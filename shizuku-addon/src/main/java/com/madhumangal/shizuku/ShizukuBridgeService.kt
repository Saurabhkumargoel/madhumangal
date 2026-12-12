package com.madhumangal.shizuku

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

data class BridgeCommandOutcome(
    val success: Boolean,
    val exitCode: Int,
    val output: String
)

/** Abstraction for executing validated allowlist commands via Shizuku binder. */
fun interface AllowlistedProcessExecutor {
    fun executeAllowlisted(argv: List<String>): BridgeCommandOutcome
}

/**
 * Privileged Shizuku bridge service executing strictly allowlisted operations:
 * 1. Doze immunity for io.github.fossrevive.madhumangal
 * 2. Call & banking app auto-silence signals to Core
 * 3. Deep Work app suspend / guaranteed restore
 */
class ShizukuBridgeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ShizukuHealthMonitor.startPassiveMonitoring()
        when (intent?.action) {
            ACTION_START_CALL_BANK_WATCH -> startForegroundSilenceWatcher()
            ACTION_STOP_CALL_BANK_WATCH -> {
                monitorJob?.cancel()
                monitorJob = null
                stopSelf()
            }
            ACTION_RESTORE_ALL_DEEP_WORK -> {
                serviceScope.launch {
                    restoreAllSuspendedApps(applicationContext)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSilenceWatcher() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                pollForegroundAndSignalSilence(applicationContext)
                delay(FOREGROUND_POLL_INTERVAL_MS)
            }
        }
    }

    companion object {
        const val ACTION_START_CALL_BANK_WATCH = "com.madhumangal.shizuku.START_WATCH"
        const val ACTION_STOP_CALL_BANK_WATCH = "com.madhumangal.shizuku.STOP_WATCH"
        const val ACTION_RESTORE_ALL_DEEP_WORK = "com.madhumangal.shizuku.RESTORE_ALL"

        private const val PREFS_NAME = "madhu_shizuku_bridge_prefs"
        private const val KEY_SUSPENDED_PACKAGES = "suspended_packages"
        private const val KEY_DOZE_IMMUNITY = "doze_immunity_enabled"
        private const val KEY_AUTO_SILENCE = "call_bank_silence_enabled"
        private const val FOREGROUND_POLL_INTERVAL_MS = 2_500L

        private val _suspendedPackages = MutableStateFlow<Set<String>>(emptySet())
        val suspendedPackages: StateFlow<Set<String>> = _suspendedPackages.asStateFlow()

        private val _lastSilenceReason = MutableStateFlow<String?>(null)
        val lastSilenceReason: StateFlow<String?> = _lastSilenceReason.asStateFlow()

        private val defaultExecutor = AllowlistedProcessExecutor { argv ->
            val validated = ShizukuBridgePolicy.validateAllowlistedCommand(argv).getOrElse { err ->
                return@AllowlistedProcessExecutor BridgeCommandOutcome(false, -1, err.message ?: "Blocked")
            }
            val snap = ShizukuHealthMonitor.refresh()
            if (snap.state != ShizukuConnectionState.CONNECTED) {
                return@AllowlistedProcessExecutor BridgeCommandOutcome(false, -1, snap.statusDetail)
            }
            runCatching {
                val binder = Shizuku.getBinder()
                    ?: return@AllowlistedProcessExecutor BridgeCommandOutcome(false, -1, "Shizuku binder unavailable")
                val service = IShizukuService.Stub.asInterface(binder)
                val remote = service.newProcess(validated.toTypedArray(), null, null)
                val stdout = ParcelFileDescriptor.AutoCloseInputStream(remote.inputStream).use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
                val stderr = ParcelFileDescriptor.AutoCloseInputStream(remote.errorStream).use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                }
                val code = remote.waitFor()
                remote.destroy()
                val combined = (stdout + "\n" + stderr).trim()
                BridgeCommandOutcome(code == 0, code, combined)
            }.getOrElse { err ->
                BridgeCommandOutcome(false, -1, err.message ?: "Shizuku execution failed")
            }
        }

        fun loadPersistedState(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _suspendedPackages.value = prefs.getStringSet(KEY_SUSPENDED_PACKAGES, emptySet()) ?: emptySet()
        }

        fun isDozeImmunityEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DOZE_IMMUNITY, false)

        fun isAutoSilenceEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_SILENCE, false)

        fun setAutoSilenceEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_AUTO_SILENCE, enabled).apply()
        }

        suspend fun setDozeImmunity(
            context: Context,
            enable: Boolean,
            executor: AllowlistedProcessExecutor = defaultExecutor
        ): BridgeCommandOutcome = withContext(Dispatchers.IO) {
            val res1 = executor.executeAllowlisted(ShizukuBridgePolicy.buildDozeWhitelistCommand(enable))
            val res2 = executor.executeAllowlisted(ShizukuBridgePolicy.buildBackgroundAppOpsCommand(enable))
            val ok = res1.success && res2.success
            if (ok) {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_DOZE_IMMUNITY, enable).apply()
            }
            BridgeCommandOutcome(ok, if (ok) 0 else res1.exitCode, listOf(res1.output, res2.output).filter { it.isNotBlank() }.joinToString(" | "))
        }

        suspend fun freezePackage(
            context: Context,
            packageName: String,
            executor: AllowlistedProcessExecutor = defaultExecutor
        ): BridgeCommandOutcome = withContext(Dispatchers.IO) {
            val cmd = ShizukuBridgePolicy.buildSuspendCommand(packageName).getOrElse { err ->
                return@withContext BridgeCommandOutcome(false, -1, err.message ?: "Blocked package")
            }
            val outcome = executor.executeAllowlisted(cmd)
            if (outcome.success) {
                val updated = _suspendedPackages.value + cmd.last()
                saveSuspendedSet(context, updated)
            }
            outcome
        }

        suspend fun restorePackage(
            context: Context,
            packageName: String,
            executor: AllowlistedProcessExecutor = defaultExecutor
        ): BridgeCommandOutcome = withContext(Dispatchers.IO) {
            val cmd = ShizukuBridgePolicy.buildUnsuspendCommand(packageName).getOrElse { err ->
                return@withContext BridgeCommandOutcome(false, -1, err.message ?: "Blocked package")
            }
            val outcome = executor.executeAllowlisted(cmd)
            if (outcome.success) {
                val updated = _suspendedPackages.value - cmd.last()
                saveSuspendedSet(context, updated)
            }
            outcome
        }

        suspend fun restoreAllSuspendedApps(
            context: Context,
            executor: AllowlistedProcessExecutor = defaultExecutor
        ): Int = withContext(Dispatchers.IO) {
            loadPersistedState(context)
            val targets = (_suspendedPackages.value + ShizukuBridgePolicy.DEFAULT_DEEP_WORK_ALLOWLIST).distinct()
            var restoredCount = 0
            val remaining = _suspendedPackages.value.toMutableSet()
            for (pkg in targets) {
                val cmd = ShizukuBridgePolicy.buildUnsuspendCommand(pkg).getOrNull() ?: continue
                if (executor.executeAllowlisted(cmd).success) {
                    remaining.remove(pkg)
                    restoredCount++
                }
            }
            saveSuspendedSet(context, remaining)
            restoredCount
        }

        suspend fun pollForegroundAndSignalSilence(
            context: Context,
            executor: AllowlistedProcessExecutor = defaultExecutor
        ): ForegroundSilenceReason? = withContext(Dispatchers.IO) {
            val outcome = executor.executeAllowlisted(ShizukuBridgePolicy.buildForegroundQueryCommand())
            if (!outcome.success) return@withContext null
            val fgPkg = ShizukuBridgePolicy.parseForegroundPackageFromDumpsys(outcome.output) ?: return@withContext null
            val reason = ShizukuBridgePolicy.classifyForegroundApp(fgPkg)
            val intent = Intent(ShizukuBridgePolicy.ACTION_SHIZUKU_SILENCE_SIGNAL).apply {
                setPackage(ShizukuBridgePolicy.CORE_PACKAGE)
                putExtra(ShizukuBridgePolicy.EXTRA_SILENCE_ACTIVE, reason != null)
                putExtra(ShizukuBridgePolicy.EXTRA_SILENCE_REASON, reason?.name.orEmpty())
                putExtra(ShizukuBridgePolicy.EXTRA_TARGET_MODE, if (reason != null) "RECORD" else "")
                putExtra(ShizukuBridgePolicy.EXTRA_FOREGROUND_PACKAGE, fgPkg)
            }
            context.sendBroadcast(intent)
            _lastSilenceReason.value = reason?.let { "${it.name}: $fgPkg" }
            reason
        }

        private fun saveSuspendedSet(context: Context, set: Set<String>) {
            _suspendedPackages.value = set
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_SUSPENDED_PACKAGES, set).apply()
        }
    }
}
