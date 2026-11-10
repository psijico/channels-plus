package app.channelsplus.publish

import android.util.Log
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.mediaType
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.SettingsRepository
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.tmdb.TmdbClient
import app.channelsplus.tmdb.TmdbTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Fetches every picked row from TMDB and writes it to the home screen. */
class HomePublisher(
    private val settings: SettingsRepository,
    private val credentials: CredentialStore,
    private val tmdb: TmdbClient,
    private val channels: HomeChannels,
    private val status: PublishStatusStore,
) {
    /** Returns false when the run should be retried later, for example with no network. */
    suspend fun publishAll(): Boolean = withContext(Dispatchers.IO) {
        val rows = settings.rowIds.first().mapNotNull(Catalog::row)
        val style = settings.display.first().cardStyle
        val publishable = rows.filter { TmdbCatalog.request(it.source, 1) != null }
        channels.removeAllExcept(publishable.map { it.id }.toSet())

        if (credentials.get(Credential.Tmdb) == null) {
            status.set(PublishStatus(PublishStatus.State.NeedsKey))
            return@withContext true
        }
        status.set(status.status.value.copy(state = PublishStatus.State.Publishing))

        var failed = 0
        for (row in publishable) {
            runCatching { channels.publish(row, fetch(row), style) }
                .onFailure {
                    failed++
                    // The type only: a message could carry a request URL, and with it the key.
                    Log.w(TAG, "Publishing ${row.id} failed: ${it.javaClass.simpleName}")
                }
        }
        val allFailed = publishable.isNotEmpty() && failed == publishable.size
        status.set(
            PublishStatus(
                state = if (allFailed) PublishStatus.State.Failed else PublishStatus.State.Done,
                finishedAt = System.currentTimeMillis(),
                rows = publishable.size - failed,
                failedRows = failed,
            )
        )
        !allFailed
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
