package app.channelsplus.publish

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.PreviewProgramColumns
import app.channelsplus.MainActivity
import app.channelsplus.R
import app.channelsplus.catalog.MediaType
import app.channelsplus.catalog.RowDefinition
import app.channelsplus.data.CardStyle
import app.channelsplus.ratings.RatingBadges
import app.channelsplus.ratings.RatingsPosters
import app.channelsplus.search.SearchActivity
import app.channelsplus.sports.SportsCatalogClient
import app.channelsplus.sports.SportsEvent
import app.channelsplus.tmdb.TmdbTitle

/**
 * The app's channels in the Android TV provider, one per row. Launchers such as Projectivy and
 * Google TV read these; the app only ever touches its own channels and programs.
 */
// Lint flags the public PreviewProgram and PreviewChannel builder calls as restricted because their
// setters are inherited from a library-internal base class. They are the documented API.
@SuppressLint("RestrictedApi")
class HomeChannels(context: Context) {
    private val context = context.applicationContext
    private val helper = PreviewChannelHelper(this.context)
    private val channelIds = this.context.getSharedPreferences("home_channels", Context.MODE_PRIVATE)

    /** Publishes the single action card that opens the type-ahead title search. */
    fun publishSearch(row: RowDefinition): Int {
        val channelId = channelFor(row)
        val programKey = "${row.id}:action"
        val program = PreviewProgram.Builder()
            .setChannelId(channelId)
            .setType(PreviewProgramColumns.TYPE_CLIP)
            .setTitle("Search movies and shows")
            .setDescription("Find a movie or show on TMDB, then open it in Stremio.")
            .setPosterArtUri(Uri.parse("android.resource://${context.packageName}/${R.drawable.search_card}"))
            .setPosterArtAspectRatio(PreviewProgramColumns.ASPECT_RATIO_MOVIE_POSTER)
            .setIntentUri(Uri.parse(Intent(context, SearchActivity::class.java).toUri(Intent.URI_INTENT_SCHEME)))
            .setInternalProviderId(programKey)
            .setWeight(1)
            .build()
        val resolver = context.contentResolver
        val existing = existingPrograms(channelId)
        val existingId = existing[programKey]
        if (existingId == null) resolver.insert(TvContractCompat.PreviewPrograms.CONTENT_URI, program.toContentValues())
        else resolver.update(TvContractCompat.buildPreviewProgramUri(existingId), program.toContentValues(), null, null)
        existing.filterKeys { it != programKey }.values.forEach { id ->
            resolver.delete(TvContractCompat.buildPreviewProgramUri(id), null, null)
        }
        Log.i(TAG, "Published search action card")
        return 1
    }

    /** Creates the launcher row before its optional feed is fetched, so setup can still find it. */
    fun ensureChannel(row: RowDefinition) {
        channelFor(row)
    }

    /** Updates live sports programs in place and removes only IDs this app previously created. */
    fun publishSports(row: RowDefinition, events: List<SportsEvent>): Int {
        val channelId = channelFor(row)
        val existing = existingPrograms(channelId)
        val resolver = context.contentResolver
        val programs = events.mapIndexed { index, event ->
            PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(PreviewProgramColumns.TYPE_CLIP)
                .setTitle(event.name)
                .setDescription(event.description.orEmpty())
                .setPosterArtUri(Uri.parse(event.poster))
                .setPosterArtAspectRatio(PreviewProgramColumns.ASPECT_RATIO_16_9)
                .setIntentUri(Uri.parse(Intent(Intent.ACTION_VIEW, Uri.parse(SportsCatalogClient.detailUri(event)))
                    .toUri(Intent.URI_INTENT_SCHEME)))
                .setInternalProviderId("${row.id}:${event.type}:${event.id}")
                .setWeight(events.size - index)
                .build()
        }
        val kept = HashSet<Long>()
        val fresh = programs.mapNotNull { program ->
            val id = existing[program.internalProviderId] ?: return@mapNotNull program.toContentValues()
            resolver.update(TvContractCompat.buildPreviewProgramUri(id), program.toContentValues(), null, null)
            kept += id
            null
        }
        if (fresh.isNotEmpty()) resolver.bulkInsert(TvContractCompat.PreviewPrograms.CONTENT_URI, fresh.toTypedArray())
        for (id in existing.values - kept) resolver.delete(TvContractCompat.buildPreviewProgramUri(id), null, null)
        Log.i(TAG, "Published sports row: cards=${programs.size} new=${fresh.size}")
        return programs.size
    }

