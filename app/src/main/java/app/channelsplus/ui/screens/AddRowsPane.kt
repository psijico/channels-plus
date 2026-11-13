package app.channelsplus.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.catalog.RowGroup
import app.channelsplus.setup.SetupRowSelection
import app.channelsplus.ui.RowArt
import app.channelsplus.ui.components.SafeVertical
import app.channelsplus.ui.components.SectionLabel
import app.channelsplus.ui.tileColor

private val addOrder = listOf(RowGroup.MoviesAndTv, RowGroup.Sports, RowGroup.Services, RowGroup.Genres)

// The 1.x "picked" green, used for the outline and the order number.
private val PickedGreen = Color(0xFF2EBD6B)
private val TileShape = RoundedCornerShape(20.dp)

/**
 * Large tiles, as in 1.x. OK picks or drops a row; picked tiles show their place in the order,
 * which is also their order on the home screen.
 */
@Composable
internal fun AddRowsPane(
    pickedIds: List<String>,
    progress: SetupRowSelection.Progress?,
    onToggle: (String) -> Unit,
    onAddToHomeScreen: () -> Unit,
) {
    val order = remember(pickedIds) { pickedIds.withIndex().associate { (index, id) -> id to index + 1 } }
    val tileHeight = rememberTileHeight()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = SafeVertical + 16.dp, bottom = SafeVertical + 48.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Text("Add rows", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Pick rows in the order you want them. The number on a tile is its place on the home screen.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        for (group in addOrder) {
            val groupRows = Catalog.rows.filter { it.group == group }
            if (groupRows.isEmpty()) continue
            item(key = "label-${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                SectionLabel(if (group == RowGroup.Tools) "Search" else group.title)
            }
            items(groupRows, key = { it.id }) { row ->
                RowTile(row = row, order = order[row.id], tileHeight = tileHeight, onClick = { onToggle(row.id) })
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Button(
                onClick = onAddToHomeScreen,
                enabled = pickedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Text(SetupRowSelection.addButtonLabel(progress))
            }
        }
    }
}

/**
 * Room for the art and two lines of title at the viewer's system text size, so every tile keeps the
 * same height. Measured rather than computed: Android scales large text sizes non-linearly.
 */
@Composable
private fun rememberTileHeight(): Dp {
    val style = MaterialTheme.typography.titleSmall
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(style, density) {
        val twoLines = with(density) { measurer.measure("1\n2", style).size.height.toDp() }
        maxOf(136.dp, 12.dp + 52.dp + 10.dp + twoLines + 12.dp)
    }
}

@Composable
private fun RowTile(row: RowDefinition, order: Int?, tileHeight: Dp, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "scale")
    val border = when {
        focused -> BorderStroke(3.dp, Color.White)
        order != null -> BorderStroke(3.dp, PickedGreen)
        else -> null
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(tileHeight)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .zIndex(if (focused) 1f else 0f),
    ) {
        Surface(
            shape = TileShape,
            color = row.group.tileColor(),
            contentColor = Color.White,
            border = border,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            ) {
                RowArt(row, logoSize = 52.dp, iconSize = 40.dp, logoShape = RoundedCornerShape(14.dp), modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (order != null) {
            Surface(
                shape = CircleShape,
                color = PickedGreen,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(order.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
