package app.channelsplus

import app.channelsplus.catalog.MediaType
import app.channelsplus.publish.CardLaunch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardLaunchTest {
    @Test
    fun aCardFromTheHomeScreenOpensItsTitle() {
        assertEquals(CardLaunch("Dune", MediaType.Movie, 438631), CardLaunch.from(" Dune ", 438631, "movie"))
        assertEquals(CardLaunch("Severance", MediaType.Tv, 95396), CardLaunch.from("Severance", 95396, "tv"))
    }

    @Test
    fun blankOrHugeTitlesOpenNothing() {
        assertNull(CardLaunch.from(null, 1, "movie"))
        assertNull(CardLaunch.from("   ", 1, "movie"))
        assertNull(CardLaunch.from("x".repeat(301), 1, "movie"))
        assertEquals(300, CardLaunch.from("x".repeat(300), 1, "movie")?.title?.length)
    }

    @Test
    fun anUnknownTypeOrIdFallsBackToSearchWithoutALookup() {
        // No media or no ID means no TMDB request; the title still opens Stremio's search.
        assertEquals(CardLaunch("Dune", null, 438631), CardLaunch.from("Dune", 438631, "person"))
        assertEquals(CardLaunch("Dune", MediaType.Movie, null), CardLaunch.from("Dune", -1, "movie"))
        assertEquals(CardLaunch("Dune", MediaType.Movie, null), CardLaunch.from("Dune", 0, "movie"))
        assertEquals(CardLaunch("Dune", MediaType.Movie, null), CardLaunch.from("Dune", Long.MAX_VALUE, "movie"))
    }
}
