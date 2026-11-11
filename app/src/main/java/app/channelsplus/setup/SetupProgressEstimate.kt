package app.channelsplus.setup

/**
 * Loading estimate from a fresh install with 22 rows on the emulator: about 7 seconds a row to show it
 * in Projectivy and 18 to move it into place, so close to 10 minutes. Rows already in place finish sooner.
 */
internal object SetupProgressEstimate {
    private const val ESTIMATED_SECONDS_PER_ROW = 26

    fun message(rows: Int): String {
        val seconds = rows.coerceAtLeast(0) * ESTIMATED_SECONDS_PER_ROW
        val minutes = ((seconds + 59) / 60).coerceAtLeast(1)
        return "This can take about $minutes ${if (minutes == 1) "minute" else "minutes"}. You do not need to press anything."
    }
}
