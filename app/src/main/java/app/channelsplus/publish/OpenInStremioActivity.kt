package app.channelsplus.publish

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.channelsplus.ChannelsPlusApp
import app.channelsplus.catalog.MediaType
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.tmdb.TmdbTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opened by a card on the home screen. Looks up the title's IMDb ID, which Stremio's links use,
 * and opens the title in Stremio. Falls back to Stremio's search if the lookup fails.
 */
class OpenInStremioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_TITLE)
        val tmdbId = intent.getLongExtra(EXTRA_TMDB_ID, -1L)
        val media = intent.getStringExtra(EXTRA_MEDIA)?.let { value -> MediaType.entries.firstOrNull { it.tmdbPath == value } }
        if (title.isNullOrBlank()) {
            finish()
            return
        }

        lifecycleScope.launch {
            val detail = media?.takeIf { tmdbId >= 0 }?.let { m -> lookUpImdbId(m, tmdbId)?.let { StremioLinks.detail(m, it) } }
            open(detail ?: StremioLinks.search(title))
        }
    }

    private suspend fun lookUpImdbId(media: MediaType, tmdbId: Long): String? = withContext(Dispatchers.IO) {
        val tmdb = (application as ChannelsPlusApp).tmdb
        withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
            runCatching { TmdbCatalog.parseImdbId(tmdb.get("/${media.tmdbPath}/$tmdbId/external_ids")) }.getOrNull()
        }
    }

    private fun open(uri: Uri) {
        // A clean task, so a running Stremio does not ignore a link to a show already in progress.
        val view = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try {
            startActivity(view)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Stremio is not installed", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TMDB_ID = "tmdb_id"
        private const val EXTRA_MEDIA = "media"
        private const val LOOKUP_TIMEOUT_MS = 4_000L

        fun intentFor(context: Context, title: TmdbTitle): Intent =
            Intent(context, OpenInStremioActivity::class.java)
                .putExtra(EXTRA_TITLE, title.title)
                .putExtra(EXTRA_TMDB_ID, title.id)
                .putExtra(EXTRA_MEDIA, title.media.tmdbPath)
    }
}

object StremioLinks {
    /** A movie opens at its stream list; a show opens at the episode Stremio has the viewer on. */
    fun detail(media: MediaType, imdbId: String): Uri = Uri.parse(
        if (media == MediaType.Tv) "stremio:///detail/series/$imdbId" else "stremio:///detail/movie/$imdbId/$imdbId"
    )

    fun search(query: String): Uri = Uri.parse("stremio:///search").buildUpon().appendQueryParameter("search", query).build()
}
