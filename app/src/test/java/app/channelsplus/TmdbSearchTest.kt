package app.channelsplus

import app.channelsplus.catalog.MediaType
import app.channelsplus.tmdb.TmdbSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbSearchTest {
    @Test fun parsesMoviesAndShowsWithTheirOwnTitleAndDateFields() {
        val results = TmdbSearch.parse(
            """{"results":[
                {"id":42,"media_type":"movie","title":"A Film","release_date":"2025-04-03","poster_path":"/film.jpg","overview":"Story","vote_average":7.25},
                {"id":73,"media_type":"tv","name":"A Series","first_air_date":"2024-02-01","poster_path":"/series.jpg"}
            ]}"""
        )
        assertEquals(2, results.size)
        assertEquals(MediaType.Movie, results[0].media)
        assertEquals("2025", results[0].year)
        assertEquals("Story", results[0].overview)
        assertEquals(MediaType.Tv, results[1].media)
        assertEquals("A Series", results[1].title)
        assertEquals("2024", results[1].year)
    }

    @Test fun ignoresPeopleInvalidIdsAndMissingTitles() {
        val results = TmdbSearch.parse(
            """{"results":[
                {"id":1,"media_type":"person","name":"Actor"},
                {"id":0,"media_type":"movie","title":"Invalid"},
                {"id":2,"media_type":"movie","title":" "},
                {"id":3,"media_type":"tv","title":"Wrong field"}
            ]}"""
        )
        assertEquals(emptyList<Any>(), results)
    }

    @Test fun rejectsNonPosterImagePaths() {
        val results = TmdbSearch.parse("""{"results":[{"id":3,"media_type":"movie","title":"Film","poster_path":"https://invalid"}]}""")
        assertNull(results.single().posterPath)
    }

    @Test fun malformedBodiesAreEmpty() {
        assertEquals(emptyList<Any>(), TmdbSearch.parse("not json"))
        assertEquals(emptyList<Any>(), TmdbSearch.parse("{}"))
    }
}
