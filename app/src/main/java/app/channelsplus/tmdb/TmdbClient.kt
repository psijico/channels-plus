package app.channelsplus.tmdb

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Minimal TMDB v3 client. Accepts either a v3 API key or a v4 read access token.
 * Errors never include the URL, because a v3 key travels in the query string.
 */
class TmdbClient(private val credential: () -> String?) {

    class TmdbException(message: String) : IOException(message)

    fun get(path: String, query: Map<String, String> = emptyMap()): String {
        val key = credential()?.trim().orEmpty()
        if (key.isEmpty()) throw TmdbException("No TMDB key")
        val usesApiKey = V3_KEY.matches(key)
        val params = query + if (usesApiKey) mapOf("api_key" to key) else emptyMap()
        val queryString = params.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
        val url = URL("$BASE_URL$path" + if (queryString.isEmpty()) "" else "?$queryString")
        return fetch(url, bearer = key.takeUnless { usesApiKey }).toString(Charsets.UTF_8)
    }

    companion object {
        const val BASE_URL = "https://api.themoviedb.org/3"
        const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p"
        private const val TIMEOUT_MS = 10_000
        // Far above any real reply: a list page is tens of KB, a logo a few.
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
        private val V3_KEY = Regex("[0-9a-fA-F]{32}")

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

        fun fetch(url: URL, bearer: String? = null): ByteArray {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                bearer?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw TmdbException("TMDB returned HTTP $code")
                return connection.inputStream.use { readCapped(it) }
            } finally {
                connection.disconnect()
            }
        }

        /** Reads a reply of at most [max] bytes, so a broken or hostile one can't use up the TV's memory. */
        internal fun readCapped(input: InputStream, max: Int = MAX_RESPONSE_BYTES): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (out.size() + count > max) throw IOException("Response larger than $max bytes")
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }
}
