package com.cybermate.app.accessibility

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class FloatingStopOverlay(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var statusTextView: TextView? = null

    fun showOrUpdate(statusText: String, onStopClick: () -> Unit) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            if (rootView == null) {
                val container = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(28, 16, 20, 16)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#E6171717"))
                        cornerRadius = 48f
                        setStroke(2, Color.parseColor("#FF383838"))
                    }
                }

                val label = TextView(context).apply {
                    text = statusText
                    setTextColor(Color.parseColor("#ECECEC"))
                    textSize = 12f
                    maxLines = 1
                    setPadding(0, 0, 20, 0)
                }

                val stopBtn = TextView(context).apply {
                    text = "急停"
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    setPadding(24, 10, 24, 10)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FFDC2626"))
                        cornerRadius = 36f
                    }
                    setOnClickListener {
                        onStopClick()
                        hide()
                    }
                }

                container.addView(label)
                container.addView(stopBtn)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = 24
                    y = 110
                }

                runCatching {
                    windowManager.addView(container, params)
                    rootView = container
                    statusTextView = label
                }
            } else {
                statusTextView?.text = statusText
            }
        }
    }

    fun hide() {
        mainHandler.post {
            rootView?.let { view ->
                runCatching { windowManager.removeView(view) }
            }
            rootView = null
            statusTextView = null
        }
    }
}
