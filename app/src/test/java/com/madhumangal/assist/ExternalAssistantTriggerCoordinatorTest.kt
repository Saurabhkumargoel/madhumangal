package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAssistantTriggerCoordinatorTest {

    private class RecordingVisibilityHost(
        private val events: MutableList<String>,
        var coordinatorRef: ExternalAssistantTriggerCoordinator? = null
    ) : AssistantVisibilityHost {
        var hideCount = 0
        var showCount = 0

        override fun hideSelf() {
            hideCount++
            events += "hideSelf"
        }

        override fun showSelfIfAllowed() {
            showCount++
            events += "showSelf"
        }
    }

    private class RecordingTargetLauncher(
        private val events: MutableList<String>,
        private val coordinatorProvider: () -> ExternalAssistantTriggerCoordinator,
        var launchSucceeds: Boolean = true
    ) : ExternalTargetLauncher {
        var lastTier1: ExternalTriggerTarget.Tier1Intent? = null
        var lastTier2: ExternalTriggerTarget.Tier2ExportedSlot? = null
        var lastTier3Argv: List<String>? = null

        override fun launchTier1(target: ExternalTriggerTarget.Tier1Intent): Boolean {
            assertTrue("Self must already be hidden before Tier 1 launch", coordinatorProvider().isSelfHiddenNow())
            lastTier1 = target
            events += "launchTier1"
            return launchSucceeds
        }

        override fun launchTier2(target: ExternalTriggerTarget.Tier2ExportedSlot): Boolean {
            assertTrue("Self must already be hidden before Tier 2 launch", coordinatorProvider().isSelfHiddenNow())
            lastTier2 = target
            events += "launchTier2"
            return launchSucceeds
        }

        override fun launchTier3Shizuku(argv: List<String>): Boolean {
            assertTrue("Self must already be hidden before Tier 3 launch", coordinatorProvider().isSelfHiddenNow())
            lastTier3Argv = argv
            events += "launchTier3"
            return launchSucceeds
        }
    }

    @Test(timeout = 15_000)
    fun `hideSelf runs strictly before Tier 1, Tier 2, and Tier 3 target launches and stays hidden until close or reinvoke`() {
        val events = mutableListOf<String>()
        val host = RecordingVisibilityHost(events)
        lateinit var coordinator: ExternalAssistantTriggerCoordinator
        val launcher = RecordingTargetLauncher(events, { coordinator })
        coordinator = ExternalAssistantTriggerCoordinator(host, launcher)

        val tier1Res = coordinator.trigger(ExternalTriggerTarget.Tier1Intent.Assist(targetPackage = "com.example.assist"))
        assertTrue(tier1Res.success)
        assertTrue(coordinator.isSelfHiddenNow())
        assertFalse(coordinator.canShowAssistantOverlay())
        assertEquals(listOf("hideSelf", "launchTier1"), events)

        coordinator.onTriggeredAppClosed()
        assertFalse(coordinator.isSelfHiddenNow())
        assertTrue(coordinator.canShowAssistantOverlay())

        events.clear()
        val tier2Res = coordinator.trigger(
            ExternalTriggerTarget.Tier2ExportedSlot(
                slotIndex = 1,
                packageName = "org.example.assistant",
                activityClassName = ".QuickVoiceActivity"
            )
        )
        assertTrue(tier2Res.success)
        assertEquals(listOf("hideSelf", "launchTier2"), events)
        assertTrue(coordinator.isSelfHiddenNow())

        coordinator.onUserReinvokedAssistant()
        assertFalse(coordinator.isSelfHiddenNow())
        assertTrue(coordinator.canShowAssistantOverlay())

        events.clear()
        val tier3Res = coordinator.trigger(
            ExternalTriggerTarget.Tier3Shizuku.ClickStatusBarTile("org.example.assistant/.AssistTileService")
        )
        assertTrue(tier3Res.success)
        assertEquals(listOf("hideSelf", "launchTier3"), events)
        assertEquals(listOf("cmd", "statusbar", "click-tile", "org.example.assistant/.AssistTileService"), launcher.lastTier3Argv)
        assertTrue(coordinator.isSelfHiddenNow())
    }

    @Test(timeout = 15_000)
    fun `supports Tier 1 VOICE_COMMAND and SEND image and Tier 3 am start -n`() {
        val events = mutableListOf<String>()
        val host = RecordingVisibilityHost(events)
        lateinit var coordinator: ExternalAssistantTriggerCoordinator
        val launcher = RecordingTargetLauncher(events, { coordinator })
        coordinator = ExternalAssistantTriggerCoordinator(host, launcher)

        assertTrue(coordinator.trigger(ExternalTriggerTarget.Tier1Intent.VoiceCommand()).success)
        coordinator.onTriggeredAppClosed()

        val sendRes = coordinator.trigger(
            ExternalTriggerTarget.Tier1Intent.SendImage(imageUriString = "content://org.example.app.provider/cache/screen.png")
        )
        assertTrue(sendRes.success)
        coordinator.onTriggeredAppClosed()

        val amRes = coordinator.trigger(
            ExternalTriggerTarget.Tier3Shizuku.AmStartComponent("org.example.app/.AssistantEntryActivity")
        )
        assertTrue(amRes.success)
        assertEquals(listOf("am", "start", "-n", "org.example.app/.AssistantEntryActivity"), launcher.lastTier3Argv)
    }

    @Test(timeout = 15_000)
    fun `rejects shell metacharacters in Tier 3 Shizuku commands without hiding or launching`() {
        val events = mutableListOf<String>()
        val host = RecordingVisibilityHost(events)
        lateinit var coordinator: ExternalAssistantTriggerCoordinator
        val launcher = RecordingTargetLauncher(events, { coordinator })
        coordinator = ExternalAssistantTriggerCoordinator(host, launcher)

        val maliciousComponents = listOf(
            "com.example.app/.Tile;rm -rf /",
            "com.example.app/.Tile&&id",
            "com.example.app/.Tile||whoami",
            "com.example.app/.Tile|cat /etc/passwd",
            "com.example.app/.Tile`id`",
            "com.example.app/.Tile$(id)",
            "com.example.app/.Tile\nreboot",
            "com.example.app/.Tile > /sdcard/pwn",
            "com.example.app/.Tile --extra 'bad'"
        )

        for (bad in maliciousComponents) {
            val tileRes = coordinator.trigger(ExternalTriggerTarget.Tier3Shizuku.ClickStatusBarTile(bad))
            assertFalse("Must reject tile component: $bad", tileRes.success)
            val amRes = coordinator.trigger(ExternalTriggerTarget.Tier3Shizuku.AmStartComponent(bad))
            assertFalse("Must reject am component: $bad", amRes.success)
            assertTrue(ShizukuReflectionBridge.isAllowlistedArgv(listOf("cmd", "statusbar", "click-tile", bad)).not())
            assertTrue(ShizukuReflectionBridge.isAllowlistedArgv(listOf("am", "start", "-n", bad)).not())
        }

        assertTrue("No hideSelf or launch should occur for rejected payloads", events.isEmpty())
        assertFalse(coordinator.isSelfHiddenNow())
    }

    @Test(timeout = 15_000)
    fun `failed target launch clears hidden state cleanly`() {
        val events = mutableListOf<String>()
        val host = RecordingVisibilityHost(events)
        lateinit var coordinator: ExternalAssistantTriggerCoordinator
        val launcher = RecordingTargetLauncher(events, { coordinator }, launchSucceeds = false)
        coordinator = ExternalAssistantTriggerCoordinator(host, launcher)

        val res = coordinator.trigger(ExternalTriggerTarget.Tier1Intent.Assist())
        assertFalse(res.success)
        assertFalse(coordinator.isSelfHiddenNow())
        assertTrue(coordinator.canShowAssistantOverlay())
        assertEquals(listOf("hideSelf", "launchTier1", "showSelf"), events)
    }
}
