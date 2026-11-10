package app.channelsplus.publish

import android.content.Context
import android.util.Log
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowSource
import app.channelsplus.catalog.mediaType
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.SettingsRepository
import app.channelsplus.ratings.RatingsPosters
import app.channelsplus.sports.SportsCatalogClient
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.tmdb.TmdbClient
import app.channelsplus.tmdb.TmdbTitle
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

        val ratings = RatingsPosters.create(context, { credentials.get(Credential.MdbList) }, display.showRatings)
        var failed = 0
        for (row in publishable) {
            val success = runCatching {
                when (row.source) {
                    RowSource.Search -> channels.publishSearch(row)
                    RowSource.Sports -> {
                        channels.ensureChannel(row)
                        val events = SportsCatalogClient.fetchToday(credentials.get(Credential.SportsStreams))
                            ?: error("Sports catalog unavailable")
                        if (events.isEmpty()) error("Sports catalog empty")
                        channels.publishSports(row, events)
                    }
                    else -> {
                        val titles = fetch(row)
                        row.source.mediaType?.let { media -> ratings.prepare(media, titles.map(TmdbTitle::id)) }
                        channels.publish(row, titles, style, ratings, display.showRatings)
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

    private companion object {
        const val TAG = "ChannelsPlus"
        const val PAGES = 2
        const val MAX_CARDS = 30
    }
}
