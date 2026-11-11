package app.channelsplus

import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.RowGroup
import app.channelsplus.catalog.RowSource
import app.channelsplus.data.RowOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    @Test
    fun rowIdsAreUnique() {
        val ids = Catalog.rows.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyServiceHasMovieAndShowRows() {
        for (service in Catalog.services) {
            assertNotNull(Catalog.row("${service.key}.movie"))
            assertNotNull(Catalog.row("${service.key}.tv"))
        }
        assertEquals(16, Catalog.rows.count { it.group == RowGroup.Services })
    }

    @Test
    fun serviceRowsPointAtKnownServices() {
        Catalog.rows.mapNotNull { it.source as? RowSource.Service }
            .forEach { assertNotNull(Catalog.service(it.serviceKey)) }
    }

    @Test
    fun defaultsAreKnownAndLeaveSportsOff() {
        Catalog.defaultRowIds.forEach { assertNotNull(Catalog.row(it)) }
        assertNotNull(Catalog.row("search"))
        assertFalse("search" in Catalog.defaultRowIds)
        assertFalse("sports" in Catalog.defaultRowIds)
    }

    @Test
    fun sportsIsOnlyOfferedInBuildsThatIncludeIt() {
        assertTrue(Catalog.rows(sports = false).none { it.source == RowSource.Sports || it.group == RowGroup.Sports })
        assertEquals(listOf("sports"), Catalog.rows(sports = true).filter { it.source == RowSource.Sports }.map { it.id })
        assertEquals(Catalog.rows(sports = false), Catalog.rows(sports = true).filter { it.source != RowSource.Sports })
    }

    @Test
    fun moveSwapsNeighbours() {
        assertEquals(listOf("b", "a", "c"), RowOrder.move(listOf("a", "b", "c"), "a", 1))
        assertEquals(listOf("a", "c", "b"), RowOrder.move(listOf("a", "b", "c"), "c", -1))
    }

    @Test
    fun moveClampsAtTheEndsAndIgnoresUnknownIds() {
        val ids = listOf("a", "b", "c")
        assertEquals(ids, RowOrder.move(ids, "a", -1))
        assertEquals(ids, RowOrder.move(ids, "c", 5))
        assertEquals(ids, RowOrder.move(ids, "x", 1))
        assertTrue(RowOrder.move(ids, "a", 10) == listOf("b", "c", "a"))
    }
}
