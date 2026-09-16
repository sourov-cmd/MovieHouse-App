package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadStarter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What has to hold for a MovieBox title to behave like any other title.
 *
 * Every fixture here is a copy of something the live API really answered on 2026-09-12 —
 * the `dubs` array is Mandaadi's own, ids and all — because a test written against an
 * imagined shape proves only that the imagination is consistent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxParityTest {

    private fun hit(
        id: String = "1",
        title: String = "A Film",
        genres: List<String> = listOf("Drama"),
        rating: String? = "",
        kid: Boolean = false,
        type: Int = 1,
    ) = MovieBoxClient.MbHit(
        subjectId = id, detailPath = "a-film", title = title, year = "2024",
        poster = "https://x/y.jpg", type = if (type == 2) "tv" else "movie",
        rating = 7.0, overview = null, genres = genres, country = "IN",
        restrictKid = kid, contentRating = rating, subjectType = type,
    )

    // ------------------------------------------------------------------ audio

    @Test
    fun `every language edition is offered, original audio first`() {
        val json = JSONObject(
            """
            {"dubs":[
              {"subjectId":"957873460620018352","lanName":"Tamil dub","lanCode":"ta","original":false},
              {"subjectId":"2237794012843369344","lanName":"Original Audio","lanCode":"ta","original":true}
            ]}
            """.trimIndent()
        )
        val dubs = MovieBoxMobile.dubsFrom(json)
        assertEquals(2, dubs.size)
        assertEquals("2237794012843369344", dubs[0].subjectId)
        assertTrue(dubs[0].original)
        assertEquals("Tamil dub", dubs[1].name)
    }

    @Test
    fun `a title with no dubs block yields no editions and never throws`() {
        assertTrue(MovieBoxMobile.dubsFrom(JSONObject("""{"title":"x"}""")).isEmpty())
        assertTrue(MovieBoxMobile.dubsFrom(null).isEmpty())
    }

    @Test
    fun `an edition listed twice is offered once`() {
        val json = JSONObject(
            """{"dubs":[{"subjectId":"7","lanName":"Hindi dub"},{"subjectId":"7","lanName":"Hindi dub"}]}"""
        )
        assertEquals(1, MovieBoxMobile.dubsFrom(json).size)
    }

    @Test
    fun `an edition with no language name still gets one`() {
        val json = JSONObject("""{"dubs":[{"subjectId":"7","lanCode":"hi"}]}""")
        assertEquals("hi", MovieBoxMobile.dubsFrom(json)[0].name)
    }

    // ------------------------------------------------ the published adult index

    @Test
    fun `the index is read in both directions`() {
        val (adult, safe, version) = MovieBoxAdult.parse(
            """{"version":4,"adult":["111","222"],"safe":["333"]}"""
        )
        assertEquals(setOf("111", "222"), adult)
        assertEquals(setOf("333"), safe)
        assertEquals(4, version)
    }

    @Test
    fun `rubbish in place of the index changes nothing`() {
        val (adult, safe, version) = MovieBoxAdult.parse("not json at all")
        assertTrue(adult.isEmpty())
        assertTrue(safe.isEmpty())
        assertEquals(0, version)
    }

    // ------------------------------------------------------------ the kill switch

    @Test
    fun `an empty rails list means no shelves, a missing one means the defaults`() {
        assertTrue(MovieBoxClient.railsOf(JSONObject("""{"rails":[]}""")).isEmpty())
        assertTrue(MovieBoxClient.railsOf(JSONObject("{}")).isNotEmpty())
    }

    // ---------------------------------------------------------------- adult rule

    @Test
    fun `MovieBox's own adult genres are adult`() {
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("Erotic", "Romance"))))
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("Hot"))))
        assertFalse(MovieBoxCards.isAdult(hit(genres = listOf("Romance"))))
    }

    @Test
    fun `a row from an adult shelf is adult whatever its fields say`() {
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("Romance")), fromAdultRail = true))
    }

    @Test
    fun `their kid flag means mature, and a certificate is a rating - neither is pornography`() {
        // Changed on 2026-09-16 on a measurement: restrictKid=1 sits on mainstream titles
        // (Vinaya Vidheya Rama [Hindi], Action/Drama) and was stamping 18+ badges on
        // ordinary dubbed films — the owner's report #10. It sets `mature` now, like the
        // certificates below; the 18+ decision rests on the published index and MovieBox's
        // own adult genres and shelves.
        assertFalse(MovieBoxCards.isAdult(hit(kid = true)))
        assertTrue(MovieBoxCards.card(hit(kid = true)).mature)
        // Changed on 2026-09-12 on the owner's report: "TV-MA" and "R" mean an adult
        // audience. Treating them as 18+ put ordinary series into the 18+ category and
        // stamped an 18+ badge on them. They set `mature`, which is Family Mode's business.
        assertFalse(MovieBoxCards.isAdult(hit(rating = "TV-MA")))
        assertFalse(MovieBoxCards.isAdult(hit(rating = "PG-13")))
        assertTrue(MovieBoxCards.card(hit(rating = "TV-MA")).mature)
    }

    // -------------------------------------------------------------- unrated rule

    @Test
    fun `a title nobody has rated is marked unrated, and a rated one is not`() {
        assertTrue(MovieBoxCards.isUnrated(hit(rating = "")))
        assertTrue(MovieBoxCards.isUnrated(hit(rating = null)))
        assertFalse(MovieBoxCards.isUnrated(hit(rating = "PG")))
        // Their kids section is itself a published rating.
        assertFalse(MovieBoxCards.isUnrated(hit(rating = "", type = 5)))
        // Adult is not "unrated": it is rated, by them, as adult.
        assertFalse(MovieBoxCards.isUnrated(hit(genres = listOf("Erotic"))))
    }

    @Test
    fun `the card carries both flags to the screen`() {
        val c = MovieBoxCards.card(hit(genres = listOf("Erotic")), -5, false)
        assertTrue(c.adult)
        assertFalse(c.unrated)
        assertEquals("moviebox", c.source)
        val d = MovieBoxCards.card(hit(), -6, false)
        assertFalse(d.adult)
        assertTrue(d.unrated)
    }

    // ------------------------------------------------------------- title cleanup

    @Test
    fun `MovieBox's own edition tags come off before a TMDB match is attempted`() {
        assertEquals("Mandaadi", MovieBoxCards.plainTitle("Mandaadi[CAM]"))
        assertEquals("Obsession", MovieBoxCards.plainTitle("Obsession [Hindi]"))
        assertEquals("Mandaadi", MovieBoxCards.plainTitle("Mandaadi [Tamil][CAM]"))
        assertEquals("Interstellar", MovieBoxCards.plainTitle("Interstellar"))
    }

    // ----------------------------------------------------------------- downloads

    @Test
    fun `a MovieBox download is filed under MovieBox's own id, not a run-time placeholder`() {
        val a = DownloadMeta(title = "X", type = "movie", tmdbId = -2_000_040, mbId = "12345")
        val b = DownloadMeta(title = "X", type = "movie", tmdbId = -9_999_999, mbId = "12345")
        assertEquals(
            DownloadStarter.idFor(a, 1080, "hi"),
            DownloadStarter.idFor(b, 1080, "hi"),
        )
        assertEquals("mh:movie:mb12345:0:0:1080:hi", DownloadStarter.idFor(a, 1080, "hi"))
    }

    @Test
    fun `a TMDB download keeps the id it has always had`() {
        val m = DownloadMeta(title = "X", type = "tv", tmdbId = 1399, season = 2, episode = 4)
        assertEquals("mh:tv:1399:2:4:720:def", DownloadStarter.idFor(m, 720, ""))
    }

    @Test
    fun `quality and language still separate two downloads of the same episode`() {
        val m = DownloadMeta(title = "X", type = "tv", tmdbId = 0, mbId = "77", season = 1, episode = 3)
        assertTrue(DownloadStarter.idFor(m, 1080, "hi") != DownloadStarter.idFor(m, 480, "hi"))
        assertTrue(DownloadStarter.idFor(m, 1080, "hi") != DownloadStarter.idFor(m, 1080, "ta"))
    }
}
