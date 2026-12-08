package com.madhumangal.assist

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.madhumangal.MadhumangalApplication
import com.madhumangal.MainActivity
import kotlin.math.abs

/**
 * Floating collapsible overlay bubble (SYSTEM_ALERT_WINDOW, opt-in via Settings).
 * Expands on tap into Listen, Screen Capture, Screen Record, and Ask actions.
 */
class FloatingAssistBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var expandedMenu: LinearLayout? = null
    private var isExpanded = false
    private var backCallback: OnBackInvokedCallback? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 32
            y = 260
        }
        rootView = buildBubbleView()
        windowManager?.addView(rootView, layoutParams)
    }

    override fun onDestroy() {
        unregisterBackCallback()
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
        expandedMenu = null
        super.onDestroy()
    }

    private fun buildBubbleView(): LinearLayout {
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val container = object : LinearLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (isExpanded && event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                        setExpanded(false)
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6141820"))
                cornerRadius = 28 * density
                setStroke((1 * density).toInt(), Color.parseColor("#4DFFFFFF"))
            }
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val bubbleIcon = TextView(this).apply {
            text = "M"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
        }
        attachDragAndTap(bubbleIcon)
        container.addView(bubbleIcon)

        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
        }
        menu.addView(actionButton("Listen") { triggerAction(ACTION_LISTEN) })
        menu.addView(actionButton("Screen Capture") { triggerAction(ACTION_SCREEN_CAPTURE) })
        menu.addView(actionButton("Screen Record") { triggerAction(ACTION_SCREEN_RECORD) })
        menu.addView(actionButton("Ask") { triggerAction(ACTION_ASK) })
        expandedMenu = menu
        container.addView(menu)
        return container
    }

    private fun actionButton(label: String, onClick: () -> Unit): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#93C5FD"))
            textSize = 13f
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
            setOnClickListener { onClick() }
        }
    }

    private fun attachDragAndTap(handle: View) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    rootView?.let { windowManager?.updateViewLayout(it, layoutParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleExpanded()
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleExpanded() {
        setExpanded(!isExpanded)
    }

    private fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        expandedMenu?.visibility = if (expanded) View.VISIBLE else View.GONE
        if (expanded) {
            layoutParams.flags = layoutParams.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            rootView?.let {
                runCatching { windowManager?.updateViewLayout(it, layoutParams) }
                it.requestFocus()
            }
            registerBackCallback()
        } else {
            unregisterBackCallback()
            layoutParams.flags = layoutParams.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            rootView?.let { runCatching { windowManager?.updateViewLayout(it, layoutParams) } }
        }
    }

    private fun registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback == null) {
            val cb = OnBackInvokedCallback { setExpanded(false) }
            backCallback = cb
            rootView?.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                cb
            )
        }
    }

    private fun unregisterBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback?.let { cb ->
                runCatching { rootView?.findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb) }
            }
            backCallback = null
        }
    }

    private fun triggerAction(action: String) {
        setExpanded(false)
        if (action == ACTION_SCREEN_CAPTURE || action == ACTION_SCREEN_RECORD || action == ACTION_SCAN) {
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            if (vm != null) {
                val captureMode = when (action) {
                    ACTION_SCREEN_CAPTURE -> ScreenScanCaptureMode.ACCESSIBILITY_ONLY
                    ACTION_SCREEN_RECORD -> ScreenScanCaptureMode.MEDIA_PROJECTION_PIXEL
                    else -> ScreenScanCaptureMode.AUTO
                }
                ScreenScanCoordinator.triggerHandsFreeScan(
                    context = applicationContext,
                    scanIntent = ScreenScanIntent(
                        action = if (action == ACTION_SCREEN_CAPTURE) ScreenScanAction.READ_AND_OVERLAY else ScreenScanAction.SCAN_AND_OVERLAY,
                        shouldSpeakSummary = action == ACTION_SCREEN_CAPTURE,
                        prioritizeQr = action != ACTION_SCREEN_CAPTURE,
                        matchedPhrase = "bubble_$action",
                        captureMode = captureMode
                    ),
                    voiceAssistantManager = vm
                )
                return
            }
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_BUBBLE_ACTION, action)
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_BUBBLE_ACTION = "com.madhumangal.EXTRA_BUBBLE_ACTION"
        const val ACTION_LISTEN = "listen"
        const val ACTION_SCAN = "scan"
        const val ACTION_SCREEN_CAPTURE = "screen_capture"
        const val ACTION_SCREEN_RECORD = "screen_record"
        const val ACTION_ASK = "ask"

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(Intent(context, FloatingAssistBubbleService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingAssistBubbleService::class.java))
        }
    }
}
