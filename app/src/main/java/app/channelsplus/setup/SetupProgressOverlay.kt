package app.channelsplus.setup

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.channelsplus.R

/** Non-interactive full-screen progress window using the app's Material 3 dark palette. */
internal class SetupProgressOverlay(
    private val service: AccessibilityService,
    rowCount: Int,
) {
    private val total = rowCount * 3
    private var completed = 0
    private val manager = service.getSystemService(WindowManager::class.java)
    private val surfaceColor = Color.rgb(20, 18, 24) // Material 3 surface
    private val primary = Color.rgb(208, 188, 255) // Material 3 primary
    private val secondary = Color.rgb(202, 196, 208) // Material 3 on-surface variant

    private val title = label("Preparing your home screen", 32, Color.WHITE, bold = true)
    private val subtitle = label(estimatedTime(rowCount), 19, secondary)
    private val description = label("Loading your rows", 16, secondary)
    private val percent = label("0%", 18, Color.WHITE, bold = true)
    private val bar = WavyProgressView(service, primary, Color.rgb(73, 69, 79)) // Material 3 surface variant track

    // The app icon as a rounded tile, the way Android shows app icons.
    private val logo = ImageView(service).apply {
        setImageResource(R.drawable.ic_launcher_user_foreground)
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.24f)
            }
        }
        clipToOutline = true
    }

    private val root = FrameLayout(service).apply {
        setBackgroundColor(surfaceColor)
        val column = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(80), dp(36), dp(80), dp(36))
            addView(logo, LinearLayout.LayoutParams(dp(120), dp(120)).apply { bottomMargin = dp(32) })
            addView(title)
            addView(subtitle, params(top = 12, bottom = 40))
            addView(bar, LinearLayout.LayoutParams(dp(720), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(percent, params(top = 20))
            addView(description, params(top = 8))
        }
        addView(
            column,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )
    }

    fun show() {
        manager.addView(
            root,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.OPAQUE,
            ),
        )
    }

    fun advance(value: String) {
        completed++
        val valuePercent = if (total == 0) 0 else (completed * 100 / total).coerceIn(0, 99)
        bar.setProgress(valuePercent / 100f)
        percent.text = "$valuePercent%"
        description.text = value
    }

    fun finished() {
        bar.complete()
        percent.text = "100%"
        title.text = "Your rows are ready"
        subtitle.text = "They are arranged on your home screen."
        description.text = "You can return to Projectivy."
    }

    fun remove() {
        if (root.isAttachedToWindow) manager.removeView(root)
    }

    private fun label(value: String, sizeSp: Int, color: Int, bold: Boolean = false) = TextView(service).apply {
        text = value
        textSize = sizeSp.toFloat()
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun estimatedTime(rows: Int): String {
        val minutes = ((rows * SECONDS_PER_ROW + 59) / 60).coerceAtLeast(1)
        return "This usually takes about $minutes ${if (minutes == 1) "minute" else "minutes"}. You do not need to press anything."
    }

    private fun params(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
    }

    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).toInt()

    private companion object {
        const val SECONDS_PER_ROW = 25
    }
}
