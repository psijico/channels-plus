package app.channelsplus.setup

import android.content.Context
import app.channelsplus.catalog.Catalog

/**
 * What the setup service already did in Projectivy, so a later run only touches what changed.
 * A row is remembered by the channel it had then: removing and adding it again makes a new channel,
 * which Projectivy hides, so that row is set up again.
 */
internal class SetupMemory(context: Context) {
    private val prefs = context.getSharedPreferences("projectivy_setup", Context.MODE_PRIVATE)
    private val channels = context.getSharedPreferences(CHANNELS_PREFS, Context.MODE_PRIVATE)

    /** The channel each of the viewer's rows has now, by row title. */
    fun currentChannels(): Map<String, Long> = channels.all.mapNotNull { (rowId, id) ->
        val title = Catalog.row(rowId)?.title ?: return@mapNotNull null
        (id as? Long)?.let { title to it }
    }.toMap()

    fun plan(rows: List<String>): Plan = plan(rows, currentChannels(), doneChannels(), doneOrder())

    fun rememberTurnedOn(rows: List<String>) {
        val now = currentChannels()
        prefs.edit().apply { rows.forEach { row -> now[row]?.let { putLong(CHANNEL + row, it) } } }.apply()
    }

    /** The rows from the top that are known to be in this order on the home screen. */
    fun rememberOrder(rows: List<String>) {
        prefs.edit().putString(ORDER, rows.joinToString(SEPARATOR)).apply()
    }

    fun forget() {
        prefs.edit().clear().apply()
    }

    private fun doneChannels(): Map<String, Long> = prefs.all.mapNotNull { (key, value) ->
        if (key.startsWith(CHANNEL) && value is Long) key.removePrefix(CHANNEL) to value else null
    }.toMap()

    private fun doneOrder(): List<String> = prefs.getString(ORDER, null)?.split(SEPARATOR)?.filter(String::isNotEmpty).orEmpty()

    /** [turnOn] rows still need Visible turned on; rows before [arrangeFrom] are already in place. */
    data class Plan(val turnOn: List<String>, val arrangeFrom: Int)

    companion object {
        private const val CHANNELS_PREFS = "home_channels"
        private const val CHANNEL = "channel:"
        private const val ORDER = "order"
        private const val SEPARATOR = "\n"

        fun plan(
            rows: List<String>,
            channels: Map<String, Long>,
            doneChannels: Map<String, Long>,
            doneOrder: List<String>,
        ): Plan {
            val turnOn = rows.filter { row -> channels[row]?.let { it == doneChannels[row] } != true }
            val inPlace = rows.zip(doneOrder).takeWhile { (row, done) -> row == done && row !in turnOn }.size
            return Plan(turnOn, inPlace)
        }
    }
}
