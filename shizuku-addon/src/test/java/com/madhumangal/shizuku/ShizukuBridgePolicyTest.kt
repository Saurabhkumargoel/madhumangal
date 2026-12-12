package com.madhumangal.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuBridgePolicyTest {

    @Test(timeout = 15_000)
    fun `allowlisted Doze commands build and validate cleanly`() {
        val dozeAdd = ShizukuBridgePolicy.buildDozeWhitelistCommand(true)
        val dozeRemove = ShizukuBridgePolicy.buildDozeWhitelistCommand(false)
        val appOpsAllow = ShizukuBridgePolicy.buildBackgroundAppOpsCommand(true)
        val appOpsDefault = ShizukuBridgePolicy.buildBackgroundAppOpsCommand(false)

        assertEquals(listOf("dumpsys", "deviceidle", "whitelist", "+io.github.fossrevive.madhumangal"), dozeAdd)
        assertEquals(listOf("dumpsys", "deviceidle", "whitelist", "-io.github.fossrevive.madhumangal"), dozeRemove)
        assertEquals(listOf("appops", "set", "io.github.fossrevive.madhumangal", "RUN_ANY_IN_BACKGROUND", "allow"), appOpsAllow)
        assertEquals(listOf("appops", "set", "io.github.fossrevive.madhumangal", "RUN_ANY_IN_BACKGROUND", "default"), appOpsDefault)

        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(dozeAdd).isSuccess)
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(dozeRemove).isSuccess)
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(appOpsAllow).isSuccess)
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(appOpsDefault).isSuccess)
    }

    @Test(timeout = 15_000)
    fun `allowlisted suspend and unsuspend commands work for safe packages`() {
        val suspendRes = ShizukuBridgePolicy.buildSuspendCommand("com.instagram.android")
        val unsuspendRes = ShizukuBridgePolicy.buildUnsuspendCommand("com.instagram.android")

        assertTrue(suspendRes.isSuccess)
        assertTrue(unsuspendRes.isSuccess)
        assertEquals(listOf("pm", "suspend", "--user", "0", "com.instagram.android"), suspendRes.getOrThrow())
        assertEquals(listOf("pm", "unsuspend", "--user", "0", "com.instagram.android"), unsuspendRes.getOrThrow())
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(suspendRes.getOrThrow()).isSuccess)
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(unsuspendRes.getOrThrow()).isSuccess)
    }

    @Test(timeout = 15_000)
    fun `blocks shell injection payloads in package names and command vectors`() {
        val maliciousPackages = listOf(
            "com.example.app;rm -rf /",
            "com.example.app&&id",
            "com.example.app|cat /etc/passwd",
            "com.example.app`whoami`",
            "com.example.app$(id)",
            "com.example.app\nrm -rf /",
            "com.example.app > /sdcard/x"
        )
        for (bad in maliciousPackages) {
            assertTrue("Expected rejection for $bad", ShizukuBridgePolicy.validatePackageName(bad).isFailure)
            assertTrue("Expected suspend block for $bad", ShizukuBridgePolicy.buildSuspendCommand(bad).isFailure)
            assertTrue("Expected unsuspend block for $bad", ShizukuBridgePolicy.buildUnsuspendCommand(bad).isFailure)
            assertTrue(
                "Expected allowlist block for $bad",
                ShizukuBridgePolicy.validateAllowlistedCommand(listOf("pm", "suspend", "--user", "0", bad)).isFailure
            )
        }

        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(listOf("sh", "-c", "id")).isFailure)
        assertTrue(ShizukuBridgePolicy.validateAllowlistedCommand(listOf("pm", "uninstall", "com.instagram.android")).isFailure)
    }

    @Test(timeout = 15_000)
    fun `blocks suspending system launcher settings shizuku and madhumangal packages`() {
        val protectedPackages = listOf(
            "io.github.fossrevive.madhumangal",
            "io.github.fossrevive.madhumangal.shizuku",
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.google.android.apps.nexuslauncher",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.android.dialer",
            "com.android.telecom",
            "moe.shizuku.privileged.api",
            "com.android.providers.settings"
        )
        for (pkg in protectedPackages) {
            assertFalse("Protected package must not be suspendable: $pkg", ShizukuBridgePolicy.isSuspendAllowed(pkg))
            assertTrue("Suspend must fail for $pkg", ShizukuBridgePolicy.buildSuspendCommand(pkg).isFailure)
        }
    }

    @Test(timeout = 15_000)
    fun `detects call and banking apps for auto-silence and parses dumpsys foreground package`() {
        assertEquals(ForegroundSilenceReason.ACTIVE_CALL, ShizukuBridgePolicy.classifyForegroundApp("com.android.telecom"))
        assertEquals(ForegroundSilenceReason.ACTIVE_CALL, ShizukuBridgePolicy.classifyForegroundApp("com.google.android.dialer"))
        assertEquals(ForegroundSilenceReason.ACTIVE_CALL, ShizukuBridgePolicy.classifyForegroundApp("com.whatsapp"))
        assertEquals(ForegroundSilenceReason.ACTIVE_CALL, ShizukuBridgePolicy.classifyForegroundApp("com.google.android.apps.meetings"))
        assertEquals(ForegroundSilenceReason.ACTIVE_CALL, ShizukuBridgePolicy.classifyForegroundApp("us.zoom.videomeetings"))

        assertEquals(ForegroundSilenceReason.BANKING_APP, ShizukuBridgePolicy.classifyForegroundApp("com.phonepe.app"))
        assertEquals(ForegroundSilenceReason.BANKING_APP, ShizukuBridgePolicy.classifyForegroundApp("net.one97.paytm"))
        assertEquals(ForegroundSilenceReason.BANKING_APP, ShizukuBridgePolicy.classifyForegroundApp("com.snapwork.hdfc"))
        assertEquals(ForegroundSilenceReason.BANKING_APP, ShizukuBridgePolicy.classifyForegroundApp("com.sbi.lotusintouch"))

        assertNull(ShizukuBridgePolicy.classifyForegroundApp("io.github.fossrevive.madhumangal"))
        assertNull(ShizukuBridgePolicy.classifyForegroundApp("org.mozilla.firefox"))

        val sampleDumpsys = """
            Display #0 (activities from top to bottom):
              topResumedActivity=ActivityRecord{12ab u0 com.whatsapp/.HomeActivity t42}
        """.trimIndent()
        assertEquals("com.whatsapp", ShizukuBridgePolicy.parseForegroundPackageFromDumpsys(sampleDumpsys))
    }
}
