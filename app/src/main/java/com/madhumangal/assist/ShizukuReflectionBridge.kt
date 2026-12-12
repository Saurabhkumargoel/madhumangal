package com.madhumangal.assist

import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.lang.reflect.Proxy

data class ShizukuCommandBytesOutcome(
    val success: Boolean,
    val exitCode: Int,
    val stdoutBytes: ByteArray,
    val stderrText: String = ""
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShizukuCommandBytesOutcome) return false
        return success == other.success &&
            exitCode == other.exitCode &&
            stdoutBytes.contentEquals(other.stdoutBytes) &&
            stderrText == other.stderrText
    }

    override fun hashCode(): Int {
        var result = success.hashCode()
        result = 31 * result + exitCode
        result = 31 * result + stdoutBytes.contentHashCode()
        result = 31 * result + stderrText.hashCode()
        return result
    }
}

/**
 * Reflection-safe bridge to rikka.shizuku.Shizuku and moe.shizuku.server.IShizukuService.
 * Compiles cleanly even in flavors that omit Shizuku dependencies while supporting
 * Shizuku, Shizuku-Next, and Porter at runtime with strict command allowlisting.
 */
object ShizukuReflectionBridge {

    private const val SHIZUKU_CLASS = "rikka.shizuku.Shizuku"
    private const val BINDER_RECEIVED_LISTENER_CLASS = "rikka.shizuku.Shizuku\$OnBinderReceivedListener"
    private const val SHIZUKU_SERVICE_STUB_CLASS = "moe.shizuku.server.IShizukuService\$Stub"
    private const val DEFAULT_MAX_STDOUT_BYTES = 32 * 1024 * 1024
    private const val MAX_STDERR_BYTES = 64 * 1024

    private val SHELL_META_REGEX = Regex("[;|&`$()<>\\\\\"'\\s\\r\\n]")
    private val COMPONENT_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+/\\.?[a-zA-Z0-9_$.]+$")
    private val KNOWN_SHIZUKU_PACKAGES = listOf(
        "moe.shizuku.privileged.api",
        "rikka.shizuku",
        "moe.shizuku.next",
        "com.github.kr328.shizuku"
    )

    private fun shizukuClassOrNull(): Class<*>? =
        runCatching { Class.forName(SHIZUKU_CLASS) }.getOrNull()

    fun isShizukuApiAvailable(): Boolean = shizukuClassOrNull() != null

