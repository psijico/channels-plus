package app.channelsplus

import app.channelsplus.setup.SetupProgressEstimate
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupProgressEstimateTest {
    @Test
    fun eightRowsRoundsUpToTwoMinutes() {
        assertEquals(
            "This usually takes about 2 minutes. You do not need to press anything.",
            SetupProgressEstimate.message(8),
        )
    }

    @Test
    fun estimateRoundsUpAndUsesSingularMinute() {
        assertEquals(
            "This usually takes about 1 minute. You do not need to press anything.",
            SetupProgressEstimate.message(1),
        )
    }
}
