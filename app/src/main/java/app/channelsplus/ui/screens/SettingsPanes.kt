package app.channelsplus.ui.screens

import android.os.Build
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.channelsplus.Features
import app.channelsplus.data.CardStyle
import app.channelsplus.data.Credential
import app.channelsplus.data.DisplaySettings
import app.channelsplus.setup.SetupRowSelection
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.NoticeCard
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.components.groupShape
import app.channelsplus.update.UpdateManifest
import app.channelsplus.update.UpdateState
import java.text.DateFormat
import java.util.Date

private data class KeyInfo(val credential: Credential, val title: String, val purpose: String, val tint: Color)

private val keyInfo = listOf(
    KeyInfo(Credential.Tmdb, "TMDB", "Required. Free at themoviedb.org", Color(0xFF90CEA1)),
    KeyInfo(Credential.MdbList, "MDBList", "Optional. Adds IMDb and Rotten Tomatoes scores", Color(0xFFFFB95A)),
    KeyInfo(Credential.SportsStreams, "Sports Streams premium", "Optional. The free tier works without one", Color(0xFF9CD67F)),
).filter { it.credential != Credential.SportsStreams || Features.sports }

@Composable
fun KeysPane(saved: Set<Credential>, onSave: (Credential, String?) -> Unit, onSetupFromPhone: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<Credential?>(null) }

    Pane(title = "API keys", subtitle = "Your own keys, encrypted on this device. They are never shown again after saving.") {
        keyInfo.forEachIndexed { index, info ->
            item(key = info.credential.name) {
                val isSaved = info.credential in saved
                PreferenceItem(
                    title = info.title,
                    summary = if (isSaved) "Saved · ${info.purpose}" else "Not set · ${info.purpose}",
                    shape = groupShape(index, keyInfo.size),
                    leading = { IconBadge(Icons.Rounded.Key, info.tint) },
                    onClick = { editing = info.credential },
                )
            }
        }
        item(key = "phone-pairing") {
            PreferenceItem(
                title = "Set up from phone",
                summary = "Scan a QR code to add keys over your local Wi-Fi.",
                leading = { IconBadge(Icons.Rounded.QrCode2, MaterialTheme.colorScheme.tertiary) },
                onClick = onSetupFromPhone,
            )
        }
    }

    val current = keyInfo.firstOrNull { it.credential == editing }
    if (current != null) {
        KeyDialog(
            info = current,
            isSaved = current.credential in saved,
            onDismiss = { editing = null },
            onSave = { value ->
                onSave(current.credential, value)
                editing = null
            },
        )
    }
}

@Composable
private fun KeyDialog(info: KeyInfo, isSaved: Boolean, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember { mutableStateOf("") }
    val saveFocus = remember { FocusRequester() }
    val save = { if (text.isBlank()) onDismiss() else onSave(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { IconBadge(Icons.Rounded.Key, info.tint) },
        title = { Text(info.title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(if (isSaved) "New key (leave blank to keep)" else "Key") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier
                    .fillMaxWidth()
                    // A text field keeps the D-pad for its cursor, and a dialog's buttons are not "below" it
                    // to a focus search, so Down goes straight to Save. While the on-screen keyboard is up it
                    // takes the D-pad itself; its own Done key saves too.
                    .onPreviewKeyEvent { event ->
                        val down = event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown
                        if (down) runCatching { saveFocus.requestFocus() }
                        down
                    },
            )
        },
        confirmButton = {
            FocusableButton("Save", save, Modifier.focusRequester(saveFocus))
        },
        dismissButton = {
            if (isSaved) {
                FocusableTextButton("Remove key") { onSave(null) }
            } else {
                FocusableTextButton("Cancel", onDismiss)
            }
        },
    )
}

/** A filled button that inverts its colors when focused, like the settings rows, so the remote's position is visible. */
@Composable
private fun FocusableButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) colors.inverseSurface else colors.primary,
            contentColor = if (focused) colors.inverseOnSurface else colors.onPrimary,
        ),
        modifier = modifier,
    ) { Text(label) }
}

/** A text button that shows a filled state when focused, so the remote's position is visible. */
@Composable
private fun FocusableTextButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    TextButton(
        onClick = onClick,
        interactionSource = interaction,
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (focused) colors.inverseSurface else Color.Transparent,
            contentColor = if (focused) colors.inverseOnSurface else colors.primary,
        ),
    ) { Text(label) }
}

@Composable
fun CardsPane(display: DisplaySettings, onShowRatings: (Boolean) -> Unit, onCardStyle: (CardStyle) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Pane(title = "Cards", subtitle = "How titles look on the home screen.") {
        item {
            PreferenceItem(
                title = "Show ratings on cards",
                summary = "IMDb and Rotten Tomatoes scores drawn on each poster. Needs an MDBList key",
                leading = { IconBadge(Icons.Rounded.StarRate, Color(0xFFFFB95A)) },
                trailing = { Switch(checked = display.showRatings, onCheckedChange = null) },
                onClick = { onShowRatings(!display.showRatings) },
            )
        }
        item { SectionLabel("Card shape") }
        val styles = listOf(
            Triple(CardStyle.Poster, "Poster", "Tall 2:3 art, like a movie poster"),
            Triple(CardStyle.Landscape, "Landscape", "Wide 16:9 art with the scores on it"),
            Triple(
                CardStyle.GoogleTv,
                "Google TV (recommended)",
                "Wide art with the title's logo and a score banner. For full-screen art in Projectivy, set Wallpaper to Focused program",
            ),
        )
        styles.forEachIndexed { index, (style, title, summary) ->
            item(key = style.name) {
                PreferenceItem(
                    title = title,
                    summary = summary,
                    shape = groupShape(index, styles.size),
                    leading = {
                        val icon = when (style) {
                            CardStyle.Poster -> Icons.Rounded.Image
                            CardStyle.Landscape -> Icons.Rounded.ViewCarousel
                            CardStyle.GoogleTv -> Icons.Rounded.Wallpaper
                        }
                        IconBadge(icon, colors.primary)
                    },
                    trailing = { RadioButton(selected = display.cardStyle == style, onClick = null) },
                    onClick = { onCardStyle(style) },
                )
            }
        }
    }
}

