package com.madhumangal.stt

import android.content.Context
import com.madhumangal.MadhumangalApplication
import com.madhumangal.ai.TinyAiProcessor
import com.madhumangal.audio.AudioRecordingState
import com.madhumangal.core.audio.SttFallbackDecision
import com.madhumangal.core.audio.SttFallbackPolicy
import com.madhumangal.core.database.SpeakerProfile
import com.madhumangal.core.database.SpeakerProfileDao
import com.madhumangal.core.database.TranscriptUtterance
import com.madhumangal.core.database.TranscriptUtteranceDao
import com.madhumangal.core.kernel.PluginRegistry
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.AudioStreamConfig
import com.madhumangal.core.pluginapi.stt.SpeakerSegment
import com.madhumangal.core.pluginapi.stt.SttCapability as PluginSttCapability
import com.madhumangal.core.pluginapi.stt.SttPlugin
import com.madhumangal.data.AudioSegment
import com.madhumangal.data.AudioSegmentDao
import com.madhumangal.data.NoteTaskDao
import com.madhumangal.data.PreferencesRepository
import com.madhumangal.data.SttCapability
import com.madhumangal.data.Transcription
import com.madhumangal.data.TranscriptionDao
import com.madhumangal.data.UserPreferences
import com.madhumangal.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class TranscriptionManager(
    private val context: Context,
    private val audioSegmentDao: AudioSegmentDao,
    private val transcriptionDao: TranscriptionDao,
    private val noteTaskDao: NoteTaskDao,
    private val pluginRegistryProvider: (() -> PluginRegistry?)? = null,
    private val transcriptUtteranceDao: TranscriptUtteranceDao? = null,
    private val speakerProfileDao: SpeakerProfileDao? = null
) {
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val transcriptionQueue = Channel<Pair<Long, String?>>(Channel.UNLIMITED)
    private val prefsRepo = PreferencesRepository(context)
    private val sttEngine: SpeechToTextEngine = HindiHinglishSTTEngine(context, prefsRepo)
    private val tinyAiProcessor = TinyAiProcessor()

    init {
        scope.launch {
            for ((segmentId, liveTranscript) in transcriptionQueue) {
                processSegment(segmentId, liveTranscript)
            }
        }
    }

    fun enqueueTranscription(segmentId: Long, liveTranscript: String? = null) {
        scope.launch {
            transcriptionQueue.send(Pair(segmentId, liveTranscript))
        }
    }

    private suspend fun processSegment(segmentId: Long, liveTranscript: String?) {
        val segment = audioSegmentDao.getSegmentById(segmentId) ?: return

        // Update status to TRANSCRIBING
        val updatedSegment = segment.copy(status = AudioSegment.STATUS_TRANSCRIBING)
        audioSegmentDao.updateSegment(updatedSegment)

        val audioFile = File(segment.filePath)
        val prefs = prefsRepo.userPreferencesFlow.first()

        var failureReason: String? = null
        val textToUse = if (!liveTranscript.isNullOrBlank()) {
            liveTranscript
        } else {
            val hasAudioFile = audioFile.exists() && audioFile.length() > 44
            val isVoskInstalled = LiveSessionPersistenceHelper.isAnyVoskInstalled(context, prefs.selectedSttModel)
            when (val decision = SttFallbackPolicy.resolve(
                selectedSttModel = prefs.selectedSttModel,
                hasAudioFile = hasAudioFile,
                isVoskInstalled = isVoskInstalled,
                activeGoogleError = AudioRecordingState.liveSttError.value
            )) {
                is SttFallbackDecision.GoogleNoMatch -> {
                    failureReason = decision.diagnosticMessage
                    "[ERROR] $failureReason"
                }
                is SttFallbackDecision.MissingOfflineModel -> {
                    failureReason = decision.diagnosticMessage
                    "[ERROR] $failureReason"
                }
                is SttFallbackDecision.UseOfflineVoskFallback,
                is SttFallbackDecision.DecodeWithSelectedEngine -> {
                    if (!hasAudioFile) {
                        failureReason = "Audio file missing or empty (${audioFile.name})"
                        "[ERROR] $failureReason"
                    } else {
                        val pluginDecoded = decodeViaPluginRegistry(audioFile, prefs)
                        if (pluginDecoded != null) {
                            pluginDecoded
                        } else {
                            val targetModel = if (decision is SttFallbackDecision.UseOfflineVoskFallback) {
                                LiveSessionPersistenceHelper.resolveInstalledVoskModelId(context)
                            } else {
                                prefs.selectedSttModel
                            }
                            AppLogger.i("TRANSCRIPTION", "Decoding ${audioFile.name} with offline model ($targetModel)...")
                            val res = sttEngine.transcribeAudioFile(audioFile, targetModel)
                            val decoded = res.getOrNull()
                            if (!decoded.isNullOrBlank() && !decoded.startsWith("[Offline model not ready")) {
                                decoded
                            } else {
                                failureReason = res.exceptionOrNull()?.message
                                    ?: AudioRecordingState.liveSttError.value
                                    ?: SttFallbackPolicy.DEFAULT_VOSK_MISSING_MESSAGE
                                "[ERROR] $failureReason"
                            }
                        }
                    }
                }
            }
        }

        if (failureReason != null) {
            com.madhumangal.util.AppLogger.e(
                "TRANSCRIPTION",
                "Transcription FAILED for ${audioFile.name}: $failureReason (skipping transcript/AI notes file saves)"
            )
            transcriptionDao.insertTranscription(
                Transcription(
                    segmentId = segment.id,
                    text = textToUse,
                    timestampMillis = segment.startTimeMillis,
                    durationSeconds = segment.durationSeconds,
                    confidence = 0.0f
                )
            )
            audioSegmentDao.updateSegment(segment.copy(status = AudioSegment.STATUS_FAILED))
            com.madhumangal.audio.AudioRecordingState.liveSttError.value = failureReason
            return
        }

        // Insert into transcriptions table
        val transcription = Transcription(
            segmentId = segment.id,
            text = textToUse,
            timestampMillis = segment.startTimeMillis,
            durationSeconds = segment.durationSeconds,
            confidence = 0.95f
        )
        val transcriptionId = transcriptionDao.insertTranscription(transcription)

        // Update live transcript display, diarize, save TranscriptUtterance & publish to EventBus ONLY if real speech
        val isRealSpeech = !textToUse.startsWith("[Ambient") &&
            !textToUse.startsWith("[Silence") &&
            !textToUse.startsWith("[No speech detected") &&
            !textToUse.startsWith("[Audio Recorded") &&
            !textToUse.startsWith("[ERROR]")
        if (isRealSpeech) {
            val diarizedSegment = if (audioFile.exists() && audioFile.length() > 44L) {
                diarizeSegmentIfHealthy(audioFile, prefs.sampleRate.coerceAtLeast(16_000))
            } else {
                null
            }
            val (resolvedSpeakerId, resolvedSpeakerLabel) = resolveSpeakerIdentity(diarizedSegment?.speakerLabel)
            runCatching {
                resolveTranscriptUtteranceDao()?.insert(
                    TranscriptUtterance(
                        segmentId = segment.id,
                        speakerId = resolvedSpeakerId,
                        speakerLabel = resolvedSpeakerLabel,
                        text = textToUse,
                        languageTag = prefs.selectedLanguage,
                        startOffsetMs = diarizedSegment?.startMs ?: 0L,
                        endOffsetMs = diarizedSegment?.endMs ?: (segment.durationSeconds * 1000L),
                        absoluteTimestampMs = segment.startTimeMillis + (diarizedSegment?.startMs ?: 0L),
                        confidence = diarizedSegment?.confidence ?: 0.95f
                    )
                )
            }

            com.madhumangal.audio.AudioRecordingState.liveTranscript.value = textToUse
            if (liveTranscript.isNullOrBlank()) {
                runCatching {
                    val app = context.applicationContext as? MadhumangalApplication ?: return@runCatching
                    app.eventBus.publish(
                        com.madhumangal.core.pluginapi.events.MadhuEvent.TranscriptCaptured(
                            segmentId = segment.id,
                            text = textToUse,
                            speakerLabel = resolvedSpeakerLabel.takeIf { it != "Unknown" } ?: "SPEAKER_000",
                            isFinal = true,
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        // Process with Tiny AI to extract NoteTasks ONLY if real speech is present!
        val extractedTasks = if (isRealSpeech) {
            val hierarchical = tinyAiProcessor.processTranscriptionHierarchical(textToUse, transcriptionId)
            val saved = tinyAiProcessor.saveHierarchicalTasksToDatabase(noteTaskDao, hierarchical)
            com.madhumangal.util.AppLogger.i("AI", "Extracted ${saved.size} background tasks into Dashboard:")
            for ((idx, task) in saved.withIndex()) {
                com.madhumangal.util.AppLogger.i("AI", "  [Task #${idx + 1}] \"${task.title}\" | Group: ${task.categoryGroup} | Prio: ${task.priority}")
            }
            saved
        } else {
            emptyList()
        }

        // Save transcription and AI notes files ONLY when real speech was captured (avoid empty dummy saves)
        if (isRealSpeech) {
            try {
                com.madhumangal.util.AppStorageManager.saveTranscriptionToFile(
                    context = context,
                    audioFileName = audioFile.name,
                    text = textToUse,
                    durationSeconds = segment.durationSeconds,
                    overlapSeconds = segment.overlapSeconds,
                    engineName = prefs.selectedSttModel,
                    tasks = extractedTasks,
                    customTranscriptionDir = prefs.transcriptionFolderPath
                )
                com.madhumangal.util.AppStorageManager.saveNotesToFile(
                    context = context,
                    audioFileName = audioFile.name,
                    transcriptionText = textToUse,
                    tasks = extractedTasks,
                    customNotesDir = prefs.notesFolderPath
                )
            } catch (e: Exception) {
                com.madhumangal.util.AppLogger.e("STORAGE", "Error saving transcript/note file", e)
            }
        }

        // Mark segment COMPLETED
        audioSegmentDao.updateSegment(segment.copy(status = AudioSegment.STATUS_COMPLETED))

        // Check auto-delete setting
        if (prefs.autoDeleteAudio && audioFile.exists()) {
            try {
                audioFile.delete()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun resolvePluginRegistry(): PluginRegistry? {
        pluginRegistryProvider?.invoke()?.let { return it }
        val app = context.applicationContext as? MadhumangalApplication ?: return null
        return runCatching { app.pluginRegistry }.getOrNull()
    }

    private fun resolveTranscriptUtteranceDao(): TranscriptUtteranceDao? {
        transcriptUtteranceDao?.let { return it }
        val app = context.applicationContext as? MadhumangalApplication ?: return null
        return runCatching { app.database.transcriptUtteranceDao() }.getOrNull()
    }

    private fun resolveSpeakerProfileDao(): SpeakerProfileDao? {
        speakerProfileDao?.let { return it }
        val app = context.applicationContext as? MadhumangalApplication ?: return null
        return runCatching { app.database.speakerProfileDao() }.getOrNull()
    }

    suspend fun checkpointLiveSession(
        sessionId: String,
        sessionTimestamp: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        text: String,
        existingSegmentId: Long? = null
    ): Long? = LiveSessionPersistenceHelper.checkpointLiveSession(
        audioSegmentDao = audioSegmentDao,
        transcriptionDao = transcriptionDao,
        sessionId = sessionId,
        sessionTimestamp = sessionTimestamp,
        startTimeMillis = startTimeMillis,
        endTimeMillis = endTimeMillis,
        text = text,
        existingSegmentId = existingSegmentId
    )

    fun persistLiveOnlySession(
        sessionId: String,
        sessionTimestamp: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        liveTranscript: String,
        selectedSttModel: String,
        activeGoogleError: String?,
        existingSegmentId: Long? = null
    ) {
        scope.launch {
            LiveSessionPersistenceHelper.persistFinalLiveSession(
                context = context,
                audioSegmentDao = audioSegmentDao,
                transcriptionDao = transcriptionDao,
                sessionId = sessionId,
                sessionTimestamp = sessionTimestamp,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                liveTranscript = liveTranscript,
                selectedSttModel = selectedSttModel,
                activeGoogleError = activeGoogleError,
                existingSegmentId = existingSegmentId,
                processSegment = { segId, cleanText -> processSegment(segId, cleanText) }
            )
        }
    }

    internal suspend fun processSegmentForTest(segmentId: Long, liveTranscript: String? = null) {
        processSegment(segmentId, liveTranscript)
    }

    private suspend fun diarizeSegmentIfHealthy(audioFile: File, sampleRateHz: Int): SpeakerSegment? {
        val registry = resolvePluginRegistry() ?: return null
        for (plugin in registry.diarizationPlugins()) {
            val isHealthy = runCatching { plugin.healthCheck() == PluginHealth.Healthy }.getOrDefault(false)
            if (!isHealthy) continue
            val result = runCatching { plugin.diarize(audioFile.absolutePath, sampleRateHz) }.getOrNull() ?: continue
            val segments = result.getOrNull().orEmpty()
            if (segments.isEmpty()) continue
            return segments.maxWithOrNull(
                compareBy<SpeakerSegment> { (it.endMs - it.startMs).coerceAtLeast(0L) }
                    .thenBy { it.confidence }
            )
        }
        return null
    }

    private suspend fun resolveSpeakerIdentity(rawLabel: String?): Pair<Long?, String> {
        val cleanLabel = rawLabel?.trim()?.takeIf { it.isNotEmpty() } ?: return null to "Unknown"
        val dao = resolveSpeakerProfileDao() ?: return null to cleanLabel
        var profile: SpeakerProfile? = dao.getByLabel(cleanLabel) ?: dao.getByDisplayName(cleanLabel)
        var hops = 0
        while (profile?.mergedIntoId != null && hops < 4) {
            profile = dao.getById(profile.mergedIntoId!!) ?: break
            hops++
        }
        if (profile == null) return null to cleanLabel
        val effectiveLabel = profile.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: profile.label
        return profile.id to effectiveLabel
    }

    private suspend fun decodeViaPluginRegistry(audioFile: File, prefs: UserPreferences): String? {
        val registry = resolvePluginRegistry() ?: return null
        val preferredId = when {
            prefs.selectedSttModel.startsWith("vosk") -> "vosk_stt"
            prefs.selectedSttModel == UserPreferences.STT_MODEL_GOOGLE_SPEECH -> "vosk_stt"
            else -> prefs.selectedSttModel
        }
        val allowFallback = preferredId == "vosk_stt" || prefs.cloudApiKey.isBlank()
        val candidates = buildList {
            (registry.findById(preferredId) as? SttPlugin)?.let { add(it) }
            if (allowFallback) {
                registry.sttPlugins()
                    .filter { it.pluginId != preferredId && it.capability != PluginSttCapability.LIVE_ONLY }
                    .forEach { add(it) }
            }
        }
        for (plugin in candidates) {
            if (plugin.capability == PluginSttCapability.LIVE_ONLY) continue
            val healthy = runCatching { plugin.healthCheck() == PluginHealth.Healthy }.getOrDefault(false)
            if (!healthy) continue

            val config = AudioStreamConfig(
                sampleRateHz = prefs.sampleRate.coerceAtLeast(16_000),
                channels = 1,
                bitsPerSample = 16,
                languageTag = prefs.selectedLanguage
            )
            val result = plugin.transcribeFile(audioFile.absolutePath, config)
            if (result.isSuccess) {
                val combined = result.getOrThrow()
                    .mapNotNull { it.text.trim().takeIf(String::isNotBlank) }
                    .joinToString(" ")
                    .trim()
                return if (combined.isNotBlank()) combined else "[Silence: ${audioFile.name}]"
            }
        }
        return null
    }
}
