package app.channelsplus.search

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.channelsplus.ChannelsPlusApp
import app.channelsplus.catalog.MediaType
import app.channelsplus.publish.OpenInStremioActivity
import app.channelsplus.tmdb.TmdbSearch
import app.channelsplus.tmdb.TmdbTitle
import app.channelsplus.ui.theme.ChannelsPlusTheme
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class SearchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ChannelsPlusTheme { SearchScreen() } }
    }
}

@Composable
private fun SearchScreen() {
    val context = LocalContext.current
    val tmdb = (context.applicationContext as ChannelsPlusApp).tmdb
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<TmdbTitle>()) }
    var message by rememberSaveable { mutableStateOf("Type at least two characters to search movies and shows.") }
    var generation by remember { mutableStateOf(0) }

    LaunchedEffect(query) {
        val current = ++generation
        delay(450)
        val term = query.trim()
        if (term.length < 2) {
            results = emptyList()
            message = "Type at least two characters to search movies and shows."
            return@LaunchedEffect
        }
        message = "Searching…"
        val found = withContext(Dispatchers.IO) {
            runCatching {
                TmdbSearch.parse(tmdb.get("/search/multi", mapOf("query" to term, "include_adult" to "false", "language" to "en-US", "page" to "1")))
            }
        }
        if (current != generation) return@LaunchedEffect
        results = found.getOrNull().orEmpty()
        message = when {
            found.isFailure -> "Search is unavailable. Check your TMDB key and connection."
            results.isEmpty() -> "No movies or shows found."
            else -> "${results.size} results · Select a title to open it in Stremio."
        }
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Search movies and shows", style = MaterialTheme.typography.headlineLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(120) },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(0.7f),
            )
            Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (results.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(results, key = { "${it.media}:${it.id}" }) { result ->
                        SearchResultCard(result) {
                            context.startActivity(OpenInStremioActivity.intentFor(context, result))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(result: TmdbTitle, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column {
            SearchPoster(result.posterPath, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
            Column(Modifier.padding(12.dp)) {
                Text(result.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(if (result.media == MediaType.Movie) "Movie" else "Show", result.year).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SearchPoster(path: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(null, path) {
        value = path?.let { poster -> withContext(Dispatchers.IO) { fetchPoster(poster) } }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap!!.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun fetchPoster(path: String): Bitmap? = runCatching {
    val connection = (URL("https://image.tmdb.org/t/p/w342$path").openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
    }
    try {
        if (connection.responseCode !in 200..299) return null
        val bytes = connection.inputStream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_POSTER_BYTES) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } finally {
        connection.disconnect()
    }
}.onFailure { Log.w(TAG, "Search poster failed: ${it.javaClass.simpleName}") }.getOrNull()

private const val MAX_POSTER_BYTES = 4 * 1024 * 1024
private const val TAG = "ChannelsPlusSearch"
