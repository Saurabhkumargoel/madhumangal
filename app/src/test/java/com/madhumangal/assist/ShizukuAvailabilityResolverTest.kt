package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuAvailabilityResolverTest {

    private class FakeShizukuAvailabilityGateway(
        var packageInstalled: Boolean = false,
        var apiAvailable: Boolean = true,
        var binderAlive: Boolean = false,
        var preV11: Boolean = false,
        var granted: Boolean = false,
        var requestReturnValue: Boolean = true
    ) : ShizukuAvailabilityGateway {
        var requestCount = 0
        var lastRequestCode = -1
        val toasts = mutableListOf<String>()
        var registeredListener: (() -> Unit)? = null
        var unregisterCount = 0

        override fun isPackageInstalled(): Boolean = packageInstalled
        override fun isApiAvailable(): Boolean = apiAvailable
        override fun isBinderAlive(): Boolean = binderAlive
        override fun isPreV11(): Boolean = preV11
        override fun isPermissionGranted(): Boolean = granted

        override fun requestPermission(requestCode: Int): Boolean {
            requestCount++
            lastRequestCode = requestCode
            return requestReturnValue
        }

        override fun showToast(message: String) {
            toasts += message
        }

        override fun registerOneShotBinderReceivedListener(onReceived: () -> Unit) {
            registeredListener = onReceived
        }

        override fun unregisterBinderReceivedListener() {
            registeredListener = null
            unregisterCount++
        }
    }

    @Test(timeout = 15_000)
    fun `resolveState distinguishes all 4 Shizuku availability states`() {
        val granted = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = true, granted = true)
        assertEquals(ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED, ShizukuAvailabilityResolver(granted).resolveState())

        val ungranted = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = true, granted = false)
        assertEquals(ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED, ShizukuAvailabilityResolver(ungranted).resolveState())

        val stopped = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = false, granted = false)
        assertEquals(ShizukuAvailabilityState.INSTALLED_STOPPED, ShizukuAvailabilityResolver(stopped).resolveState())

        val notInstalled = FakeShizukuAvailabilityGateway(packageInstalled = false, binderAlive = false, granted = false)
        assertEquals(ShizukuAvailabilityState.NOT_INSTALLED, ShizukuAvailabilityResolver(notInstalled).resolveState())
    }

    @Test(timeout = 15_000)
    fun `startup requests permission once silently when alive and ungranted with zero toasts`() {
        val gateway = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = true, granted = false)
        val resolver = ShizukuAvailabilityResolver(gateway, requestCode = 5150)

        assertEquals(ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED, resolver.onStartup())
        assertEquals(ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED, resolver.onStartup())
        assertEquals(1, gateway.requestCount)
        assertEquals(5150, gateway.lastRequestCode)
        assertTrue(gateway.toasts.isEmpty())
    }

    @Test(timeout = 15_000)
    fun `startup is silent with zero toasts when not installed or stopped`() {
        val missingGateway = FakeShizukuAvailabilityGateway(packageInstalled = false, binderAlive = false)
        val missingResolver = ShizukuAvailabilityResolver(missingGateway)
        assertEquals(ShizukuAvailabilityState.NOT_INSTALLED, missingResolver.onStartup())
        assertEquals(0, missingGateway.requestCount)
        assertNull(missingGateway.registeredListener)
        assertTrue(missingGateway.toasts.isEmpty())

        val stoppedGateway = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = false)
        val stoppedResolver = ShizukuAvailabilityResolver(stoppedGateway)
        assertEquals(ShizukuAvailabilityState.INSTALLED_STOPPED, stoppedResolver.onStartup())
        assertEquals(0, stoppedGateway.requestCount)
        assertNotNull(stoppedGateway.registeredListener)
        assertTrue(stoppedGateway.toasts.isEmpty())

        stoppedGateway.binderAlive = true
        stoppedGateway.registeredListener?.invoke()
        stoppedGateway.registeredListener?.invoke()
        assertEquals(1, stoppedGateway.requestCount)
        assertTrue(stoppedGateway.toasts.isEmpty())
    }

    @Test(timeout = 15_000)
    fun `on-demand INSTALLED_ALIVE_GRANTED runs action immediately without toast`() {
        val gateway = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = true, granted = true)
        var executed = false

        val outcome = ShizukuAvailabilityResolver(gateway).handleOnDemand { executed = true }

        assertEquals(ShizukuOnDemandActionOutcome.EXECUTED, outcome)
        assertTrue(executed)
        assertEquals(0, gateway.requestCount)
        assertTrue(gateway.toasts.isEmpty())
    }

    @Test(timeout = 15_000)
    fun `on-demand INSTALLED_ALIVE_UNGRANTED requests permission without executing`() {
        val gateway = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = true, granted = false)
        var executed = false

        val outcome = ShizukuAvailabilityResolver(gateway, requestCode = 777).handleOnDemand { executed = true }

        assertEquals(ShizukuOnDemandActionOutcome.PERMISSION_REQUESTED, outcome)
        assertFalse(executed)
        assertEquals(1, gateway.requestCount)
        assertEquals(777, gateway.lastRequestCode)
        assertTrue(gateway.toasts.isEmpty())
    }

    @Test(timeout = 15_000)
    fun `on-demand INSTALLED_STOPPED displays exact start Shizuku toast`() {
        val gateway = FakeShizukuAvailabilityGateway(packageInstalled = true, binderAlive = false, granted = false)
        var executed = false

        val outcome = ShizukuAvailabilityResolver(gateway).handleOnDemand { executed = true }

        assertEquals(ShizukuOnDemandActionOutcome.SHIZUKU_STOPPED_TOASTED, outcome)
        assertFalse(executed)
        assertEquals(0, gateway.requestCount)
        assertEquals(
            listOf("Shizuku is installed but not running. Start Shizuku to use this feature."),
            gateway.toasts
        )
    }

    @Test(timeout = 15_000)
    fun `on-demand NOT_INSTALLED displays exact not-installed toast`() {
        val gateway = FakeShizukuAvailabilityGateway(packageInstalled = false, binderAlive = false, granted = false)
        var executed = false

        val outcome = ShizukuAvailabilityResolver(gateway).handleOnDemand { executed = true }

        assertEquals(ShizukuOnDemandActionOutcome.SHIZUKU_NOT_INSTALLED_TOASTED, outcome)
        assertFalse(executed)
        assertEquals(0, gateway.requestCount)
        assertEquals(
            listOf("This action requires Shizuku, which is not installed."),
            gateway.toasts
        )
    }
}
