package com.madhumangal.cache

import com.madhumangal.data.AskCacheUiState
import com.madhumangal.data.ChatMessage
import com.madhumangal.data.UserPreferences
import com.madhumangal.ui.components.HelpfulPillMode
import com.madhumangal.ui.components.resolveAskCachePillMode
import com.madhumangal.util.SettingsExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AskCacheUiAndExportTest {

    @Test
    fun helpfulPillModeTransitionsMatchCacheHitAndMissStates() {
        val hit = ChatMessage(
            isUser = false,
            text = "Buy milk",
            cacheEntryId = 42L,
            cacheUiState = AskCacheUiState.CACHE_HIT
        )
        assertEquals(HelpfulPillMode.ASK_HELPFUL, resolveAskCachePillMode(hit))
        assertEquals(HelpfulPillMode.VOTED_UP, resolveAskCachePillMode(hit.copy(helpfulVote = 1)))
        assertEquals(HelpfulPillMode.VOTED_DOWN_ACTIONS, resolveAskCachePillMode(hit.copy(helpfulVote = -1)))
        assertEquals(
            HelpfulPillMode.RESOLVED_REMOVED,
            resolveAskCachePillMode(hit.copy(helpfulVote = -1, cacheActionResolved = true))
        )

        val pending = ChatMessage(
            isUser = false,
            text = "Call doctor",
            cacheEntryId = 43L,
            cacheUiState = AskCacheUiState.CACHE_MISS_PENDING_CONFIRM
        )
        assertEquals(HelpfulPillMode.PENDING_CONFIRM, resolveAskCachePillMode(pending))
        assertEquals(HelpfulPillMode.HIDDEN, resolveAskCachePillMode(pending.copy(cacheActionResolved = true)))
    }

    @Test
    fun settingsExportAndImportPreservesAskCacheAutoAdd() {
        val json = SettingsExportHelper.exportToJson(UserPreferences(askCacheAutoAdd = true))
        val imported = SettingsExportHelper.importFromJson(json)
        assertNotNull(imported)
        assertEquals(true, imported!!.askCacheAutoAdd)

        val jsonFalse = SettingsExportHelper.exportToJson(UserPreferences(askCacheAutoAdd = false))
        val importedFalse = SettingsExportHelper.importFromJson(jsonFalse)
        assertNotNull(importedFalse)
        assertEquals(false, importedFalse!!.askCacheAutoAdd)
    }
}
