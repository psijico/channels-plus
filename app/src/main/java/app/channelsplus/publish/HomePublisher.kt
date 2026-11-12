package app.channelsplus.publish

import android.content.Context
import android.util.Log
import app.channelsplus.Features
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowSource
import app.channelsplus.catalog.mediaType
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.ServiceLogos
import app.channelsplus.data.SettingsRepository
import app.channelsplus.ratings.RatingsPosters
import app.channelsplus.sports.SportsCatalogClient
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.tmdb.TmdbCardMetadata
import app.channelsplus.tmdb.TmdbCardMetadataCache
import app.channelsplus.tmdb.TmdbCardDetails
import app.channelsplus.tmdb.TmdbClient
import app.channelsplus.tmdb.TmdbTitle
import app.channelsplus.tmdb.mapBounded
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Fetches every picked row from TMDB and writes it to the home screen. */
class HomePublisher(
    context: Context,
    private val settings: SettingsRepository,
    private val credentials: CredentialStore,
    private val tmdb: TmdbClient,
    private val channels: HomeChannels,
    private val status: PublishStatusStore,
    private val serviceLogos: ServiceLogos,
) {
    private val context = context.applicationContext
    private val publishMutex = Mutex()

    /** Returns false when the run should be retried later, for example with no network. */
    suspend fun publishAll(onRowFinished: (title: String, success: Boolean) -> Unit = { _, _ -> }): Boolean =
        withContext(Dispatchers.IO) {
            publishMutex.withLock { publishAllLocked(onRowFinished) }
        }

    private suspend fun publishAllLocked(onRowFinished: (title: String, success: Boolean) -> Unit): Boolean {
        val search = Catalog.row("search")
        val rows = listOfNotNull(search) + settings.rowIds.first().mapNotNull(Catalog::row).filter { it.id != search?.id }
        val display = settings.display.first()
        val style = display.cardStyle
        val publishable = rows.filter { row ->
            row.source == RowSource.Search || row.source == RowSource.Sports || TmdbCatalog.request(row.source, 1) != null
        }
        channels.removeAllExcept(publishable.map { it.id }.toSet())

        if (credentials.get(Credential.Tmdb) == null) {
            status.set(PublishStatus(PublishStatus.State.NeedsKey))
            return true
        }
        status.set(status.status.value.copy(state = PublishStatus.State.Publishing))
        // Projectivy keeps the logo a row had when it first appeared, so a service row created before
        // its logo arrives would show the plain tile for good. Fetch any missing logos first.
        serviceLogos.downloadMissing()

        val ratings = RatingsPosters.create(context, { credentials.get(Credential.MdbList) }, display.showRatings)
        val metadataCache = TmdbCardMetadataCache(File(context.noBackupFilesDir, "tmdb_card_metadata.json")).apply { load() }
        val metadataSession = TmdbCardMetadataSession(tmdb, metadataCache)
        val programMetadata = mutableMapOf<String, CardProgramMetadata>()
        var failed = 0
        for (row in publishable) {
            val success = runCatching {
                when (row.source) {
                    RowSource.Search -> channels.publishSearch(row)
                    RowSource.Sports -> {
                        // Constant in each build, so a public build's shrinker drops the Sports client.
                        if (!Features.sports) error("Sports is not in this build")
                        channels.ensureChannel(row)
                        val events = SportsCatalogClient.fetchToday(credentials.get(Credential.SportsStreams))
                            ?: error("Sports catalog unavailable")
                        if (events.isEmpty()) error("Sports catalog empty")
                        channels.publishSports(row, events)
                    }
                    else -> {
                        // An empty list would delete the row's cards, and a launcher may then drop the row.
                        val titles = fetch(row).ifEmpty { error("No titles") }
                        row.source.mediaType?.let { media -> ratings.prepare(media, titles.map(TmdbTitle::id)) }
                        val detailsById = metadataSession.detailsFor(titles)
                        row.source.mediaType?.let { media ->
                            val logoPaths = if (style == app.channelsplus.data.CardStyle.GoogleTv) {
                                detailsById.mapNotNull { (id, details) -> details?.logoPath?.let { id to it } }.toMap()
                            } else emptyMap()
                            ratings.setTitleLogoPaths(media, logoPaths)
                        }
                        val count = channels.publish(row, titles, style, ratings, display.showRatings)
                        if (count > 0) titles.forEach { title ->
                            val details = detailsById[title.id]
                            programMetadata[PreviewProgramMetadataWriter.internalId(row.id, title.id)] =
                                title.toProgramMetadata(details)
                        }
                        count
                    }
                }
            }
                .onFailure {
                    failed++
                    // The type only: a message could carry a request URL, and with it the key.
                    Log.w(TAG, "Publishing ${row.id} failed: ${it.javaClass.simpleName}")
                }
                .isSuccess
            runCatching { onRowFinished(row.title, success) }
        }
        runCatching { metadataCache.save() }.onFailure { Log.w(TAG, "TMDB metadata cache save failed: ${it.javaClass.simpleName}") }
        PreviewProgramMetadataWriter.update(context.contentResolver, programMetadata)
        ratings.finish(failed)
        PosterArtRefresh.refresh(context.contentResolver, "${context.packageName}.posters", System.nanoTime().toString())
        val allFailed = publishable.isNotEmpty() && failed == publishable.size
        status.set(
            PublishStatus(
                state = if (allFailed) PublishStatus.State.Failed else PublishStatus.State.Done,
                finishedAt = System.currentTimeMillis(),
                rows = publishable.size - failed,
                failedRows = failed,
            )
        )
        return !allFailed
    }

    private fun fetch(row: RowDefinition): List<TmdbTitle> {
        val media = row.source.mediaType ?: return emptyList()
        return (1..PAGES).flatMap { page ->
            val request = TmdbCatalog.request(row.source, page) ?: return@flatMap emptyList()
            TmdbCatalog.parse(tmdb.get(request.path, request.query), media)
        }.distinctBy { it.id }.take(MAX_CARDS)
    }

    private fun TmdbTitle.toProgramMetadata(details: TmdbCardDetails?) = CardProgramMetadata(
        genres = TmdbCardMetadata.genreNames(media, genreIds),
        runtimeMillis = details?.runtimeMinutes?.toLong()?.times(60_000L),
        contentRating = TmdbCardMetadata.contentRating(media, details?.usCertification),
        reviewPercent = TmdbCardMetadata.reviewPercent(voteAverage),
    )

    private companion object {
        const val TAG = "ChannelsPlus"
        const val PAGES = 2
        const val MAX_CARDS = 30
    }
}

