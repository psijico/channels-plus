package app.channelsplus.publish

import android.content.ContentValues
import android.content.ContentResolver
import android.net.Uri
import android.provider.BaseColumns
import android.util.Log
import androidx.tvprovider.media.tv.TvContractCompat
import java.net.URI

/** Changes only the URI cache key for our rendered poster files after a catalog refresh. */
internal object PosterArtRefresh {
    fun bumpedUri(uri: String, authority: String, token: String): String? {
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
        if (parsed.scheme != "content" || parsed.authority != authority) return null
        val query = parsed.rawQuery.orEmpty().split('&')
            .filterNot { it.startsWith("channelsplus_refresh=") }
            .plus("channelsplus_refresh=$token")
            .joinToString("&")
        val fragment = parsed.rawFragment?.let { "#$it" }.orEmpty()
        return "${uri.substringBefore('?').substringBefore('#')}?$query$fragment"
    }

    fun refresh(resolver: ContentResolver, authority: String, token: String): Int {
        val projection = arrayOf(BaseColumns._ID, POSTER_ART_URI)
        var changed = 0
        runCatching {
            resolver.query(TvContractCompat.PreviewPrograms.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
                val uriColumn = cursor.getColumnIndexOrThrow(POSTER_ART_URI)
                while (cursor.moveToNext()) {
                    val oldUri = cursor.getString(uriColumn) ?: continue
                    val newUri = bumpedUri(oldUri, authority, token) ?: continue
                    val values = ContentValues(1).apply { put(POSTER_ART_URI, newUri) }
                    if (resolver.update(TvContractCompat.buildPreviewProgramUri(cursor.getLong(idColumn)), values, null, null) > 0) {
                        changed++
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Could not refresh cached poster URIs: ${it.javaClass.simpleName}") }
        if (changed > 0) Log.i(TAG, "Refreshed cached poster URIs: $changed")
        return changed
    }

    private const val POSTER_ART_URI = "poster_art_uri"
    private const val TAG = "ChannelsPlusPublish"
}
