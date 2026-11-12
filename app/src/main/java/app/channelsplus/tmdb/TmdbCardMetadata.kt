package app.channelsplus.tmdb

import app.channelsplus.catalog.MediaType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

@Serializable
data class TmdbCardDetails(
    val logoPath: String? = null,
    val runtimeMinutes: Int? = null,
    val usCertification: String? = null,
)

data class TmdbLogoCandidate(val language: String?, val path: String?, val voteAverage: Double)
data class TmdbContentRating(val system: String, val rating: String)

/** Pure TMDB card metadata parsing and formatting rules. */
object TmdbCardMetadata {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseDetails(body: String, media: MediaType): TmdbCardDetails? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val images = root["images"]?.jsonObject
        val logo = chooseLogo(images?.get("logos")?.jsonArray?.mapNotNull(::logoCandidate).orEmpty())
        val runtime = if (media == MediaType.Movie) root.int("runtime")?.takeIf { it > 0 } else null
        val certification = when (media) {
            MediaType.Movie -> movieCertification(root)
            MediaType.Tv -> tvCertification(root)
        }
        TmdbCardDetails(logo, runtime, certification)
    }.getOrNull()

    fun chooseLogo(candidates: List<TmdbLogoCandidate>): String? {
        val logos = candidates.filter { isSafeLogoPath(it.path) }
        return (logos.filter { it.language.equals("en", ignoreCase = true) }.ifEmpty { logos })
            .maxByOrNull { it.voteAverage }?.path
    }

    fun genreNames(media: MediaType, ids: List<Int>): List<String> {
        val names = if (media == MediaType.Movie) MOVIE_GENRES else TV_GENRES
        return ids.distinct().mapNotNull(names::get)
    }

    fun contentRating(media: MediaType, certification: String?): TmdbContentRating? {
        val value = certification?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return null
        val allowed = when (media) {
            MediaType.Movie -> MOVIE_CERTIFICATIONS
            MediaType.Tv -> TV_CERTIFICATIONS
        }
        val mapped = allowed[value] ?: return null
        return TmdbContentRating(if (media == MediaType.Movie) "US_MV" else "US_TV", mapped)
    }

    fun reviewPercent(voteAverage: Double): Double? =
        voteAverage.takeIf { it.isFinite() && it > 0.0 && it <= 10.0 }?.times(10.0)

    private fun logoCandidate(element: kotlinx.serialization.json.JsonElement): TmdbLogoCandidate? {
        val item = element as? JsonObject ?: return null
        return TmdbLogoCandidate(
            language = item.string("iso_639_1"),
            path = item.string("file_path"),
            voteAverage = item["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        )
    }

    private fun movieCertification(root: JsonObject): String? {
        val us = root.objectAt("release_dates")?.arrayAt("results")?.mapNotNull { it as? JsonObject }
            ?.filter { it.string("iso_3166_1") == "US" }.orEmpty()
        val dates = us.flatMap { country ->
            country.arrayAt("release_dates")?.mapNotNull { it as? JsonObject }.orEmpty()
        }
        return dates.sortedBy { if (it.int("type") == 3) 0 else if (it.int("type") == 2) 1 else 2 }
            .firstNotNullOfOrNull { it.string("certification")?.takeIf(String::isNotBlank) }
    }

    private fun tvCertification(root: JsonObject): String? =
        root.objectAt("content_ratings")?.arrayAt("results")?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { it.string("iso_3166_1") == "US" }
            ?.string("rating")?.takeIf(String::isNotBlank)

    private fun isSafeLogoPath(path: String?): Boolean =
        path != null && LOGO_PATH.matches(path) && ".." !in path

    private fun JsonObject.objectAt(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arrayAt(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

    private val LOGO_PATH = Regex("/[A-Za-z0-9_./-]+\\.(?:png|jpe?g|webp)", RegexOption.IGNORE_CASE)
    private val MOVIE_GENRES = mapOf(
        28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History",
        27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Science Fiction",
        10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western",
    )
    private val TV_GENRES = mapOf(
        10759 to "Action & Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime",
        99 to "Documentary", 18 to "Drama", 10751 to "Family", 10762 to "Kids", 9648 to "Mystery",
        10763 to "News", 10764 to "Reality", 10765 to "Sci-Fi & Fantasy", 10766 to "Soap",
        10767 to "Talk", 10768 to "War & Politics", 37 to "Western",
    )
    private val MOVIE_CERTIFICATIONS = mapOf(
        "G" to "US_MV_G", "PG" to "US_MV_PG", "PG-13" to "US_MV_PG_13", "R" to "US_MV_R", "NC-17" to "US_MV_NC_17",
    )
    private val TV_CERTIFICATIONS = mapOf(
        "TV-Y" to "US_TV_Y", "TV-Y7" to "US_TV_Y7", "TV-G" to "US_TV_G", "TV-PG" to "US_TV_PG",
        "TV-14" to "US_TV_14", "TV-MA" to "US_TV_MA",
    )
}

/** Per-title TMDB cache. A found logo lives one week; missing logos/details retry after one day. */
class TmdbCardMetadataCache(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    private data class Entry(val fetchedAt: Long, val details: TmdbCardDetails?)

    private val json = Json { ignoreUnknownKeys = true }
    private val entries = HashMap<String, Entry>()

    @Synchronized
    fun load() {
        entries.clear()
        runCatching {
            if (file.isFile) entries.putAll(json.decodeFromString<Map<String, Entry>>(file.readText()))
        }.onFailure { entries.clear() }
    }

    @Synchronized
    fun get(media: MediaType, id: Long): TmdbCardDetails? = entries[key(media, id)]?.details

    @Synchronized
    fun needsFetch(media: MediaType, id: Long): Boolean {
        val entry = entries[key(media, id)] ?: return true
        val ttl = if (entry.details?.logoPath == null) MISSING_TTL_MS else FOUND_TTL_MS
        return now() - entry.fetchedAt >= ttl
    }

    @Synchronized
    fun store(media: MediaType, id: Long, details: TmdbCardDetails?) {
        entries[key(media, id)] = Entry(now(), details)
    }

    @Synchronized
    fun save() {
        val bounded = entries.entries.sortedByDescending { it.value.fetchedAt }.take(MAX_ENTRIES).associate { it.key to it.value }
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(json.encodeToString(bounded))
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    private fun key(media: MediaType, id: Long) = "${media.tmdbPath}:$id"

    companion object {
        const val MAX_ENTRIES = 6000
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        const val FOUND_TTL_MS = 7L * DAY_MS
        const val MISSING_TTL_MS = DAY_MS
    }
}
