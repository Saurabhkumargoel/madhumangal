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
 * Holds a single Bitmap strictly in memory (zero disk writes) and recycles it immediately
 * after processing.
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
        onError: (String) -> Unit
    ) {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection: MediaProjection? = manager.getMediaProjection(resultCode, data)
        if (projection == null) {
            onError("MediaProjection unavailable")
            return
        }

        val metrics = context.resources.displayMetrics
        val width = metrics.widthPixels.coerceAtLeast(1)
        val height = metrics.heightPixels.coerceAtLeast(1)
        val densityDpi = metrics.densityDpi

        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val handled = AtomicBoolean(false)
        var virtualDisplay: VirtualDisplay? = null

        val cleanup = {
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader.close() }
            runCatching { projection.stop() }
        }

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
        }, Handler(Looper.getMainLooper()))

        virtualDisplay = projection.createVirtualDisplay(
            "MadhumangalRamScreenCapture",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.surface,
            null,
            Handler(Looper.getMainLooper())
        )
    }
}
