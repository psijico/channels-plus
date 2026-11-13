package app.channelsplus.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.channelsplus.Features
import app.channelsplus.R
import app.channelsplus.ui.components.GroupGap
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SafeHorizontal
import app.channelsplus.ui.components.SafeVertical
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.components.groupShape

private data class Step(val icon: ImageVector, val tint: Color, val title: String, val body: String)

private val steps = listOf(
    Step(
        Icons.Rounded.ViewAgenda, Color(0xFFD0BCFF), "Pick your rows",
        if (Features.sports) "Trending, streaming services, genres and live sports." else "Trending, streaming services and genres.",
    ),
    Step(Icons.Rounded.Key, Color(0xFFFFB95A), "Add a free TMDB key", "Titles and art come from TMDB. Type it in or scan a code with your phone."),
    Step(Icons.Rounded.AddCircle, Color(0xFFC4E7A3), "Add them to your home screen", "Rows then refresh by themselves."),
)

/** Shown once, on first launch: what Channels+ does, and the one Android setting Projectivy needs. */
@Composable
fun WelcomeScreen(
    projectivyInstalled: Boolean,
    serviceEnabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val firstAction = remember { FocusRequester() }
    val setupFirst = projectivyInstalled && !serviceEnabled
    LaunchedEffect(Unit) { runCatching { firstAction.requestFocus() } }

    Row(Modifier.fillMaxSize().padding(horizontal = SafeHorizontal)) {
        // Centered while it fits; with a large system text size it scrolls instead of being cut off.
        BoxWithConstraints(Modifier.width(380.dp).fillMaxHeight()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(vertical = SafeVertical),
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_user_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(80.dp).clip(RoundedCornerShape(24.dp)),
                )
                Spacer(Modifier.height(20.dp))
                Text("Welcome to Channels+", style = MaterialTheme.typography.headlineLarge)
                Text("for Stremio", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Channels+ adds rows of ${Features.rowKinds} to your TV's home screen. Pick a card and it opens in Stremio.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(28.dp))
                // Here rather than under the steps, so the whole screen fits without scrolling at the default text size.
                PreferenceItem(
                    title = "Get started",
                    summary = if (setupFirst) "You can turn on Home screen setup later in Channels+." else null,
                    selected = true,
                    leading = { IconBadge(Icons.Rounded.PlayArrow, colors.primary) },
                    onClick = onDone,
                    modifier = if (setupFirst) Modifier else Modifier.focusRequester(firstAction),
                )
            }
        }
        Spacer(Modifier.width(36.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(vertical = SafeVertical + 8.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(GroupGap, Alignment.CenterVertically),
        ) {
            steps.forEachIndexed { index, step ->
                item(key = step.title) { StepRow(step, index, steps.size) }
            }
            if (projectivyInstalled) {
                item { SectionLabel("Projectivy Launcher") }
                item(key = "setup") {
                    PreferenceItem(
                        title = if (serviceEnabled) "Home screen setup is on" else "Turn on Home screen setup",
                        summary = if (serviceEnabled) {
                            "Channels+ can show its new rows in Projectivy and put them in your order."
                        } else {
                            "Projectivy hides new rows. In accessibility settings, choose Channels+ Home screen setup and turn it on."
                        },
                        leading = { IconBadge(Icons.Rounded.AccessibilityNew, Color(0xFFB8C7D9)) },
                        trailing = if (serviceEnabled) {
                            { Icon(Icons.Rounded.CheckCircle, contentDescription = "On", tint = colors.primary) }
                        } else null,
                        onClick = onOpenAccessibility,
                        modifier = if (setupFirst) Modifier.focusRequester(firstAction) else Modifier,
                    )
                }
            }
        }
    }
}

/** A step in the same rounded group as the settings lists, but not focusable: there is nothing to select. */
@Composable
private fun StepRow(step: Step, index: Int, count: Int) {
    Surface(shape = groupShape(index, count), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            IconBadge(step.icon, step.tint)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("${index + 1}. ${step.title}", style = MaterialTheme.typography.titleMedium)
                Text(step.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
