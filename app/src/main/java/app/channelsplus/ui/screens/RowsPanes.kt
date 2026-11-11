package app.channelsplus.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.publish.PublishStatus
import app.channelsplus.ui.RowBadge
import java.text.DateFormat
import java.util.Date
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.NoticeCard
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.components.groupShape

/**
 * The viewer's rows. Coming back from a row's page, [returnFocusId] names that row, so focus lands on
 * it (or on Update now, if the row was removed) instead of falling back to the section list.
 */
@Composable
fun RowsPane(
    rows: List<RowDefinition>?,
    status: PublishStatus,
    onUpdateNow: () -> Unit,
    onOpen: (String) -> Unit,
    returnFocusId: String? = null,
    onFocusReturned: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val returnFocus = remember { FocusRequester() }
    val returnIndex = rows?.indexOfFirst { it.id == returnFocusId } ?: -1
    LaunchedEffect(returnFocusId, rows != null) {
        if (returnFocusId == null || rows == null) return@LaunchedEffect
        // The pane's title, subtitle, Update now and a spacer come before the first row.
        if (returnIndex >= 0) listState.scrollToItem(returnIndex + 4)
        withFrameNanos { }
        runCatching { returnFocus.requestFocus() }
        onFocusReturned()
    }
    Pane(title = "Your rows", subtitle = "They appear on the home screen in this order, below Continue Watching.", state = listState) {
        item {
            val (_, summary) = statusText(status)
            PreferenceItem(
                title = "Update now",
                summary = summary,
                shape = groupShape(0, 1),
                leading = { IconBadge(Icons.Rounded.Refresh, colors.tertiary) },
                onClick = onUpdateNow,
                modifier = if (returnFocusId != null && returnIndex < 0) Modifier.focusRequester(returnFocus) else Modifier,
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
        when {
            rows == null -> Unit
            rows.isEmpty() -> item { NoticeCard("No rows yet", "Open Add rows to choose movies, shows and services.") }
            else -> itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                PreferenceItem(
                    title = row.title,
                    summary = "Row ${index + 1} · ${row.summary}",
                    shape = groupShape(index, rows.size),
                    leading = { RowBadge(row) },
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) },
                    onClick = { onOpen(row.id) },
                    modifier = Modifier.animateItem().then(if (index == returnIndex) Modifier.focusRequester(returnFocus) else Modifier),
                )
            }
        }
    }
}

private fun statusText(status: PublishStatus): Pair<String, String> {
    return when (status.state) {
        PublishStatus.State.NotYet -> "Not on the home screen yet" to "Publish the selected rows and arrange them in Projectivy."
        PublishStatus.State.NeedsKey -> "Add your TMDB key" to "Rows go on the home screen once a TMDB key is saved under API keys."
        PublishStatus.State.Publishing -> "Updating the home screen…" to "Publishing and arranging your selected rows."
        PublishStatus.State.Failed -> "Could not update the home screen" to "It tries again when the TV is online. Select to try now."
        PublishStatus.State.Done -> {
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(status.finishedAt))
            val failed = if (status.failedRows > 0) " ${status.failedRows} could not load." else ""
            "On your home screen" to "Updated at $time.$failed"
        }
    }
}

@Composable
fun RowDetailPane(
    row: RowDefinition,
    position: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    // Opening a row's page would otherwise leave focus on the section list.
    LaunchedEffect(row.id) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Pane(title = row.title, subtitle = "Row ${position + 1} of $count · ${row.summary}") {
        item {
            PreferenceItem(
                title = "Back to your rows",
                leading = { IconBadge(Icons.AutoMirrored.Rounded.ArrowBack, colors.secondary) },
                onClick = onBack,
                modifier = Modifier.focusRequester(first),
            )
        }
        item { SectionLabel("Position") }
        // Both stay enabled at the ends, with nothing to do: an item that turns off while focused
        // drops focus back to the section list.
        item {
            PreferenceItem(
                title = "Move up",
                summary = if (position == 0) "Already the first row" else "Swap with the row above",
                shape = groupShape(0, 2),
                leading = { IconBadge(Icons.Rounded.KeyboardArrowUp, colors.primary) },
                onClick = { if (position > 0) onMove(-1) },
            )
        }
        item {
            PreferenceItem(
                title = "Move down",
                summary = if (position == count - 1) "Already the last row" else "Swap with the row below",
                shape = groupShape(1, 2),
                leading = { IconBadge(Icons.Rounded.KeyboardArrowDown, colors.primary) },
                onClick = { if (position < count - 1) onMove(1) },
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
        item {
            PreferenceItem(
                title = "Remove from home screen",
                summary = "You can add it again from Add rows",
                leading = { IconBadge(Icons.Rounded.Delete, colors.error) },
                onClick = onRemove,
            )
        }
    }
}