    /**
     * Makes a row's cards match [titles], creating its channel first if needed. Cards are updated in
     * place and only then are leftovers removed: a launcher that sees a row go empty, even briefly,
     * may drop it and add it back at the bottom. Returns the number of cards.
     */
    fun publish(
        row: RowDefinition,
        titles: List<TmdbTitle>,
        style: CardStyle,
        ratings: RatingsPosters,
        showRatings: Boolean,
    ): Int {
        val channelId = channelFor(row)
        val resolver = context.contentResolver
        val existing = existingPrograms(channelId)

        val programs = titles.mapIndexedNotNull { index, title ->
            val art = CardArt.uri(title, style) ?: return@mapIndexedNotNull null
            // Scores are on the art, so the description is the title's own, trimmed to what launchers show.
            val description = CardText.fitDescription(title.overview)
            val ratedArt = RatingBadges.layoutFor(style, showRatings)?.let { ratings.posterUri(title.media, title.id, art, it) }
            PreviewProgram.Builder()
                .setChannelId(channelId)
                .setType(if (title.media == MediaType.Tv) PreviewProgramColumns.TYPE_TV_SERIES else PreviewProgramColumns.TYPE_MOVIE)
                .setTitle(title.title)
                .setDescription(description)
                .apply { title.year?.let(::setReleaseDate) }
                .apply {
                    if (style == CardStyle.GoogleTv) {
                        // Projectivy draws the card from the thumbnail and fills the screen with the poster art,
                        // so the scores and logo go on the card and the full-screen picture stays clean.
                        setPosterArtUri(ratings.fadedUri(title.media, title.id, art) ?: Uri.parse(art))
                        setThumbnailUri(ratedArt ?: Uri.parse(art))
                        setThumbnailAspectRatio(CardArt.aspectRatio(style))
                    } else {
                        setPosterArtUri(ratedArt ?: Uri.parse(art))
                        // Cleared outright: an update leaves out-of-date columns as they were.
                        setThumbnailUri(null)
                    }
                }
                .setPosterArtAspectRatio(CardArt.aspectRatio(style))
                .setIntentUri(Uri.parse(OpenInStremioActivity.intentFor(context, title).toUri(Intent.URI_INTENT_SCHEME)))
                .setInternalProviderId("${row.id}:${title.id}")
                // Launchers sort by weight, highest first, so this keeps TMDB's order.
                .setWeight(titles.size - index)
                .build()
        }

        val kept = HashSet<Long>()
        val fresh = programs.mapNotNull { program ->
            val id = existing[program.internalProviderId]
            if (id == null) return@mapNotNull program.toContentValues()
            resolver.update(TvContractCompat.buildPreviewProgramUri(id), program.toContentValues(), null, null)
            kept += id
            null
        }
        if (fresh.isNotEmpty()) resolver.bulkInsert(TvContractCompat.PreviewPrograms.CONTENT_URI, fresh.toTypedArray())
        for (id in existing.values - kept) resolver.delete(TvContractCompat.buildPreviewProgramUri(id), null, null)

        Log.i(TAG, "Published ${row.id}: cards=${programs.size} new=${fresh.size} removed=${existing.size - kept.size} style=$style")
        return programs.size
    }

    /** This app's cards already in [channelId], by the key it gave them. */
    private fun existingPrograms(channelId: Long): Map<String, Long> {
        val projection = arrayOf(TvContractCompat.PreviewPrograms._ID, TvContractCompat.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID)
        val found = HashMap<String, Long>()
        context.contentResolver.query(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val key = cursor.getString(1) ?: continue
                found[key] = cursor.getLong(0)
            }
        }
        return found
    }

    /**
     * Deletes the channels of rows the viewer no longer has, and any channel of this app that was never
     * recorded here. Those are left over from 1.x, which installs under the same app ID, and their
     * cards open screens that no longer exist. The provider only lists this app's own channels.
     */
    fun removeAllExcept(keepRowIds: Set<String>) {
        val stale = channelIds.all.keys - keepRowIds
        for (rowId in stale) {
            val id = channelIds.getLong(rowId, -1L)
            if (id != -1L) runCatching { helper.deletePreviewChannel(id) }.onFailure { Log.w(TAG, "Could not delete channel for $rowId") }
            channelIds.edit().remove(rowId).apply()
        }
        val known = channelIds.all.values.filterIsInstance<Long>().toSet()
        val leftovers = runCatching { helper.allChannels }.getOrDefault(emptyList()).filter { it.id !in known }
        for (channel in leftovers) {
            runCatching { helper.deletePreviewChannel(channel.id) }.onFailure { Log.w(TAG, "Could not delete leftover channel ${channel.id}") }
        }
        if (leftovers.isNotEmpty()) Log.i(TAG, "Removed ${leftovers.size} leftover channels")
    }

    private fun channelFor(row: RowDefinition): Long {
        val channel = PreviewChannel.Builder()
            .setDisplayName(row.title)
            .setDescription(row.summary)
            .setAppLinkIntentUri(Uri.parse(Intent(context, MainActivity::class.java).toUri(Intent.URI_INTENT_SCHEME)))
            .setInternalProviderId(row.id)
            // A bitmap also stops the library looking for a stored logo on a channel that does not exist yet.
            .setLogo(RowLogos.bitmap(context, row))
            .build()

        val saved = channelIds.getLong(row.id, -1L)
        if (saved != -1L && helper.getPreviewChannel(saved) != null) {
            helper.updatePreviewChannel(saved, channel)
            return saved
        }
        val created = helper.publishChannel(channel)
        channelIds.edit().putLong(row.id, created).apply()
        // Google TV asks the viewer before showing a new channel; other launchers ignore this.
        runCatching { TvContractCompat.requestChannelBrowsable(context, created) }
        return created
    }

    private companion object {
        const val TAG = "ChannelsPlus"
    }
}
