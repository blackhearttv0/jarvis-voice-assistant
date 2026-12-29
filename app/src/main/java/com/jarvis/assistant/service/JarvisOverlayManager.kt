package com.jarvis.assistant.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.jarvis.assistant.MainActivity

class JarvisOverlayManager(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var containerView: LinearLayout? = null
    private var statusView: TextView? = null

    fun show(status: String, onStopClick: (() -> Unit)? = null) {
        if (!Settings.canDrawOverlays(context)) return
        if (containerView != null) {
            statusView?.text = "●  jarvis · $status"
            return
        }

        val dp = { v: Float ->
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()
        }

        val bg = GradientDrawable().apply {
            setColor(Color.BLACK)
            cornerRadius = dp(24f).toFloat()
            setStroke(dp(1f), Color.parseColor("#333333"))
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
        }

        val tvStatus = TextView(context).apply {
            text = "●  jarvis · $status"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = android.graphics.Typeface.MONOSPACE
            setOnClickListener {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
            }
        }

        val tvGear = TextView(context).apply {
            text = "  ⚙"
            setTextColor(Color.parseColor("#AAAAAA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8f), 0, dp(4f), 0)
            setOnClickListener {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
            }
        }

        val tvStop = TextView(context).apply {
            text = "  ✕"
            setTextColor(Color.parseColor("#808080"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(6f), 0, 0, 0)
            setOnClickListener {
                onStopClick?.invoke()
                hide()
            }
        }

        row.addView(tvStatus)
        row.addView(tvGear)
        row.addView(tvStop)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(40f)
        }

        try {
            windowManager.addView(row, params)
            containerView = row
            statusView = tvStatus
        } catch (_: Exception) {
        }
    }

    fun hide() {
        val v = containerView ?: return
        try {
            windowManager.removeView(v)
        } catch (_: Exception) {
        }
        containerView = null
        statusView = null
    }
}
