package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The full detail page for a title only the origin library carries.
 *
 * The owner asked why those pages show so much less than ours. They were built from a
 * search row; this is the detail answer, which carries the rest. The JSON below is
 * trimmed from the real answer for The Conjuring (6130398871043850488) and Game of
 * Thrones (2036860087691609120), read live on 2026-09-14.
 */
@RunWith(RobolectricTestRunner::class)
class MbOriginDetailTest {

    private val film = JSONObject(
        """
        {"subjectId":"6130398871043850488","subjectType":1,"title":"The Conjuring",
         "description":"Paranormal investigators Ed and Lorraine Warren work to help a family.",
         "releaseDate":"2013-07-19","duration":"1h 52m","durationSeconds":6720,
         "genre":"Horror, Mystery, Thriller","countryName":"United States",
         "language":"English, Latin","imdbRatingValue":"7.5","contentRating":"R",
         "subtitles":"English,Filipino,Indonesian","aka":"","viewers":2589,"seNum":0,
         "stills":{"url":"https://example/still.jpg"},
         "trailer":{"VideoAddress":{"url":"https://example/b164fbfb.mp4","duration":21}},
         "staffList":[
           {"staffType":2,"name":"James Wan","character":"Director","avatarUrl":"https://example/w.jpg"},
           {"staffType":1,"name":"Patrick Wilson","character":"Ed Warren","avatarUrl":"https://example/p.jpg"},
           {"staffType":1,"name":"Vera Farmiga","character":"Lorraine Warren","avatarUrl":""}]}
        """.trimIndent()
    )

    private val series = JSONObject(
        """
        {"subjectId":"2036860087691609120","subjectType":2,"title":"Game of Thrones",
         "description":"Nine noble families fight for control over the lands of Westeros.",
         "releaseDate":"2011-04-17","duration":"","durationSeconds":0,
         "genre":"Action, Adventure, Drama","countryName":"United States","language":"English",
         "imdbRatingValue":"9.2","contentRating":"TV-MA","subtitles":"","aka":"","viewers":0,
         "seNum":8,"stills":null,"staffList":[]}
        """.trimIndent()
    )

    @Test
    fun `a film detail carries everything the search row did not`() {
        val d = MovieBoxMobile.detailFrom("6130398871043850488", film)!!
        assertEquals("The Conjuring", d.title)
        assertEquals(112, d.runtimeMinutes)                       // 6720s = 1h52m
        assertEquals(7.5, d.imdbRating!!, 0.001)
        assertEquals("R", d.certificate)
        assertEquals(listOf("Horror", "Mystery", "Thriller"), d.genres)
        assertEquals(listOf("English", "Latin"), d.languages)
        assertEquals(listOf("English", "Filipino", "Indonesian"), d.subtitleLanguages)
        assertEquals("United States", d.country)
        assertEquals(2589, d.viewers)
        assertEquals("https://example/still.jpg", d.still)
    }

    @Test
    fun `cast and crew are separated by their own staffType`() {
        val d = MovieBoxMobile.detailFrom("6130398871043850488", film)!!
        assertEquals(listOf("Patrick Wilson", "Vera Farmiga"), d.cast.map { it.name })
        assertEquals("Ed Warren", d.cast[0].role)
        assertEquals(listOf("James Wan"), d.crew.map { it.name })
        assertEquals("Director", d.crew[0].role)
    }

    @Test
    fun `a series reports no runtime rather than a wrong one`() {
        // durationSeconds is 0 on every series: the number belongs to an episode, not the
        // show, and reporting 0 minutes on the page would be worse than reporting nothing.
        val d = MovieBoxMobile.detailFrom("2036860087691609120", series)!!
        assertNull(d.runtimeMinutes)
        assertEquals(8, d.seasonCount)
        assertEquals(9.2, d.imdbRating!!, 0.001)
    }

    @Test
    fun `blank and missing fields come back empty and never as the string null`() {
        val d = MovieBoxMobile.detailFrom("2036860087691609120", series)!!
        assertTrue(d.subtitleLanguages.isEmpty())
        assertTrue(d.alsoKnownAs.isEmpty())
        assertTrue(d.still.isEmpty())          // "stills": null
        assertTrue(d.cast.isEmpty())
        assertTrue(d.crew.isEmpty())
    }

    @Test
    fun `nothing is returned for an answer with no title in it`() {
        assertNull(MovieBoxMobile.detailFrom("1", null))
        assertNull(MovieBoxMobile.detailFrom("1", JSONObject("""{"subjectId":"1"}""")))
    }

    /**
     * The important one.
     *
     * Their detail answer carries a `trailer.VideoAddress.url` that looks perfectly
     * usable. It is the same 21-second file on every title in the library — verified on
     * 2026-09-14 across forty subjects from fourteen unrelated titles, one distinct URL
     * between them. It is their app's own promotion. Reading it would put one identical
     * clip behind a Trailer button on every page, which is exactly the failure the owner
     * ruled out: one title's video must never appear inside another title.
     *
     * So [MovieBoxMobile.Detail] has no trailer field at all. If somebody adds one, this
     * test is where they should have to explain themselves first.
     */
    @Test
    fun `the origin trailer is never read, because it is the same clip for every title`() {
        val fields = MovieBoxMobile.Detail::class.java.declaredFields.map { it.name.lowercase() }
        assertTrue(
            "a trailer field reappeared on the origin detail: see this test",
            fields.none { it.contains("trailer") || it.contains("video") },
        )
    }
}
