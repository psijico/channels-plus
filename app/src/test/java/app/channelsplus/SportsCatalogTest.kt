package app.channelsplus

import app.channelsplus.sports.SportsCatalogClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsCatalogTest {
    @Test fun parsesPremiumKeysFromUuidOrInstallLink() {
        val key = "12345678-1234-ABCD-9012-1234567890AB"
        assertEquals(key.lowercase(), SportsCatalogClient.parseKey(key))
        assertEquals(key.lowercase(), SportsCatalogClient.parseKey("install://addon/$key/manifest.json"))
        assertNull(SportsCatalogClient.parseKey("not-a-key"))
        assertNull(SportsCatalogClient.catalogUrl("not-a-key"))
    }

    @Test fun mapsSafeCatalogItemsAndUsesPosterOrBackground() {
        val events = SportsCatalogClient.parseCatalog(
            """{"metas":[
                {"id":"event:1","type":"sport","name":"Game One","poster":"https://images.invalid/game.jpg","description":"Live"},
                {"id":"event-2","name":"Game Two","background":"https://images.invalid/game2.jpg"},
                {"id":"bad/id","name":"Bad ID","poster":"https://images.invalid/bad.jpg"},
                {"id":"no-art","name":"No art"}
            ]}"""
        )
        assertEquals(2, events?.size)
        assertEquals("Game One", events?.get(0)?.name)
        assertEquals("Game Two", events?.get(1)?.name)
        assertEquals("sport", events?.get(1)?.type)
        assertEquals("https://images.invalid/game2.jpg", events?.get(1)?.poster)
        assertEquals("stremio:///detail/sport/event:1/event:1", events?.get(0)?.let(SportsCatalogClient::detailUri))
    }

    @Test fun malformedCatalogsAreRejectedAndEmptyCatalogsStayEmpty() {
        assertNull(SportsCatalogClient.parseCatalog("not json"))
        assertNull(SportsCatalogClient.parseCatalog("{}"))
        assertTrue(SportsCatalogClient.parseCatalog("""{"metas":[]}""")!!.isEmpty())
    }

    @Test fun onlyHttpsArtworkIsAccepted() {
        val items = SportsCatalogClient.parseCatalog(
            """{"metas":[
                {"id":"plain-http","name":"HTTP","poster":"http://images.invalid/a.jpg"},
                {"id":"https","name":"HTTPS","poster":"https://images.invalid/a.jpg"}
            ]}"""
        )
        assertEquals(listOf("https"), items?.map { it.id })
    }
}
