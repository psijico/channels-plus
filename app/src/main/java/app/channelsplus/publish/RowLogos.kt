package app.channelsplus.publish

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowSource
import app.channelsplus.catalog.pathData
import app.channelsplus.catalog.tileArgb
import app.channelsplus.data.ServiceLogos

/**
 * Each row's logo for the launcher's row list, matching the row picker: the streaming service's own
 * logo, or the row's white icon on its 1.x tile color.
 */
internal object RowLogos {
    private const val SIZE = 256
    private const val CORNER = SIZE * 0.22f

    fun bitmap(context: Context, row: RowDefinition): Bitmap {
        val serviceKey = (row.source as? RowSource.Service)?.serviceKey
        val logo = serviceKey?.let { ServiceLogos.file(context, it) }?.takeIf { it.isFile }
            ?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
        return logo?.let(::serviceTile) ?: glyphTile(row)
    }

    private fun serviceTile(logo: Bitmap): Bitmap {
        val tile = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val scale = SIZE / minOf(logo.width, logo.height).toFloat()
        val shader = BitmapShader(logo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate((SIZE - logo.width * scale) / 2f, (SIZE - logo.height * scale) / 2f)
            })
        }
        Canvas(tile).drawRoundRect(RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), CORNER, CORNER, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        logo.recycle()
        return tile
    }

    private fun glyphTile(row: RowDefinition): Bitmap {
        val tile = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(tile)
        val bounds = RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat())
        val color = row.group.tileArgb
        // A slight top-to-bottom lift keeps the flat 1.x colors from looking dull next to real logos.
        canvas.drawRoundRect(bounds, CORNER, CORNER, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, SIZE.toFloat(), lighten(color, 0.12f), color, Shader.TileMode.CLAMP)
        })

        val glyph = runCatching { PathParser.createPathFromPathData(row.glyph.pathData) }.getOrNull() ?: Path()
        glyph.fillType = Path.FillType.EVEN_ODD
        val iconSize = SIZE * 0.56f
        canvas.save()
        canvas.translate((SIZE - iconSize) / 2f, (SIZE - iconSize) / 2f)
        canvas.scale(iconSize / 24f, iconSize / 24f)
        canvas.drawPath(glyph, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE })
        canvas.restore()
        return tile
    }

    private fun lighten(color: Int, amount: Float): Int {
        fun channel(value: Int) = (value + (255 - value) * amount).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), channel(Color.red(color)), channel(Color.green(color)), channel(Color.blue(color)))
    }
}
