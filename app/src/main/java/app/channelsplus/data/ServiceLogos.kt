package app.channelsplus.data

import android.content.Context
import android.util.Log
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.StreamingService
import app.channelsplus.ratings.BoundedImageLoader
import app.channelsplus.tmdb.TmdbClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** Streaming service logos from TMDB, downloaded once with the viewer's key and kept on the device. */
class ServiceLogos(context: Context, private val tmdb: TmdbClient) {
    private val dir = File(context.applicationContext.noBackupFilesDir, "service_logos")
    private val _files = MutableStateFlow(cachedFiles())

    /** Service key to its logo file, for every logo already on the device. */
    val files: StateFlow<Map<String, File>> = _files.asStateFlow()

    suspend fun downloadMissing() = withContext(Dispatchers.IO) {
        val missing = Catalog.services.filterNot { fileFor(it).exists() }
        if (missing.isEmpty()) return@withContext
        runCatching {
            val paths = listOf("movie", "tv").fold(emptyMap<String, String>()) { found, type -> found + logoPaths(type) }
            for (service in missing) {
                val path = paths[service.tmdbProviderIds.substringBefore('|')] ?: continue
                val bytes = BoundedImageLoader.downloadBytes("${TmdbClient.IMAGE_BASE_URL}/w154$path", TMDB_IMAGE_HOST)
                val target = fileFor(service).apply { parentFile?.mkdirs() }
                File(target.path + ".tmp").apply { writeBytes(bytes) }.renameTo(target)
            }
        }.onFailure {
            // Only the type: a message could carry a request URL, and with it the key.
            Log.w(TAG, "Logo download failed: ${it.javaClass.simpleName}")
        }
        _files.value = cachedFiles()
    }

    private fun logoPaths(type: String): Map<String, String> {
        val body = tmdb.get("/watch/providers/$type", mapOf("watch_region" to "US"))
        return Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty().associate { entry ->
            val provider = entry.jsonObject
            provider["provider_id"]?.jsonPrimitive?.content.orEmpty() to provider["logo_path"]?.jsonPrimitive?.content.orEmpty()
        }.filterValues { it.isNotEmpty() }
    }

    private fun fileFor(service: StreamingService) = file(dir, service.key)

    private fun cachedFiles(): Map<String, File> =
        Catalog.services.associate { it.key to fileFor(it) }.filterValues { it.exists() }

    companion object {
        private const val TAG = "ChannelsPlus"
        private const val TMDB_IMAGE_HOST = "image.tmdb.org"

        /** Where a service's logo is kept, whether or not it has been downloaded yet. */
        fun file(context: Context, serviceKey: String): File =
            file(File(context.applicationContext.noBackupFilesDir, "service_logos"), serviceKey)

        private fun file(dir: File, serviceKey: String) = File(dir, "$serviceKey.jpg")
    }
}
