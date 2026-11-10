package app.channelsplus.tmdb

import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.MediaType
import app.channelsplus.catalog.RowSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class TmdbTitle(
    val id: Long,
    val media: MediaType,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val voteAverage: Double,
    val releaseDate: String?,
    val genreIds: List<Int> = emptyList(),
) {
    val year: String? get() = releaseDate?.take(4)?.takeIf { it.length == 4 }
}

/** Maps a row to its TMDB request and reads the titles back. Pure, so it is unit tested. */
object TmdbCatalog {
    data class Request(val path: String, val query: Map<String, String>)

    /** Null for rows that do not come from TMDB (Search, Sports). */
    fun request(source: RowSource, page: Int): Request? {
        val base = mapOf("language" to "en-US", "page" to page.toString())
        return when (source) {
            is RowSource.TmdbList -> Request("/${source.media.tmdbPath}/${source.list}", base + regionFor(source.media))
            is RowSource.Trending -> Request("/trending/${source.media.tmdbPath}/${source.window}", base)
            is RowSource.Service -> {
                val service = Catalog.service(source.serviceKey) ?: return null
                Request(
                    "/discover/${source.media.tmdbPath}",
                    base + mapOf(
                        "watch_region" to "US",
                        "with_watch_providers" to service.tmdbProviderIds,
                        "with_watch_monetization_types" to "flatrate",
                        "sort_by" to "popularity.desc",
                    ),
                )
            }
            is RowSource.Genre -> Request(
                "/discover/${source.media.tmdbPath}",
                base + mapOf("with_genres" to source.genreId.toString(), "sort_by" to "popularity.desc", "vote_count.gte" to "50"),
            )
            RowSource.Search, RowSource.Sports -> null
        }
    }

    private fun regionFor(media: MediaType) = if (media == MediaType.Movie) mapOf("region" to "US") else emptyMap()

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String, media: MediaType): List<TmdbTitle> {
        val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.long("id") ?: return@mapNotNull null
            // Movies use title and release_date; shows use name and first_air_date.
            val title = item.string("title") ?: item.string("name") ?: return@mapNotNull null
            TmdbTitle(
                id = id,
                media = media,
                title = title,
                overview = item.string("overview").orEmpty(),
                posterPath = item.string("poster_path"),
                backdropPath = item.string("backdrop_path"),
                voteAverage = item["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                releaseDate = item.string("release_date") ?: item.string("first_air_date"),
                genreIds = item["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty(),
            )
        }
    }

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull

    fun parseImdbId(body: String): String? =
        runCatching { json.parseToJsonElement(body).jsonObject.string("imdb_id") }.getOrNull()?.takeIf { IMDB_ID.matches(it) }

    private val IMDB_ID = Regex("tt\\d+")
}
