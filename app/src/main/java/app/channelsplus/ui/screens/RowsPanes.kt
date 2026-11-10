package app.channelsplus.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowGroup
import app.channelsplus.ui.RowBadge
import app.channelsplus.ui.components.IconBadge
import app.channelsplus.ui.components.NoticeCard
import app.channelsplus.ui.components.PreferenceItem
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.components.groupShape

@Composable
fun RowsPane(rows: List<RowDefinition>?, onOpen: (String) -> Unit) {
    Pane(title = "Your rows", subtitle = "They appear on the home screen in this order, below Continue Watching.") {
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
                    modifier = Modifier.animateItem(),
                )
            }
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
    Pane(title = row.title, subtitle = "Row ${position + 1} of $count · ${row.summary}") {
        item {
            PreferenceItem(
                title = "Back to your rows",
                leading = { IconBadge(Icons.AutoMirrored.Rounded.ArrowBack, colors.secondary) },
                onClick = onBack,
            )
        }
        item { SectionLabel("Position") }
        item {
            PreferenceItem(
                title = "Move up",
                summary = if (position == 0) "Already the first row" else "Swap with the row above",
                shape = groupShape(0, 2),
                enabled = position > 0,
                leading = { IconBadge(Icons.Rounded.KeyboardArrowUp, colors.primary) },
                onClick = { onMove(-1) },
            )
        }
        item {
            PreferenceItem(
                title = "Move down",
                summary = if (position == count - 1) "Already the last row" else "Swap with the row below",
                shape = groupShape(1, 2),
                enabled = position < count - 1,
                leading = { IconBadge(Icons.Rounded.KeyboardArrowDown, colors.primary) },
                onClick = { onMove(1) },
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

private val addOrder = listOf(RowGroup.Tools, RowGroup.MoviesAndTv, RowGroup.Services, RowGroup.Genres, RowGroup.Sports)

@Composable
fun AddRowsPane(selectedIds: Set<String>, onToggle: (String) -> Unit) {
    Pane(title = "Add rows", subtitle = "Turn a row on and it joins the end of Your rows.") {
        for (group in addOrder) {
            val groupRows = Catalog.rows.filter { it.group == group }
            item(key = "label-${group.name}") { SectionLabel(group.title, Modifier.padding(top = 4.dp)) }
            itemsIndexed(groupRows, key = { _, row -> row.id }) { index, row ->
                val on = row.id in selectedIds
                PreferenceItem(
                    title = row.title,
                    summary = row.summary,
                    shape = groupShape(index, groupRows.size),
                    leading = { RowBadge(row) },
                    trailing = { Switch(checked = on, onCheckedChange = null) },
                    onClick = { onToggle(row.id) },
                )
            }
        }
    }
}
