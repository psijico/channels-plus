package app.channelsplus.ratings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.net.Uri
import android.util.Log
import app.channelsplus.catalog.MediaType
import app.channelsplus.tmdb.TmdbClient
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** One bounded refresh pass. All network and bitmap work is performed by the publisher's IO thread. */
class RatingsPosters private constructor(
    private val context: Context,
    private val client: MdbListClient,
    private val cache: RatingsCache,
    private val directory: File,
    private val shouldFetch: Boolean,
    private val shouldDrawRatings: Boolean,
) {
    private val referencedPosters = mutableSetOf<String>()
    private val titleLogoPaths = HashMap<String, String>()
    private val deadline = System.currentTimeMillis() + PASS_TIME_LIMIT_MS
    private var directoryBytes = directory.listFiles().orEmpty().sumOf(File::length)
    private var renderBudget = 0
    private var fadeBudget = 0
    private var lookupsStopped = false
    private var consecutiveFailures = 0

    /** Call once before publishing each row, so the per-row rendering budget resets. */
    fun prepare(media: MediaType, tmdbIds: List<Long>) {
        renderBudget = RENDERS_PER_ROW
        fadeBudget = RENDERS_PER_ROW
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

    fun setTitleLogoPaths(media: MediaType, paths: Map<Long, String>) {
        titleLogoPaths.clear()
        paths.forEach { (id, path) -> titleLogoPaths["${media.tmdbPath}:$id"] = path }
    }


    /** The title's scores as a line of text, or null without an MDBList key or scores. */
    fun scoreLine(media: MediaType, tmdbId: Long): String? =
        if (shouldDrawRatings) RatingBadges.emojiLine(cache.ratings(media, tmdbId)) else null

    /** Returns a content URI for an image with scores, or null to keep the remote TMDB image. */
    fun posterUri(media: MediaType, tmdbId: Long, artUrl: String, layout: RatingsLayout): Uri? {
        if (expired()) return null
        val ratings = cache.ratings(media, tmdbId)
        val badges = if (shouldDrawRatings) RatingBadges.badges(ratings) else emptyList()
        val logoPath = titleLogoPaths["${media.tmdbPath}:$tmdbId"]
        if (badges.isEmpty() && logoPath == null) return null

        val name = RatingBadges.posterFileName(media.tmdbPath, tmdbId, artUrl, ratings, layout, logoPath)
        val target = File(directory, name)
        if (!target.isFile && !renderPoster(artUrl, badges, layout, target, logoPath)) return null
        referencedPosters += name
        return Uri.parse("content://${context.packageName}$AUTHORITY_SUFFIX/$name")
    }

    /** A clean copy of the art with a fade from the left, for a launcher's full-screen picture. Null to keep the TMDB image. */
    fun fadedUri(media: MediaType, tmdbId: Long, artUrl: String): Uri? {
        if (expired()) return null
        val name = RatingBadges.posterFileName(media.tmdbPath, tmdbId, artUrl, emptyList(), RatingsLayout.Fade)
        val target = File(directory, name)
        if (!target.isFile && !renderPoster(artUrl, emptyList(), RatingsLayout.Fade, target, null)) return null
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

    private fun renderPoster(artUrl: String, badges: List<Badge>, layout: RatingsLayout, target: File, logoPath: String?): Boolean {
        if (expired() || directoryBytes >= MAX_DIRECTORY_BYTES || !takeRenderBudget(layout)) return false
        val temp = File(directory, "${target.name}.tmp")
        return runCatching {
            directory.mkdirs()
            val poster = downloadBitmap(artUrl)
            try {
                when (layout) {
                    RatingsLayout.Bar -> drawBadges(poster, badges)
                    RatingsLayout.Backdrop -> drawBackdropBadges(poster, badges, logoPath)
                    RatingsLayout.Fade -> drawLeftFade(poster)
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
     * A see-through banner of icons and scores along the bottom, with the title's logo stacked above
     * it on the left. Without scores, the logo sits alone in that corner.
     */
    private fun drawBackdropBadges(backdrop: Bitmap, badges: List<Badge>, logoPath: String?) {
        val width = backdrop.width.toFloat()
        val height = backdrop.height.toFloat()
        val margin = width * 0.035f
        val canvas = Canvas(backdrop)
        shadeUnderLauncherText(backdrop, canvas)
        if (badges.isEmpty()) {
            drawTitleLogo(backdrop, logoPath, bottom = height - margin)
            return
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            // Large enough to read on a card a fifth of the screen wide.
            textSize = width * 0.034f
            letterSpacing = 0.02f
        }
        fun iconSize() = text.textSize * 1.1f
        fun valueOffset(badge: Badge) = RatingIcons.width(badge.icon, iconSize()) + text.textSize * 0.35f
        fun gap() = text.textSize * 1.4f
        fun rowWidth() = badges.sumOf { (valueOffset(it) + text.measureText(it.value)).toDouble() }.toFloat() + gap() * (badges.size - 1)

        // Sized before any shrinking, so the banner is the same height on every card in a row.
        val bandHeight = text.textSize * 2.4f
        val availableWidth = width - margin * 2
        if (rowWidth() > availableWidth) text.textSize *= availableWidth / rowWidth()
        text.setShadowLayer(text.textSize * 0.15f, 0f, text.textSize * 0.04f, Color.argb(120, 0, 0, 0))

        val bandTop = height - bandHeight
        val feather = bandHeight * 0.6f
        canvas.drawRect(0f, bandTop - feather, width, bandTop, Paint().apply {
            shader = LinearGradient(0f, bandTop - feather, 0f, bandTop, Color.TRANSPARENT, Color.argb(BANNER_ALPHA, 0, 0, 0), Shader.TileMode.CLAMP)
        })
        canvas.drawRect(0f, bandTop, width, height, Paint().apply { color = Color.argb(BANNER_ALPHA, 0, 0, 0) })

        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 255, 255, 255)
            strokeWidth = maxOf(1f, text.textSize * 0.06f)
        }
        val centerY = bandTop + bandHeight / 2f
        val baseline = centerY - (text.descent() + text.ascent()) / 2f
        var x = margin
        badges.forEachIndexed { index, badge ->
            if (index > 0) {
                val lineX = x - gap() / 2f
                canvas.drawLine(lineX, centerY - iconSize() * 0.35f, lineX, centerY + iconSize() * 0.35f, divider)
            }
            RatingIcons.draw(canvas, badge.icon, x, centerY - iconSize() / 2f, iconSize())
            canvas.drawText(badge.value, x + valueOffset(badge), baseline, text)
            x += valueOffset(badge) + text.measureText(badge.value) + gap()
        }
        drawTitleLogo(backdrop, logoPath, bottom = bandTop - margin * 0.4f)
    }

    /** The title's logo on the left, its lower edge at [bottom]. */
    private fun drawTitleLogo(backdrop: Bitmap, logoPath: String?, bottom: Float) {
        if (logoPath == null || !LOGO_PATH.matches(logoPath) || ".." in logoPath) return
        val logo = runCatching { downloadBitmap("${TmdbClient.IMAGE_BASE_URL}/w500$logoPath") }
            .onFailure { Log.w(TAG, "Title logo download failed: ${it.javaClass.simpleName}") }
            .getOrNull() ?: return
        try {
            val width = backdrop.width.toFloat()
            val height = backdrop.height.toFloat()
            val maxWidth = width * 0.28f
            val maxHeight = height * 0.18f
            val scale = minOf(maxWidth / logo.width, maxHeight / logo.height)
            if (!scale.isFinite() || scale <= 0f) return
            val logoWidth = logo.width * scale
            val logoHeight = logo.height * scale
            val margin = width * 0.035f
            val destination = RectF(margin, bottom - logoHeight, margin + logoWidth, bottom)
            val alpha = runCatching { logo.extractAlpha() }.getOrNull()
            if (alpha != null) {
                val shadow = RectF(destination).apply { offset(0f, logoHeight * 0.025f) }
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(Color.argb(190, 0, 0, 0), PorterDuff.Mode.SRC_IN)
                    maskFilter = BlurMaskFilter(maxOf(2f, logoHeight * 0.08f), BlurMaskFilter.Blur.NORMAL)
                }
                Canvas(backdrop).drawBitmap(alpha, null, shadow, shadowPaint)
                alpha.recycle()
            }
            Canvas(backdrop).drawBitmap(logo, null, destination, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } finally {
            logo.recycle()
        }
    }

    /**
     * Darkens the lower left, where the launcher writes the focused title and description in white
     * over this image, by as much as that part of the photo needs. Dark photos are left as they are.
     */
    private fun shadeUnderLauncherText(backdrop: Bitmap, canvas: Canvas) {
        val width = backdrop.width
        val height = backdrop.height
        val alpha = textScrimAlpha(textAreaLumas(backdrop))
        if (alpha == 0) return
        val bottom = height.toFloat()
        canvas.drawRect(0f, 0f, width.toFloat(), bottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, bottom, width * 0.75f,
                intArrayOf(Color.argb(alpha, 0, 0, 0), Color.argb(alpha * 6 / 10, 0, 0, 0), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            ).apply {
                // Wider than tall, to follow the text block rather than climb up the photo.
                setLocalMatrix(Matrix().apply { setScale(1f, 0.6f, 0f, bottom) })
            }
        })
    }

    /**
     * Google TV's dark fade from the left edge, under the launcher's white title and description when
     * it fills the screen with this picture. Bright photos get a deeper fade.
     */
    private fun drawLeftFade(art: Bitmap) {
        val width = art.width.toFloat()
        val height = art.height.toFloat()
        val alpha = fadeAlpha(textAreaLumas(art))
        val canvas = Canvas(art)
        canvas.drawRect(0f, 0f, width, height, Paint().apply {
            shader = LinearGradient(
                0f, 0f, width * 0.7f, 0f,
                intArrayOf(Color.argb(alpha, 0, 0, 0), Color.argb(alpha * 6 / 10, 0, 0, 0), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        })
        // And up from the bottom, where the launcher's rows and description sit, as Google TV does.
        canvas.drawRect(0f, height * 0.45f, width, height, Paint().apply {
            shader = LinearGradient(0f, height, 0f, height * 0.45f, Color.argb(alpha * 8 / 10, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
    }

    /** Brightness (0 to 1) across the lower left, where launchers write the focused title and description. */
    private fun textAreaLumas(art: Bitmap): FloatArray {
        val width = art.width
        val height = art.height
        return FloatArray(TEXT_SAMPLES * TEXT_SAMPLES) { index ->
            val x = width * TEXT_AREA_WIDTH * (index % TEXT_SAMPLES + 0.5f) / TEXT_SAMPLES
            val y = height * (TEXT_AREA_TOP + (1f - TEXT_AREA_TOP) * (index / TEXT_SAMPLES + 0.5f) / TEXT_SAMPLES)
            val pixel = art.getPixel(x.toInt(), y.toInt())
            (0.2126f * Color.red(pixel) + 0.7152f * Color.green(pixel) + 0.0722f * Color.blue(pixel)) / 255f
        }
    }

    // Cards and full-screen pictures have separate budgets, so new full-screen pictures never cost a row its scores.
    private fun takeRenderBudget(layout: RatingsLayout): Boolean {
        if (layout == RatingsLayout.Fade) {
            if (fadeBudget <= 0) return false
            fadeBudget--
        } else {
            if (renderBudget <= 0) return false
            renderBudget--
        }
        return true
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
        // The Google TV banner's shade: dark enough for white scores, light enough to see the photo through.
        private const val BANNER_ALPHA = 150
        private val LOGO_PATH = Regex("/[A-Za-z0-9_./-]+\\.(?:png|jpe?g|webp)", RegexOption.IGNORE_CASE)
        private const val TEXT_SAMPLES = 12
        private const val TEXT_AREA_WIDTH = 0.6f
        private const val TEXT_AREA_TOP = 0.45f
        // Brightness (0 to 1) up to which white text already reads, and the shade at full white.
        private const val CALM_LUMA = 0.35f
        private const val MIN_TEXT_SCRIM = 60
        private const val MAX_TEXT_SCRIM = 185
        // The left fade every full-screen picture gets, and its limit on the brightest photos.
        private const val BASE_FADE = 90
        private const val MAX_FADE = 230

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
                shouldDrawRatings = hasKey,
            )
        }

        fun directory(context: Context): File = File(context.noBackupFilesDir, "posters")

        /** How dark to shade the launcher's text area, judged by its brighter parts so a bright patch is not averaged away. */
        internal fun textScrimAlpha(lumas: FloatArray): Int {
            if (lumas.isEmpty()) return 0
            val bright = lumas.sorted()[lumas.size * 3 / 4]
            if (bright <= CALM_LUMA) return 0
            val strength = (bright - CALM_LUMA) / (1f - CALM_LUMA)
            return (MIN_TEXT_SCRIM + strength * (MAX_TEXT_SCRIM - MIN_TEXT_SCRIM)).roundToInt().coerceIn(0, MAX_TEXT_SCRIM)
        }

        /** How dark the left fade starts: always some, like Google TV, and deeper the brighter the text area. */
        internal fun fadeAlpha(lumas: FloatArray): Int = (BASE_FADE + textScrimAlpha(lumas)).coerceAtMost(MAX_FADE)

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
