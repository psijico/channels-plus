package app.channelsplus

import android.app.Application
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.SettingsRepository

class ChannelsPlusApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var credentials: CredentialStore
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        credentials = CredentialStore(this)
    }
}
