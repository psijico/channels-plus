package app.channelsplus.setup

/** Loading estimate calibrated from the measured 90–110 second setup for eight rows. */
internal object SetupProgressEstimate {
    private const val ESTIMATED_SECONDS_PER_ROW = 13

    fun message(rows: Int): String {
        val seconds = rows.coerceAtLeast(0) * ESTIMATED_SECONDS_PER_ROW
        val minutes = ((seconds + 59) / 60).coerceAtLeast(1)
        return "This usually takes about $minutes ${if (minutes == 1) "minute" else "minutes"}. You do not need to press anything."
    }
}
