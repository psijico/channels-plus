package app.channelsplus.catalog

import app.channelsplus.Features
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MediaType(val tmdbPath: String, val label: String) {
    @SerialName("movie") Movie("movie", "Movies"),
    @SerialName("tv") Tv("tv", "Shows"),
}

/** Where a row's titles come from. Serialized into custom rows, so names are stable. */
@Serializable
sealed interface RowSource {
    @Serializable @SerialName("list")
    data class TmdbList(val media: MediaType, val list: String) : RowSource

    @Serializable @SerialName("trending")
    data class Trending(val media: MediaType, val window: String) : RowSource

    @Serializable @SerialName("provider")
    data class Service(val media: MediaType, val serviceKey: String) : RowSource

    @Serializable @SerialName("genre")
    data class Genre(val media: MediaType, val genreId: Int) : RowSource

    @Serializable @SerialName("search")
    data object Search : RowSource

    @Serializable @SerialName("sports")
    data object Sports : RowSource
}

/** Movies or shows, for the rows that list titles; null for Search and Sports. */
val RowSource.mediaType: MediaType?
    get() = when (this) {
        is RowSource.TmdbList -> media
        is RowSource.Trending -> media
        is RowSource.Service -> media
        is RowSource.Genre -> media
        RowSource.Search, RowSource.Sports -> null
    }

enum class RowGroup(val title: String) {
    MoviesAndTv("Movies and TV"),
    Services("Streaming services"),
    Genres("Genres"),
    Tools("Search"),
    Sports("Live sports"),
}

/** The icon shown for a row. Kept free of Compose so the catalog stays testable. */
enum class Glyph { Search, Movie, Tv, Live, Popular, Trending, TopRated, Upcoming, Action, Comedy, Horror, SciFi, Documentary, Family, Sports }

data class RowDefinition(
    val id: String,
    val title: String,
    val group: RowGroup,
    val source: RowSource,
    val glyph: Glyph,
    val summary: String,
)

/** A US streaming service and its TMDB watch-provider IDs ("|" means any of them). The first ID picks the logo. */
data class StreamingService(val key: String, val name: String, val tmdbProviderIds: String)

private data class GenreEntry(val tmdbId: Int, val name: String, val media: MediaType, val glyph: Glyph)

object Catalog {
    val services = listOf(
        StreamingService("netflix", "Netflix", "8|1796"),
        StreamingService("hbo-max", "HBO Max", "1899"),
        StreamingService("disney-plus", "Disney+", "337"),
        StreamingService("hulu", "Hulu", "15"),
        StreamingService("prime-video", "Prime Video", "9|2100"),
        StreamingService("paramount-plus", "Paramount+", "2303|2616"),
        StreamingService("apple-tv", "Apple TV", "350"),
        StreamingService("discovery-plus", "Discovery+", "520"),
    )

    private val genres = listOf(
        GenreEntry(28, "Action", MediaType.Movie, Glyph.Action),
        GenreEntry(35, "Comedy", MediaType.Movie, Glyph.Comedy),
        GenreEntry(27, "Horror", MediaType.Movie, Glyph.Horror),
        GenreEntry(878, "Sci-Fi", MediaType.Movie, Glyph.SciFi),
        GenreEntry(99, "Documentary", MediaType.Movie, Glyph.Documentary),
        GenreEntry(10751, "Family", MediaType.Movie, Glyph.Family),
    )

    val rows: List<RowDefinition> = rows(sports = Features.sports)

    /** Every row on offer; Sports only in builds that include it. */
    internal fun rows(sports: Boolean): List<RowDefinition> = buildList {
        add(RowDefinition("search", "Search", RowGroup.Tools, RowSource.Search, Glyph.Search, "A card that finds any movie or show"))

        fun list(media: MediaType, list: String, title: String, glyph: Glyph) =
            add(RowDefinition("${media.tmdbPath}.$list", title, RowGroup.MoviesAndTv, RowSource.TmdbList(media, list), glyph, "From TMDB"))
        fun trending(media: MediaType, window: String, title: String) =
            add(RowDefinition("${media.tmdbPath}.trending.$window", title, RowGroup.MoviesAndTv, RowSource.Trending(media, window), Glyph.Trending, "From TMDB"))

        list(MediaType.Movie, "now_playing", "Now Playing Movies", Glyph.Movie)
        list(MediaType.Movie, "popular", "Popular Movies", Glyph.Popular)
        trending(MediaType.Movie, "day", "Trending Movies Today")
        trending(MediaType.Movie, "week", "Trending Movies This Week")
        list(MediaType.Movie, "upcoming", "Upcoming Movies", Glyph.Upcoming)
        list(MediaType.Movie, "top_rated", "Top Rated Movies", Glyph.TopRated)
        list(MediaType.Tv, "popular", "Popular TV", Glyph.Popular)
        list(MediaType.Tv, "top_rated", "Top Rated TV", Glyph.TopRated)
        trending(MediaType.Tv, "day", "Trending TV Today")
        trending(MediaType.Tv, "week", "Trending TV This Week")
        list(MediaType.Tv, "airing_today", "Airing Today TV", Glyph.Live)
        list(MediaType.Tv, "on_the_air", "On The Air TV", Glyph.Live)

        for (service in services) {
            for (media in MediaType.entries) {
                add(
                    RowDefinition(
                        "${service.key}.${media.tmdbPath}", "${service.name} ${media.label}", RowGroup.Services,
                        RowSource.Service(media, service.key), if (media == MediaType.Movie) Glyph.Movie else Glyph.Tv,
                        "Streaming on ${service.name} in the US",
                    )
                )
            }
        }

        for (genre in genres) {
            val media = genre.media
            add(
                RowDefinition(
                    "genre.${media.tmdbPath}.${genre.tmdbId}", "${genre.name} ${media.label}", RowGroup.Genres,
                    RowSource.Genre(media, genre.tmdbId), genre.glyph, "Popular ${genre.name} ${media.label.lowercase()}",
                )
            )
        }

        if (sports) {
            add(
                RowDefinition(
                    "sports", "Sports", RowGroup.Sports, RowSource.Sports, Glyph.Sports,
                    "Live games. Needs the Sports Streams addon in Stremio",
                )
            )
        }
    }

    private val byId = rows.associateBy { it.id }

    fun row(id: String): RowDefinition? = byId[id]

    fun service(key: String): StreamingService? = services.firstOrNull { it.key == key }

    /** First-run picks. Sports stays off until the viewer turns it on. */
    val defaultRowIds = listOf("movie.popular", "tv.popular", "movie.trending.week", "tv.trending.week")
}
