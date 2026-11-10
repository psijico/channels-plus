package app.channelsplus.publish

import androidx.tvprovider.media.tv.TvContractCompat.PreviewProgramColumns
import app.channelsplus.data.CardStyle
import app.channelsplus.tmdb.TmdbClient
import app.channelsplus.tmdb.TmdbTitle

/** Which TMDB image a card uses for each card style, and the shape the launcher should draw. */
object CardArt {
    fun uri(title: TmdbTitle, style: CardStyle): String? = when (style) {
        CardStyle.Poster -> title.posterPath?.let { "${TmdbClient.IMAGE_BASE_URL}/w500$it" }
        CardStyle.Landscape -> title.backdropPath?.let { "${TmdbClient.IMAGE_BASE_URL}/w780$it" }
        // Large enough to fill a 1080p screen when the launcher uses it as the background.
        CardStyle.GoogleTv -> title.backdropPath?.let { "${TmdbClient.IMAGE_BASE_URL}/w1280$it" }
    }

    fun aspectRatio(style: CardStyle): Int = when (style) {
        CardStyle.Poster -> PreviewProgramColumns.ASPECT_RATIO_MOVIE_POSTER
        CardStyle.Landscape, CardStyle.GoogleTv -> PreviewProgramColumns.ASPECT_RATIO_16_9
    }
}
