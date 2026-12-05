package com.madhumangal.core.audio

import android.util.Log

/**
 * Lightweight logging bridge allowing lower-level modules (such as `:plugins:stt-android`)
 * to forward diagnostic logs into the app's [AppLogger] without reversing module dependencies.
 */
object DiagnosticLogBridge {
    @Volatile
    private var sink: ((level: String, tag: String, message: String, throwable: Throwable?) -> Unit)? = null

    fun registerSink(
        handler: (level: String, tag: String, message: String, throwable: Throwable?) -> Unit
    ) {
        sink = handler
    }

    fun d(tag: String, message: String) = emit("DEBUG", tag, message, null)
    fun i(tag: String, message: String) = emit("INFO", tag, message, null)
    fun w(tag: String, message: String) = emit("WARN", tag, message, null)
    fun e(tag: String, message: String, throwable: Throwable? = null) = emit("ERROR", tag, message, throwable)

    private fun emit(level: String, tag: String, message: String, throwable: Throwable?) {
        val activeSink = sink
        if (activeSink != null) {
            activeSink(level, tag, message, throwable)
            return
        }
        runCatching {
            when (level) {
                "DEBUG" -> Log.d(tag, message)
                "INFO" -> Log.i(tag, message)
                "WARN" -> Log.w(tag, message)
                "ERROR" -> Log.e(tag, message, throwable)
                else -> Log.v(tag, message)
            }
        }
    }
}
