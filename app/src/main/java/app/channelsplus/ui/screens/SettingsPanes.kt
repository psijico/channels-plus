package app.channelsplus.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.channelsplus.data.CardStyle
import app.channelsplus.data.Credential
import app.channelsplus.data.DisplaySettings
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.NoticeCard
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.components.groupShape

private data class KeyInfo(val credential: Credential, val title: String, val purpose: String, val tint: Color)

private val keyInfo = listOf(
    KeyInfo(Credential.Tmdb, "TMDB", "Required. Free at themoviedb.org", Color(0xFF90CEA1)),
    KeyInfo(Credential.MdbList, "MDBList", "Optional. Adds IMDb and Rotten Tomatoes scores", Color(0xFFFFB95A)),
    KeyInfo(Credential.SportsStreams, "Sports Streams premium", "Optional. The free tier works without one", Color(0xFF9CD67F)),
)

@Composable
fun KeysPane(saved: Set<Credential>, onSave: (Credential, String?) -> Unit) {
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
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isBlank()) onDismiss() else onSave(text) }) { Text("Save") }
        },
        dismissButton = {
            if (isSaved) {
                TextButton(onClick = { onSave(null) }) { Text("Remove key") }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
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
            Triple(CardStyle.Landscape, "Landscape", "Wide 16:9 art, fills the home screen background"),
        )
        styles.forEachIndexed { index, (style, title, summary) ->
            item(key = style.name) {
                PreferenceItem(
                    title = title,
                    summary = summary,
                    shape = groupShape(index, styles.size),
                    leading = {
                        IconBadge(if (style == CardStyle.Poster) Icons.Rounded.Image else Icons.Rounded.ViewCarousel, colors.primary)
                    },
                    trailing = { RadioButton(selected = display.cardStyle == style, onClick = null) },
                    onClick = { onCardStyle(style) },
                )
            }
        }
    }
}

@Composable
fun AboutPane() {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    val entries = listOf(
        Triple(Icons.Rounded.Tag, "Version", version),
        Triple(Icons.Rounded.Movie, "Titles and art", "This product uses the TMDB API but is not endorsed or certified by TMDB."),
        Triple(Icons.Rounded.StarRate, "Ratings", "Scores come from MDBList when you add a key."),
        Triple(Icons.Rounded.SportsScore, "Live sports", "Listings come from the Sports Streams addon, which you install in Stremio."),
        Triple(Icons.Rounded.Policy, "Not affiliated", "Channels+ is an independent app. It is not made by or affiliated with Stremio."),
    )
    Pane(title = "About") {
        item { NoticeCard("Channels+ for Stremio", "Adds rows of movies, shows and live sports to your TV's home screen. Pick a card and it opens in Stremio.") }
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
