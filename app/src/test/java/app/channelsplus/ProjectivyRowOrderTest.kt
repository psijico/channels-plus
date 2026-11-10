package app.channelsplus

import app.channelsplus.setup.ProjectivyRowOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectivyRowOrderTest {
    @Test
    fun placementsFollowPickedOrderAndKeepContinueWatchingAsAnAnchor() {
        val placements = ProjectivyRowOrder.placements(listOf("Movies", "Shows"), hasContinueWatching = true)
        assertEquals(listOf("Movies" to "Continue Watching", "Shows" to "Movies"), placements)
        assertFalse(placements.any { it.first == ProjectivyRowOrder.CONTINUE_WATCHING })
    }

    @Test
    fun missingAnchorPlacesFirstPickedRowAtTheTop() {
        assertEquals(listOf("Movies" to null, "Shows" to "Movies"), ProjectivyRowOrder.placements(listOf("Movies", "Shows"), false))
        assertEquals(ProjectivyRowOrder.Move.Up, ProjectivyRowOrder.nextMove(listOf("Popular", "Movies"), "Movies", null))
        assertNull(ProjectivyRowOrder.nextMove(listOf("Movies", "Popular"), "Movies", null))
    }

    @Test
    fun movementDecisionsReachTheTargetWithoutMovingTheAnchor() {
        assertEquals(ProjectivyRowOrder.Move.DownAndStop, ProjectivyRowOrder.nextMove(listOf("Movies", "Continue Watching"), "Movies", "Continue Watching"))
        assertEquals(ProjectivyRowOrder.Move.DownAndStop, ProjectivyRowOrder.nextMove(listOf("Movies", "Shows", "Continue Watching"), "Movies", "Continue Watching"))
        assertNull(ProjectivyRowOrder.nextMove(listOf("Continue Watching", "Movies", "Shows"), "Movies", "Continue Watching"))
        assertTrue(ProjectivyRowOrder.isDirectlyBelow(listOf("Continue Watching", "Movies"), "Movies", "Continue Watching"))
    }

    @Test
    fun offscreenAnchorMovesUpTowardTheAnchor() {
        assertEquals(
            ProjectivyRowOrder.Move.Up,
            ProjectivyRowOrder.nextMove(listOf("Search", "Popular Movies"), "Search", "Trending TV"),
        )
    }

    @Test
    fun continueWatchingCanBeOffscreenAboveTheRow() {
        assertEquals(
            ProjectivyRowOrder.Move.Up,
            ProjectivyRowOrder.nextMove(listOf("Search", "Popular Movies", "Trending TV"), "Search", ProjectivyRowOrder.CONTINUE_WATCHING),
        )
    }

    @Test
    fun rowSeenAboveContinueWatchingMovesDownOnceThenStops() {
        val order = listOf("Search", ProjectivyRowOrder.CONTINUE_WATCHING, "Popular Movies")
        assertEquals(ProjectivyRowOrder.Move.DownAndStop, ProjectivyRowOrder.nextMove(order, "Search", ProjectivyRowOrder.CONTINUE_WATCHING))
    }

    @Test
    fun safetyMoveCountsAsPlacedWhenItLeavesRowDirectlyBelowContinueWatching() {
        val before = listOf("Search", ProjectivyRowOrder.CONTINUE_WATCHING, "Popular Movies")
        assertEquals(ProjectivyRowOrder.Move.DownAndStop, ProjectivyRowOrder.nextMove(before, "Search", ProjectivyRowOrder.CONTINUE_WATCHING))

        val afterOneDown = listOf(ProjectivyRowOrder.CONTINUE_WATCHING, "Search", "Popular Movies")
        assertTrue(ProjectivyRowOrder.isDirectlyBelow(afterOneDown, "Search", ProjectivyRowOrder.CONTINUE_WATCHING))
    }

    @Test
    fun movingUpTowardContinueWatchingStopsDirectlyBelowIt() {
        val order = listOf(ProjectivyRowOrder.CONTINUE_WATCHING, "Popular Movies", "Search")
        assertEquals(ProjectivyRowOrder.Move.Up, ProjectivyRowOrder.nextMove(order, "Search", ProjectivyRowOrder.CONTINUE_WATCHING))
        assertNull(ProjectivyRowOrder.nextMove(listOf(ProjectivyRowOrder.CONTINUE_WATCHING, "Search", "Popular Movies"), "Search", ProjectivyRowOrder.CONTINUE_WATCHING))
    }
}
