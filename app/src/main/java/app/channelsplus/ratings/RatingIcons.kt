package app.channelsplus.ratings

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

/** Vector-drawn marks keep third-party logo artwork out of the app package. */
internal object RatingIcons {
    private const val IMDB_ASPECT = 2.1f
    private val imdbYellow = Color.rgb(245, 197, 24)
    private val tomatoRed = Color.rgb(250, 50, 10)
    private val stemGreen = Color.rgb(0, 145, 45)
    private val splatGreen = Color.rgb(10, 200, 85)
    private val bucketRed = Color.rgb(225, 30, 30)
    private val paleGreen = Color.rgb(190, 240, 200)
    private val popcornCream = Color.rgb(255, 233, 168)
    private val stemRadii = floatArrayOf(0.22f, 0.07f, 0.22f, 0.07f, 0.22f, 0.07f, 0.22f, 0.07f, 0.22f, 0.07f)
    private val splatRadii = floatArrayOf(
        0.5f, 0.27f, 0.42f, 0.24f, 0.5f, 0.28f, 0.38f, 0.25f,
        0.5f, 0.26f, 0.44f, 0.28f, 0.47f, 0.25f,
    )

    fun width(icon: BadgeIcon, size: Float): Float = if (icon == BadgeIcon.Imdb) size * IMDB_ASPECT else size

    fun draw(canvas: Canvas, icon: BadgeIcon, left: Float, top: Float, size: Float) {
        if (icon == BadgeIcon.Imdb) {
            drawImdb(canvas, left, top, size)
            return
        }
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(size, size)
        when (icon) {
            BadgeIcon.Tomato -> drawTomato(canvas)
            BadgeIcon.Splat -> drawSplat(canvas)
            BadgeIcon.Popcorn -> drawPopcorn(canvas)
            BadgeIcon.SpilledPopcorn -> drawSpilledPopcorn(canvas)
            BadgeIcon.Imdb -> Unit
        }
        canvas.restore()
    }

    private fun drawImdb(canvas: Canvas, left: Float, top: Float, size: Float) {
        val box = RectF(left, top, left + size * IMDB_ASPECT, top + size)
        canvas.drawRoundRect(box, size * 0.16f, size * 0.16f, fill(imdbYellow))
        val text = fill(Color.BLACK).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = size * 0.66f
        }
        canvas.drawText("IMDb", box.centerX(), box.centerY() - (text.descent() + text.ascent()) / 2f, text)
    }

    private fun drawTomato(canvas: Canvas) {
        canvas.drawOval(RectF(0.04f, 0.16f, 0.96f, 1f), fill(tomatoRed))
        canvas.drawOval(RectF(0.2f, 0.36f, 0.42f, 0.56f), fill(Color.argb(90, 255, 255, 255)))
        canvas.drawPath(radialPath(0.5f, 0.22f, stemRadii), fill(stemGreen))
    }

    private fun drawSplat(canvas: Canvas) {
        canvas.drawPath(radialPath(0.5f, 0.5f, splatRadii), fill(splatGreen).apply { pathEffect = CornerPathEffect(0.05f) })
    }

    private fun drawPopcorn(canvas: Canvas) {
        val puff = fill(popcornCream)
        canvas.drawCircle(0.27f, 0.3f, 0.17f, puff)
        canvas.drawCircle(0.73f, 0.3f, 0.17f, puff)
        canvas.drawCircle(0.5f, 0.2f, 0.2f, puff)
        drawBucket(canvas, bucketRed, Color.WHITE)
    }

    private fun drawSpilledPopcorn(canvas: Canvas) {
        canvas.save()
        canvas.rotate(72f, 0.42f, 0.55f)
        drawBucket(canvas, splatGreen, paleGreen)
        canvas.restore()
        val puff = fill(paleGreen)
        canvas.drawCircle(0.84f, 0.5f, 0.12f, puff)
        canvas.drawCircle(0.93f, 0.76f, 0.1f, puff)
        canvas.drawCircle(0.82f, 0.9f, 0.09f, puff)
    }

    private fun drawBucket(canvas: Canvas, main: Int, stripe: Int) {
        for (slice in 0 until 5) {
            val from = slice / 5f
            val to = (slice + 1) / 5f
            val path = Path().apply {
                moveTo(lerp(0.14f, 0.86f, from), 0.4f)
                lineTo(lerp(0.14f, 0.86f, to), 0.4f)
                lineTo(lerp(0.26f, 0.74f, to), 1f)
                lineTo(lerp(0.26f, 0.74f, from), 1f)
                close()
            }
            canvas.drawPath(path, fill(if (slice % 2 == 0) main else stripe))
        }
    }

    private fun radialPath(centerX: Float, centerY: Float, radii: FloatArray): Path = Path().apply {
        radii.forEachIndexed { index, radius ->
            val angle = 2.0 * Math.PI * index / radii.size - Math.PI / 2.0
            val x = centerX + radius * cos(angle).toFloat()
            val y = centerY + radius * sin(angle).toFloat()
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun lerp(start: Float, end: Float, fraction: Float) = start + (end - start) * fraction

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }
}
