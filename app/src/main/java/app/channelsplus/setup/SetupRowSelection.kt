package app.channelsplus.setup

/** Keeps Projectivy setup scoped to successfully published rows in the viewer's chosen order. */
internal object SetupRowSelection {
    fun <T> visibleSections(sections: List<T>, setupSection: T, projectivyInstalled: Boolean): List<T> =
        sections.filter { projectivyInstalled || it != setupSection }

    data class Result(val published: List<String>, val skipped: List<String>)

    fun resolve(selected: List<String>, outcomes: Map<String, Boolean>): Result = Result(
        published = selected.filter { outcomes[it] == true },
        skipped = selected.filter { outcomes[it] != true },
    )

    fun unavailableMessage(projectivyInstalled: Boolean, serviceReady: Boolean, skipped: List<String>): String = buildString {
        append("Publishing finished. ")
        if (!projectivyInstalled) {
            append("Projectivy is not installed, so Channels+ skipped Projectivy arrangement.")
        } else if (!serviceReady) {
            append("Turn on Channels+ Home screen setup in Accessibility settings to arrange rows in Projectivy.")
        }
        if (skipped.isNotEmpty()) append(" Could not publish: ${skipped.joinToString(", ")}.")
    }
}
