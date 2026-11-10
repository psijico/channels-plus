package app.channelsplus.setup

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A Material 3 Expressive style wavy progress bar: the finished part is a moving wave, then a gap,
 * the flat remaining track and a stop dot. The wave glides to each new value and flattens when done.
 */
internal class WavyProgressView(
    context: Context,
    private val activeColor: Int,
    private val trackColor: Int,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val thickness = 6f * density
    private val amplitude = 4f * density
    private val wavelength = 40f * density
    private val gap = 8f * density
    private val active = paint(activeColor)
    private val track = paint(trackColor)
    private val stop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = activeColor }
    private val wave = Path()

    private var shown = 0f
    private var target = 0f
    private var waveScale = 1f
    private var waveTarget = 1f

    /** [fraction] runs from 0 to 1. */
    fun setProgress(fraction: Float) {
        target = fraction.coerceIn(0f, 1f)
        postInvalidateOnAnimation()
    }

    /** Fills the bar and lets the wave settle flat. */
    fun complete() {
        target = 1f
        waveTarget = 0f
        postInvalidateOnAnimation()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = (thickness + amplitude * 2 + 4 * density).toInt()
        setMeasuredDimension(getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        shown = approach(shown, target, 0.08f)
        waveScale = approach(waveScale, waveTarget, 0.06f)

        val left = paddingLeft + thickness / 2
        val right = width - paddingRight - thickness / 2
        val centerY = height / 2f
        val activeEnd = left + (right - left) * shown

        if (shown > 0f) {
            val phase = (SystemClock.uptimeMillis() % WAVE_PERIOD_MS) / WAVE_PERIOD_MS.toFloat() * 2f * PI.toFloat()
            // The wave fades in over its first wavelength, so the bar starts at the centre line.
            wave.reset()
            var x = left
            wave.moveTo(x, centerY)
            while (x < activeEnd) {
                x = minOf(x + STEP_PX, activeEnd)
                val ramp = ((x - left) / wavelength).coerceAtMost(1f)
                val y = centerY + amplitude * waveScale * ramp * sin(2f * PI.toFloat() * (x - left) / wavelength - phase)
                wave.lineTo(x, y)
            }
            canvas.drawPath(wave, active)
        }

        val trackStart = activeEnd + if (shown > 0f) gap else 0f
        if (trackStart < right) {
            canvas.drawLine(trackStart, centerY, right, centerY, track)
            canvas.drawCircle(right, centerY, thickness / 3f, stop)
        }

        // Keeps the wave moving while the screen is up.
        if (isAttachedToWindow) postInvalidateOnAnimation()
    }

    private fun approach(value: Float, goal: Float, rate: Float): Float =
        if (abs(goal - value) < 0.001f) goal else value + (goal - value) * rate

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = thickness
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private companion object {
        const val WAVE_PERIOD_MS = 1_200L
        const val STEP_PX = 3f
    }
}
