package app.channelsplus.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.Glyph
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowSource
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.TextBadge

private fun Glyph.icon(): ImageVector = when (this) {
    Glyph.Search -> Icons.Rounded.Search
    Glyph.NowPlaying -> Icons.Rounded.Theaters
    Glyph.Popular -> Icons.Rounded.ThumbUp
    Glyph.Trending -> Icons.Rounded.Whatshot
    Glyph.Upcoming -> Icons.Rounded.Event
    Glyph.TopRated -> Icons.Rounded.Star
    Glyph.OnAir -> Icons.Rounded.LiveTv
    Glyph.Genre -> Icons.Rounded.Category
    Glyph.Service -> Icons.Rounded.Subscriptions
    Glyph.Sports -> Icons.Rounded.EmojiEvents
}

// Pastel tones in the style of the Settings home page.
private fun Glyph.tint(): Color = when (this) {
    Glyph.Search -> Color(0xFFA8C7FA)
    Glyph.NowPlaying, Glyph.Upcoming -> Color(0xFFD0BCFF)
    Glyph.Popular, Glyph.TopRated -> Color(0xFFFFB95A)
    Glyph.Trending -> Color(0xFFFFB4AB)
    Glyph.OnAir -> Color(0xFF7FD4C1)
    Glyph.Genre -> Color(0xFFC4E7A3)
    Glyph.Service -> Color(0xFFCAC4D0)
    Glyph.Sports -> Color(0xFF9CD67F)
}

@Composable
fun RowBadge(row: RowDefinition) {
    val source = row.source
    val service = (source as? RowSource.Service)?.let { Catalog.service(it.serviceKey) }
    if (service != null) {
        TextBadge(service.badge, Color(service.brandColor))
    } else {
        IconBadge(row.glyph.icon(), row.glyph.tint())
    }
}
