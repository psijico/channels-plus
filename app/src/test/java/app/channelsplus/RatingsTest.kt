package app.channelsplus

import app.channelsplus.catalog.MediaType
import app.channelsplus.data.CardStyle
import app.channelsplus.ratings.MdbListClient
import app.channelsplus.ratings.MdbListParser
import app.channelsplus.ratings.MdbListResult
import app.channelsplus.ratings.Rating
import app.channelsplus.ratings.RatingBadges
import app.channelsplus.ratings.RatingsCache
import app.channelsplus.ratings.RatingsLayout
import app.channelsplus.ratings.RatingsPosters
import app.channelsplus.ratings.BoundedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingsTest {
    @Test
    fun parserMatchesByTmdbIdAndKeepsMissingRatingsMissing() {
        val body = """
            [
              {"type":"movie","ids":{"tmdb":11},"ratings":[{"source":"imdb","value":8.4},{"source":"tomatoes","value":null}]},
              {"type":"movie","ids":{"tmdb":12},"ratings":[]},
              {"type":"show","ids":{"tmdb":13},"ratings":[{"source":"imdb","value":9.0}]},
              {"type":"movie","ids":{"tmdb":99},"ratings":[{"source":"imdb","value":10.0}]}
            ]
        """.trimIndent()

        val parsed = MdbListParser.parse(body, "movie", setOf(11, 12, 13))
        assertEquals(setOf(11L, 12L), parsed.keys)
        assertEquals(listOf(Rating("imdb", 8.4)), parsed.getValue(11))
        assertTrue(parsed.getValue(12).isEmpty())
    }

    @Test
    fun clientBoundsBatchesAndDoesNotExposeKeyInNetworkErrors() {
        val secret = "test-key-do-not-log"
        var calls = 0
        val client = MdbListClient({ secret }) { _, key, _ ->
            calls++
            throw IOException("failure containing $key")
        }
        val result = client.fetch(MediaType.Movie, listOf(5)) as MdbListResult.Unavailable
        assertEquals("IOException", result.reason)
        assertFalse(result.reason.contains(secret))
        assertEquals(1, calls)

        val oversized = runCatching { client.fetch(MediaType.Movie, (1L..51L).toList()) }.exceptionOrNull()
        assertTrue(oversized is IllegalArgumentException)
        assertEquals(1, calls)
    }

    @Test
    fun badgesShowOnlyKnownPositiveScoresInStableOrder() {
        val ratings = listOf(
            Rating("imdb", 8.46),
            Rating("tomatoes", 59.9),
            Rating("popcorn", 100.0),
            Rating("metacritic", 88.0),
            Rating("bad", Double.NaN),
        )
        assertEquals("IMDb 8.5 · RT 59% · Aud 100%", RatingBadges.summary(ratings))
        assertEquals(3, RatingBadges.badges(ratings).size)
        assertNull(RatingBadges.summary(listOf(Rating("imdb", 0.0), Rating("tomatoes", 101.0))))
        // 59.9% is below the fresh cutoff, so it gets a thumbs down.
        assertEquals("⭐ 8.5   👎 59%   🍿 100%", RatingBadges.emojiLine(ratings))
        assertEquals("🍿 100%", RatingBadges.emojiLine(listOf(Rating("popcorn", 100.0))))
        assertNull(RatingBadges.emojiLine(listOf(Rating("imdb", 0.0))))
    }

    @Test
    fun cardStylesKeepGoogleTvAvailableForLogoOnlyArt() {
        assertEquals(RatingsLayout.Backdrop, RatingBadges.layoutFor(CardStyle.GoogleTv, showRatings = true))
        assertEquals(RatingsLayout.Bar, RatingBadges.layoutFor(CardStyle.Poster, showRatings = true))
        assertEquals(RatingsLayout.Bar, RatingBadges.layoutFor(CardStyle.Landscape, showRatings = true))
        assertEquals(RatingsLayout.Backdrop, RatingBadges.layoutFor(CardStyle.GoogleTv, showRatings = false))
        assertNull(RatingBadges.layoutFor(CardStyle.Poster, showRatings = false))
        assertNull(RatingBadges.layoutFor(CardStyle.Landscape, showRatings = false))
    }

    @Test
    fun posterNamesDifferByLayoutAndStaySafeForTheProvider() {
        val ratings = listOf(Rating("imdb", 8.4))
        val bar = RatingBadges.posterFileName("movie", 155, "https://image.example/a.jpg", ratings, RatingsLayout.Bar)
        val corner = RatingBadges.posterFileName("movie", 155, "https://image.example/a.jpg", ratings, RatingsLayout.Backdrop)
        val logo = RatingBadges.posterFileName("movie", 155, "https://image.example/a.jpg", ratings, RatingsLayout.Backdrop, "/logo.png")
        assertTrue(bar != corner)
        assertTrue(corner != logo)
        assertTrue(RatingBadges.isSafeFileName(bar))
        assertTrue(RatingBadges.isSafeFileName(corner))
        assertTrue(RatingBadges.isSafeFileName(logo))
    }

    @Test
    fun cacheUsesDifferentTtlsForFoundAndMissingTitlesAndCapsEntries() {
        val file = File.createTempFile("ratings", ".json").apply { delete() }
        var now = 1_000_000L
        try {
            val cache = RatingsCache(file) { now }
            cache.load()
            cache.store(MediaType.Movie, listOf(1, 2), mapOf(1L to listOf(Rating("imdb", 7.0))))
            cache.save()
            val loaded = RatingsCache(file) { now }.apply { load() }
            assertFalse(loaded.needsFetch(MediaType.Movie, 1))
            assertFalse(loaded.needsFetch(MediaType.Movie, 2))
            assertEquals(listOf(Rating("imdb", 7.0)), loaded.ratings(MediaType.Movie, 1))
            assertTrue(loaded.ratings(MediaType.Movie, 2).isEmpty())

            now += RatingsCache.MISSING_TTL_MS
            assertFalse(loaded.needsFetch(MediaType.Movie, 1))
            assertTrue(loaded.needsFetch(MediaType.Movie, 2))
            now += RatingsCache.FOUND_TTL_MS - RatingsCache.MISSING_TTL_MS
            assertTrue(loaded.needsFetch(MediaType.Movie, 1))

            val bounded = RatingsCache(file) { now }
            bounded.load()
            bounded.store(MediaType.Tv, (1L..(RatingsCache.MAX_ENTRIES + 1L)).toList(), emptyMap())
            bounded.save()
            val reread = RatingsCache(file) { now }.apply { load() }
            assertEquals(RatingsCache.MAX_ENTRIES, reread.size)
        } finally {
            file.delete()
        }
    }

    @Test
    fun posterCacheRemovesTempsAndPrunesOldUnreferencedFilesToCapacity() {
        val directory = Files.createTempDirectory("poster-cache-").toFile()
        try {
            val temp = File(directory, "poster.tmp").apply { writeBytes(ByteArray(4)) }
            val oldest = File(directory, "old.jpg").apply { writeBytes(ByteArray(8)) }
            val recent = File(directory, "recent.jpg").apply { writeBytes(ByteArray(8)) }
            oldest.setLastModified(1_000)
            recent.setLastModified(2_000)
            assertEquals(1, RatingsPosters.cleanOrphanedTempFiles(directory))
            assertFalse(temp.exists())

            val freed = RatingsPosters.pruneToCapacity(directory, setOf("recent.jpg"), 8)
            assertEquals(8L, freed)
            assertFalse(oldest.exists())
            assertTrue(recent.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun fullScreenFadeIsAlwaysThereAndDeeperOnBrightPhotos() {
        val dark = RatingsPosters.fadeAlpha(FloatArray(144) { 0.1f })
        val bright = RatingsPosters.fadeAlpha(FloatArray(144) { 0.95f })
        assertEquals(90, dark)
        assertTrue(bright > dark)
        assertEquals(230, RatingsPosters.fadeAlpha(FloatArray(144) { 1f }))
    }

    @Test
    fun launcherTextShadeFollowsHowBrightThePhotoIs() {
        assertEquals(0, RatingsPosters.textScrimAlpha(FloatArray(144) { 0.2f }))
        val bright = RatingsPosters.textScrimAlpha(FloatArray(144) { 0.95f })
        val middling = RatingsPosters.textScrimAlpha(FloatArray(144) { 0.6f })
        assertTrue(middling in 1 until bright)
        assertEquals(185, RatingsPosters.textScrimAlpha(FloatArray(144) { 1f }))
        // A bright patch over a third of the area still counts, though the average is dark.
        assertTrue(RatingsPosters.textScrimAlpha(FloatArray(144) { if (it % 3 == 0) 0.95f else 0.1f }) > 0)
        assertEquals(0, RatingsPosters.textScrimAlpha(FloatArray(0)))
    }

    @Test
    fun posterRenderOutputCannotExceedItsRemainingDirectoryBudget() {
        val output = ByteArrayOutputStream()
        val bounded = BoundedOutputStream(output, 3)
        bounded.write(byteArrayOf(1, 2, 3))
        assertEquals(3, output.size())
        assertTrue(runCatching { bounded.write(4) }.exceptionOrNull() is IOException)
        assertEquals(3, output.size())
    }
}
