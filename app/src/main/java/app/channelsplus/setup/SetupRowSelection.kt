package app.channelsplus.setup

/** Keeps Projectivy setup scoped to successfully published rows in the viewer's chosen order. */
internal object SetupRowSelection {
    fun <T> visibleSections(sections: List<T>, setupSection: T, projectivyInstalled: Boolean): List<T> =
        sections.filter { projectivyInstalled || it != setupSection }

    data class Result(val published: List<String>, val skipped: List<String>)

    fun resolve(
        selected: List<String>,
        outcomes: Map<String, Boolean>,
        fixedRows: List<String> = listOf("Search"),
    ): Result {
        val ordered = (fixedRows + selected).distinct()
        return Result(
            published = ordered.filter { outcomes[it] == true },
            skipped = ordered.filter { outcomes[it] != true },
        )
    }

    /** The rows to turn on by hand in Projectivy, in home screen order: Search first, then the viewer's picks. */
    fun manualRows(selected: List<String>, fixedRows: List<String> = listOf("Search")): List<String> =
        (fixedRows + selected).distinct()

    /** The steps the setup service would take, for viewers doing them by hand in Projectivy. */
    val manualSteps = listOf(
        "In Projectivy, open Settings, then Edit channels, then Channels+.",
        "Open each row below and turn on Visible.",
        "To put them in order, go to the home screen and press Left to show the row names. Select a row, " +
            "choose its move button, move it with Up and Down, then press Back.",
    )

    /** How far "Add to home screen" has got. The total counts Search and is 0 until the rows are known. */
    data class Progress(val done: Int, val total: Int)

    /** Publishing many rows takes a minute or more, so the button counts them instead of looking idle. */
    fun addButtonLabel(progress: Progress?): String = when {
        progress == null -> "Add to home screen"
        progress.total == 0 -> "Adding rows…"
        else -> "Adding rows… ${progress.done} of ${progress.total}"
    }

    fun unavailableMessage(
        projectivyInstalled: Boolean,
        serviceEnabled: Boolean,
        serviceReady: Boolean,
        skipped: List<String>,
    ): String = buildString {
        append("Publishing finished. ")
        if (!projectivyInstalled) {
            append("Projectivy is not installed, so Channels+ skipped Projectivy arrangement.")
        } else if (!serviceEnabled) {
            append("Turn the rows on in Projectivy's settings. Home screen setup in Channels+ shows how.")
        } else if (!serviceReady) {
            append("Channels+ Home screen setup is enabled but not connected. Reopen Channels+ or toggle the service off and on, then choose Update now.")
        }
        if (skipped.isNotEmpty()) append(" Could not publish: ${skipped.joinToString(", ")}.")
    }
}
