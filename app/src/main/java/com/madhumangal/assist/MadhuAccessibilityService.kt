package com.madhumangal.assist

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Opt-in 100% FOSS Android AccessibilityService (OFF by default until enabled by the user).
 * When active, reads visible window / [rootInActiveWindow] text bounds and supports API 30+
 * [takeScreenshot] so protected screens (e.g., Settings -> App Info) scan on the same screen.
 */
class MadhuAccessibilityService : AccessibilityService() {

    private val screenshotExecutor = Executors.newSingleThreadExecutor()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive: screen text & screenshot are only read on explicit user/voice scan trigger.
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        runCatching { screenshotExecutor.shutdownNow() }
        super.onDestroy()
    }

    fun extractVisibleTextBlocks(screenWidth: Int, screenHeight: Int): List<DetectedTextBlock> {
        val collected = mutableListOf<DetectedTextBlock>()
        val roots = mutableListOf<AccessibilityNodeInfo>()

        runCatching {
            windows?.forEach { win ->
                val pkg = win.root?.packageName?.toString()
                if (pkg != packageName || roots.isEmpty()) {
                    win.root?.let { roots.add(it) }
                }
            }
        }
        if (roots.isEmpty()) {
            rootInActiveWindow?.let { roots.add(it) }
        }

        val rect = Rect()
        for (root in roots) {
            collectNodeBlocks(root, rect, screenWidth, screenHeight, collected, depth = 0)
        }
        return ScreenCoordinateScaler.deduplicateTextBlocks(collected)
    }

    fun captureScreenBitmap(onBitmap: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onBitmap(null)
            return
        }
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        onBitmap(decodeHardwareScreenshot(screenshot))
                    }

                    override fun onFailure(errorCode: Int) {
                        onBitmap(null)
                    }
                }
            )
        }.onFailure {
            onBitmap(null)
        }
    }

    /**
     * Synchronous API 30+ screenshot helper for background fallback-chain threads.
     * Never blocks the main looper.
     */
    fun captureScreenBitmapSync(timeoutMs: Long = SCREENSHOT_TIMEOUT_MS): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (Looper.myLooper() == Looper.getMainLooper()) return null

        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<Bitmap?>(null)
        val launched = runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        resultRef.set(decodeHardwareScreenshot(screenshot))
                        latch.countDown()
                    }

                    override fun onFailure(errorCode: Int) {
                        latch.countDown()
                    }
                }
            )
            true
        }.getOrDefault(false)

        if (!launched) return null
        runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }
        return resultRef.get()
    }

    private fun decodeHardwareScreenshot(screenshot: ScreenshotResult): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        var hwBitmap: Bitmap? = null
        return try {
            hwBitmap = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
            hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { screenshot.hardwareBuffer.close() }
            runCatching { hwBitmap?.recycle() }
        }
    }

    private fun collectNodeBlocks(
        node: AccessibilityNodeInfo,
        rect: Rect,
        screenWidth: Int,
        screenHeight: Int,
        out: MutableList<DetectedTextBlock>,
        depth: Int
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= MAX_TEXT_BLOCKS) return
        if (!node.isVisibleToUser) return

        node.getBoundsInScreen(rect)
        val left = rect.left.coerceIn(0, screenWidth).toFloat()
        val top = rect.top.coerceIn(0, screenHeight).toFloat()
        val right = rect.right.coerceIn(0, screenWidth).toFloat()
        val bottom = rect.bottom.coerceIn(0, screenHeight).toFloat()

        val box = ScreenBox(left, top, right, bottom)
        val rawText = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (node.childCount == 0) {
                node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            } else null

        if (rawText != null && box.width >= 4f && box.height >= 4f) {
            out.add(
                DetectedTextBlock(
                    text = rawText,
                    bounds = box,
                    source = TextBlockSource.ACCESSIBILITY
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNodeBlocks(child, rect, screenWidth, screenHeight, out, depth + 1)
        }
    }

    companion object {
        private const val MAX_TREE_DEPTH = 48
        private const val MAX_TEXT_BLOCKS = 120
        private const val SCREENSHOT_TIMEOUT_MS = 1800L

        @Volatile
        var instance: MadhuAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, MadhuAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabledServices.split(':').any {
                ComponentName.unflattenFromString(it) == expected
            }
        }

        fun isServiceActive(context: Context): Boolean =
            instance != null && isEnabled(context)
    }
}
