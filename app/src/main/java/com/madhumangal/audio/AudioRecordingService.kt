package com.madhumangal.audio

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.madhumangal.MadhumangalApplication
import com.madhumangal.core.audio.AudioRecordingState
import com.madhumangal.core.audio.DualBusAudioSplitter
import com.madhumangal.core.audio.LiveMicArbiter
import com.madhumangal.core.audio.LiveMicDecision
import com.madhumangal.core.audio.LiveTranscriptBus
import com.madhumangal.core.audio.VadFrameTracker
import com.madhumangal.core.pluginapi.mode.OperatingMode
import com.madhumangal.data.UserPreferences
import com.madhumangal.stt.LiveSpeechRecognizer
import com.madhumangal.stt.VoskLiveTranscriber
import com.madhumangal.util.AppLogger
import com.madhumangal.util.AppStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AudioRecordingService : Service() {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lifecycleLock = Any()

    private var audioRecord: AudioRecord? = null
    private var acousticEchoCanceler: AcousticEchoCanceler? = null
    @Volatile private var isRecording = false
    @Volatile private var isSttPausedForTts = false
    private var recordingThread: Thread? = null
    private var timerJob: Job? = null
    private var startPipelineJob: Job? = null

    private lateinit var bufferManager: AudioBufferManager
    @Volatile private var hardwareSampleRate = 16000
    @Volatile private var targetSampleRate = UserPreferences.QUALITY_SPEECH
    @Volatile private var dualBusSplitter = DualBusAudioSplitter(16000, UserPreferences.QUALITY_SPEECH)
    private val vadFrameTracker = VadFrameTracker()
    private val speechAccumulator = SpeechCycleAccumulator()

    private var voskLiveTranscriber: VoskLiveTranscriber? = null
    private var liveSpeechRecognizer: LiveSpeechRecognizer? = null
    private var liveSttPluginSession: LiveSttPluginSession? = null

    private var sessionTimestamp: String = ""
    @Volatile private var sessionStartTimeMillis: Long = 0L
    private var subtitleSequence: Int = 0
    @Volatile private var customTranscriptionDir: String? = null
    @Volatile private var currentLogExtension: String = "txt"
    @Volatile private var latestPrefs: UserPreferences? = null
    @Volatile private var activeMicDecision: LiveMicDecision = LiveMicArbiter.resolve(UserPreferences.STT_MODEL_GOOGLE_SPEECH, true)
    @Volatile private var liveCheckpointSegmentId: Long? = null

    private val prefsRepo by lazy {
        (applicationContext as MadhumangalApplication).preferencesRepository
    }

    inner class LocalBinder : Binder() {
        fun getService(): AudioRecordingService = this@AudioRecordingService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        instance = this
        (applicationContext as MadhumangalApplication).voiceAssistantManager
        val audioDir = AppStorageManager.getAudioDirectory(applicationContext)

        bufferManager = AudioBufferManager(
            outputDirectory = audioDir,
            bufferLengthSeconds = 1800,
            overlapSeconds = 10,
            sampleRate = UserPreferences.QUALITY_TINIEST,
            skipSilence = true,
            onSegmentCreated = { file, startTime, endTime, duration, overlap ->
                voskLiveTranscriber?.flushRemaining()
                val speechCaptured = speechAccumulator.consumeCycleSpeech()
                onAudioSegmentSaved(file, startTime, endTime, duration, overlap, speechCaptured)
            }
        )

        AudioLivePipelineHelper.startModeEngineObserver(applicationContext, serviceScope)

        serviceScope.launch {
            var previousMode = OperatingMode.REPLY
            prefsRepo.userPreferencesFlow.collectLatest { prefs ->
                latestPrefs = prefs
                applyPreferences(prefs)
                previousMode = AudioLivePipelineHelper.syncOperatingModeChange(
                    applicationContext, serviceScope, previousMode, prefs.operatingMode
                )
            }
        }
    }

    private fun applyPreferences(prefs: UserPreferences) {
        bufferManager.outputDirectory = AppStorageManager.getAudioDirectory(applicationContext, prefs.audioFolderPath)
        customTranscriptionDir = prefs.transcriptionFolderPath
        bufferManager.bufferLengthSeconds = prefs.bufferLengthSeconds
        bufferManager.overlapSeconds = prefs.overlapSeconds
        if (targetSampleRate != prefs.sampleRate) {
            targetSampleRate = prefs.sampleRate
            dualBusSplitter = DualBusAudioSplitter(hardwareSampleRate, targetSampleRate)
            bufferManager.sampleRate = targetSampleRate
            AudioRecordingState.actualSampleRate.value = targetSampleRate
        }
        bufferManager.skipSilence = prefs.skipSilence
        currentLogExtension = prefs.logFileExtension
        AudioRecordingState.muteRecognizerBeepsAfterFirstStart.value = prefs.muteRecognizerBeepsAfterFirstStart
        liveSpeechRecognizer?.setLanguage(prefs.selectedLanguage)
        liveSpeechRecognizer?.setMuteBeepsAfterFirstStart(prefs.muteRecognizerBeepsAfterFirstStart)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START, null -> startRecording()
            ACTION_STOP -> stopRecording()
            else -> if (!isRecording) {
                AudioServiceNotificationHelper.stopForegroundAndCancel(this, NOTIFICATION_ID)
                stopSelf()
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        synchronized(lifecycleLock) {
            if (isRecording) return
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                AudioRecordingState.statusMessage.value = "Microphone permission required"; stopSelf(); return
            }

            val notification = AudioServiceNotificationHelper.buildRecordingNotification(
                context = this, bufferLengthSeconds = bufferManager.bufferLengthSeconds, sampleRate = targetSampleRate
            )
            if (!AudioServiceNotificationHelper.tryStartForegroundCompat(this, NOTIFICATION_ID, notification)) {
                AudioRecordingState.statusMessage.value = "Foreground recording blocked"; stopSelf(); return
            }

            isRecording = true
            isSttPausedForTts = false
            (applicationContext as? MadhumangalApplication)?.voiceAssistantManager?.onRecordingSessionStarted()
            sessionStartTimeMillis = System.currentTimeMillis()
            sessionTimestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(sessionStartTimeMillis))
            subtitleSequence = 0
            liveCheckpointSegmentId = null
            vadFrameTracker.reset()

            AudioRecordingState.isRunning.value = true; AudioRecordingState.isAudioRecordCapturing.value = false
            AudioRecordingState.isMicMuted.value = false
            AudioRecordingState.currentSessionId.value = "session_$sessionTimestamp"; AudioRecordingState.statusMessage.value = "RECORDING LIVE"
            AudioRecordingState.elapsedSeconds.value = 0L; AudioRecordingState.liveTranscript.value = ""; AudioRecordingState.liveSttError.value = null

            timerJob?.cancel()
            timerJob = serviceScope.launch {
                while (isActive && isRecording) {
                    delay(1000)
                    AudioRecordingState.elapsedSeconds.value = AudioRecordingState.elapsedSeconds.value + 1
                }
            }

            startPipelineJob?.cancel()
            startPipelineJob = serviceScope.launch {
                val currentPrefs = latestPrefs ?: prefsRepo.userPreferencesFlow.first()
                applyPreferences(currentPrefs)
                if (!isActive || !isRecording) return@launch

                val micDecision = LiveMicArbiter.resolve(currentPrefs.selectedSttModel, currentPrefs.liveTranscribe, currentPrefs.operatingMode)
                activeMicDecision = micDecision
                speechAccumulator.syncToLiveTranscriptBus = !micDecision.useExternalSpeechRecognizer
                LiveTranscriptBus.startSession("session_$sessionTimestamp", micDecision.engineBadgeLabel)
                AudioRecordingState.isAudioRecordCapturing.value = micDecision.shouldCaptureAudioRecord

                AppLogger.startNewSession(applicationContext, customLogsDir = currentPrefs.logsFolderPath.ifBlank { null }, extension = currentLogExtension)
                AppLogger.i("AUDIO", "Recording started ($sessionTimestamp): Engine=${micDecision.activeEngineId}, AudioRecord=${micDecision.shouldCaptureAudioRecord}, Mode=${currentPrefs.operatingMode}")
                LiveSessionFinalizer.startLiveSttEngine(
                    appContext = applicationContext, prefs = currentPrefs, micDecision = micDecision,
                    serviceScope = serviceScope, mainHandler = mainHandler, isStillRecording = { isRecording },
                    onPartial = { if (!isSttPausedForTts) speechAccumulator.onPartial(it) }, onFinal = { handleFinalUtterance(it) },
                    onPluginSession = { liveSttPluginSession = it }, onVoskReady = { voskLiveTranscriber = it },
                    onGoogleReady = { liveSpeechRecognizer = it }
                )

                if (micDecision.shouldCaptureAudioRecord) {
                    val recordPair = AudioLivePipelineHelper.createAudioRecord(targetSampleRate)
                    if (recordPair == null) {
                        AudioRecordingState.statusMessage.value = "ERROR: Microphone Incompatible"
                        stopRecording()
                        return@launch
                    }
                    synchronized(lifecycleLock) {
                        if (!isRecording) {
                            AudioLivePipelineHelper.releaseSilently { recordPair.first.release() }
                            return@synchronized
                        }
                        audioRecord = recordPair.first
                        acousticEchoCanceler = AudioLivePipelineHelper.attachAcousticEchoCanceler(recordPair.first.audioSessionId)
                        hardwareSampleRate = recordPair.second
                        dualBusSplitter = DualBusAudioSplitter(hardwareSampleRate, targetSampleRate)
                        bufferManager.sampleRate = targetSampleRate
                        AudioRecordingState.actualSampleRate.value = targetSampleRate
                        audioRecord?.startRecording()
                        launchCaptureThread()
                    }
                }
            }
        }
    }

    private fun handleFinalUtterance(text: String) {
        val arbitrator = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager?.audioArbitrator
        if (arbitrator?.shouldRejectTranscript(text) == true) {
            AppLogger.d("STT", "Rejected post-TTS echo transcript")
            return
        }
        val (utteranceStartMs, utteranceEndMs) = vadFrameTracker.resolveUtteranceWindow()
        subtitleSequence++
        AppStorageManager.appendLiveSessionSrt(
            context = applicationContext, sessionTimestamp = sessionTimestamp, entryIndex = subtitleSequence,
            startMs = utteranceStartMs, endMs = utteranceEndMs, text = text, customDir = customTranscriptionDir
        )
        speechAccumulator.onFinal(text)
        AudioLivePipelineHelper.publishFinalTranscriptEvent(
            appContext = applicationContext, scope = serviceScope, segmentId = 0L,
            text = text, timestampMs = System.currentTimeMillis()
        )
        (applicationContext as? MadhumangalApplication)?.voiceAssistantManager?.onFinalTranscript(text)
        if (!activeMicDecision.shouldCaptureAudioRecord) {
            val committed = LiveTranscriptBus.state.value.committedText.ifBlank { text }
            val ts = sessionTimestamp
            val startMs = sessionStartTimeMillis
            serviceScope.launch {
                val app = applicationContext as? MadhumangalApplication ?: return@launch
                liveCheckpointSegmentId = app.transcriptionManager.checkpointLiveSession(
                    "session_$ts", ts, startMs, System.currentTimeMillis(), committed, liveCheckpointSegmentId
                )
            }
        }
    }

    private fun launchCaptureThread() {
        recordingThread = Thread {
            val audioBuffer = ByteArray(2048)
            try {
                while (isRecording && !Thread.currentThread().isInterrupted) {
                    val record = audioRecord ?: break
                    val read = try { record.read(audioBuffer, 0, audioBuffer.size) } catch (_: Throwable) { -1 }
                    if (read > 0 && isRecording && !isSttPausedForTts && !AudioRecordingState.isMicMuted.value) {
                        val dualFrame = dualBusSplitter.split(audioBuffer, read)
                        val analysisPcm = dualFrame.analysisPcm16kHz
                        vadFrameTracker.markSpeechFrame(analysisPcm.size, vadFrameTracker.isSpeechFrame(analysisPcm, analysisPcm.size))
                        liveSttPluginSession?.feedAudio(analysisPcm, analysisPcm.size)
                        voskLiveTranscriber?.feedAudio(analysisPcm, analysisPcm.size)
                        bufferManager.appendPcmData(dualFrame.archivalPcm, dualFrame.archivalPcm.size)
                        AudioLivePipelineHelper.updateLevelMeters(audioBuffer, read)
                    }
                }
            } catch (e: Throwable) {
                AppLogger.w("AUDIO", "Recording thread terminated cleanly: ${e.message}")
            }
        }.apply { name = "Madhumangal-AudioRecord"; start() }
    }

    fun stopRecording() {
        val wasRecording: Boolean; val threadToJoin: Thread?; val micDecision = activeMicDecision
        val activeTs = sessionTimestamp; val startedMs = sessionStartTimeMillis; val checkpointId = liveCheckpointSegmentId
        val activeGoogleError = AudioRecordingState.liveSttError.value
        val activeSttModel = latestPrefs?.selectedSttModel ?: UserPreferences.STT_MODEL_GOOGLE_SPEECH
        synchronized(lifecycleLock) {
            wasRecording = isRecording; isRecording = false; AudioRecordingState.reset()
            startPipelineJob?.cancel(); startPipelineJob = null; timerJob?.cancel(); timerJob = null
            threadToJoin = recordingThread; recordingThread = null
        }

        AudioLivePipelineHelper.releaseSilently { threadToJoin?.interrupt(); threadToJoin?.join(500) }
        mainHandler.post { AudioLivePipelineHelper.releaseSilently { liveSpeechRecognizer?.stopListening(); liveSpeechRecognizer = null } }
        AudioLivePipelineHelper.releaseSilently {
            liveSttPluginSession?.close(); voskLiveTranscriber?.flushRemaining(); voskLiveTranscriber?.close()
        }
        liveSttPluginSession = null; voskLiveTranscriber = null
        AudioLivePipelineHelper.releaseSilently { acousticEchoCanceler?.release() }; acousticEchoCanceler = null
        AudioLivePipelineHelper.releaseSilently { audioRecord?.stop(); audioRecord?.release() }; audioRecord = null
        isSttPausedForTts = false

        val accumulatedLive = LiveTranscriptBus.finishSession(clearTranscript = false).ifBlank { speechAccumulator.consumeCycleSpeech() }
        if (wasRecording) {
            LiveSessionFinalizer.persistStopOutcome(
                appContext = applicationContext, micDecision = micDecision, flushBuffer = { bufferManager.flushSegment() },
                sessionTimestamp = activeTs, startTimeMillis = startedMs, accumulatedLiveText = accumulatedLive,
                selectedSttModel = activeSttModel, activeGoogleError = activeGoogleError, checkpointSegmentId = checkpointId
            )
            AppLogger.i("AUDIO", "Recording stopped and buffer flushed")
        }
        AudioServiceNotificationHelper.stopForegroundAndCancel(this, NOTIFICATION_ID); stopSelf()
    }

    private fun onAudioSegmentSaved(file: File, startMs: Long, endMs: Long, dur: Int, overlap: Int, speech: String) {
        serviceScope.launch {
            AudioLivePipelineHelper.persistSegmentAndEnqueue(
                applicationContext, sessionTimestamp, file, startMs, endMs, dur, overlap, speech, customTranscriptionDir
            )
        }
    }

    fun pauseSttForTts() {
        isSttPausedForTts = true; AudioRecordingState.isSpeechDetected.value = false
        mainHandler.post {
            AudioLivePipelineHelper.releaseSilently { liveSpeechRecognizer?.stopListening() }
            if (activeMicDecision.useExternalSpeechRecognizer) {
                AudioLivePipelineHelper.releaseSilently { liveSttPluginSession?.close() }; liveSttPluginSession = null
            }
        }
    }

    fun resumeSttAfterTts() {
        isSttPausedForTts = false
        if (AudioRecordingState.isMicMuted.value) return
        LiveSessionFinalizer.resumeExternalSttAfterTts(
            appContext = applicationContext, prefs = latestPrefs, micDecision = activeMicDecision,
            serviceScope = serviceScope, mainHandler = mainHandler, isStillActive = { isRecording && !isSttPausedForTts },
            liveSpeechRecognizer = liveSpeechRecognizer, liveSttPluginSession = liveSttPluginSession,
            onPartial = { if (!isSttPausedForTts) speechAccumulator.onPartial(it) }, onFinal = { handleFinalUtterance(it) },
            onPluginSession = { liveSttPluginSession = it }, onVoskReady = { voskLiveTranscriber = it }, onGoogleReady = { liveSpeechRecognizer = it }
        )
    }

    override fun onDestroy() { if (instance === this) instance = null; stopRecording(); serviceScope.cancel(); super.onDestroy() }

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.madhumangal.ACTION_START"
        const val ACTION_STOP = "com.madhumangal.ACTION_STOP"
        const val ACTION_NOTIFICATION_STOP = "com.madhumangal.ACTION_NOTIFICATION_STOP"
        @Volatile var instance: AudioRecordingService? = null
            private set

        fun setMicMuted(muted: Boolean) {
            AudioRecordingState.isMicMuted.value = muted
            if (muted) {
                AudioRecordingState.clearLiveAudioLevels(); instance?.pauseSttForTts()
                if (AudioRecordingState.isRunning.value) AudioRecordingState.statusMessage.value = "MIC MUTED"
            } else {
                val active = instance
                if (active != null && active.isRecording) {
                    AudioRecordingState.statusMessage.value = "RECORDING LIVE"; active.resumeSttAfterTts()
                }
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, AudioRecordingService::class.java).apply { action = ACTION_START }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            try {
                val activeService = instance
                if (activeService != null) activeService.stopRecording() else {
                    cancelRemnantNotification(context); AudioRecordingState.reset()
                    context.stopService(Intent(context, AudioRecordingService::class.java).apply { action = ACTION_STOP })
                }
            } catch (e: Exception) {
                AppLogger.w("AUDIO", "Error stopping service via companion stop(): ${e.message}")
            } finally { cancelRemnantNotification(context) }
        }

        fun cancelRemnantNotification(context: Context) = AudioServiceNotificationHelper.cancelRemnantNotification(context, NOTIFICATION_ID)
    }
}
