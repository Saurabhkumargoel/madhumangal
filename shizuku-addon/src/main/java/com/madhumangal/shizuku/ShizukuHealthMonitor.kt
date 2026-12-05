package com.madhumangal.shizuku

import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

enum class ShizukuConnectionState {
    CONNECTED,
    STANDBY,
    NOT_AUTHORIZED
}

data class ShizukuHealthSnapshot(
    val state: ShizukuConnectionState = ShizukuConnectionState.STANDBY,
    val binderAlive: Boolean = false,
    val permissionGranted: Boolean = false,
    val shizukuUid: Int = -1,
    val statusDetail: String = "Standby (Shizuku binder not active)"
)

/**
 * Strictly passive Shizuku binder + permission monitor.
 * Never nags or auto-opens Shizuku UI when Developer Options are off or Shizuku-Next is idle.
 */
object ShizukuHealthMonitor {

    private const val REQUEST_CODE_SHIZUKU = 2301

    private val _snapshot = MutableStateFlow(ShizukuHealthSnapshot())
    val snapshot: StateFlow<ShizukuHealthSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var listenersRegistered = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refresh()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            refresh(explicitGrantResult = grantResult)
        }
    }

    fun startPassiveMonitoring() {
        if (listenersRegistered) {
            refresh()
            return
        }
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            listenersRegistered = true
        }
        refresh()
    }

    fun stopPassiveMonitoring() {
        if (!listenersRegistered) return
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        listenersRegistered = false
    }

    fun refresh(explicitGrantResult: Int? = null): ShizukuHealthSnapshot {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            val standby = ShizukuHealthSnapshot(
                state = ShizukuConnectionState.STANDBY,
                binderAlive = false,
                permissionGranted = false,
                shizukuUid = -1,
                statusDetail = "Standby — Shizuku service not running (passive)"
            )
            _snapshot.value = standby
            return standby
        }

        val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        val granted = if (explicitGrantResult != null) {
            explicitGrantResult == PackageManager.PERMISSION_GRANTED
        } else {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)
        }

        val snap = if (granted) {
            ShizukuHealthSnapshot(
                state = ShizukuConnectionState.CONNECTED,
                binderAlive = true,
                permissionGranted = true,
                shizukuUid = uid,
                statusDetail = "Connected (UID $uid • allowlisted ops ready)"
            )
        } else {
            ShizukuHealthSnapshot(
                state = ShizukuConnectionState.NOT_AUTHORIZED,
                binderAlive = true,
                permissionGranted = false,
                shizukuUid = uid,
                statusDetail = "Not Authorized — tap Authorize when ready"
            )
        }
        _snapshot.value = snap
        return snap
    }

    /** Explicit user-initiated authorization request only; never called automatically. */
    fun requestAuthorization(): Boolean {
        val current = refresh()
        if (!current.binderAlive) return false
        if (current.permissionGranted) return true
        return runCatching {
            if (Shizuku.isPreV11()) {
                false
            } else {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                true
            }
        }.getOrDefault(false)
    }
}
