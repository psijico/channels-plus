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
            selected = listOf("Popular Movies", "Netflix Movies", "Sports", "Search"),
            outcomes = mapOf("Popular Movies" to true, "Netflix Movies" to false, "Search" to true),
        )

        assertEquals(listOf("Popular Movies", "Search"), result.published)
        assertEquals(listOf("Netflix Movies", "Sports"), result.skipped)
    }

    @Test fun unavailableSetupExplainsWhyAndNamesSkippedRows() {
        assertEquals(
            "Publishing finished. Projectivy is not installed, so Channels+ skipped Projectivy arrangement. Could not publish: Sports.",
            SetupRowSelection.unavailableMessage(false, false, false, listOf("Sports")),
        )
        assertEquals(
            "Publishing finished. Turn on Channels+ Home screen setup in Accessibility settings to arrange rows in Projectivy later.",
            SetupRowSelection.unavailableMessage(true, false, false, emptyList()),
        )
        assertEquals(
            "Publishing finished. Channels+ Home screen setup is enabled but not connected. Reopen Channels+ or toggle the service off and on, then choose Update now.",
            SetupRowSelection.unavailableMessage(true, true, false, emptyList()),
        )
    }
}
