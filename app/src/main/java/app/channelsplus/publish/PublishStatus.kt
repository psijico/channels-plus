package app.channelsplus.publish

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PublishStatus(
    val state: State = State.NotYet,
    val finishedAt: Long = 0L,
    val rows: Int = 0,
    val failedRows: Int = 0,
) {
    enum class State { NotYet, NeedsKey, Publishing, Done, Failed }
}

/** The last publish result, kept across restarts so the app can say when rows were last updated. */
class PublishStatusStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("publish_status", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(read())
    val status: StateFlow<PublishStatus> = _status.asStateFlow()

    fun set(status: PublishStatus) {
        prefs.edit()
            .putString(STATE, status.state.name)
            .putLong(FINISHED_AT, status.finishedAt)
            .putInt(ROWS, status.rows)
            .putInt(FAILED, status.failedRows)
            .apply()
        _status.value = status
    }

    private fun read(): PublishStatus {
        val state = prefs.getString(STATE, null)?.let { runCatching { PublishStatus.State.valueOf(it) }.getOrNull() }
            ?: return PublishStatus()
        // A run that was still going when the app last stopped did not finish.
        val settled = if (state == PublishStatus.State.Publishing) PublishStatus.State.Failed else state
        return PublishStatus(settled, prefs.getLong(FINISHED_AT, 0L), prefs.getInt(ROWS, 0), prefs.getInt(FAILED, 0))
    }

    private companion object {
        const val STATE = "state"
        const val FINISHED_AT = "finished_at"
        const val ROWS = "rows"
        const val FAILED = "failed"
    }
}
