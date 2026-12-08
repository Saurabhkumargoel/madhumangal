package com.madhumangal.assist

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Trigger-only, RAM-only screen capture manager using MediaProjection and ImageReader.
 * Registers a MediaProjection.Callback (required on Android 14+), holds a single Bitmap
 * strictly in memory (zero disk writes), and recycles it immediately after processing.
 */
class ScreenCaptureManager(private val context: Context) {

    fun createScreenCaptureIntent(): Intent {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        return manager.createScreenCaptureIntent()
    }

    fun captureOnce(
        resultCode: Int,
        data: Intent,
        onCaptured: (Bitmap) -> Unit,
        onError: (String) -> Unit,
        onSecurityRevoked: (() -> Unit)? = null
    ) {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection: MediaProjection? = try {
            manager.getMediaProjection(resultCode, data)
        } catch (se: SecurityException) {
            onSecurityRevoked?.invoke()
            onError(se.message ?: "Screen capture permission expired")
            return
        }
        if (projection == null) {
            onSecurityRevoked?.invoke()
            onError("MediaProjection unavailable")
            return
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val densityDpi = metrics.densityDpi

        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val handled = AtomicBoolean(false)
        var virtualDisplay: VirtualDisplay? = null

        val projectionCallback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (handled.compareAndSet(false, true)) {
                    runCatching { virtualDisplay?.release() }
                    runCatching { imageReader.close() }
                }
            }
        }

        val cleanup = {
            runCatching { projection.unregisterCallback(projectionCallback) }
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader.close() }
            runCatching { projection.stop() }
        }

        // Android 14+ requires registering a MediaProjection.Callback before createVirtualDisplay().
        runCatching { projection.registerCallback(projectionCallback, mainHandler) }

        imageReader.setOnImageAvailableListener({ reader ->
            if (!handled.compareAndSet(false, true)) return@setOnImageAvailableListener
            var bitmap: Bitmap? = null
            try {
                val image = reader.acquireLatestImage()
                if (image == null) {
                    onError("No screen frame captured")
                    return@setOnImageAvailableListener
                }
                image.use { img ->
                    val plane = img.planes[0]
                    val buffer = plane.buffer
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val rowPadding = rowStride - pixelStride * width
                    val rawBitmap = Bitmap.createBitmap(
                        width + rowPadding / pixelStride,
                        height,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    bitmap = if (rowPadding == 0) {
                        rawBitmap
                    } else {
                        Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also {
                            rawBitmap.recycle()
                        }
                    }
                }
                bitmap?.let { onCaptured(it) } ?: onError("Failed to decode screen frame")
            } catch (e: Exception) {
                onError(e.message ?: "Screen capture failed")
            } finally {
                bitmap?.recycle()
                cleanup()
            }
        }, mainHandler)

        try {
            virtualDisplay = projection.createVirtualDisplay(
                "MadhumangalRamScreenCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                mainHandler
            )
        } catch (se: SecurityException) {
            if (handled.compareAndSet(false, true)) {
                cleanup()
                onSecurityRevoked?.invoke()
                onError(se.message ?: "Screen capture permission required")
            }
        } catch (e: Exception) {
            if (handled.compareAndSet(false, true)) {
                cleanup()
                onError(e.message ?: "Screen capture failed")
            }
        }
    }
}
