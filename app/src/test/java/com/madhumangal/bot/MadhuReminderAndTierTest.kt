package com.madhumangal.bot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MadhuReminderAndTierTest {

    @Test
    fun testGranularTierVisibilityLogic() {
        fun isVisible(settingTier: String, appMode: String, isCurrentlyActive: Boolean): Boolean {
            if (isCurrentlyActive) return true
            return when (appMode) {
                "DEVELOPER" -> true
                "ADVANCED" -> settingTier == "SMART" || settingTier == "ADVANCED"
                "SMART" -> settingTier == "SMART"
                else -> false
            }
        }

        assertTrue(isVisible("SMART", "SMART", false))
        assertTrue(isVisible("SMART", "ADVANCED", false))
        assertTrue(isVisible("SMART", "DEVELOPER", false))

        assertFalse(isVisible("ADVANCED", "SMART", false))
        assertTrue(isVisible("ADVANCED", "ADVANCED", false))
        assertTrue(isVisible("ADVANCED", "DEVELOPER", false))

        assertFalse(isVisible("DEVELOPER", "SMART", false))
        assertFalse(isVisible("DEVELOPER", "ADVANCED", false))
        assertTrue(isVisible("DEVELOPER", "DEVELOPER", false))

        assertTrue(isVisible("DEVELOPER", "SMART", true))
    }

    @Test
    fun testHomeThemesSupported() {
        val themes = listOf(
            com.madhumangal.data.UserPreferences.HOME_THEME_CHARCOAL,
            com.madhumangal.data.UserPreferences.HOME_THEME_MIDNIGHT,
            com.madhumangal.data.UserPreferences.HOME_THEME_EMERALD,
            com.madhumangal.data.UserPreferences.HOME_THEME_CARBON
        )
        assertEquals(4, themes.size)
        assertTrue(themes.contains(com.madhumangal.data.UserPreferences.HOME_THEME_CHARCOAL))
        assertTrue(themes.contains(com.madhumangal.data.UserPreferences.HOME_THEME_MIDNIGHT))
        assertTrue(themes.contains(com.madhumangal.data.UserPreferences.HOME_THEME_EMERALD))
        assertTrue(themes.contains(com.madhumangal.data.UserPreferences.HOME_THEME_CARBON))
    }

    @Test
    fun testReminderTriggersDetection() {
        val reminderQueries = listOf(
            "mujhe yaad dilana",
            "Mujhe Yaad Dilana",
            "मुझे याद दिलाना",
            "याद दिलाना",
            "याद दिलाओ",
            "याद दिला देना",
            "याद दिला",
            "remind me to call Mom",
            "remind me at 5pm",
            "याद रखना कल मीटिंग है"
        )

        for (q in reminderQueries) {
            val qLower = q.lowercase(Locale.ROOT)
            val isReminder = qLower.contains("याद दिला") ||
                qLower.contains("याद दिलाना") ||
                qLower.contains("remind me") ||
                qLower.contains("याद रखना") ||
                qLower.contains("yaad dilana") ||
                qLower.contains("yaad rakhna")
            assertTrue("Expected query '$q' to be detected as reminder", isReminder)
        }
    }

    @Test
    fun testReminderFutureTimeCalculation() {
        fun extractReminderTime(query: String, baseNow: Long = System.currentTimeMillis()): Long {
            val qLower = query.lowercase(Locale.ROOT)
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = baseNow }
            return when {
                qLower.contains("कल") || qLower.contains("tomorrow") -> {
                    cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                    cal.set(java.util.Calendar.HOUR_OF_DAY, 9)
                    cal.set(java.util.Calendar.MINUTE, 0)
                    cal.timeInMillis
                }
                qLower.contains("minute") || qLower.contains("मिनट") -> {
                    val match = Regex("(\\d+)\\s*(minute|min|मिनट)").find(qLower)
                    val mins = match?.groupValues?.get(1)?.toIntOrNull() ?: 10
                    baseNow + (mins * 60 * 1000L)
                }
                else -> baseNow + (60 * 60 * 1000L)
            }
        }

        val baseNow = System.currentTimeMillis()
        val tomorrowTime = extractReminderTime("मुझे कल याद दिलाना", baseNow)
        assertTrue("Tomorrow time must be greater than now", tomorrowTime > baseNow)

        val fifteenMinTime = extractReminderTime("remind me in 15 minutes", baseNow)
        val diffMins = (fifteenMinTime - baseNow) / (60 * 1000)
        assertEquals(15L, diffMins)
    }

    @Test
    fun testDevModeAdvancedOptionVisibility() {
        val devVisibleSettings = setOf("card_display_mode", "card_theme", "card_voice_output")

        fun isOptionVisibleInAdvancedMode(
            optionKey: String,
            activeValue: String,
            currentOptionValue: String,
            allowedDevSet: Set<String>
        ): Boolean {
            if (activeValue == currentOptionValue) return true
            return allowedDevSet.contains(optionKey)
        }

        assertTrue(isOptionVisibleInAdvancedMode("card_debug", "ACTIVE_VAL", "ACTIVE_VAL", devVisibleSettings))
        assertTrue(isOptionVisibleInAdvancedMode("card_display_mode", "OTHER_VAL", "NEW_VAL", devVisibleSettings))
        assertFalse(isOptionVisibleInAdvancedMode("card_hidden_feature", "OTHER_VAL", "NEW_VAL", devVisibleSettings))
    }

    @Test
    fun testReverseRecordingsSortLogic() {
        data class Chunk(val id: Long, val timestamp: Long)
        val chunks = listOf(Chunk(1, 1000L), Chunk(2, 2000L), Chunk(3, 3000L))
        val normal = chunks.sortedBy { it.timestamp }
        assertEquals(1L, normal.first().id)
        assertEquals(3L, normal.last().id)

        val inverted = chunks.sortedByDescending { it.timestamp }
        assertEquals(3L, inverted.first().id)
        assertEquals(1L, inverted.last().id)
    }

    @Test
    fun testVoskModelValidationRequiresAllComponents() {
        val tempDir = java.io.File.createTempFile("vosk_test", "dir")
        tempDir.delete()
        tempDir.mkdirs()

        try {
            assertFalse(com.madhumangal.stt.VoskSTTEngine.isValidModelFolder(tempDir))
            java.io.File(tempDir, "conf").apply { mkdirs() }.let { java.io.File(it, "model.conf").writeText("test") }
            assertFalse(com.madhumangal.stt.VoskSTTEngine.isValidModelFolder(tempDir))
            java.io.File(tempDir, "am").apply { mkdirs() }.let { java.io.File(it, "final.mdl").writeText("test") }
            assertFalse(com.madhumangal.stt.VoskSTTEngine.isValidModelFolder(tempDir))
            java.io.File(tempDir, "graph").apply { mkdirs() }.let { java.io.File(it, "HCLG.fst").writeText("test") }
            assertTrue(com.madhumangal.stt.VoskSTTEngine.isValidModelFolder(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testVoskModelFindsNestedSubdirectory() {
        val rootDir = java.io.File.createTempFile("vosk_nested", "dir")
        rootDir.delete()
        rootDir.mkdirs()

        try {
            val nestedModel = java.io.File(rootDir, "vosk-model-small-hi-0.22").apply { mkdirs() }
            java.io.File(nestedModel, "conf").apply { mkdirs() }.let { java.io.File(it, "model.conf").writeText("test") }
            java.io.File(nestedModel, "am").apply { mkdirs() }.let { java.io.File(it, "final.mdl").writeText("test") }
            java.io.File(nestedModel, "graph").apply { mkdirs() }.let { java.io.File(it, "Gr.fst").writeText("test") }

            val found = com.madhumangal.stt.VoskSTTEngine.findValidModelDir(rootDir)
            assertTrue("Expected to resolve nested valid model directory", found != null)
            assertEquals(nestedModel.absolutePath, found?.absolutePath)
        } finally {
            rootDir.deleteRecursively()
        }
    }

    @Test
    fun testMultiTurnConversationalWindowCountdownLogic() {
        var isWaitingForFollowUp = true
        var isBotSpeaking = true
        var windowSecondsRemaining = 15

        if (isWaitingForFollowUp && !isBotSpeaking) windowSecondsRemaining--
        assertEquals(15, windowSecondsRemaining)

        isBotSpeaking = false
        if (isWaitingForFollowUp && !isBotSpeaking) windowSecondsRemaining--
        assertEquals(14, windowSecondsRemaining)
    }

    @Test
    fun testCustomBotNameAndAcousticAliasesMatching() {
        val customBotName = "Echo"
        val customWakeAliases = setOf("एकको", "ऐको", "एक्को", "इको")
        val baseVariants = mutableListOf("madhu", "मधु", Regex.escape(customBotName), "hey\\s*${Regex.escape(customBotName)}")
        customWakeAliases.forEach { baseVariants.add(Regex.escape(it)) }
        val dynamicRegex = Regex("(?i)(" + baseVariants.joinToString("|") + ")")

        assertTrue(dynamicRegex.containsMatchIn("Echo what is the time"))
        assertTrue(dynamicRegex.containsMatchIn("hey echo how are you"))
        assertTrue(dynamicRegex.containsMatchIn("एकको तारीख बताओ"))
        assertTrue(dynamicRegex.containsMatchIn("मधु समय बताओ"))
    }

    @Test
    fun testDefaultBufferLengthAndOverlapSettings() {
        val prefs = com.madhumangal.data.UserPreferences()
        assertEquals(1800, prefs.bufferLengthSeconds)
        assertEquals(10, prefs.overlapSeconds)
        assertTrue(prefs.inverseRecordingsSort)
        assertEquals("DETAILED", prefs.mediaViewMode)
        assertEquals(2.5f, prefs.orbScaleMultiplier, 0.01f)
    }

    @Test
    fun testReleaseNotesRegistryDynamicLatestVersion() {
        val allReleases = com.madhumangal.ui.releasenotes.ReleaseNotesRegistry.getAllReleases()
        assertTrue(allReleases.isNotEmpty())
        val latest = allReleases.first()
        assertTrue(latest.versionName.isNotBlank())
        assertTrue(latest.highlights.isNotEmpty())
    }
}
