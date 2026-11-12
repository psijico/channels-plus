package app.channelsplus

import app.channelsplus.catalog.MediaType
import app.channelsplus.tmdb.TmdbCardMetadata
import app.channelsplus.tmdb.TmdbCardMetadataCache
import app.channelsplus.tmdb.TmdbCardDetails
import app.channelsplus.tmdb.TmdbLogoCandidate
import app.channelsplus.tmdb.mapBounded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class TmdbCardMetadataTest {
    @Test
    fun metadataRequestsUseBoundedConcurrencyAndPreserveTitleOrder() {
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val result = mapBounded((1..12).toList(), maxConcurrency = 4) { value ->
            val now = active.incrementAndGet()
            peak.updateAndGet { old -> maxOf(old, now) }
            try {
                Thread.sleep(25)
                value * 2
            } finally {
                active.decrementAndGet()
            }
        }
        assertEquals((1..12).map { it * 2 }, result)
        assertTrue(peak.get() in 2..4)
    }

    @Test
    fun prefersEnglishLogoThenHighestVoteAverage() {
        assertEquals(
            "/english-high.png",
            TmdbCardMetadata.chooseLogo(
                listOf(
                    TmdbLogoCandidate("es", "/spanish.png", 9.9),
                    TmdbLogoCandidate("en", "/english-low.png", 5.0),
                    TmdbLogoCandidate("en", "/english-high.png", 8.1),
                ),
            ),
        )
        assertEquals(
            "/fr.png",
            TmdbCardMetadata.chooseLogo(listOf(TmdbLogoCandidate("fr", "/fr.png", 7.5), TmdbLogoCandidate(null, "/null.png", 6.0))),
        )
        assertNull(TmdbCardMetadata.chooseLogo(listOf(TmdbLogoCandidate("en", "https://bad/logo.png", 10.0))))
    }

    @Test
    fun extractsMovieAndTvUsAgeRatingsAndMovieRuntime() {
        val movie = TmdbCardMetadata.parseDetails(
            """{"runtime":121,"images":{"logos":[{"iso_639_1":"en","file_path":"/title.png","vote_average":8.2}]},"release_dates":{"results":[{"iso_3166_1":"CA","release_dates":[{"certification":"14A","type":3}]},{"iso_3166_1":"US","release_dates":[{"certification":"PG-13","type":3}]}]}}""",
            MediaType.Movie,
        )
        assertEquals(TmdbCardDetails("/title.png", 121, "PG-13"), movie)
        assertEquals("US_MV_PG_13", TmdbCardMetadata.contentRating(MediaType.Movie, movie?.usCertification)?.rating)

        val tv = TmdbCardMetadata.parseDetails(
            """{"episode_run_time":[44],"content_ratings":{"results":[{"iso_3166_1":"GB","rating":"15"},{"iso_3166_1":"US","rating":"TV-14"}]}}""",
            MediaType.Tv,
        )
        assertEquals(null, tv?.runtimeMinutes)
        assertEquals("TV-14", tv?.usCertification)
        assertEquals("US_TV_14", TmdbCardMetadata.contentRating(MediaType.Tv, tv?.usCertification)?.rating)
        assertNull(TmdbCardMetadata.contentRating(MediaType.Movie, "Not Rated"))
    }

    @Test
    fun mapsGenresAndOnlyRealReviewScores() {
        assertEquals(listOf("Action", "Science Fiction"), TmdbCardMetadata.genreNames(MediaType.Movie, listOf(28, 878, 999)))
        assertEquals(listOf("Action & Adventure", "Kids"), TmdbCardMetadata.genreNames(MediaType.Tv, listOf(10759, 10762)))
        assertEquals(82.5, TmdbCardMetadata.reviewPercent(8.25)!!, 0.001)
        assertNull(TmdbCardMetadata.reviewPercent(0.0))
        assertNull(TmdbCardMetadata.reviewPercent(11.0))
    }

    @Test
    fun metadataCacheUsesWeekForFoundLogoAndDayForMissingLogo() {
        val file = Files.createTempDirectory("tmdb-card-cache").resolve("metadata.json").toFile()
        try {
            var now = 1_000L
            val cache = TmdbCardMetadataCache(file) { now }
            cache.store(MediaType.Movie, 1, TmdbCardDetails("/logo.png", 100, "PG"))
            cache.store(MediaType.Movie, 2, TmdbCardDetails(runtimeMinutes = 90))
            cache.save()
            val loaded = TmdbCardMetadataCache(file) { now }.apply { load() }
            assertFalse(loaded.needsFetch(MediaType.Movie, 1))
            assertFalse(loaded.needsFetch(MediaType.Movie, 2))
            now += TmdbCardMetadataCache.MISSING_TTL_MS
            assertFalse(loaded.needsFetch(MediaType.Movie, 1))
            assertTrue(loaded.needsFetch(MediaType.Movie, 2))
            now += TmdbCardMetadataCache.FOUND_TTL_MS - TmdbCardMetadataCache.MISSING_TTL_MS
            assertTrue(loaded.needsFetch(MediaType.Movie, 1))
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }
}