    fun isShizukuPackageInstalled(context: Context): Boolean {
        val pm = context.packageManager
        return KNOWN_SHIZUKU_PACKAGES.any { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    fun pingBinder(): Boolean {
        val cls = shizukuClassOrNull() ?: return false
        return runCatching {
            cls.getMethod("pingBinder").invoke(null) as? Boolean ?: false
        }.getOrDefault(false)
    }

    fun isPreV11(): Boolean {
        val cls = shizukuClassOrNull() ?: return false
        return runCatching {
            cls.getMethod("isPreV11").invoke(null) as? Boolean ?: false
        }.getOrDefault(false)
    }

    fun isPermissionGranted(): Boolean {
        val cls = shizukuClassOrNull() ?: return false
        return runCatching {
            val status = cls.getMethod("checkSelfPermission").invoke(null) as? Int
            status == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun requestPermission(requestCode: Int): Boolean {
        val cls = shizukuClassOrNull() ?: return false
        return runCatching {
            cls.getMethod("requestPermission", Int::class.javaPrimitiveType).invoke(null, requestCode)
            true
        }.getOrDefault(false)
    }

    fun getBinder(): IBinder? {
        val cls = shizukuClassOrNull() ?: return null
        return runCatching {
            cls.getMethod("getBinder").invoke(null) as? IBinder
        }.getOrNull()
    }

    fun addBinderReceivedListenerSticky(onReceived: () -> Unit): Any? {
        val cls = shizukuClassOrNull() ?: return null
        return runCatching {
            val listenerClass = Class.forName(BINDER_RECEIVED_LISTENER_CLASS)
            val proxy = Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass)
            ) { _, method, _ ->
                if (method.name == "onBinderReceived") {
                    onReceived()
                }
                null
            }
            cls.getMethod("addBinderReceivedListenerSticky", listenerClass).invoke(null, proxy)
            proxy
        }.getOrNull()
    }

    fun removeBinderReceivedListener(listenerProxy: Any?) {
        if (listenerProxy == null) return
        val cls = shizukuClassOrNull() ?: return
        runCatching {
            val listenerClass = Class.forName(BINDER_RECEIVED_LISTENER_CLASS)
            cls.getMethod("removeBinderReceivedListener", listenerClass).invoke(null, listenerProxy)
        }
    }

    fun isAllowlistedArgv(argv: List<String>): Boolean {
        if (argv.isEmpty()) return false
        if (argv.any { it.isBlank() || SHELL_META_REGEX.containsMatchIn(it) }) return false
        return when {
            argv == listOf("screencap", "-p") -> true
            argv == listOf("dumpsys", "activity", "activities") -> true
            argv.size == 4 && argv[0] == "cmd" && argv[1] == "statusbar" && argv[2] == "click-tile" ->
                COMPONENT_REGEX.matches(argv[3])
            argv.size == 4 && argv[0] == "am" && argv[1] == "start" && argv[2] == "-n" ->
                COMPONENT_REGEX.matches(argv[3])
            else -> false
        }
    }

    fun executeAllowlistedCommandBytes(
        argv: List<String>,
        maxBytes: Int = DEFAULT_MAX_STDOUT_BYTES
    ): ShizukuCommandBytesOutcome {
        if (!isAllowlistedArgv(argv)) {
            return ShizukuCommandBytesOutcome(false, -1, ByteArray(0), "Blocked non-allowlisted Shizuku command")
        }
        if (!pingBinder() || !isPermissionGranted()) {
            return ShizukuCommandBytesOutcome(false, -1, ByteArray(0), "Shizuku binder not alive or unauthorized")
        }
        val binder = getBinder()
            ?: return ShizukuCommandBytesOutcome(false, -1, ByteArray(0), "Shizuku binder unavailable")

        var remote: Any? = null
        return runCatching {
            val stubClass = Class.forName(SHIZUKU_SERVICE_STUB_CLASS)
            val service = stubClass.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                ?: return ShizukuCommandBytesOutcome(false, -1, ByteArray(0), "IShizukuService unavailable")

            remote = service.javaClass.getMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).invoke(service, argv.toTypedArray(), null, null)
                ?: return ShizukuCommandBytesOutcome(false, -1, ByteArray(0), "Failed to spawn Shizuku process")

            val proc = remote!!
            val outPfd = proc.javaClass.getMethod("getInputStream").invoke(proc) as? ParcelFileDescriptor
            val errPfd = proc.javaClass.getMethod("getErrorStream").invoke(proc) as? ParcelFileDescriptor
            val stdout = outPfd?.let { readPfdBytes(it, maxBytes) } ?: ByteArray(0)
            val stderr = errPfd?.let { readPfdBytes(it, MAX_STDERR_BYTES).toString(Charsets.UTF_8).trim() }.orEmpty()
            val exitCode = proc.javaClass.getMethod("waitFor").invoke(proc) as? Int ?: -1
            ShizukuCommandBytesOutcome(exitCode == 0, exitCode, stdout, stderr)
        }.getOrElse { err ->
            ShizukuCommandBytesOutcome(false, -1, ByteArray(0), err.message ?: "Shizuku command failed")
        }.also {
            runCatching { remote?.javaClass?.getMethod("destroy")?.invoke(remote) }
        }
    }

    private fun readPfdBytes(pfd: ParcelFileDescriptor, maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
            val chunk = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                if (read == 0) continue
                if (total + read > maxBytes) {
                    throw IllegalStateException("Shizuku stream exceeded $maxBytes bytes")
                }
                buffer.write(chunk, 0, read)
                total += read
            }
        }
        return buffer.toByteArray()
    }
}
