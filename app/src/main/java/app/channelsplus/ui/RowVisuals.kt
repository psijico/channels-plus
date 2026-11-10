package app.channelsplus.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.channelsplus.catalog.Glyph
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowGroup
import app.channelsplus.catalog.RowSource
import app.channelsplus.catalog.pathData
import app.channelsplus.catalog.tileArgb
import java.io.File

/** Service key to logo file, provided once at the top of the screen. */
val LocalServiceLogos = compositionLocalOf<Map<String, File>> { emptyMap() }

// The tile colors from 1.x, one per kind of row.
fun RowGroup.tileColor(): Color = Color(tileArgb)

/** A small tile for lists: the service logo, or a white icon on the row's color. */
@Composable
fun RowBadge(row: RowDefinition, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    RowArt(row, logoSize = 44.dp, iconSize = 26.dp, logoShape = shape, modifier = modifier.size(44.dp).clip(shape).background(row.group.tileColor()))
}

/**
 * The service logo at [logoSize] when one is on the device, otherwise the row's white icon at [iconSize].
 * Draws no background, so it can sit on a list badge or a large tile.
 */
@Composable
fun RowArt(
    row: RowDefinition,
    logoSize: Dp,
    iconSize: Dp,
    logoShape: Shape,
    modifier: Modifier = Modifier,
) {
    val logo = (row.source as? RowSource.Service)?.let { LocalServiceLogos.current[it.serviceKey] }
    val bitmap = remember(logo) { logo?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(logoSize).clip(logoShape))
        } else {
            Icon(row.glyph.vector, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
        }
    }
}

private val vectors = HashMap<Glyph, ImageVector>()

private val Glyph.vector: ImageVector
    get() = vectors.getOrPut(this) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes(pathData), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.White))
            .build()
    }
