package com.madhumangal.assist

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class ShizukuAvailabilityState {
    INSTALLED_ALIVE_GRANTED,
    INSTALLED_ALIVE_UNGRANTED,
    INSTALLED_STOPPED,
    NOT_INSTALLED
}

enum class ShizukuOnDemandActionOutcome {
    EXECUTED,
    PERMISSION_REQUESTED,
    SHIZUKU_STOPPED_TOASTED,
    SHIZUKU_NOT_INSTALLED_TOASTED,
    PRE_V11_UNSUPPORTED
}

interface ShizukuAvailabilityGateway {
    fun isPackageInstalled(): Boolean
    fun isApiAvailable(): Boolean
    fun isBinderAlive(): Boolean
    fun isPreV11(): Boolean
    fun isPermissionGranted(): Boolean
    fun requestPermission(requestCode: Int): Boolean
    fun showToast(message: String)
    fun registerOneShotBinderReceivedListener(onReceived: () -> Unit) {}
    fun unregisterBinderReceivedListener() {}
}

private class AndroidShizukuAvailabilityGateway(
    private val appContext: Context
) : ShizukuAvailabilityGateway {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var activeListenerProxy: Any? = null

    override fun isPackageInstalled(): Boolean =
        ShizukuReflectionBridge.isShizukuPackageInstalled(appContext)

    override fun isApiAvailable(): Boolean =
        ShizukuReflectionBridge.isShizukuApiAvailable()

    override fun isBinderAlive(): Boolean =
        ShizukuReflectionBridge.pingBinder()

    override fun isPreV11(): Boolean =
        ShizukuReflectionBridge.isPreV11()

    override fun isPermissionGranted(): Boolean =
        ShizukuReflectionBridge.isPermissionGranted()

    override fun requestPermission(requestCode: Int): Boolean =
        ShizukuReflectionBridge.requestPermission(requestCode)

    override fun showToast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        } else {
            mainHandler.post {
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
            }
        }
    }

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
 * 4-state Shizuku availability handler for both cold startup and on-demand Shizuku actions:
 * - [ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED] -> run immediately.
 * - [ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED] -> request permission via Shizuku.requestPermission().
 * - [ShizukuAvailabilityState.INSTALLED_STOPPED] -> Toast start prompt on-demand; silent at startup.
 * - [ShizukuAvailabilityState.NOT_INSTALLED] -> Toast not-installed message on-demand; silent at startup.
 */
class ShizukuAvailabilityResolver(
    private val gateway: ShizukuAvailabilityGateway,
    private val requestCode: Int = DEFAULT_REQUEST_CODE
) {
    private val startupEvaluated = AtomicBoolean(false)
    private val startupPermissionRequested = AtomicBoolean(false)

    fun resolveState(): ShizukuAvailabilityState {
        val apiAvailable = runCatching { gateway.isApiAvailable() }.getOrDefault(false)
        val binderAlive = apiAvailable && runCatching { gateway.isBinderAlive() }.getOrDefault(false)
        if (binderAlive) {
            val preV11 = runCatching { gateway.isPreV11() }.getOrDefault(false)
            val granted = !preV11 && runCatching { gateway.isPermissionGranted() }.getOrDefault(false)
            return if (granted) {
                ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED
            } else {
                ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED
            }
        }
        val installed = runCatching { gateway.isPackageInstalled() }.getOrDefault(false)
        return if (installed) {
            ShizukuAvailabilityState.INSTALLED_STOPPED
        } else {
            ShizukuAvailabilityState.NOT_INSTALLED
        }
    }

    /**
     * Cold-startup check: silently requests permission once if Shizuku is alive & ungranted,
     * registers a one-shot sticky listener when installed & stopped, and never toasts on startup.
     */
    fun onStartup(): ShizukuAvailabilityState {
        val state = resolveState()
        if (!startupEvaluated.compareAndSet(false, true)) {
            return state
        }
        when (state) {
            ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED -> requestOnceOnStartup()
            ShizukuAvailabilityState.INSTALLED_STOPPED -> {
                if (runCatching { gateway.isApiAvailable() }.getOrDefault(false)) {
                    runCatching {
                        gateway.registerOneShotBinderReceivedListener {
                            if (resolveState() == ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED) {
                                requestOnceOnStartup()
                            }
                        }
                    }
                }
            }
            ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED,
            ShizukuAvailabilityState.NOT_INSTALLED -> Unit
        }
        return state
    }

    /**
     * On-demand Shizuku action guard: runs [onReady] immediately when granted, requests permission
     * when alive & ungranted, or surfaces the appropriate Toast when stopped or not installed.
     */
    fun handleOnDemand(onReady: () -> Unit = {}): ShizukuOnDemandActionOutcome {
        return when (resolveState()) {
            ShizukuAvailabilityState.INSTALLED_ALIVE_GRANTED -> {
                onReady()
                ShizukuOnDemandActionOutcome.EXECUTED
            }
            ShizukuAvailabilityState.INSTALLED_ALIVE_UNGRANTED -> {
                if (runCatching { gateway.isPreV11() }.getOrDefault(false)) {
                    ShizukuOnDemandActionOutcome.PRE_V11_UNSUPPORTED
                } else {
                    runCatching { gateway.requestPermission(requestCode) }
                    ShizukuOnDemandActionOutcome.PERMISSION_REQUESTED
                }
            }
            ShizukuAvailabilityState.INSTALLED_STOPPED -> {
                runCatching { gateway.showToast(TOAST_SHIZUKU_STOPPED) }
                ShizukuOnDemandActionOutcome.SHIZUKU_STOPPED_TOASTED
            }
            ShizukuAvailabilityState.NOT_INSTALLED -> {
                runCatching { gateway.showToast(TOAST_SHIZUKU_NOT_INSTALLED) }
                ShizukuOnDemandActionOutcome.SHIZUKU_NOT_INSTALLED_TOASTED
            }
        }
    }

    fun releaseListener() {
        runCatching { gateway.unregisterBinderReceivedListener() }
    }

    private fun requestOnceOnStartup() {
        if (runCatching { gateway.isPreV11() }.getOrDefault(false)) return
        if (!startupPermissionRequested.compareAndSet(false, true)) return
        runCatching { gateway.requestPermission(requestCode) }
    }

    companion object {
        const val DEFAULT_REQUEST_CODE = 2309
        const val TOAST_SHIZUKU_STOPPED =
            "Shizuku is installed but not running. Start Shizuku to use this feature."
        const val TOAST_SHIZUKU_NOT_INSTALLED =
            "This action requires Shizuku, which is not installed."

        private val sharedStartupResolver = AtomicReference<ShizukuAvailabilityResolver?>(null)

        fun forContext(context: Context): ShizukuAvailabilityResolver =
            ShizukuAvailabilityResolver(AndroidShizukuAvailabilityGateway(context.applicationContext))

        fun resolve(context: Context): ShizukuAvailabilityState =
            forContext(context).resolveState()

        fun onAppStartup(context: Context): ShizukuAvailabilityState {
            val resolver = sharedStartupResolver.get()
                ?: forContext(context).also { candidate ->
                    sharedStartupResolver.compareAndSet(null, candidate)
                }.let { sharedStartupResolver.get()!! }
            return resolver.onStartup()
        }

        fun handleOnDemand(context: Context, onReady: () -> Unit = {}): ShizukuOnDemandActionOutcome =
            forContext(context).handleOnDemand(onReady)

        fun releaseStartupListener() {
            sharedStartupResolver.get()?.releaseListener()
        }
    }
}
