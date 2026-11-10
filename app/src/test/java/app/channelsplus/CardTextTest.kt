package app.channelsplus

import app.channelsplus.publish.CardText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTextTest {
    @Test
    fun shortDescriptionsAreKeptWhole() {
        assertEquals("A heist goes wrong.", CardText.fitDescription("  A heist   goes wrong. "))
    }

    @Test
    fun wholeSentencesAreKeptWhenTheyFillMostOfTheSpace() {
        val overview = "Science teacher Ryland Grace wakes up on a spaceship light years from home. " +
            "He has no memory of who he is or how he got there."
        val fitted = CardText.fitDescription(overview)
        assertEquals("Science teacher Ryland Grace wakes up on a spaceship light years from home.", fitted)
    }

    @Test
    fun longTextIsCutAtAWordWithAnEllipsis() {
        val overview = "Science teacher Ryland Grace wakes up on a spaceship light years from home with no " +
            "recollection of who he is or how he got there, and only a few weeks to save the Earth."
        val fitted = CardText.fitDescription(overview)
        assertTrue(fitted, fitted.length <= CardText.MAX_DESCRIPTION)
        assertTrue(fitted.endsWith("…"))
        assertTrue(overview.startsWith(fitted.removeSuffix("…")))
        // Never ends on a broken word.
        assertEquals(' ', overview[fitted.length - 1])
    }

    @Test
    fun aShortFirstSentenceIsNotUsedAlone() {
        val overview = "Fitz is back. Henry Fitzgerald has spent years living quietly off the grid until an old " +
            "enemy forces him out of hiding for one last job."
        val fitted = CardText.fitDescription(overview)
        assertTrue(fitted.startsWith("Fitz is back. Henry"))
        assertTrue(fitted.endsWith("…"))
    }
}
