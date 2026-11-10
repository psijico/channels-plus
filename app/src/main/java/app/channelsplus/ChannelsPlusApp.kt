package app.channelsplus

import android.app.Application
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.ServiceLogos
import app.channelsplus.data.SettingsRepository
import app.channelsplus.tmdb.TmdbClient

class ChannelsPlusApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var credentials: CredentialStore
        private set
    lateinit var tmdb: TmdbClient
        private set
    lateinit var serviceLogos: ServiceLogos
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        credentials = CredentialStore(this)
        tmdb = TmdbClient { credentials.get(Credential.Tmdb) }
        serviceLogos = ServiceLogos(this, tmdb)
    }
}
