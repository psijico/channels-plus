package app.channelsplus

/** What this build includes. Sports is kept to personal builds for now (see app/build.gradle.kts). */
object Features {
    val sports: Boolean = BuildConfig.PERSONAL

    /** What the rows are made of, for the app's descriptions of itself. */
    val rowKinds: String = if (sports) "movies, shows and live sports" else "movies and shows"
}
