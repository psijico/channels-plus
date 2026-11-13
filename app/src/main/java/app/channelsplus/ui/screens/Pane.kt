package app.channelsplus.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.channelsplus.ui.components.GroupGap
import app.channelsplus.ui.components.SafeVertical

/** A detail pane: a large title like a collapsed app bar, then a scrolling list. */
@Composable
fun Pane(title: String, subtitle: String? = null, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = SafeVertical + 16.dp, bottom = SafeVertical + 48.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        item {
            Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 8.dp, bottom = if (subtitle == null) 20.dp else 6.dp))
        }
        if (subtitle != null) {
            item {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, bottom = 20.dp),
                )
            }
        }
        content()
    }
}
