package app.channelsplus

import app.channelsplus.pairing.PhonePairingCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhonePairingCredentialsTest {
    @Test fun trimsValuesAndParsesTheSportsKey() {
        val parsed = PhonePairingCredentials.parse(
            "  tmdb-value ",
            " mdblist-value ",
            " install://sports/00000000-0000-4000-8000-000000000001/manifest.json ",
        )
        assertEquals("tmdb-value", parsed?.tmdb)
        assertEquals("mdblist-value", parsed?.mdblist)
        assertEquals("00000000-0000-4000-8000-000000000001", parsed?.sports)
    }

    @Test fun blankFieldsMeanUnchangedAndInvalidSportsRejectsTheWholeImport() {
        assertEquals(PhonePairingCredentials.parse(null, " ", ""), PhonePairingCredentials.parse("", "", null))
        assertNull(PhonePairingCredentials.parse("new-tmdb", "new-mdblist", "not-a-sports-key"))
    }
}
