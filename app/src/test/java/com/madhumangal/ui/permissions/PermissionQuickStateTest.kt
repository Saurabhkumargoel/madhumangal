package com.madhumangal.ui.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionQuickStateTest {

    @Test(timeout = 15_000)
    fun `all ungranted snapshot reports exact core and optional ungranted counts`() {
        val state = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = false,
            isDefaultAssistant = false,
            hasNotifications = false,
            hasOverlay = false,
            isBatteryUnrestricted = false,
            hasCalendar = false,
            isAccessibilityEnabled = false
        )
        assertEquals(7, state.items.size)
        assertEquals(1, state.coreItems.size)
        assertEquals(6, state.optionalItems.size)
        assertEquals(7, state.ungrantedCount)
        assertEquals(1, state.coreUngrantedCount)
        assertEquals(6, state.optionalUngrantedCount)
        assertFalse(state.allGranted)
        assertTrue(state.coreItems.single().id == AppPermissionId.MICROPHONE)
    }

    @Test(timeout = 15_000)
    fun `partial grant updates ungranted count and per-permission status accurately`() {
        val state = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = true,
            isDefaultAssistant = true,
            hasNotifications = false,
            hasOverlay = false,
            isBatteryUnrestricted = true,
            hasCalendar = false,
            isAccessibilityEnabled = false
        )
        assertEquals(0, state.coreUngrantedCount)
        assertEquals(4, state.optionalUngrantedCount)
        assertEquals(4, state.ungrantedCount)
        assertFalse(state.allGranted)
        assertTrue(state.isGranted(AppPermissionId.MICROPHONE))
        assertTrue(state.isGranted(AppPermissionId.DEFAULT_ASSISTANT))
        assertTrue(state.isGranted(AppPermissionId.BATTERY_UNRESTRICTED))
        assertFalse(state.isGranted(AppPermissionId.NOTIFICATIONS))
        assertFalse(state.isGranted(AppPermissionId.OVERLAY))
    }

    @Test(timeout = 15_000)
    fun `all granted snapshot reports zero ungranted and allGranted true`() {
        val state = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = true,
            isDefaultAssistant = true,
            hasNotifications = true,
            hasOverlay = true,
            isBatteryUnrestricted = true,
            hasCalendar = true,
            isAccessibilityEnabled = true
        )
        assertEquals(0, state.ungrantedCount)
        assertEquals(0, state.coreUngrantedCount)
        assertEquals(0, state.optionalUngrantedCount)
        assertTrue(state.allGranted)
    }

    @Test(timeout = 15_000)
    fun `isDefaultAssistantComponent matches full and short Madhumangal component names only`() {
        val pkg = "io.github.fossrevive.madhumangal"
        val svc = "com.madhumangal.assist.MadhumangalVoiceInteractionService"

        assertTrue(PermissionQuickStateEvaluator.isDefaultAssistantComponent("$pkg/$svc", pkg, svc))
        assertTrue(
            PermissionQuickStateEvaluator.isDefaultAssistantComponent(
                "$pkg/.MadhumangalVoiceInteractionService",
                pkg,
                svc
            )
        )
        assertFalse(
            PermissionQuickStateEvaluator.isDefaultAssistantComponent(
                "com.google.android.googlequicksearchbox/com.google.android.voiceinteraction.GsaVoiceInteractionService",
                pkg,
                svc
            )
        )
        assertFalse(PermissionQuickStateEvaluator.isDefaultAssistantComponent(null, pkg, svc))
        assertFalse(PermissionQuickStateEvaluator.isDefaultAssistantComponent("   ", pkg, svc))
    }

    @Test(timeout = 15_000)
    fun `isDefaultAssistantComponent matches dev applicationIdSuffix builds`() {
        val devPkg = "io.github.fossrevive.madhumangal.dev"
        val svc = "com.madhumangal.assist.MadhumangalVoiceInteractionService"

        assertTrue(PermissionQuickStateEvaluator.isDefaultAssistantComponent("$devPkg/$svc", devPkg, svc))
        assertFalse(PermissionQuickStateEvaluator.isDefaultAssistantComponent("io.github.fossrevive.madhumangal/$svc", devPkg, svc))
    }

    @Test(timeout = 15_000)
    fun `bilingual titles and descriptions resolve for English and Hindi`() {
        val state = PermissionQuickStateEvaluator.fromSnapshot(
            hasMicrophone = false,
            isDefaultAssistant = false,
            hasNotifications = false,
            hasOverlay = false,
            isBatteryUnrestricted = false
        )
        val assistantItem = state.items.first { it.id == AppPermissionId.DEFAULT_ASSISTANT }
        assertTrue(assistantItem.title(isHindi = false).contains("Assistant"))
        assertTrue(assistantItem.title(isHindi = true).contains("असिस्टेंट"))
        assertTrue(assistantItem.description(isHindi = false).isNotBlank())
        assertTrue(assistantItem.description(isHindi = true).isNotBlank())
    }
}