/** Fetches missing per-title metadata once per cache TTL, with a bounded part of each publish pass. */
private class TmdbCardMetadataSession(
    private val tmdb: TmdbClient,
    private val cache: TmdbCardMetadataCache,
) {
    private val deadline = System.currentTimeMillis() + PASS_TIME_LIMIT_MS
    private val stateLock = Any()
    private val failedTitles = mutableSetOf<String>()
    private var requests = 0
    private var consecutiveFailures = 0
    private var stopped = false

    fun detailsFor(titles: List<TmdbTitle>): Map<Long, TmdbCardDetails?> =
        mapBounded(titles, MAX_CONCURRENT_REQUESTS) { title ->
            title.id to details(title.media, title.id)
        }.toMap()

    fun details(media: app.channelsplus.catalog.MediaType, id: Long): TmdbCardDetails? {
        val cached = cache.get(media, id)
        if (!cache.needsFetch(media, id)) return cached
        val key = "${media.tmdbPath}:$id"
        val reserved = synchronized(stateLock) {
            if (key in failedTitles || stopped || requests >= MAX_REQUESTS_PER_PASS || System.currentTimeMillis() >= deadline) {
                false
            } else {
                requests++
                true
            }
        }
        if (!reserved) return cached
        val append = if (media == app.channelsplus.catalog.MediaType.Movie) "images,release_dates" else "images,content_ratings"
        return runCatching {
            val response = tmdb.get(
                "/${media.tmdbPath}/$id",
                mapOf("language" to "en-US", "append_to_response" to append, "include_image_language" to "en,null"),
            )
            val details = TmdbCardMetadata.parseDetails(response, media) ?: TmdbCardDetails()
            cache.store(media, id, details)
            synchronized(stateLock) { consecutiveFailures = 0 }
            details
        }.onFailure {
            synchronized(stateLock) {
                failedTitles += key
                consecutiveFailures++
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) stopped = true
            }
            Log.w(TAG, "TMDB card metadata request failed: ${it.javaClass.simpleName}")
        }.getOrNull() ?: cached
    }

    private companion object {
        const val TAG = "ChannelsPlusPublish"
        // Enough for the title logos on a typical first publish; rows only refresh every 6 hours.
        const val MAX_REQUESTS_PER_PASS = 180
        const val MAX_CONCURRENT_REQUESTS = 4
        const val MAX_CONSECUTIVE_FAILURES = 3
        const val PASS_TIME_LIMIT_MS = 5L * 60L * 1000L
    }
}
