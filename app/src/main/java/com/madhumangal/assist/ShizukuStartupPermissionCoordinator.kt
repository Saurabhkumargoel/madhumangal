package com.madhumangal.assist

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

interface ShizukuBinderGateway {
    fun isApiAvailable(): Boolean
    fun isBinderAlive(): Boolean
    fun isPreV11(): Boolean
    fun isPermissionGranted(): Boolean
    fun requestPermission(requestCode: Int): Boolean
    fun registerOneShotBinderReceivedListener(onReceived: () -> Unit) {}
    fun unregisterBinderReceivedListener() {}
}

enum class ShizukuStartupOutcome {
    API_UNAVAILABLE,
    NOT_FOUND_OR_NOT_RUNNING,
    ALREADY_GRANTED,
    PRE_V11_UNSUPPORTED,
    PERMISSION_REQUESTED,
    REQUEST_FAILED,
    ALREADY_ATTEMPTED_THIS_SESSION
}

private object ReflectionShizukuBinderGateway : ShizukuBinderGateway {
    @Volatile
    private var activeListenerProxy: Any? = null

    override fun isApiAvailable(): Boolean = ShizukuReflectionBridge.isShizukuApiAvailable()
    override fun isBinderAlive(): Boolean = ShizukuReflectionBridge.pingBinder()
    override fun isPreV11(): Boolean = ShizukuReflectionBridge.isPreV11()
    override fun isPermissionGranted(): Boolean = ShizukuReflectionBridge.isPermissionGranted()
    override fun requestPermission(requestCode: Int): Boolean = ShizukuReflectionBridge.requestPermission(requestCode)

    override fun registerOneShotBinderReceivedListener(onReceived: () -> Unit) {
        unregisterBinderReceivedListener()
        activeListenerProxy = ShizukuReflectionBridge.addBinderReceivedListenerSticky {
            unregisterBinderReceivedListener()
            onReceived()
        }
    }

    override fun unregisterBinderReceivedListener() {
        val proxy = activeListenerProxy ?: return
        activeListenerProxy = null
        ShizukuReflectionBridge.removeBinderReceivedListener(proxy)
    }
}

/**
 * Requests Shizuku permission proactively at cold app startup ONLY when a Shizuku /
 * Shizuku-Next / Porter binder is found alive and permission is not yet granted.
 * Silently no-ops when Shizuku is absent or not running, and never nags twice per session.
 */
class ShizukuStartupPermissionCoordinator(
    private val gateway: ShizukuBinderGateway = ReflectionShizukuBinderGateway,
    private val requestCode: Int = DEFAULT_REQUEST_CODE
) {
    private val startupEvaluated = AtomicBoolean(false)
    private val permissionRequested = AtomicBoolean(false)

    fun onAppStartup(context: Context): ShizukuStartupOutcome {
        val installedHint = runCatching {
            ShizukuReflectionBridge.isShizukuPackageInstalled(context.applicationContext)
        }.getOrDefault(false)
        return onColdStart(isShizukuInstalledHint = installedHint)
    }

    fun onColdStart(isShizukuInstalledHint: Boolean = true): ShizukuStartupOutcome {
        if (!startupEvaluated.compareAndSet(false, true)) {
            return ShizukuStartupOutcome.ALREADY_ATTEMPTED_THIS_SESSION
        }
        if (!runCatching { gateway.isApiAvailable() }.getOrDefault(false)) {
            return ShizukuStartupOutcome.API_UNAVAILABLE
        }
        val alive = runCatching { gateway.isBinderAlive() }.getOrDefault(false)
        if (!alive) {
            if (isShizukuInstalledHint) {
                runCatching {
                    gateway.registerOneShotBinderReceivedListener {
                        if (runCatching { gateway.isBinderAlive() }.getOrDefault(false)) {
                            evaluateWhenBinderAlive()
                        }
                    }
                }
            }
            return ShizukuStartupOutcome.NOT_FOUND_OR_NOT_RUNNING
        }
        return evaluateWhenBinderAlive()
    }

    fun releaseListener() {
        runCatching { gateway.unregisterBinderReceivedListener() }
    }

    private fun evaluateWhenBinderAlive(): ShizukuStartupOutcome {
        if (runCatching { gateway.isPreV11() }.getOrDefault(false)) {
            return ShizukuStartupOutcome.PRE_V11_UNSUPPORTED
        }
        if (runCatching { gateway.isPermissionGranted() }.getOrDefault(false)) {
            return ShizukuStartupOutcome.ALREADY_GRANTED
        }
        if (!permissionRequested.compareAndSet(false, true)) {
            return ShizukuStartupOutcome.ALREADY_ATTEMPTED_THIS_SESSION
        }
        val ok = runCatching { gateway.requestPermission(requestCode) }.getOrDefault(false)
        return if (ok) {
            ShizukuStartupOutcome.PERMISSION_REQUESTED
        } else {
            ShizukuStartupOutcome.REQUEST_FAILED
        }
    }

    companion object {
        const val DEFAULT_REQUEST_CODE = 2309
        val shared: ShizukuStartupPermissionCoordinator by lazy { ShizukuStartupPermissionCoordinator() }
    }
}
