package app.channelsplus.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.channelsplus.catalog.Catalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Poster and Landscape draw scores on the art. GoogleTv, the default, puts the scores and the title's
 * logo on the card and keeps a clean wide picture for a launcher that fills the screen with the focused
 * title (Projectivy's "Focused program" wallpaper), like Google TV.
 */
enum class CardStyle { Poster, Landscape, GoogleTv }

@Serializable
data class DisplaySettings(val showRatings: Boolean = true, val cardStyle: CardStyle = CardStyle.GoogleTv)

/** The viewer's rows (in home-screen order) and display choices. */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore
    private val json = Json { ignoreUnknownKeys = true }

    val rowIds: Flow<List<String>> = store.data.map { prefs ->
        val stored = prefs[ROWS] ?: return@map Catalog.defaultRowIds
        decodeIds(stored)
    }

    val display: Flow<DisplaySettings> = store.data.map { prefs ->
        DisplaySettings(
            showRatings = prefs[SHOW_RATINGS] ?: true,
            cardStyle = prefs[CARD_STYLE]?.let { runCatching { CardStyle.valueOf(it) }.getOrNull() } ?: CardStyle.GoogleTv,
        )
    }

    /** Whether the viewer has been through the first-launch welcome. */
    val welcomeSeen: Flow<Boolean> = store.data.map { it[WELCOME_SEEN] ?: false }

    suspend fun markWelcomeSeen() {
        store.edit { it[WELCOME_SEEN] = true }
    }

    suspend fun toggleRow(id: String) = editRows { ids -> if (id in ids) ids - id else ids + id }

    suspend fun removeRow(id: String) = editRows { it - id }

    suspend fun moveRow(id: String, by: Int) = editRows { ids -> RowOrder.move(ids, id, by) }

    suspend fun setShowRatings(show: Boolean) {
        store.edit { it[SHOW_RATINGS] = show }
    }

    suspend fun setCardStyle(style: CardStyle) {
        store.edit { it[CARD_STYLE] = style.name }
    }

    private suspend fun editRows(change: (List<String>) -> List<String>) {
        store.edit { prefs ->
            val current = prefs[ROWS]?.let(::decodeIds) ?: Catalog.defaultRowIds
            prefs[ROWS] = json.encodeToString(change(current))
        }
    }

    // Drops IDs a newer or older build no longer knows, so the list never points at nothing.
    private fun decodeIds(stored: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(stored) }.getOrDefault(emptyList())
            .filter { it != "search" && Catalog.row(it) != null }

    private companion object {
        val ROWS = stringPreferencesKey("rows")
        val SHOW_RATINGS = booleanPreferencesKey("show_ratings")
        val WELCOME_SEEN = booleanPreferencesKey("welcome_seen")
        val CARD_STYLE = stringPreferencesKey("card_style")
    }
}

object RowOrder {
    /** Moves [id] by [by] places, clamped to the ends of the list. */
    fun move(ids: List<String>, id: String, by: Int): List<String> {
        val from = ids.indexOf(id)
        if (from < 0) return ids
        val to = (from + by).coerceIn(0, ids.lastIndex)
        if (to == from) return ids
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }
}
