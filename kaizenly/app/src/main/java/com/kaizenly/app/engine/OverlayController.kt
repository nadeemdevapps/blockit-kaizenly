package com.kaizenly.app.engine

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.kaizenly.app.core.TimeUtils
import kotlin.math.abs

/**
 * Floating session pill, drawn as a WindowManager overlay — exactly like blockit's pill
 * (`j9.h`), not a full-screen overlay. The block screen itself is MainActivity.
 *
 * Tap opens the block screen; drag moves the pill.
 */
object OverlayController {

    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    private var label: TextView? = null
    private var appContext: Context? = null

    fun update(context: Context, remainingSeconds: Long, allowedAppInForeground: Boolean) {
        appContext = context.applicationContext
        if (!LockManager.isEnforcing() || !Settings.canDrawOverlays(context) || !allowedAppInForeground) {
            hideAll()
            return
        }
        val pill = view ?: create(context)
        label?.text = TimeUtils.formatDuration(remainingSeconds)
        if (pill.parent == null) {
            try {
                windowManager?.addView(pill, params)
            } catch (_: Throwable) {
                view = null
                params = null
                windowManager = null
                label = null
            }
        }
    }

    fun hideAll() {
        val v = view ?: return
        try {
            windowManager?.removeViewImmediate(v)
        } catch (_: Throwable) {
        }
        view = null
        params = null
        windowManager = null
        label = null
    }

    private fun create(context: Context): View {
        val ctx = context.applicationContext
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = ctx.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(Color.parseColor("#EE141C19"))
                setStroke(dp(1), Color.parseColor("#806FE7B7"))
            }
            elevation = dp(8).toFloat()
        }

        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#6FE7B7"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            }
        }

        val text = TextView(ctx).apply {
            text = "00:00"
            setTextColor(Color.parseColor("#E4E9D8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
        }
        label = text

        row.addView(dot)
        row.addView(text)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(14)
            y = dp(120)
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        row.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) dragging = true
                    if (dragging) {
                        lp.x = startX - dx.toInt()
                        lp.y = startY + dy.toInt()
                        try {
                            wm.updateViewLayout(row, lp)
                        } catch (_: Throwable) {
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        try {
                            LockManager.showBlockScreen()
                        } catch (_: Throwable) {
                        }
                    }
                    true
                }

                else -> false
            }
        }

        view = row
        params = lp
        return row
    }
}
