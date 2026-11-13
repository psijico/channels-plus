package app.channelsplus

import app.channelsplus.setup.SetupMemory
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupMemoryTest {
    private val rows = listOf("Search", "Popular Movies", "Netflix Shows")
    private val channels = mapOf("Search" to 1L, "Popular Movies" to 2L, "Netflix Shows" to 3L)

    @Test fun aFirstRunSetsUpEveryRow() {
        val plan = SetupMemory.plan(rows, channels, emptyMap(), emptyList())

        assertEquals(rows, plan.turnOn)
        assertEquals(0, plan.arrangeFrom)
    }

    @Test fun nothingIsRedoneWhenNothingChanged() {
        val plan = SetupMemory.plan(rows, channels, channels, rows)

        assertEquals(emptyList<String>(), plan.turnOn)
        assertEquals(3, plan.arrangeFrom)
    }

    @Test fun anAddedRowIsTheOnlyOneTurnedOnAndMoved() {
        val withHulu = rows + "Hulu Movies"
        val plan = SetupMemory.plan(withHulu, channels + ("Hulu Movies" to 4L), channels, rows)

        assertEquals(listOf("Hulu Movies"), plan.turnOn)
        assertEquals(3, plan.arrangeFrom)
    }

    @Test fun aRowAddedAgainHasANewChannelSoItIsSetUpAgain() {
        val plan = SetupMemory.plan(rows, channels + ("Popular Movies" to 9L), channels, rows)

        assertEquals(listOf("Popular Movies"), plan.turnOn)
        // Rows after it are re-checked too; ones already in place are left alone without moving.
        assertEquals(1, plan.arrangeFrom)
    }

    @Test fun reorderingMovesRowsFromTheFirstChange() {
        val reordered = listOf("Search", "Netflix Shows", "Popular Movies")
        val plan = SetupMemory.plan(reordered, channels, channels, rows)

        assertEquals(emptyList<String>(), plan.turnOn)
        assertEquals(1, plan.arrangeFrom)
    }

    @Test fun removingTheLastRowNeedsNoMoves() {
        val plan = SetupMemory.plan(rows.dropLast(1), channels, channels, rows)

        assertEquals(emptyList<String>(), plan.turnOn)
        assertEquals(2, plan.arrangeFrom)
    }

    @Test fun theHomeScreenMatchingMemoryChangesNothing() {
        val plan = SetupMemory.plan(rows, channels, channels, rows)

        assertEquals(plan, SetupMemory.reconcile(plan, rows, rows + "TV Apps", firstInPlace = true))
    }

    @Test fun aRowMovedInProjectivyIsArrangedAgainFromThere() {
        val plan = SetupMemory.plan(rows, channels, channels, rows)
        val moved = listOf("Search", "Netflix Shows", "Popular Movies")

        val checked = SetupMemory.reconcile(plan, rows, moved, firstInPlace = true)

        assertEquals(emptyList<String>(), checked.turnOn)
        assertEquals(1, checked.arrangeFrom)
    }

    @Test fun aRowHiddenInProjectivyIsTurnedOnAgain() {
        val plan = SetupMemory.plan(rows, channels, channels, rows)

        val checked = SetupMemory.reconcile(plan, rows, listOf("Search", "Popular Movies", "TV Apps"), firstInPlace = true)

        assertEquals(listOf("Netflix Shows"), checked.turnOn)
        assertEquals(2, checked.arrangeFrom)
    }

    @Test fun theFirstRowOutOfPlaceArrangesEveryRow() {
        val plan = SetupMemory.plan(rows, channels, channels, rows)

        assertEquals(0, SetupMemory.reconcile(plan, rows, rows, firstInPlace = false).arrangeFrom)
    }

    @Test fun aRowWithoutAChannelYetIsNeverSkipped() {
        val plan = SetupMemory.plan(rows, channels - "Netflix Shows", channels, rows)

        assertEquals(listOf("Netflix Shows"), plan.turnOn)
        assertEquals(2, plan.arrangeFrom)
    }
}
