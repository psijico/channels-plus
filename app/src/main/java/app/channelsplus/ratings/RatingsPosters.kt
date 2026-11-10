package app.channelsplus.ratings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import app.channelsplus.catalog.MediaType
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/** One bounded refresh pass. All network and bitmap work is performed by the publisher's IO thread. */
class RatingsPosters private constructor(
    private val context: Context,
    private val client: MdbListClient,
    private val cache: RatingsCache,
    private val directory: File,
    private val shouldFetch: Boolean,
    private val shouldDraw: Boolean,
) {
    private val referencedPosters = mutableSetOf<String>()
    private val deadline = System.currentTimeMillis() + PASS_TIME_LIMIT_MS
    private var directoryBytes = directory.listFiles().orEmpty().sumOf(File::length)
    private var renderBudget = 0
    private var lookupsStopped = false
    private var consecutiveFailures = 0

    /** Call once before publishing each row, so the per-row rendering budget resets. */
    fun prepare(media: MediaType, tmdbIds: List<Long>) {
        renderBudget = RENDERS_PER_ROW
        if (!shouldFetch || lookupsStopped || expired()) return

        tmdbIds.distinct().filter { it > 0 && cache.needsFetch(media, it) }.chunked(BATCH_SIZE).forEach { batch ->
            if (lookupsStopped || expired()) return
            when (val result = client.fetch(media, batch)) {
                is MdbListResult.Success -> {
                    consecutiveFailures = 0
                    cache.store(media, batch, result.ratings)
                }
                is MdbListResult.Refused -> stopLookups("httpStatus=${result.status}")
                is MdbListResult.Unavailable -> noteFailedBatch(result.reason)
            }
        }
    }

    fun summary(media: MediaType, tmdbId: Long): String? = RatingBadges.summary(cache.ratings(media, tmdbId))

    /** Returns a content URI for an image with scores, or null to keep the remote TMDB image. */
    fun posterUri(media: MediaType, tmdbId: Long, artUrl: String, layout: RatingsLayout): Uri? {
        if (!shouldDraw || expired()) return null
        val ratings = cache.ratings(media, tmdbId)
        val badges = RatingBadges.badges(ratings)
        if (badges.isEmpty()) return null

        val name = RatingBadges.posterFileName(media.tmdbPath, tmdbId, artUrl, ratings, layout)
        val target = File(directory, name)
        if (!target.isFile && !renderPoster(artUrl, badges, layout, target)) return null
        referencedPosters += name
        return Uri.parse("content://${context.packageName}$AUTHORITY_SUFFIX/$name")
    }

    fun finish(failedRows: Int) {
        runCatching { cache.save() }.onFailure { Log.w(TAG, "Ratings cache save failed: ${it.javaClass.simpleName}") }
        // Failed rows keep their old cards and may still point at earlier poster files.
        if (failedRows == 0) {
            pruneToCapacity(directory, referencedPosters, MAX_DIRECTORY_BYTES)
            directory.listFiles().orEmpty().filter { it.name !in referencedPosters }.forEach { it.delete() }
        }
    }

    private fun renderPoster(artUrl: String, badges: List<Badge>, layout: RatingsLayout, target: File): Boolean {
        if (renderBudget <= 0 || expired()) return false
        if (directoryBytes >= MAX_DIRECTORY_BYTES) return false
        renderBudget--
        val temp = File(directory, "${target.name}.tmp")
        return runCatching {
            directory.mkdirs()
            val poster = downloadBitmap(artUrl)
            try {
                when (layout) {
                    RatingsLayout.Bar -> drawBadges(poster, badges)
                    RatingsLayout.Corner -> drawCornerBadges(poster, badges)
                }
                temp.outputStream().use { fileStream ->
                    val available = (MAX_DIRECTORY_BYTES - directoryBytes).coerceAtLeast(0)
                    val bounded = BoundedOutputStream(fileStream, available)
                    check(poster.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bounded))
                    bounded.flush()
                }
                check(temp.renameTo(target)) { "Could not store poster" }
                directoryBytes += target.length()
            } finally {
                poster.recycle()
                if (temp.exists()) temp.delete()
            }
        }.onFailure { Log.w(TAG, "Poster render failed: ${it.javaClass.simpleName}") }.isSuccess
    }

    private fun downloadBitmap(artUrl: String): Bitmap {
        val connection = (URL(artUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
        }
        try {
            check(connection.responseCode in 200..299) { "Poster download failed" }
            val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                ?: error("Poster could not be decoded")
            return try {
                decoded.copy(Bitmap.Config.ARGB_8888, true) ?: error("Poster could not be copied")
            } finally {
                decoded.recycle()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun drawBadges(poster: Bitmap, badges: List<Badge>) {
        val width = poster.width.toFloat()
        val height = poster.height.toFloat()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textSize = minOf(width, height * 0.66f) * 0.085f
        }
        fun iconSize() = text.textSize * 1.15f
        fun valueOffset(badge: Badge) = RatingIcons.width(badge.icon, iconSize()) + text.textSize * 0.3f
        fun gap() = text.textSize * 0.9f
        fun rowWidth() = badges.sumOf { (valueOffset(it) + text.measureText(it.value)).toDouble() }.toFloat() + gap() * (badges.size - 1)

        val availableWidth = width * 0.76f
        if (rowWidth() > availableWidth) text.textSize *= availableWidth / rowWidth()
        val bandHeight = text.textSize * 2.8f
        val canvas = Canvas(poster)
        canvas.drawRect(0f, height - bandHeight, width, height, Paint().apply { color = Color.argb(205, 0, 0, 0) })
        val centerY = height - bandHeight * 0.58f
        val baseline = centerY - (text.descent() + text.ascent()) / 2f
        var x = (width - rowWidth()) / 2f
        badges.forEach { badge ->
            RatingIcons.draw(canvas, badge.icon, x, centerY - iconSize() / 2f, iconSize())
            canvas.drawText(badge.value, x + valueOffset(badge), baseline, text)
            x += valueOffset(badge) + text.measureText(badge.value) + gap()
        }
    }

    /**
     * Icons and scores in the top-left corner over shading that fades into the photo. That corner stays
     * visible when the launcher fills the screen with this image: its cards and title cover the bottom,
     * and its clock sits top-right.
     */
    private fun drawCornerBadges(backdrop: Bitmap, badges: List<Badge>) {
        val width = backdrop.width.toFloat()
        val margin = width * 0.04f
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = width * 0.032f
            setShadowLayer(textSize * 0.25f, 0f, textSize * 0.05f, Color.argb(170, 0, 0, 0))
        }
        fun iconSize() = text.textSize * 1.1f
        fun valueOffset(badge: Badge) = RatingIcons.width(badge.icon, iconSize()) + text.textSize * 0.3f
        fun gap() = text.textSize * 1.1f
        fun rowWidth() = badges.sumOf { (valueOffset(it) + text.measureText(it.value)).toDouble() }.toFloat() + gap() * (badges.size - 1)

        val availableWidth = width * 0.5f
        if (rowWidth() > availableWidth) text.textSize *= availableWidth / rowWidth()

        val canvas = Canvas(backdrop)
        val radius = width * 0.6f
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, radius,
                intArrayOf(Color.argb(165, 0, 0, 0), Color.argb(90, 0, 0, 0), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, radius, radius, shade)

        val centerY = margin + iconSize() / 2f
        val baseline = centerY - (text.descent() + text.ascent()) / 2f
        var x = margin
        badges.forEach { badge ->
            RatingIcons.draw(canvas, badge.icon, x, centerY - iconSize() / 2f, iconSize())
            canvas.drawText(badge.value, x + valueOffset(badge), baseline, text)
            x += valueOffset(badge) + text.measureText(badge.value) + gap()
        }
    }

    private fun expired() = System.currentTimeMillis() >= deadline

    private fun noteFailedBatch(reason: String) {
        consecutiveFailures++
        Log.w(TAG, "MDBList batch failed: $reason")
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) stopLookups("repeated failures")
    }

    private fun stopLookups(reason: String) {
        lookupsStopped = true
        Log.w(TAG, "Stopping MDBList lookups for this refresh: $reason")
    }

    companion object {
        private const val TAG = "ChannelsPlus"
        private const val AUTHORITY_SUFFIX = ".posters"
        private const val BATCH_SIZE = 50
        private const val MAX_CONSECUTIVE_FAILURES = 3
        private const val RENDERS_PER_ROW = 15
        private const val PASS_TIME_LIMIT_MS = 5L * 60L * 1000L
        private const val MAX_DIRECTORY_BYTES = 256L * 1024L * 1024L
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val JPEG_QUALITY = 85

        fun create(context: Context, key: () -> String?, enabled: Boolean): RatingsPosters {
            val app = context.applicationContext
            val directory = directory(app)
            cleanOrphanedTempFiles(directory)
            val cache = RatingsCache(File(app.noBackupFilesDir, "ratings_cache.json")).apply { load() }
            val hasKey = enabled && !key().isNullOrBlank()
            return RatingsPosters(
                app,
                MdbListClient(key),
                cache,
                directory,
                shouldFetch = hasKey,
                shouldDraw = hasKey,
            )
        }

        fun directory(context: Context): File = File(context.noBackupFilesDir, "posters")

        internal fun cleanOrphanedTempFiles(directory: File): Int {
            var deleted = 0
            directory.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }.forEach { if (it.delete()) deleted++ }
            return deleted
        }

        internal fun pruneToCapacity(directory: File, referenced: Set<String>, maxBytes: Long): Long {
            val files = directory.listFiles().orEmpty()
            var bytes = files.sumOf(File::length)
            if (bytes <= maxBytes) return 0
            var freed = 0L
            files.filter { it.name !in referenced && !it.name.endsWith(".tmp") }
                .sortedBy(File::lastModified)
                .forEach { file ->
                    if (bytes <= maxBytes) return@forEach
                    val size = file.length()
                    if (file.delete()) {
                        freed += size
                        bytes -= size
                    }
                }
            return freed
        }
    }
}

/** Caps a single render while bytes are written, keeping the directory under its global ceiling. */
internal class BoundedOutputStream(private val target: OutputStream, private val maxBytes: Long) : OutputStream() {
    private var written = 0L

    override fun write(value: Int) {
        ensureCapacity(1)
        target.write(value)
        written++
    }

    override fun write(buffer: ByteArray, offset: Int, length: Int) {
        ensureCapacity(length)
        target.write(buffer, offset, length)
        written += length
    }

    override fun flush() = target.flush()
    override fun close() = target.close()

    private fun ensureCapacity(additional: Int) {
        if (additional < 0 || written + additional > maxBytes) throw IOException("Poster size limit reached")
    }
}
