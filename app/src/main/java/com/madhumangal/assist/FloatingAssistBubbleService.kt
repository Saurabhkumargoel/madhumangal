package com.madhumangal.assist

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.madhumangal.MadhumangalApplication
import com.madhumangal.MainActivity
import kotlin.math.abs

/**
 * Floating collapsible overlay bubble (SYSTEM_ALERT_WINDOW, opt-in via Settings).
 * Expands on tap into Listen, Scan Screen, and Ask actions.
 */
class FloatingAssistBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var expandedMenu: LinearLayout? = null
    private var isExpanded = false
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
        rootView?.let { runCatching { windowManager?.removeView(it) } }
        rootView = null
        expandedMenu = null
        super.onDestroy()
    }

    private fun buildBubbleView(): LinearLayout {
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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
        menu.addView(actionButton("Scan Screen") { triggerAction(ACTION_SCAN) })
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
        isExpanded = !isExpanded
        expandedMenu?.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    private fun triggerAction(action: String) {
        isExpanded = false
        expandedMenu?.visibility = View.GONE
        if (action == ACTION_SCAN) {
            val vm = (applicationContext as? MadhumangalApplication)?.voiceAssistantManager
            if (vm != null) {
                ScreenScanCoordinator.triggerHandsFreeScan(
                    context = applicationContext,
                    scanIntent = ScreenScanIntent(
                        action = ScreenScanAction.SCAN_AND_OVERLAY,
                        shouldSpeakSummary = false,
                        prioritizeQr = true,
                        matchedPhrase = "bubble_scan"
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
