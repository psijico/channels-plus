package app.channelsplus.ratings

import app.channelsplus.catalog.MediaType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Ratings kept on the device between refreshes. A title MDBList does not know is
 * remembered for a day, a found one for a week; the file never grows past [MAX_ENTRIES].
 */
class RatingsCache(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    @Serializable
    private data class Entry(val t: Long, val r: List<Rating>? = null)

    private val json = Json { ignoreUnknownKeys = true }
    private val entries = HashMap<String, Entry>()

    fun load() {
        entries.clear()
        runCatching {
            if (file.isFile) entries.putAll(json.decodeFromString<Map<String, Entry>>(file.readText()))
        }.onFailure { entries.clear() }
    }

    fun needsFetch(media: MediaType, tmdbId: Long): Boolean {
        val entry = entries[key(media, tmdbId)] ?: return true
        val maxAge = if (entry.r == null) MISSING_TTL_MS else FOUND_TTL_MS
        return now() - entry.t >= maxAge
    }

    fun ratings(media: MediaType, tmdbId: Long): List<Rating> = entries[key(media, tmdbId)]?.r.orEmpty()

    fun store(media: MediaType, requested: List<Long>, found: Map<Long, List<Rating>>) {
        val at = now()
        for (id in requested) entries[key(media, id)] = Entry(at, found[id])
    }

    fun save() {
        val kept = entries.entries.sortedByDescending { it.value.t }.take(MAX_ENTRIES).associate { it.key to it.value }
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(json.encodeToString(kept))
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    val size: Int get() = entries.size

    private fun key(media: MediaType, tmdbId: Long) = "${media.tmdbPath}:$tmdbId"

    companion object {
        const val MAX_ENTRIES = 6000
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        const val FOUND_TTL_MS = 7L * DAY_MS
        const val MISSING_TTL_MS = DAY_MS
    }
}
