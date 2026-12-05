package com.madhumangal.plugins.voiceinterrupter

import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.stt.SpeakerIdentityOperations
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationInput
import com.madhumangal.core.pluginapi.voice.VoiceEvaluationResult
import com.madhumangal.core.pluginapi.voice.VoiceRuntimeConfigProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicVoiceInterrupterPluginTest {

    @Test
    fun `healthCheck validates non-blank dynamic botName`() = runTest {
        val blankPlugin = DynamicVoiceInterrupterPlugin(fakeConfig(botName = "   "))
        assertTrue(blankPlugin.healthCheck() is PluginHealth.Unavailable)

        val readyPlugin = DynamicVoiceInterrupterPlugin(fakeConfig(botName = "Nova"))
        assertEquals(PluginHealth.Healthy, readyPlugin.healthCheck())
    }

    @Test
    fun `wake matcher matches Unicode Devanagari and Latin tokens with true boundaries`() {
        val aliases = setOf("नोवा", "नौवा")

        val latin = DynamicWakeWordMatcher.matchWakeWord("Hey Nova, set an alarm", "Nova", aliases)
        assertEquals("Nova", latin?.matchedToken)
        assertEquals("set an alarm", latin?.strippedQuery)

        val devanagari = DynamicWakeWordMatcher.matchWakeWord("नोवा तारीख बताओ", "Nova", aliases)
        assertEquals("नोवा", devanagari?.matchedToken)
        assertEquals("तारीख बताओ", devanagari?.strippedQuery)

        val embeddedWord = DynamicWakeWordMatcher.matchWakeWord("सुनोवा तारीख बताओ", "Nova", aliases)
        assertNull("Devanagari boundary must not match inside compound word", embeddedWord)

        val mangalWake = DynamicWakeWordMatcher.matchWakeWord("हे मंगल, अलार्म लगाओ", "मंगल", emptySet())
        assertEquals("मंगल", mangalWake?.matchedToken)
        assertEquals("अलार्म लगाओ", mangalWake?.strippedQuery)

        assertNull(
            "Devanagari boundary must not match inside अमंगल",
            DynamicWakeWordMatcher.matchWakeWord("अमंगल बात मत करो", "मंगल", emptySet())
        )
        assertNull(
            "Devanagari boundary must not match inside सुमंगल",
            DynamicWakeWordMatcher.matchWakeWord("सुमंगल आओ", "मंगल", emptySet())
        )
    }

    @Test
    fun `mid-session swap of customBotName to Jarvis and मंगल updates wake matching immediately`() = runTest {
        var activeBotName = "Nova"
        val mutableConfig = object : VoiceRuntimeConfigProvider {
            override suspend fun currentBotName(): String = activeBotName
            override suspend fun currentWakeAliases(): Set<String> = emptySet()
            override suspend fun currentNoiseGateDb(): Int = -20
            override suspend fun currentModelsDirectoryPath(): String = ""
            override suspend fun selectedSttPluginId(): String = "vosk_stt"
            override suspend fun selectedLanguageTag(): String = "hi-IN"
        }
        val plugin = DynamicVoiceInterrupterPlugin(mutableConfig)

        val initialWake = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova open notes", timestampMs = 1000L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        ) as VoiceEvaluationResult.AcceptedQuery
        assertEquals("Nova", initialWake.matchedWakeToken)
        plugin.resetWindow()

        activeBotName = "Jarvis"
        assertEquals(
            VoiceEvaluationResult.Ignored,
            plugin.evaluateUtterance(
                VoiceEvaluationInput("Nova open notes", timestampMs = 4000L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
            )
        )
        val jarvisWake = plugin.evaluateUtterance(
            VoiceEvaluationInput("Hey Jarvis set reminder", timestampMs = 4500L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        ) as VoiceEvaluationResult.AcceptedQuery
        assertTrue(jarvisWake.triggeredByWakeWord)
        assertEquals("Jarvis", jarvisWake.matchedWakeToken)
        assertEquals("set reminder", jarvisWake.queryText)
        plugin.resetWindow()

        activeBotName = "मंगल"
        assertEquals(
            VoiceEvaluationResult.Ignored,
            plugin.evaluateUtterance(
                VoiceEvaluationInput("Jarvis मौसम बताओ", timestampMs = 8000L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
            )
        )
        val mangalWake = plugin.evaluateUtterance(
            VoiceEvaluationInput("मंगल मौसम बताओ", timestampMs = 8500L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        ) as VoiceEvaluationResult.AcceptedQuery
        assertTrue(mangalWake.triggeredByWakeWord)
        assertEquals("मंगल", mangalWake.matchedWakeToken)
        assertEquals("मौसम बताओ", mangalWake.queryText)
    }

    @Test
    fun `anti-echo gate blocks TTS playback, 1200ms post-TTS grace, and sub-gate noise`() = runTest {
        val plugin = DynamicVoiceInterrupterPlugin(fakeConfig(botName = "Nova", noiseGateDb = -20))

        val whileTts = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova hello", timestampMs = 5000L, inputDb = -10, isTtsSpeaking = true, lastTtsEndedMs = 4000L)
        )
        assertEquals(VoiceEvaluationResult.Ignored, whileTts)

        val withinGrace = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova hello", timestampMs = 5199L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 4000L)
        )
        assertEquals(VoiceEvaluationResult.Ignored, withinGrace)

        val lowDb = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova hello", timestampMs = 6000L, inputDb = -25, isTtsSpeaking = false, lastTtsEndedMs = 4000L)
        )
        assertEquals(VoiceEvaluationResult.Ignored, lowDb)

        val afterGrace = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova hello", timestampMs = 5200L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 4000L)
        )
        assertTrue(afterGrace is VoiceEvaluationResult.AcceptedQuery)
    }

    @Test
    fun `dedupe window blocks identical normalized utterances within 2500ms`() = runTest {
        val plugin = DynamicVoiceInterrupterPlugin(fakeConfig(botName = "Nova"))

        val first = plugin.evaluateUtterance(
            VoiceEvaluationInput("Nova time please", timestampMs = 10_000L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        )
        assertTrue(first is VoiceEvaluationResult.AcceptedQuery)

        val duplicate = plugin.evaluateUtterance(
            VoiceEvaluationInput("nova time please!", timestampMs = 12_500L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        )
        assertEquals(VoiceEvaluationResult.Ignored, duplicate)

        val afterWindow = plugin.evaluateUtterance(
            VoiceEvaluationInput("nova time please", timestampMs = 12_501L, inputDb = -10, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        )
        assertTrue(afterWindow is VoiceEvaluationResult.AcceptedQuery)
    }

    @Test
    fun `follow-up window pauses during TTS, refreshes on follow-up, and closes on dismissal`() = runTest {
        val plugin = DynamicVoiceInterrupterPlugin(fakeConfig(botName = "Nova", aliases = setOf("नोवा")))

        val wake = plugin.evaluateUtterance(
            VoiceEvaluationInput("नोवा मौसम बताओ", timestampMs = 1000L, inputDb = -12, isTtsSpeaking = false, lastTtsEndedMs = 0L)
        ) as VoiceEvaluationResult.AcceptedQuery
        assertTrue(wake.triggeredByWakeWord)
        assertTrue(plugin.isFollowUpWindowActive)
        assertEquals(15, plugin.remainingWindowSeconds)

        plugin.onTtsStarted(1100L)
        assertEquals(15, plugin.tickFollowUpWindow(2100L, elapsedStepSeconds = 1))
        plugin.onTtsCompleted(2500L)

        assertEquals(13, plugin.tickFollowUpWindow(4500L, elapsedStepSeconds = 2))

        val followUp = plugin.evaluateUtterance(
            VoiceEvaluationInput("कल का भी बताओ", timestampMs = 5000L, inputDb = -12, isTtsSpeaking = false, lastTtsEndedMs = 2500L)
        ) as VoiceEvaluationResult.AcceptedQuery
        assertFalse(followUp.triggeredByWakeWord)
        assertEquals(15, plugin.remainingWindowSeconds)

        val nonDismissal = DynamicWakeWordMatcher.matchDismissal("बस्ता लाना है")
        assertNull(nonDismissal)

        val dismissed = plugin.evaluateUtterance(
            VoiceEvaluationInput("बाय", timestampMs = 9000L, inputDb = -12, isTtsSpeaking = false, lastTtsEndedMs = 2500L)
        )
        assertTrue(dismissed is VoiceEvaluationResult.Dismissed)
        assertFalse(plugin.isFollowUpWindowActive)
        assertEquals(0, plugin.remainingWindowSeconds)
    }

    @Test(timeout = 15_000)
    fun `dynamic voice speaker naming renames last unknown speaker in English and Devanagari Hindi`() = runTest {
        val renamedCalls = mutableListOf<Pair<Long, String>>()
        val fakeIdentityOps = object : SpeakerIdentityOperations {
            override suspend fun findLastUnknownSpeakerId(): Long = 42L
            override suspend fun renameSpeaker(speakerId: Long, displayName: String): Result<Unit> {
                renamedCalls += speakerId to displayName
                return Result.success(Unit)
            }
            override suspend fun mergeSpeakers(sourceId: Long, targetId: Long): Result<Unit> = Result.success(Unit)
        }

        val englishPlugin = DynamicVoiceInterrupterPlugin(
            configProvider = fakeConfig(botName = "Jarvis"),
            speakerIdentityOperations = fakeIdentityOps
        )
        val englishResult = englishPlugin.evaluateUtterance(
            VoiceEvaluationInput(
                transcript = "Jarvis, that voice was Rahul",
                timestampMs = 5000L,
                inputDb = -10,
                isTtsSpeaking = false,
                lastTtsEndedMs = 0L
            )
        ) as VoiceEvaluationResult.AcceptedQuery
        assertEquals("Rahul", englishResult.speakerRenamedTo)
        assertEquals(listOf(42L to "Rahul"), renamedCalls)

        val hindiPlugin = DynamicVoiceInterrupterPlugin(
            configProvider = fakeConfig(botName = "मंगल"),
            speakerIdentityOperations = fakeIdentityOps
        )
        val hindiResult = hindiPlugin.evaluateUtterance(
            VoiceEvaluationInput(
                transcript = "मंगल, वह आवाज़ राहुल की थी",
                timestampMs = 8000L,
                inputDb = -10,
                isTtsSpeaking = false,
                lastTtsEndedMs = 0L
            )
        ) as VoiceEvaluationResult.AcceptedQuery
        assertEquals("राहुल", hindiResult.speakerRenamedTo)
        assertEquals(listOf(42L to "Rahul", 42L to "राहुल"), renamedCalls)
    }

    private fun fakeConfig(
        botName: String,
        aliases: Set<String> = emptySet(),
        noiseGateDb: Int = -20
    ) = object : VoiceRuntimeConfigProvider {
        override suspend fun currentBotName(): String = botName
        override suspend fun currentWakeAliases(): Set<String> = aliases
        override suspend fun currentNoiseGateDb(): Int = noiseGateDb
        override suspend fun currentModelsDirectoryPath(): String = ""
        override suspend fun selectedSttPluginId(): String = "vosk_stt"
        override suspend fun selectedLanguageTag(): String = "hi-IN"
    }
}
