package app.channelsplus

import app.channelsplus.catalog.Catalog
import app.channelsplus.catalog.MediaType
import app.channelsplus.catalog.RowSource
import app.channelsplus.data.CardStyle
import app.channelsplus.publish.CardArt
import app.channelsplus.tmdb.TmdbCatalog
import app.channelsplus.tmdb.TmdbTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbCatalogTest {
    @Test
    fun listsUseTheirEndpointAndMoviesAreLimitedToTheUs() {
        val movie = TmdbCatalog.request(RowSource.TmdbList(MediaType.Movie, "popular"), 2)!!
        assertEquals("/movie/popular", movie.path)
        assertEquals("2", movie.query["page"])
        assertEquals("US", movie.query["region"])
        assertNull(TmdbCatalog.request(RowSource.TmdbList(MediaType.Tv, "popular"), 1)!!.query["region"])
    }

    @Test
    fun trendingUsesTheWindow() {
        assertEquals("/trending/tv/week", TmdbCatalog.request(RowSource.Trending(MediaType.Tv, "week"), 1)!!.path)
    }

    @Test
    fun serviceRowsDiscoverByProviderInTheUs() {
        val request = TmdbCatalog.request(RowSource.Service(MediaType.Movie, "netflix"), 1)!!
        assertEquals("/discover/movie", request.path)
        assertEquals("8|1796", request.query["with_watch_providers"])
        assertEquals("US", request.query["watch_region"])
        assertEquals("flatrate", request.query["with_watch_monetization_types"])
    }

    @Test
    fun everyCatalogRowExceptSearchAndSportsHasARequest() {
        for (row in Catalog.rows) {
            val request = TmdbCatalog.request(row.source, 1)
            if (row.source == RowSource.Search || row.source == RowSource.Sports) assertNull(request) else assertEquals(true, request != null)
        }
    }

    @Test
    fun parsesMoviesAndShowsAndSkipsBrokenEntries() {
        val body = """
            {"results":[
              {"id":1,"title":"Movie A","overview":"o","poster_path":"/p.jpg","backdrop_path":"/b.jpg","vote_average":7.5,"release_date":"2024-05-01","genre_ids":[28,18]},
              {"id":2,"name":"Show B","first_air_date":"2019-01-02","poster_path":null},
              {"title":"No id"},
              {"id":3}
            ]}
        """.trimIndent()
        val titles = TmdbCatalog.parse(body, MediaType.Movie)
        assertEquals(listOf(1L, 2L), titles.map { it.id })
        assertEquals("Movie A", titles[0].title)
        assertEquals("2024", titles[0].year)
        assertEquals(listOf(28, 18), titles[0].genreIds)
        assertEquals("Show B", titles[1].title)
        assertEquals("2019", titles[1].year)
        assertNull(titles[1].posterPath)
    }

    @Test
    fun fieldsOfTheWrongTypeAreDroppedWithoutLosingTheRow() {
        val body = """
            {"results":[
              {"id":1,"title":"Kept","genre_ids":{"a":1},"vote_average":{"x":1},"overview":["not text"]},
              {"id":{"no":1},"title":"Bad id"},
              {"id":2,"title":{"no":1},"name":"Name instead","genre_ids":[12,"x",{"y":1}]},
              "not an object"
            ]}
        """.trimIndent()
        val titles = TmdbCatalog.parse(body, MediaType.Movie)
        assertEquals(listOf(1L, 2L), titles.map { it.id })
        assertEquals(emptyList<Int>(), titles[0].genreIds)
        assertEquals(0.0, titles[0].voteAverage, 0.0)
        assertEquals("", titles[0].overview)
        assertEquals("Name instead", titles[1].title)
        assertEquals(listOf(12), titles[1].genreIds)
    }

    @Test
    fun aReplyWithoutAResultsListFailsInsteadOfEmptyingTheRow() {
        for (body in listOf("""{"status_message":"down"}""", """{"results":{"id":1}}""", "[]", "null")) {
            assertTrue(body, runCatching { TmdbCatalog.parse(body, MediaType.Tv) }.isFailure)
        }
        assertEquals(emptyList<TmdbTitle>(), TmdbCatalog.parse("""{"results":[]}""", MediaType.Tv))
    }

    @Test
    fun readsOnlyRealImdbIds() {
        assertEquals("tt0468569", TmdbCatalog.parseImdbId("""{"imdb_id":"tt0468569"}"""))
        assertNull(TmdbCatalog.parseImdbId("""{"imdb_id":""}"""))
        assertNull(TmdbCatalog.parseImdbId("""{"imdb_id":"nm123"}"""))
        assertNull(TmdbCatalog.parseImdbId("not json"))
    }

    @Test
    fun artFollowsTheCardStyle() {
        val title = TmdbTitle(1, MediaType.Movie, "T", "", "/p.jpg", "/b.jpg", 0.0, null)
        assertEquals("https://image.tmdb.org/t/p/w500/p.jpg", CardArt.uri(title, CardStyle.Poster))
        assertEquals("https://image.tmdb.org/t/p/w780/b.jpg", CardArt.uri(title, CardStyle.Landscape))
        assertEquals("https://image.tmdb.org/t/p/w1280/b.jpg", CardArt.uri(title, CardStyle.GoogleTv))
        assertNull(CardArt.uri(title.copy(backdropPath = null), CardStyle.GoogleTv))
    }
}
