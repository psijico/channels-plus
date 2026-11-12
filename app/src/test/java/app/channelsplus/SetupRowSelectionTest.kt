package app.channelsplus

import app.channelsplus.setup.SetupRowSelection
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupRowSelectionTest {
    @Test fun setupSectionIsHiddenWithoutProjectivy() {
        val allSections = listOf("Rows", "Add", "Setup", "Keys")

        assertEquals(listOf("Rows", "Add", "Keys"), SetupRowSelection.visibleSections(allSections, "Setup", false))
        assertEquals(allSections, SetupRowSelection.visibleSections(allSections, "Setup", true))
    }

    @Test fun onlyPublishedRowsAreArrangedAndPickOrderIsKept() {
        val result = SetupRowSelection.resolve(
            selected = listOf("Popular Movies", "Netflix Movies", "Sports"),
            outcomes = mapOf("Popular Movies" to true, "Netflix Movies" to false, "Search" to true),
        )

        assertEquals(listOf("Search", "Popular Movies"), result.published)
        assertEquals(listOf("Netflix Movies", "Sports"), result.skipped)
    }

    @Test fun manualSetupListsSearchFirstThenThePicksInOrder() {
        assertEquals(
            listOf("Search", "Popular Movies", "Netflix Shows"),
            SetupRowSelection.manualRows(listOf("Popular Movies", "Netflix Shows")),
        )
        assertEquals(listOf("Search"), SetupRowSelection.manualRows(emptyList()))
        assertEquals(listOf("Search", "Popular TV"), SetupRowSelection.manualRows(listOf("Search", "Popular TV")))
        // The steps name the Projectivy screens the setup service itself goes through.
        assertEquals(true, SetupRowSelection.manualSteps.first().contains("Edit channels"))
        assertEquals(true, SetupRowSelection.manualSteps.any { it.contains("Visible") })
    }

    @Test fun addButtonCountsRowsWhileTheyGoOut() {
        assertEquals("Add to home screen", SetupRowSelection.addButtonLabel(null))
        assertEquals("Adding rows…", SetupRowSelection.addButtonLabel(SetupRowSelection.Progress(0, 0)))
        assertEquals("Adding rows… 3 of 17", SetupRowSelection.addButtonLabel(SetupRowSelection.Progress(3, 17)))
    }

    @Test fun unavailableSetupExplainsWhyAndNamesSkippedRows() {
        assertEquals(
            "Publishing finished. Projectivy is not installed, so Channels+ skipped Projectivy arrangement. Could not publish: Sports.",
            SetupRowSelection.unavailableMessage(false, false, false, listOf("Sports")),
        )
        assertEquals(
            "Publishing finished. Turn the rows on in Projectivy's settings. Home screen setup in Channels+ shows how.",
            SetupRowSelection.unavailableMessage(true, false, false, emptyList()),
        )
        assertEquals(
            "Publishing finished. Channels+ Home screen setup is enabled but not connected. Reopen Channels+ or toggle the service off and on, then choose Update now.",
            SetupRowSelection.unavailableMessage(true, true, false, emptyList()),
        )
    }
}