@Composable
fun HomeSetupPane(enabled: Boolean, rowTitles: List<String>, onOpenSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Pane(title = "Home screen setup", subtitle = "Let Channels+ arrange its rows in Projectivy.") {
        item {
            PreferenceItem(
                title = if (enabled) "Service is on" else "Service is off",
                summary = if (enabled) {
                    "It runs only when you choose Add to home screen or Update now."
                } else {
                    "Turn it on to let Channels+ change row visibility and order in Projectivy."
                },
                shape = groupShape(0, 1),
                leading = { IconBadge(Icons.Rounded.Settings, colors.primary) },
                onClick = onOpenSettings,
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
        item {
            PreferenceItem(
                title = "Open accessibility settings",
                summary = "Choose Channels+ Home screen setup, then turn it on.",
                leading = { IconBadge(Icons.Rounded.AccessibilityNew, colors.tertiary) },
                onClick = onOpenSettings,
            )
        }
        // The same steps the service takes, for doing them by hand. The cards are focusable so the
        // remote can scroll down to them.
        if (!enabled) {
            item { Spacer(Modifier.height(20.dp)) }
            item {
                NoticeCard(
                    "Or turn the rows on yourself",
                    SetupRowSelection.manualSteps.withIndex().joinToString("\n") { (i, step) -> "${i + 1}. $step" },
                    modifier = Modifier.focusable(),
                )
            }
            item { Spacer(Modifier.height(12.dp)) }
            item {
                NoticeCard(
                    "Your rows, in home screen order",
                    SetupRowSelection.manualRows(rowTitles).withIndex().joinToString("\n") { (i, row) -> "${i + 1}. $row" },
                    modifier = Modifier.focusable(),
                )
            }
        }
        // Android 13 and later block this setting for apps installed from a downloaded file, and
        // Google TV has no screen to allow it, so the switch just turns itself back off.
        if (!enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item { Spacer(Modifier.height(12.dp)) }
            item {
                val packageName = LocalContext.current.packageName
                NoticeCard(
                    "If the switch turns itself back off",
                    "Android blocks it for apps installed from a downloaded file. Turn the rows on yourself as above, " +
                        "or, from a computer with adb, run adb shell appops set $packageName ACCESS_RESTRICTED_SETTINGS allow " +
                        "and turn it on again.",
                    modifier = Modifier.focusable(),
                )
            }
        }
    }
}

@Composable
fun AboutPane(update: UpdateState, onUpdate: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    val (updateTitle, updateSummary) = updateText(update)
    val entries = listOfNotNull(
        Triple(Icons.Rounded.Tag, "Version", version),
        Triple(Icons.Rounded.Code, "Developer", "Developed by psijico, 2026"),
        Triple(Icons.Rounded.Movie, "Titles and art", "This product uses the TMDB API but is not endorsed or certified by TMDB."),
        Triple(Icons.Rounded.StarRate, "Ratings", "Scores come from MDBList when you add a key."),
        if (Features.sports) Triple(Icons.Rounded.SportsScore, "Live sports", "Listings come from the Sports Streams addon, which you install in Stremio.") else null,
        Triple(Icons.Rounded.Policy, "Not affiliated", "Channels+ is an independent app. It is not made by or affiliated with Stremio."),
    )
    Pane(title = "About") {
        item { NoticeCard("Channels+ for Stremio", "Adds rows of ${Features.rowKinds} to your TV's home screen. Pick a card and it opens in Stremio.") }
        item { Spacer(Modifier.height(20.dp)) }
        item(key = "updates") {
            PreferenceItem(
                title = updateTitle,
                summary = updateSummary,
                leading = { IconBadge(Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.tertiary) },
                onClick = onUpdate,
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
        entries.forEachIndexed { index, (icon, title, body) ->
            item(key = title) {
                PreferenceItem(
                    title = title,
                    summary = body,
                    shape = groupShape(index, entries.size),
                    leading = { IconBadge(icon, MaterialTheme.colorScheme.secondary) },
                    onClick = {},
                )
            }
        }
    }
}

private fun updateText(state: UpdateState): Pair<String, String> {
    fun notes(manifest: UpdateManifest) = manifest.changelog.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
    return when (state) {
        UpdateState.Idle -> "Check for updates" to "Updates come from the Channels+ update server."
        UpdateState.Checking -> "Checking for updates…" to "This takes a few seconds."
        is UpdateState.UpToDate -> {
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(state.checkedAt))
            "Channels+ is up to date" to "Checked at $time. Select to check again."
        }
        is UpdateState.Available -> "Version ${state.manifest.versionName} is available" to "Select to download and install it.${notes(state.manifest)}"
        is UpdateState.Downloading -> "Downloading version ${state.manifest.versionName}" to "${state.percent}%"
        is UpdateState.Ready -> "Version ${state.manifest.versionName} is ready" to "Select to install. Channels+ closes while it updates.${notes(state.manifest)}"
        is UpdateState.Installing -> "Installing version ${state.manifest.versionName}…" to "Android may ask you to confirm."
        is UpdateState.NeedsPermission -> "Allow Channels+ to install updates" to "Turn on Install unknown apps for Channels+, then select this again."
        is UpdateState.Failed -> "Update didn't finish" to "${state.message} Select to try again."
    }
}
