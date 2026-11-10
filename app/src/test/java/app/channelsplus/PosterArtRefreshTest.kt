package app.channelsplus

import app.channelsplus.publish.PosterArtRefresh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URI

class PosterArtRefreshTest {
    @Test
    fun refreshTokenChangesOnlyOurPosterCacheUri() {
        val original = "content://com.example.posters/movie-42-abcd.jpg"
        val refreshed = PosterArtRefresh.bumpedUri(original, "com.example.posters", "123")

        assertEquals("movie-42-abcd.jpg", URI(refreshed).path.substringAfterLast('/'))
        assertEquals("123", URI(refreshed).rawQuery.substringAfter("channelsplus_refresh="))
    }

    @Test
    fun replacingRefreshTokenDoesNotGrowTheUri() {
        val original = "content://com.example.posters/movie-42-abcd.jpg?channelsplus_refresh=old&source=cards"
        val refreshed = PosterArtRefresh.bumpedUri(original, "com.example.posters", "new")
        val query = URI(refreshed).rawQuery

        assertEquals("source=cards&channelsplus_refresh=new", query)
    }

    @Test
    fun remoteAndOtherProviderUrisAreNotChanged() {
        assertNull(PosterArtRefresh.bumpedUri("https://images.example/poster.jpg", "com.example.posters", "1"))
        assertNull(PosterArtRefresh.bumpedUri("content://other.provider/poster.jpg", "com.example.posters", "1"))
    }
}
