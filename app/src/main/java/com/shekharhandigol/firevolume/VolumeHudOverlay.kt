package com.shekharhandigol.firevolume

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

class VolumeHudOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var rootView: LinearLayout? = null
    private var titleView: TextView? = null
    private var valueView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var subtitleView: TextView? = null

    private val hideRunnable = Runnable { hideImmediate() }

    fun show(state: VolumeUiState) {
        mainHandler.post {
            ensureCreated()
            val view = rootView ?: return@post
            val settings = state.settings
            val effectivePercent = if (settings.muted) 0 else settings.volumePercent

            titleView?.text = if (settings.muted) "MUTED" else "MEDIA VOLUME"
            valueView?.text = if (settings.muted) "0%" else "${effectivePercent}%"
            progressBar?.progress = effectivePercent
            subtitleView?.text = state.activeBackend

            if (view.parent == null) {
                val params = WindowManager.LayoutParams(
                    dp(340),
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.END
                    x = dp(36)
                    y = dp(32)
                }
                runCatching { windowManager.addView(view, params) }
            }

            view.visibility = View.VISIBLE
            mainHandler.removeCallbacks(hideRunnable)
            mainHandler.postDelayed(hideRunnable, 1800L)
        }
    }

    fun destroy() {
        mainHandler.post {
            mainHandler.removeCallbacks(hideRunnable)
            hideImmediate()
            rootView = null
        }
    }

    private fun hideImmediate() {
        val view = rootView ?: return
        if (view.parent != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
    }

    private fun ensureCreated() {
        if (rootView != null) return

        val bg = GradientDrawable().apply {
            setColor(Color.argb(232, 15, 23, 42))
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.argb(90, 56, 189, 248))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(context).apply {
            setTextColor(Color.rgb(125, 211, 252))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val value = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        }

        topRow.addView(title)
        topRow.addView(value)

        val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(8)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
        }

        val subtitle = TextView(context).apply {
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
        }

        container.addView(topRow)
        container.addView(progress)
        container.addView(subtitle)

        rootView = container
        titleView = title
        valueView = value
        progressBar = progress
        subtitleView = subtitle
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
