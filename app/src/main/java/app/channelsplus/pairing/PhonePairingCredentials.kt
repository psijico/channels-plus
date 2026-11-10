package app.channelsplus.pairing

import app.channelsplus.sports.SportsCatalogClient

data class ImportedCredentials(val tmdb: String?, val mdblist: String?, val sports: String?)

/** Validates the only structured credential before any stored value is changed. */
object PhonePairingCredentials {
    fun parse(tmdb: String?, mdblist: String?, sports: String?): ImportedCredentials? {
        val parsedSports = if (sports.isNullOrBlank()) null else SportsCatalogClient.parseKey(sports) ?: return null
        return ImportedCredentials(
            tmdb = tmdb?.trim()?.takeIf(String::isNotEmpty),
            mdblist = mdblist?.trim()?.takeIf(String::isNotEmpty),
            sports = parsedSports,
        )
    }
}
