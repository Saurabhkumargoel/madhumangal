package com.madhumangal.plugins.stt.vosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HotwordManagerTest {

    @Test
    fun `builds weighted hotwords from contacts plugins and manual corrections`() {
        val manager = HotwordManager()
        manager.updateContacts(listOf("Aarav Sharma", "  Priya  ", "x"))
        manager.updatePluginNames(listOf("Calendar Action", "Alarm"))
        manager.recordManualCorrection("Aarav Sharma")
        manager.recordManualCorrection("Aarav Sharma")
        manager.recordManualCorrection("Madhumangal")

        val hotwords = manager.buildWeightedHotwords()
        assertEquals(4, hotwords.size)
        assertEquals("Aarav Sharma", hotwords[0].phrase)
        assertEquals(HotwordSource.MANUAL_CORRECTION, hotwords[0].source)
        assertTrue(hotwords[0].weight > HotwordManager.CORRECTION_BASE_WEIGHT)

        val formatted = manager.formatForSherpaOnnx()
        assertTrue(formatted.contains("Aarav Sharma :"))
        assertTrue(formatted.contains("Calendar Action :"))
    }

    @Test
    fun `respects maxEntries and clear`() {
        val manager = HotwordManager()
        manager.updateContacts(listOf("One", "Two", "Three"))
        assertEquals(2, manager.buildWeightedHotwords(maxEntries = 2).size)
        assertEquals(0, manager.buildWeightedHotwords(maxEntries = 0).size)

        manager.clear()
        assertTrue(manager.buildWeightedHotwords().isEmpty())
    }
}
