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
import java.io.File

/** Service key to logo file, provided once at the top of the screen. */
val LocalServiceLogos = compositionLocalOf<Map<String, File>> { emptyMap() }

// The tile colors from 1.x, one per kind of row.
fun RowGroup.tileColor(): Color = when (this) {
    RowGroup.MoviesAndTv, RowGroup.Tools -> Color(0xFF1F4E79)
    RowGroup.Genres -> Color(0xFF4A2F73)
    RowGroup.Services -> Color(0xFF26343F)
    RowGroup.Sports -> Color(0xFF1F6B45)
}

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

// Outlines on a 24-unit grid, carried over from 1.x. Most are Material Icons (Apache License 2.0);
// Horror and Sci-Fi were drawn for this app.
private val Glyph.pathData: String
    get() = when (this) {
        Glyph.Movie -> "M18,4l2,4h-3l-2,-4h-2l2,4h-3l-2,-4H8l2,4H7L5,4H4c-1.1,0 -1.99,0.9 -1.99,2L2,18c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V4h-4z"
        Glyph.Tv -> "M21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h5v2h8v-2h5c1.1,0 1.99,-0.9 1.99,-2L23,5c0,-1.1 -0.9,-2 -2,-2zM21,17H3V5h18v12z"
        Glyph.Live -> "M21,6h-7.59l3.29,-3.29L16,2l-4,4 -4,-4 -0.71,0.71L10.59,6H3c-1.1,0 -2,0.89 -2,2v12c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2V8c0,-1.11 -0.9,-2 -2,-2zM21,20H3V8h18v12zM9,10v8l7,-4z"
        Glyph.Popular -> "M1,21h4V9H1v12zM23,10c0,-1.1 -0.9,-2 -2,-2h-6.31l0.95,-4.57 0.03,-0.32c0,-0.41 -0.17,-0.79 -0.44,-1.06L14.17,1 7.59,7.59C7.22,7.95 7,8.45 7,9v10c0,1.1 0.9,2 2,2h9c0.83,0 1.54,-0.5 1.84,-1.22l3.02,-7.05c0.09,-0.23 0.14,-0.47 0.14,-0.73v-2z"
        Glyph.Trending -> "M13.5,0.67s0.74,2.65 0.74,4.8c0,2.06 -1.35,3.73 -3.41,3.73 -2.07,0 -3.63,-1.67 -3.63,-3.73l0.03,-0.36C5.21,7.51 4,10.62 4,14c0,4.42 3.58,8 8,8s8,-3.58 8,-8C20,8.61 17.41,3.8 13.5,0.67zM11.71,19c-1.78,0 -3.22,-1.4 -3.22,-3.14 0,-1.62 1.05,-2.76 2.81,-3.12 1.77,-0.36 3.6,-1.21 4.62,-2.58 0.39,1.29 0.59,2.65 0.59,4.04 0,2.65 -2.15,4.8 -4.8,4.8z"
        Glyph.TopRated -> "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z"
        Glyph.Upcoming -> "M17,12h-5v5h5v-5zM16,1v2H8V1H6v2H5c-1.11,0 -1.99,0.9 -1.99,2L3,19c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2h-1V1h-2zM19,19H5V8h14v11z"
        Glyph.Action -> "M7,2v11h3v9l7,-12h-4l4,-8z"
        Glyph.Comedy -> "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM15.5,11c0.83,0 1.5,-0.67 1.5,-1.5S16.33,8 15.5,8 14,8.67 14,9.5s0.67,1.5 1.5,1.5zM8.5,11c0.83,0 1.5,-0.67 1.5,-1.5S9.33,8 8.5,8 7,8.67 7,9.5 7.67,11 8.5,11zM12,17.5c2.33,0 4.31,-1.46 5.11,-3.5H6.89c0.8,2.04 2.78,3.5 5.11,3.5z"
        Glyph.Horror -> "M12,2c-4.4,0 -8,3.6 -8,8v12l2.7,-2 2.6,2 2.7,-2 2.7,2 2.6,-2 2.7,2V10c0,-4.4 -3.6,-8 -8,-8zM9,8.5a1.5,1.5 0 1,0 0.01,0zM15,8.5a1.5,1.5 0 1,0 0.01,0z"
        Glyph.SciFi -> "M12,2c3,2.5 4.5,6 4.5,10l2.5,3v4l-4,-2h-6l-4,2v-4l2.5,-3C7.5,8 9,4.5 12,2zM12,8a2,2 0 1,0 0.01,0z"
        Glyph.Documentary -> "M17,10.5V7c0,-0.55 -0.45,-1 -1,-1H4c-0.55,0 -1,0.45 -1,1v10c0,0.55 0.45,1 1,1h12c0.55,0 1,-0.45 1,-1v-3.5l4,4v-11l-4,4z"
        Glyph.Family -> "M16,11c1.66,0 2.99,-1.34 2.99,-3S17.66,5 16,5c-1.66,0 -3,1.34 -3,3s1.34,3 3,3zM8,11c1.66,0 2.99,-1.34 2.99,-3S9.66,5 8,5C6.34,5 5,6.34 5,8s1.34,3 3,3zM8,13c-2.33,0 -7,1.17 -7,3.5V19h14v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5zM16,13c-0.29,0 -0.62,0.02 -0.97,0.05 1.16,0.84 1.97,1.97 1.97,3.45V19h6v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5z"
        Glyph.Sports -> "M19,5h-2V3H7v2H5c-1.1,0 -2,0.9 -2,2v1c0,2.55 1.92,4.63 4.39,4.94 0.63,1.5 1.98,2.63 3.61,2.96V19H7v2h10v-2h-4v-3.1c1.63,-0.33 2.98,-1.46 3.61,-2.96C19.08,12.63 21,10.55 21,8V7c0,-1.1 -0.9,-2 -2,-2zM5,8V7h2v3.82C5.84,10.4 5,9.3 5,8zM19,8c0,1.3 -0.84,2.4 -2,2.82V7h2v1z"
        Glyph.Search -> "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z"
    }
