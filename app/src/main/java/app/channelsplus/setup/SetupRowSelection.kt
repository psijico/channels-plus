package app.channelsplus.setup

/** Keeps Projectivy setup scoped to successfully published rows in the viewer's chosen order. */
internal object SetupRowSelection {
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
