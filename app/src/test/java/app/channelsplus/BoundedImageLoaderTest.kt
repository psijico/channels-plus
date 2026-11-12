package app.channelsplus

import app.channelsplus.ratings.BoundedImageLoader
import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedImageLoaderTest {
    @Test
    fun acceptsOnlyHttpsUrlsOnTheExpectedHost() {
        assertTrue(BoundedImageLoader.isTrustedUrl("https://image.tmdb.org/t/p/w500/a.jpg", "image.tmdb.org"))
        assertFalse(BoundedImageLoader.isTrustedUrl("http://image.tmdb.org/a.jpg", "image.tmdb.org"))
        assertFalse(BoundedImageLoader.isTrustedUrl("https://image.tmdb.org.evil.example/a.jpg", "image.tmdb.org"))
        assertFalse(BoundedImageLoader.isTrustedUrl("https://user@image.tmdb.org/a.jpg", "image.tmdb.org"))
        assertFalse(BoundedImageLoader.isTrustedUrl("https://image.tmdb.org:444/a.jpg", "image.tmdb.org"))
    }

    @Test
    fun capsCompressedImageBytesEvenWithoutAContentLength() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), BoundedImageLoader.readCapped(input, 3))
        val oversized = runCatching { BoundedImageLoader.readCapped(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), 3) }
            .exceptionOrNull()
        assertTrue(oversized is IOException)
    }
}
