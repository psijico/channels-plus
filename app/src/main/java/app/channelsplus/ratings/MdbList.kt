package app.channelsplus.ratings

import app.channelsplus.catalog.MediaType
import app.channelsplus.tmdb.TmdbClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One score from MDBList, in the source's own scale (IMDb out of 10, Rotten Tomatoes out of 100). */
@Serializable
data class Rating(val source: String, val value: Double)

sealed interface MdbListResult {
    data class Success(val ratings: Map<Long, List<Rating>>) : MdbListResult
    /** 4xx: a bad key or a spent quota, so this pass should stop asking. */
    data class Refused(val status: Int) : MdbListResult
    /** Network trouble or a 5xx: worth trying the next batch. */
    data class Unavailable(val reason: String) : MdbListResult
}

/**
 * MDBList's batch lookup by TMDB ID. Blocking; call off the main thread.
 * Errors keep only the exception type, because the key travels in the URL.
 */
class MdbListClient(
    private val key: () -> String?,
    private val transport: (path: String, key: String, body: String) -> Pair<Int, String> = ::post,
) {
    fun fetch(media: MediaType, tmdbIds: List<Long>): MdbListResult {
        val ids = tmdbIds.distinct().filter { it > 0 }
        if (ids.isEmpty()) return MdbListResult.Success(emptyMap())
        require(ids.size <= MAX_BATCH) { "MDBList takes at most $MAX_BATCH IDs per batch" }
        val apiKey = key()?.trim()?.takeIf { it.isNotEmpty() } ?: return MdbListResult.Refused(401)
        return try {
            val type = if (media == MediaType.Tv) "show" else "movie"
            val body = JsonObject(mapOf("ids" to JsonArray(ids.map(::JsonPrimitive)))).toString()
            val (status, response) = transport("/tmdb/$type/", apiKey, body)
            when (status) {
                in 200..299 -> MdbListResult.Success(MdbListParser.parse(response, type, ids.toSet()))
                in 400..499 -> MdbListResult.Refused(status)
                else -> MdbListResult.Unavailable("HTTP $status")
            }
        } catch (error: Exception) {
            MdbListResult.Unavailable(error.javaClass.simpleName)
        }
    }

    companion object {
        const val MAX_BATCH = 50

        private fun post(path: String, key: String, body: String): Pair<Int, String> {
            val url = URL("https://api.mdblist.com$path?apikey=${URLEncoder.encode(key, "UTF-8")}")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                // Error bodies are not needed and can echo request details.
                val text = if (status in 200..299) {
                    connection.inputStream.use { TmdbClient.readCapped(it) }.toString(Charsets.UTF_8)
                } else ""
                return status to text
            } finally {
                connection.disconnect()
            }
        }
    }
}

object MdbListParser {
    private val json = Json { ignoreUnknownKeys = true }

    /** Results are matched by their TMDB ID, never by position: MDBList leaves out titles it does not know. */
    fun parse(body: String, expectedType: String, requested: Set<Long>): Map<Long, List<Rating>> {
        val items = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyMap()
        val found = LinkedHashMap<Long, List<Rating>>()
        for (element in items) {
            val item = element as? JsonObject ?: continue
            val id = ((item["ids"] as? JsonObject)?.get("tmdb") as? JsonPrimitive)?.longOrNull ?: continue
            if (id !in requested || (item["type"] as? JsonPrimitive)?.contentOrNull != expectedType) continue
            found[id] = (item["ratings"] as? JsonArray).orEmpty().mapNotNull { entry ->
                val rating = entry as? JsonObject ?: return@mapNotNull null
                val source = (rating["source"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val value = (rating["value"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() } ?: return@mapNotNull null
                Rating(source, value)
            }
        }
        return found
    }
}
