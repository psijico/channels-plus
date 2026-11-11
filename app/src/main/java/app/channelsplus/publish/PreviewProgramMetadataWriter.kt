package app.channelsplus.publish

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.ContentValues
import android.media.tv.TvContentRating
import android.media.tv.TvContract
import android.provider.BaseColumns
import android.util.Log
import androidx.tvprovider.media.tv.TvContractCompat
import app.channelsplus.tmdb.TmdbContentRating
import java.util.Locale

internal data class CardProgramMetadata(
    val genres: List<String>,
    val runtimeMillis: Long?,
    val contentRating: TmdbContentRating?,
    val reviewPercent: Double?,
)

/** Adds card fields after HomeChannels publishes, without changing its channel/logo behavior. */
internal object PreviewProgramMetadataWriter {
    fun internalId(rowId: String, titleId: Long): String = "$rowId:$titleId"

    fun update(resolver: ContentResolver, metadata: Map<String, CardProgramMetadata>): Int {
        if (metadata.isEmpty()) return 0
        val projection = arrayOf(BaseColumns._ID, TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID)
        var updated = 0
        runCatching {
            resolver.query(TvContractCompat.PreviewPrograms.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
                val providerIdColumn = cursor.getColumnIndexOrThrow(TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID)
                while (cursor.moveToNext()) {
                    val providerId = cursor.getString(providerIdColumn) ?: continue
                    val details = metadata[providerId] ?: continue
                    val values = values(details)
                    if (resolver.update(TvContractCompat.buildPreviewProgramUri(cursor.getLong(idColumn)), values, null, null) > 0) updated++
                }
            }
        }.onFailure { Log.w(TAG, "Could not update preview program metadata: ${it.javaClass.simpleName}") }
        if (updated > 0) Log.i(TAG, "Updated preview program metadata: $updated")
        return updated
    }

    // TMDB's genre names, not Android's genre constants: Projectivy shows this field as text under the
    // title ("Horror, Science Fiction"), and the constants would read as "MOVIES".
    @SuppressLint("WrongConstant")
    private fun values(metadata: CardProgramMetadata): ContentValues = ContentValues(5).apply {
        put("genre", metadata.genres.takeIf { it.isNotEmpty() }?.let { TvContract.Programs.Genres.encode(*it.toTypedArray()) })
        if (metadata.runtimeMillis != null && metadata.runtimeMillis > 0) put("duration_millis", metadata.runtimeMillis)
        else putNull("duration_millis")

        val rating = metadata.contentRating?.let {
            runCatching { TvContentRating.createRating(DOMAIN, it.system, it.rating).flattenToString() }.getOrNull()
        }
        if (rating != null) put("content_rating", rating) else putNull("content_rating")

        val percentage = metadata.reviewPercent?.takeIf { it.isFinite() && it in 0.0..100.0 }
        if (percentage != null) {
            put("review_rating", String.format(Locale.US, "%.1f", percentage))
            put("review_rating_style", TvContract.PreviewPrograms.REVIEW_RATING_STYLE_PERCENTAGE)
        } else {
            putNull("review_rating")
            putNull("review_rating_style")
        }
    }

    private const val DOMAIN = "com.android.tv"
    private const val TAG = "ChannelsPlusPublish"
}
