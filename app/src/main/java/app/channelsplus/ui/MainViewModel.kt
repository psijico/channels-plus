package app.channelsplus.ui

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.channelsplus.ChannelsPlusApp
import app.channelsplus.Features
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.data.CardStyle
import app.channelsplus.data.Credential
import app.channelsplus.data.CredentialStore
import app.channelsplus.data.DisplaySettings
import app.channelsplus.data.ServiceLogos
import app.channelsplus.data.SettingsRepository
import app.channelsplus.publish.PublishStatus
import app.channelsplus.publish.PublishStatusStore
import app.channelsplus.publish.HomePublisher
import app.channelsplus.publish.PublishScheduler
import app.channelsplus.pairing.LocalPairingServer
import app.channelsplus.pairing.PairingPresentation
import app.channelsplus.pairing.PairingQrCode
import app.channelsplus.pairing.PhonePairingCredentials
import app.channelsplus.setup.ProjectivySetupService
import app.channelsplus.setup.SetupRowSelection
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.update.AppUpdater
import app.channelsplus.update.UpdateState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MainViewModel(
    private val context: Context,
    private val settings: SettingsRepository,
    private val credentials: CredentialStore,
    serviceLogos: ServiceLogos,
    publishStatusStore: PublishStatusStore,
    private val publisher: HomePublisher,
    private val updater: AppUpdater,
) : ViewModel() {

    val logos: StateFlow<Map<String, File>> = serviceLogos.files
    val publishStatus: StateFlow<PublishStatus> = publishStatusStore.status
    val update: StateFlow<UpdateState> = updater.state

    /** The Updates row does whatever comes next: check, download and install, or ask for permission. */
    fun onUpdateAction() {
        viewModelScope.launch {
            when (val state = updater.state.value) {
                is UpdateState.Available -> if (updater.download(state.manifest)) updater.install(state.manifest, interactive = true)
                is UpdateState.Ready -> updater.install(state.manifest, interactive = true)
                is UpdateState.NeedsPermission -> updater.install(state.manifest, interactive = true)
                UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> Unit
                UpdateState.Idle, is UpdateState.UpToDate, is UpdateState.Failed -> updater.check()
            }
        }
    }

    private val _projectivyEnabled = MutableStateFlow(ProjectivySetupService.isEnabled(context))
    val projectivyEnabled = _projectivyEnabled.asStateFlow()
    private val _projectivyInstalled = MutableStateFlow(ProjectivySetupService.isInstalled(context))
    val projectivyInstalled = _projectivyInstalled.asStateFlow()
    private val _phonePairing = MutableStateFlow<PairingPresentation?>(null)
    val phonePairing = _phonePairing.asStateFlow()
    private val _phonePairingError = MutableStateFlow<String?>(null)
    val phonePairingError = _phonePairingError.asStateFlow()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pairingServer: LocalPairingServer? = null

    fun startPhonePairing() {
        stopPhonePairing()
        val server = runCatching {
            LocalPairingServer(
                askForSports = Features.sports,
                credentialSaver = credentialSaver@{ tmdb, mdblist, sports ->
                    val imported = PhonePairingCredentials.parse(tmdb, mdblist, sports.takeIf { Features.sports })
                        ?: return@credentialSaver false
                    imported.tmdb?.let { credentials.set(Credential.Tmdb, it) }
                    imported.mdblist?.let { credentials.set(Credential.MdbList, it) }
                    imported.sports?.let { credentials.set(Credential.SportsStreams, it) }
                    true
                },
                onSaved = {
                    mainHandler.post {
                        pairingServer = null
                        _phonePairing.value = null
                        _phonePairingError.value = null
                    }
                },
                onExpired = {
                    mainHandler.post {
                        pairingServer = null
                        _phonePairing.value = null
                        _phonePairingError.value = "The pairing code expired. Start phone setup again to get a new code."
                    }
                },
            )
        }.onFailure {
            _phonePairingError.value = "Could not start phone setup on this network."
        }.getOrNull() ?: return

        pairingServer = server
        runCatching {
            server.start()
            _phonePairing.value = PairingPresentation(PairingQrCode.generateBitmap(server.pairingUrl), server.address)
        }.onFailure {
            server.stop()
            pairingServer = null
            _phonePairingError.value = "Could not start phone setup on this network."
        }
    }

    fun stopPhonePairing() {
        pairingServer?.stop()
        pairingServer = null
        _phonePairing.value = null
        _phonePairingError.value = null
    }

    fun refreshProjectivyState() {
        _projectivyEnabled.value = ProjectivySetupService.isEnabled(context)
        _projectivyInstalled.value = ProjectivySetupService.isInstalled(context)
    }

    fun openProjectivySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private val _setupProgress = MutableStateFlow<SetupRowSelection.Progress?>(null)
    /** Rows published so far while "Add to home screen" runs; null when it isn't running. */
    internal val setupProgress = _setupProgress.asStateFlow()

    /** An explicit user action: publish first, then ask the service to arrange the rows. */
    fun setupHomeScreen() {
        // Another press while rows are still going out would only queue a second full run.
        if (_setupProgress.value != null) return
        _setupProgress.value = SetupRowSelection.Progress(0, 0)
        // This publish covers any pending one from changes made just before.
        PublishScheduler.cancelSoon(context)
        viewModelScope.launch {
            val selected = settings.rowIds.first().mapNotNull(Catalog::row)
                .filter {
                    it.source == app.channelsplus.catalog.RowSource.Sports ||
                        TmdbCatalog.request(it.source, 1) != null
                }
            _setupProgress.value = SetupRowSelection.Progress(0, selected.size + 1)
            val projectivyInstalled = ProjectivySetupService.isInstalled(context)
            val serviceEnabled = projectivyInstalled && ProjectivySetupService.isEnabled(context)
            val serviceReady = serviceEnabled && ProjectivySetupService.isReady(context)
            val canShowProgress = serviceReady && ProjectivySetupService.showProgress(context, selected.size + 1)
            val outcomes = mutableMapOf<String, Boolean>()
            publisher.publishAll { title, success ->
                outcomes[title] = success
                _setupProgress.update { it?.copy(done = it.done + 1) }
                if (canShowProgress) ProjectivySetupService.reportPublishedRow(title, success)
            }

            if (publishStatus.value.state == PublishStatus.State.NeedsKey) {
                ProjectivySetupService.cancelProgress()
                Toast.makeText(context, "Add your TMDB API key before publishing rows.", Toast.LENGTH_LONG).show()
                return@launch
            }

            val selection = SetupRowSelection.resolve(selected.map(RowDefinition::title), outcomes)
            val setupRows = selection.published
            val skippedRows = selection.skipped
            when {
                !projectivyInstalled -> {
                    Toast.makeText(
                        context,
                        SetupRowSelection.unavailableMessage(false, false, false, skippedRows),
                        Toast.LENGTH_LONG,
                    ).show()
                    ProjectivySetupService.cancelProgress()
                }
                !serviceReady -> {
                    Toast.makeText(
                        context,
                        SetupRowSelection.unavailableMessage(true, serviceEnabled, false, skippedRows),
                        Toast.LENGTH_LONG,
                    ).show()
                    ProjectivySetupService.cancelProgress()
                }
                setupRows.isEmpty() -> {
                    ProjectivySetupService.cancelProgress()
                    Toast.makeText(
                        context,
                        if (skippedRows.isEmpty()) "Choose at least one row before arranging your home screen."
                        else "No rows were published. Could not publish: ${skippedRows.joinToString(", ")}.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                !ProjectivySetupService.start(setupRows, skippedRows) -> {
                    ProjectivySetupService.cancelProgress()
                    Toast.makeText(
                        context,
                        SetupRowSelection.unavailableMessage(true, serviceEnabled, false, skippedRows),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }.invokeOnCompletion { _setupProgress.value = null }
    }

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

    /** Null until settings load, so the welcome screen neither flashes past nor gets skipped. */
    val welcomeSeen: StateFlow<Boolean?> = settings.welcomeSeen
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun finishWelcome() = launch { settings.markWelcomeSeen() }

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

    override fun onCleared() {
        pairingServer?.stop()
        pairingServer = null
        super.onCleared()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ChannelsPlusApp
                MainViewModel(app, app.settings, app.credentials, app.serviceLogos, app.publishStatus, app.publisher, app.updater)
            }
        }
    }
}
