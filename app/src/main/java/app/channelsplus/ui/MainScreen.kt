package app.channelsplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.channelsplus.R
import app.channelsplus.ui.components.GroupGap
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SafeHorizontal
import app.channelsplus.ui.components.SafeVertical
import app.channelsplus.ui.components.fadingEdges
import app.channelsplus.ui.components.groupShape
import app.channelsplus.ui.screens.AboutPane
import app.channelsplus.ui.screens.AddRowsPane
import app.channelsplus.ui.screens.CardsPane
import app.channelsplus.ui.screens.KeysPane
import app.channelsplus.ui.screens.HomeSetupPane
import app.channelsplus.ui.screens.RowDetailPane
import app.channelsplus.ui.screens.RowsPane
import app.channelsplus.ui.screens.WelcomeScreen
import app.channelsplus.data.Credential
import app.channelsplus.pairing.PhonePairingDialog
import app.channelsplus.pairing.PhonePairingErrorDialog
import app.channelsplus.setup.SetupRowSelection

enum class Section(val title: String, val summary: String, val icon: ImageVector, val tint: Color) {
    Rows("Your rows", "Order and options for each row", Icons.Rounded.ViewAgenda, Color(0xFFD0BCFF)),
    Add("Add rows", "Movies, shows, services and genres", Icons.Rounded.AddCircle, Color(0xFFC4E7A3)),
    Setup("Home screen setup", "Arrange rows in Projectivy", Icons.Rounded.AccessibilityNew, Color(0xFFB8C7D9)),
    Keys("API keys", "TMDB and MDBList", Icons.Rounded.Key, Color(0xFFFFB95A)),
    Cards("Cards", "Ratings and card shape", Icons.Rounded.Palette, Color(0xFFA8C7FA)),
    About("About", "Version, updates and credits", Icons.Rounded.Info, Color(0xFFCAC4D0)),
}

