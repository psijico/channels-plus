package app.channelsplus

import app.channelsplus.tmdb.TmdbClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class ResponseLimitTest {
    @Test
    fun repliesUpToTheLimitAreReadWhole() {
        val body = ByteArray(40_000) { (it % 251).toByte() }
        assertArrayEquals(body, TmdbClient.readCapped(ByteArrayInputStream(body), max = body.size))
    }

    @Test
    fun aLargerReplyStopsWithoutReadingItAll() {
        var served = 0L
        // Never ends, like a broken server streaming forever.
        val endless = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int { served += len; return len }
        }
        val error = runCatching { TmdbClient.readCapped(endless, max = 100_000) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertTrue("read $served bytes", served < 200_000)
    }
}
