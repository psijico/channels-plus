package app.channelsplus.setup

/** Row placement rules used only by the explicit Projectivy setup flow. */
internal object ProjectivyRowOrder {
    const val CONTINUE_WATCHING = "Continue Watching"

    enum class Move { Up, Down, DownAndStop, RowNotVisible }

    /** Null means the row is already directly below its anchor. */
    fun nextMove(order: List<String>, row: String, anchor: String?): Move? {
        val rowIndex = order.indexOf(row)
        val anchorIndex = anchor?.let(order::indexOf) ?: -1
        val continueWatchingIndex = order.indexOf(CONTINUE_WATCHING)
        return when {
            rowIndex < 0 -> Move.RowNotVisible
            continueWatchingIndex >= 0 && rowIndex < continueWatchingIndex -> Move.DownAndStop
            anchor != null && anchorIndex < 0 -> Move.Up
            anchor == null && rowIndex == 0 -> null
            anchor == null -> Move.Up
            rowIndex == anchorIndex + 1 -> null
            rowIndex > anchorIndex -> Move.Up
            else -> Move.Down
        }
    }

    fun isDirectlyBelow(order: List<String>, row: String, anchor: String): Boolean {
        val index = order.indexOf(row)
        return index > 0 && order[index - 1] == anchor
    }

    /** Continue Watching can anchor the requested order, but is never itself moved. */
    fun placements(selected: List<String>, hasContinueWatching: Boolean): List<Pair<String, String?>> =
        selected.mapIndexed { index, row ->
            row to (selected.getOrNull(index - 1) ?: CONTINUE_WATCHING.takeIf { hasContinueWatching })
        }
}
