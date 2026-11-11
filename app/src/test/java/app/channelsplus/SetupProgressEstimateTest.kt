package app.channelsplus

import app.channelsplus.setup.SetupProgressEstimate
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupProgressEstimateTest {
    @Test
    fun eightRowsRoundsUpToFourMinutes() {
        assertEquals(
            "This can take about 4 minutes. You do not need to press anything.",
            SetupProgressEstimate.message(8),
        )
    }

    @Test
    fun twentyTwoRowsMatchesTheMeasuredTenMinutes() {
        assertEquals(
            "This can take about 10 minutes. You do not need to press anything.",
            SetupProgressEstimate.message(22),
        )
    }

    @Test
    fun estimateRoundsUpAndUsesSingularMinute() {
        assertEquals(
            "This can take about 1 minute. You do not need to press anything.",
            SetupProgressEstimate.message(1),
        )
    }
}
