package app.channelsplus

import android.app.Application
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.ServiceLogos
import app.channelsplus.data.SettingsRepository
import app.channelsplus.publish.HomeChannels
import app.channelsplus.publish.HomePublisher
import app.channelsplus.publish.PublishScheduler
import app.channelsplus.publish.PublishStatusStore
import app.channelsplus.tmdb.TmdbClient
import app.channelsplus.update.AppUpdater
import app.channelsplus.update.UpdateScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ChannelsPlusApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var credentials: CredentialStore
        private set
    lateinit var tmdb: TmdbClient
        private set
    lateinit var serviceLogos: ServiceLogos
        private set
    lateinit var publishStatus: PublishStatusStore
        private set
    lateinit var publisher: HomePublisher
        private set
    lateinit var updater: AppUpdater
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        credentials = CredentialStore(this)
        tmdb = TmdbClient { credentials.get(Credential.Tmdb) }
        serviceLogos = ServiceLogos(this, tmdb)
        publishStatus = PublishStatusStore(this)
        publisher = HomePublisher(this, settings, credentials, tmdb, HomeChannels(this), publishStatus, serviceLogos)

        updater = AppUpdater(this)

        PublishScheduler.keepFresh(this)
        UpdateScheduler.keepUpdated(this)
        // Republish whenever the rows, the card style or the TMDB key change. The first value is
        // what is already published (or about to be, by keepFresh), so it is skipped.
        scope.launch {
            combine(settings.rowIds, settings.display, credentials.saved.map { Credential.Tmdb in it }) { rows, display, hasKey ->
                Triple(rows, display, hasKey)
            }
                .distinctUntilChanged()
                .drop(1)
                .collect { PublishScheduler.publishSoon(this@ChannelsPlusApp) }
        }
    }
}
