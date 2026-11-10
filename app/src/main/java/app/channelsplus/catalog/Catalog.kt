package app.channelsplus.catalog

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

enum class RowGroup(val title: String) {
    MoviesAndTv("Movies and TV"),
    Services("Streaming services"),
    Genres("Genres"),
    Tools("Search"),
    Sports("Live sports"),
}

/** What the UI shows next to a row. Kept free of Compose so the catalog stays testable. */
enum class Glyph { Search, NowPlaying, Popular, Trending, Upcoming, TopRated, OnAir, Genre, Service, Sports }

data class RowDefinition(
    val id: String,
    val title: String,
    val group: RowGroup,
    val source: RowSource,
    val glyph: Glyph,
    val summary: String,
)

/** A US streaming service and its TMDB watch-provider IDs ("|" means any of them). */
data class StreamingService(val key: String, val name: String, val tmdbProviderIds: String, val brandColor: Long, val badge: String)

object Catalog {
    val services = listOf(
        StreamingService("netflix", "Netflix", "8|1796", 0xFFE50914, "N"),
        StreamingService("hbo-max", "HBO Max", "1899", 0xFF2E2BD9, "max"),
        StreamingService("disney-plus", "Disney+", "337", 0xFF113CCF, "D+"),
        StreamingService("hulu", "Hulu", "15", 0xFF1CE783, "hulu"),
        StreamingService("prime-video", "Prime Video", "9|2100", 0xFF00A8E1, "pv"),
        StreamingService("paramount-plus", "Paramount+", "2303|2616", 0xFF0064FF, "P+"),
        StreamingService("apple-tv", "Apple TV", "350", 0xFF1C1C1E, "tv"),
        StreamingService("discovery-plus", "Discovery+", "520", 0xFF2175D9, "d+"),
    )

    private val genres = listOf(
        Triple(28, "Action", MediaType.Movie),
        Triple(35, "Comedy", MediaType.Movie),
        Triple(27, "Horror", MediaType.Movie),
        Triple(878, "Sci-Fi", MediaType.Movie),
        Triple(99, "Documentary", MediaType.Movie),
        Triple(10751, "Family", MediaType.Movie),
    )

    val rows: List<RowDefinition> = buildList {
        add(RowDefinition("search", "Search", RowGroup.Tools, RowSource.Search, Glyph.Search, "A card that finds any movie or show"))

        fun list(media: MediaType, list: String, title: String, glyph: Glyph) =
            add(RowDefinition("${media.tmdbPath}.$list", title, RowGroup.MoviesAndTv, RowSource.TmdbList(media, list), glyph, "From TMDB"))
        fun trending(media: MediaType, window: String, title: String) =
            add(RowDefinition("${media.tmdbPath}.trending.$window", title, RowGroup.MoviesAndTv, RowSource.Trending(media, window), Glyph.Trending, "From TMDB"))

        list(MediaType.Movie, "now_playing", "Now Playing Movies", Glyph.NowPlaying)
        list(MediaType.Movie, "popular", "Popular Movies", Glyph.Popular)
        trending(MediaType.Movie, "day", "Trending Movies Today")
        trending(MediaType.Movie, "week", "Trending Movies This Week")
        list(MediaType.Movie, "upcoming", "Upcoming Movies", Glyph.Upcoming)
        list(MediaType.Movie, "top_rated", "Top Rated Movies", Glyph.TopRated)
        list(MediaType.Tv, "popular", "Popular TV", Glyph.Popular)
        list(MediaType.Tv, "top_rated", "Top Rated TV", Glyph.TopRated)
        trending(MediaType.Tv, "day", "Trending TV Today")
        trending(MediaType.Tv, "week", "Trending TV This Week")
        list(MediaType.Tv, "airing_today", "Airing Today TV", Glyph.OnAir)
        list(MediaType.Tv, "on_the_air", "On The Air TV", Glyph.OnAir)

        for (service in services) {
            for (media in MediaType.entries) {
                add(
                    RowDefinition(
                        "${service.key}.${media.tmdbPath}", "${service.name} ${media.label}", RowGroup.Services,
                        RowSource.Service(media, service.key), Glyph.Service, "Streaming on ${service.name} in the US",
                    )
                )
            }
        }

        for ((id, name, media) in genres) {
            add(
                RowDefinition(
                    "genre.${media.tmdbPath}.$id", "$name ${media.label}", RowGroup.Genres,
                    RowSource.Genre(media, id), Glyph.Genre, "Popular $name ${media.label.lowercase()}",
                )
            )
        }

        add(
            RowDefinition(
                "sports", "Sports", RowGroup.Sports, RowSource.Sports, Glyph.Sports,
                "Live games. Needs the Sports Streams addon in Stremio",
            )
        )
    }

    private val byId = rows.associateBy { it.id }

    fun row(id: String): RowDefinition? = byId[id]

    fun service(key: String): StreamingService? = services.firstOrNull { it.key == key }

    /** First-run picks. Sports stays off until the viewer turns it on. */
    val defaultRowIds = listOf("search", "movie.popular", "tv.popular", "movie.trending.week", "tv.trending.week")
}
