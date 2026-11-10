package app.channelsplus.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.channelsplus.ChannelsPlusApp
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.data.CardStyle
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.DisplaySettings
import app.channelsplus.data.ServiceLogos
import app.channelsplus.data.SettingsRepository
import app.channelsplus.publish.PublishScheduler
import app.channelsplus.publish.PublishStatus
import app.channelsplus.publish.PublishStatusStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val settings: SettingsRepository,
    private val credentials: CredentialStore,
    serviceLogos: ServiceLogos,
    publishStatusStore: PublishStatusStore,
    private val requestPublish: () -> Unit,
) : ViewModel() {

    val logos: StateFlow<Map<String, File>> = serviceLogos.files
    val publishStatus: StateFlow<PublishStatus> = publishStatusStore.status

    fun publishNow() = requestPublish()

    init {
        // Logos need the viewer's TMDB key, so fetch them whenever one is saved.
        viewModelScope.launch {
            credentials.saved
                .map { Credential.Tmdb in it }
                .distinctUntilChanged()
                .filter { it }
                .collect { serviceLogos.downloadMissing() }
        }
    }

    /** The viewer's rows in home-screen order, or null until settings have loaded. */
    val rows: StateFlow<List<RowDefinition>?> = settings.rowIds
        .map { ids -> ids.mapNotNull(Catalog::row) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val display: StateFlow<DisplaySettings> = settings.display
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DisplaySettings())

    val savedKeys: StateFlow<Set<Credential>> = credentials.saved

    fun toggleRow(id: String) = launch { settings.toggleRow(id) }
    fun removeRow(id: String) = launch { settings.removeRow(id) }
    fun moveRow(id: String, by: Int) = launch { settings.moveRow(id, by) }
    fun setShowRatings(show: Boolean) = launch { settings.setShowRatings(show) }
    fun setCardStyle(style: CardStyle) = launch { settings.setCardStyle(style) }

    fun saveKey(credential: Credential, value: String?) {
        viewModelScope.launch(Dispatchers.Default) { credentials.set(credential, value) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ChannelsPlusApp
                MainViewModel(app.settings, app.credentials, app.serviceLogos, app.publishStatus) {
                    PublishScheduler.publishSoon(app)
                }
            }
        }
    }
}
