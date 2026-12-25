package com.roshan.graillapse.engine

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.roshan.graillapse.MainActivity
import kotlin.math.abs

/**
 * Optional draggable matte-hardware floating Mini-HUD bubble (SYSTEM_ALERT_WINDOW).
 * Lets the user attend emergency phone calls or reply to SMS/WhatsApp while monitoring
 * an active Holy Grail timelapse shoot without leaving the capture running blind.
 */
class FloatingHudService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var statusLabel: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                removeBubble()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW, ACTION_UPDATE -> {
                if (!canDraw(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val text = intent.getStringExtra(EXTRA_TEXT) ?: lastText
                lastText = text
                if (rootView == null) {
                    createBubble(text)
                } else {
                    statusLabel?.text = text
                }
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubble(initialText: String) {
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        fun dp(v: Float): Int = (v * density + 0.5f).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(8f), dp(14f), dp(8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999f).toFloat()
                setColor(Color.parseColor("#E60E0F11"))
                setStroke(dp(1f), Color.parseColor("#47FFFFFF"))
            }
            elevation = dp(8f).toFloat()
        }

        val dot = View(this).apply {
            val size = dp(8f)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(7f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#D62218"))
            }
        }

        val label = TextView(this).apply {
            text = initialText
            setTextColor(Color.parseColor("#F5F5F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
        }

        container.addView(dot)
        container.addView(label)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16f)
            y = dp(96f)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = (startX + dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(0)
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                            )
                        }
                        runCatching { startActivity(openIntent) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            rootView = container
            statusLabel = label
            layoutParams = params
        }
    }

    private fun removeBubble() {
        val view = rootView
        if (view != null) {
            runCatching { windowManager?.removeView(view) }
            rootView = null
            statusLabel = null
            layoutParams = null
        }
    }

    override fun onDestroy() {
        removeBubble()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_SHOW = "com.roshan.graillapse.hud.SHOW"
        private const val ACTION_UPDATE = "com.roshan.graillapse.hud.UPDATE"
        private const val ACTION_STOP = "com.roshan.graillapse.hud.STOP"
        private const val EXTRA_TEXT = "extra_text"
        @Volatile
        private var lastText: String = "SHOOT ACTIVE"

        fun canDraw(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun requestPermission(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            }
        }

        fun show(context: Context, text: String) {
            lastText = text
            if (!canDraw(context)) return
            runCatching {
                val intent = Intent(context, FloatingHudService::class.java).apply {
                    action = ACTION_SHOW
                    putExtra(EXTRA_TEXT, text)
                }
                context.startService(intent)
            }
        }

        fun update(context: Context, text: String) {
            lastText = text
            if (!canDraw(context)) return
            runCatching {
                val intent = Intent(context, FloatingHudService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TEXT, text)
                }
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, FloatingHudService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }
}
