package app.channelsplus.tmdb

import app.channelsplus.catalog.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Parser for TMDB's multi search. People and malformed entries are ignored. */
object TmdbSearch {
    fun parse(body: String): List<TmdbTitle> = runCatching {
        val root = Json.parseToJsonElement(body).jsonObject
        val results = root["results"]?.jsonArray ?: return emptyList()
        results.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val media = when (item.string("media_type")) {
                "movie" -> MediaType.Movie
                "tv" -> MediaType.Tv
                else -> return@mapNotNull null
            }
            val id = item.long("id")?.takeIf { it > 0 } ?: return@mapNotNull null
            val title = item.string(if (media == MediaType.Movie) "title" else "name") ?: return@mapNotNull null
            TmdbTitle(
                id = id,
                media = media,
                title = title,
                overview = item.string("overview").orEmpty(),
                posterPath = item.string("poster_path")?.takeIf { it.startsWith('/') },
                backdropPath = item.string("backdrop_path")?.takeIf { it.startsWith('/') },
                voteAverage = item["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                releaseDate = item.string(if (media == MediaType.Movie) "release_date" else "first_air_date"),
            )
        }
    }.getOrDefault(emptyList())

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
}
