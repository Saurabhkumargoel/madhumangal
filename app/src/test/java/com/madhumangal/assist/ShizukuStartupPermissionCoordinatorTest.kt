package com.madhumangal.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuStartupPermissionCoordinatorTest {

    private class FakeShizukuBinderGateway(
        var apiAvailable: Boolean = true,
        var binderAlive: Boolean = false,
        var preV11: Boolean = false,
        var granted: Boolean = false,
        var requestReturnValue: Boolean = true
    ) : ShizukuBinderGateway {
        var requestCount = 0
        var lastRequestCode = -1
        var registeredListener: (() -> Unit)? = null
        var unregisterCount = 0

        override fun isApiAvailable(): Boolean = apiAvailable
        override fun isBinderAlive(): Boolean = binderAlive
        override fun isPreV11(): Boolean = preV11
        override fun isPermissionGranted(): Boolean = granted

        override fun requestPermission(requestCode: Int): Boolean {
            requestCount++
            lastRequestCode = requestCode
            return requestReturnValue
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
    fun `requests permission once when Shizuku binder is alive and ungranted`() {
        val gateway = FakeShizukuBinderGateway(binderAlive = true, granted = false)
        val coordinator = ShizukuStartupPermissionCoordinator(gateway, requestCode = 4242)

        val first = coordinator.onColdStart()
        val second = coordinator.onColdStart()

        assertEquals(ShizukuStartupOutcome.PERMISSION_REQUESTED, first)
        assertEquals(ShizukuStartupOutcome.ALREADY_ATTEMPTED_THIS_SESSION, second)
        assertEquals(1, gateway.requestCount)
        assertEquals(4242, gateway.lastRequestCode)
    }

    @Test(timeout = 15_000)
    fun `silent no-op when Shizuku permission is already granted`() {
        val gateway = FakeShizukuBinderGateway(binderAlive = true, granted = true)
        val coordinator = ShizukuStartupPermissionCoordinator(gateway)

        val outcome = coordinator.onColdStart()

        assertEquals(ShizukuStartupOutcome.ALREADY_GRANTED, outcome)
        assertEquals(0, gateway.requestCount)
    }

    @Test(timeout = 15_000)
    fun `silent no-op when Shizuku is not found or binder is dead`() {
        val deadGateway = FakeShizukuBinderGateway(binderAlive = false, granted = false)
        val deadCoord = ShizukuStartupPermissionCoordinator(deadGateway)
        assertEquals(ShizukuStartupOutcome.NOT_FOUND_OR_NOT_RUNNING, deadCoord.onColdStart(isShizukuInstalledHint = false))
        assertEquals(0, deadGateway.requestCount)
        assertEquals(null, deadGateway.registeredListener)

        val noApiGateway = FakeShizukuBinderGateway(apiAvailable = false, binderAlive = true, granted = false)
        val noApiCoord = ShizukuStartupPermissionCoordinator(noApiGateway)
        assertEquals(ShizukuStartupOutcome.API_UNAVAILABLE, noApiCoord.onColdStart())
        assertEquals(0, noApiGateway.requestCount)
    }

    @Test(timeout = 15_000)
    fun `late sticky binder callback requests at most once and respects already granted`() {
        val gateway = FakeShizukuBinderGateway(binderAlive = false, granted = false)
        val coordinator = ShizukuStartupPermissionCoordinator(gateway)

        assertEquals(ShizukuStartupOutcome.NOT_FOUND_OR_NOT_RUNNING, coordinator.onColdStart(isShizukuInstalledHint = true))
        assertEquals(0, gateway.requestCount)

        gateway.binderAlive = true
        gateway.registeredListener?.invoke()
        gateway.registeredListener?.invoke()

        assertEquals(1, gateway.requestCount)
    }

    @Test(timeout = 15_000)
    fun `no-op when Shizuku is pre-v11`() {
        val gateway = FakeShizukuBinderGateway(binderAlive = true, preV11 = true, granted = false)
        val coordinator = ShizukuStartupPermissionCoordinator(gateway)

        assertEquals(ShizukuStartupOutcome.PRE_V11_UNSUPPORTED, coordinator.onColdStart())
        assertEquals(0, gateway.requestCount)
    }
}
