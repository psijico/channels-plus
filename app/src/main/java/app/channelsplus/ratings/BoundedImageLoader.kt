package app.channelsplus.ratings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Downloads only HTTPS images from an expected host and bounds both compressed and decoded size. */
internal object BoundedImageLoader {
    const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    private const val MAX_DIMENSION = 16_384
    private const val MAX_DECODED_PIXELS = 8_000_000L
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000

    fun isTrustedUrl(value: String, expectedHost: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals(expectedHost, ignoreCase = true) &&
            uri.port == -1 && uri.userInfo == null && uri.rawFragment == null
    }.getOrDefault(false)

    @Throws(IOException::class)
    fun downloadBytes(value: String, expectedHost: String): ByteArray {
        if (!isTrustedUrl(value, expectedHost)) throw IOException("Untrusted image URL")
        val connection = (URL(value).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "image/*")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("Image server returned HTTP ${connection.responseCode}")
            val length = connection.contentLengthLong
            if (length > MAX_RESPONSE_BYTES) throw IOException("Image response is too large")
            return connection.inputStream.use { readCapped(it, MAX_RESPONSE_BYTES) }
        } finally {
            connection.disconnect()
        }
    }

    @Throws(IOException::class)
    fun readCapped(input: InputStream, maxBytes: Int): ByteArray {
        require(maxBytes >= 0)
        val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() > maxBytes - count) throw IOException("Image response is too large")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    fun downloadBitmap(value: String, expectedHost: String): Bitmap {
        val bytes = downloadBytes(value, expectedHost)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw IOException("Image dimensions are invalid or too large")
        }
        var sample = 1
        while (sample < MAX_DIMENSION &&
            ((width + sample - 1L) / sample) * ((height + sample - 1L) / sample) > MAX_DECODED_PIXELS
        ) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: throw IOException("Image could not be decoded")
        return try {
            decoded.copy(Bitmap.Config.ARGB_8888, true) ?: throw IOException("Image could not be copied")
        } finally {
            decoded.recycle()
        }
    }
}