/** Two panes, like Settings on a large screen: sections on the left, the chosen one on the right. */
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val display by viewModel.display.collectAsStateWithLifecycle()
    val savedKeys by viewModel.savedKeys.collectAsStateWithLifecycle()
    val logos by viewModel.logos.collectAsStateWithLifecycle()
    val publishStatus by viewModel.publishStatus.collectAsStateWithLifecycle()
    val setupProgress by viewModel.setupProgress.collectAsStateWithLifecycle()
    val projectivyEnabled by viewModel.projectivyEnabled.collectAsStateWithLifecycle()
    val projectivyInstalled by viewModel.projectivyInstalled.collectAsStateWithLifecycle()
    val phonePairing by viewModel.phonePairing.collectAsStateWithLifecycle()
    val phonePairingError by viewModel.phonePairingError.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val welcomeSeen by viewModel.welcomeSeen.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var section by rememberSaveable { mutableStateOf(Section.Rows) }
    var openRowId by rememberSaveable { mutableStateOf<String?>(null) }
    // The row whose page was just closed, so the list puts focus back on it. Empty after a removal,
    // which sends focus to Update now: the row may still be in the list for a moment.
    var returnFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    val closeRow = { removed: Boolean ->
        returnFocusId = if (removed) "" else openRowId
        openRowId = null
    }

    LaunchedEffect(projectivyInstalled) {
        if (!projectivyInstalled && section == Section.Setup) section = Section.Rows
    }

    BackHandler(enabled = openRowId != null) { closeRow(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshProjectivyState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (welcomeSeen != true) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            if (welcomeSeen == false) {
                WelcomeScreen(
                    projectivyInstalled = projectivyInstalled,
                    serviceEnabled = projectivyEnabled,
                    onOpenAccessibility = viewModel::openProjectivySettings,
                    onDone = {
                        // Without a TMDB key nothing can be published, so that is the next stop.
                        section = if (Credential.Tmdb in savedKeys) Section.Rows else Section.Keys
                        viewModel.finishWelcome()
                    },
                )
            }
        }
        return
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(horizontal = SafeHorizontal)) {
            NavigationPane(
                current = section,
                projectivyInstalled = projectivyInstalled,
                onSelect = {
                    if (it != section) openRowId = null
                    section = it
                },
                // 360dp of menu plus 8dp on each side for the focused item to grow into.
                modifier = Modifier.width(376.dp).fillMaxHeight(),
            )
            Spacer(Modifier.width(20.dp))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                val currentRows = rows
                CompositionLocalProvider(LocalServiceLogos provides logos) {
                    when (section) {
                        Section.Rows -> {
                            val open = openRowId?.let { id -> currentRows?.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }
                            if (open != null && currentRows != null) {
                                RowDetailPane(
                                    row = currentRows[open],
                                    position = open,
                                    count = currentRows.size,
                                    onMove = { by -> viewModel.moveRow(currentRows[open].id, by) },
                                    onRemove = {
                                        viewModel.removeRow(currentRows[open].id)
                                        closeRow(true)
                                    },
                                    onBack = { closeRow(false) },
                                )
                            } else {
                                RowsPane(
                                    rows = currentRows,
                                    status = publishStatus,
                                    onUpdateNow = viewModel::setupHomeScreen,
                                    onOpen = { openRowId = it },
                                    returnFocusId = returnFocusId,
                                    onFocusReturned = { returnFocusId = null },
                                )
                            }
                        }
                        Section.Add -> AddRowsPane(
                            pickedIds = currentRows.orEmpty().map { it.id },
                            progress = setupProgress,
                            onToggle = viewModel::toggleRow,
                            onAddToHomeScreen = viewModel::setupHomeScreen,
                        )
                        Section.Setup -> if (projectivyInstalled) {
                            HomeSetupPane(projectivyEnabled, currentRows.orEmpty().map { it.title }, viewModel::openProjectivySettings)
                        } else {
                            RowsPane(rows = currentRows, status = publishStatus, onUpdateNow = viewModel::setupHomeScreen, onOpen = { openRowId = it })
                        }
                        Section.Keys -> KeysPane(
                            saved = savedKeys,
                            onSave = viewModel::saveKey,
                            onSetupFromPhone = viewModel::startPhonePairing,
                        )
                        Section.Cards -> CardsPane(
                            display = display,
                            onShowRatings = viewModel::setShowRatings,
                            onCardStyle = viewModel::setCardStyle,
                        )
                        Section.About -> AboutPane(update = update, onUpdate = viewModel::onUpdateAction)
                    }
                }
            }
        }
    }
    phonePairing?.let { PhonePairingDialog(it, viewModel::stopPhonePairing) }
    if (phonePairing == null && phonePairingError != null) {
        PhonePairingErrorDialog(phonePairingError.orEmpty(), viewModel::stopPhonePairing)
    }
}

@Composable
private fun NavigationPane(
    current: Section,
    projectivyInstalled: Boolean,
    onSelect: (Section) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = SetupRowSelection.visibleSections(Section.entries, Section.Setup, projectivyInstalled)
    // The name stays put; only the sections scroll when a large system text size makes them taller than the screen.
    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, top = SafeVertical + 16.dp, bottom = 20.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_user_foreground),
                contentDescription = null,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Channels+", style = MaterialTheme.typography.headlineMedium)
                Text("for Stremio", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        NavigationList(sections, current, onSelect, Modifier.weight(1f))
    }
}

@Composable
private fun NavigationList(
    sections: List<Section>,
    current: Section,
    onSelect: (Section) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState()
    LazyColumn(
        state = state,
        // Coming back with Left lands on the open section, not whichever item happens to be nearest.
        modifier = modifier.fadingEdges(state).focusRestorer(),
        // The fade draws into an offscreen layer, which clips; the side padding keeps the focused item's growth inside it.
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = SafeVertical + 8.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        itemsIndexed(sections) { index, entry ->
            PreferenceItem(
                title = entry.title,
                summary = entry.summary,
                shape = groupShape(index, sections.size),
                selected = entry == current,
                leading = { IconBadge(entry.icon, entry.tint) },
                onFocused = { onSelect(entry) },
                onClick = { onSelect(entry) },
            )
        }
    }
}
