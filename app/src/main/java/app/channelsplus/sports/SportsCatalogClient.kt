package app.channelsplus.sports

import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class SportsEvent(
    val id: String,
    val type: String,
    val name: String,
    val poster: String,
    val description: String?,
)

/** Reads the Sports Streams catalog only when the viewer selects the optional Sports row. */
object SportsCatalogClient {
    private const val TAG = "ChannelsPlusSports"
    private const val FREE_BASE = "https://sportsfree-us2.highfly.to"
    private const val PREMIUM_BASE = "https://premium.highfly.to"
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024
    private const val TIMEOUT_MS = 10_000
    private val keyPattern = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private val safeId = Regex("[A-Za-z0-9:_.-]{1,200}")
    private val json = Json { ignoreUnknownKeys = true }

    /** Accepts a premium UUID by itself or inside the addon's install link. */
    fun parseKey(input: String): String? = keyPattern.find(input)?.value?.lowercase()

    fun catalogUrl(key: String?): String? {
        val parsed = key?.let(::parseKey)
        if (key != null && parsed == null) return null
        val base = if (parsed == null) FREE_BASE else "$PREMIUM_BASE/$parsed"
        return "$base/catalog/sport/sports_today.json"
    }

    /** Null means transport or response validation failed; valid empty catalogs remain empty. */
    fun parseCatalog(body: String): List<SportsEvent>? = runCatching {
        val metas = json.parseToJsonElement(body).jsonObject["metas"]?.jsonArray ?: return null
        metas.take(MAX_EVENTS).mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.string("id")?.takeIf(safeId::matches) ?: return@mapNotNull null
            val type = item.string("type")?.takeIf(safeId::matches) ?: "sport"
            val name = item.string("name")?.takeIf { it.length <= 500 } ?: return@mapNotNull null
            val art = listOfNotNull(item.string("poster"), item.string("background"))
                .firstOrNull(::isHttpsUrl) ?: return@mapNotNull null
            SportsEvent(id, type, name, art, item.string("description")?.take(2_000))
        }
    }.getOrNull()

    fun fetchToday(key: String?): List<SportsEvent>? = runCatching {
        val url = catalogUrl(key) ?: return null
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.use(::readBounded)
            parseCatalog(body) ?: return null
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.w(TAG, "Sports catalog failed: ${it.javaClass.simpleName}") }.getOrNull()

    fun detailUri(item: SportsEvent): String = "stremio:///detail/${item.type}/${item.id}/${item.id}"

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

    private fun isHttpsUrl(value: String): Boolean = runCatching {
        URL(value).protocol.equals("https", ignoreCase = true) && URL(value).host.isNotBlank()
    }.getOrDefault(false)

    private fun readBounded(input: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > MAX_BODY_BYTES) throw IllegalArgumentException("Sports response too large")
            output.write(buffer, 0, count)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private const val MAX_EVENTS = 100
}
