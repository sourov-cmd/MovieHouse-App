package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The catalogue side of MovieBox: the request body their list endpoint accepts, the row
 * definitions the gateway hands down, and the adult classification a card carries.
 *
 * The two body rules are not style choices, they are measured refusals (2026-09-12):
 * perPage 21 answers HTTP 400 LIMIT_EXCEED "up to 20", and sending "genre":"" returns a
 * page with no items at all while omitting the field returns the whole section.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxCatalogueTest {

    private fun hit(
        title: String = "A Film",
        genres: List<String> = emptyList(),
        restrictKid: Boolean = false,
        rating: String? = null,
        year: String? = "2024",
        // Distinct per title+year by default: one answer never lists two different works
        // under one subjectId, and cards() folds a repeated id on purpose (measured
        // 2026-09-16, one id twice in their Latest feed). "123" stays for the id tests.
        subjectId: String = "123-" + title.hashCode() + "-" + (year ?: ""),
    ) = MovieBoxClient.MbHit(
        subjectId = subjectId, detailPath = "/detail/a", title = title, year = year,
        poster = "https://p/a.jpg", type = "movie", rating = 7.0, overview = null,
        genres = genres, country = "India", restrictKid = restrictKid, contentRating = rating,
    )

    // ---------------- list body

    @Test
    fun perPageNeverExceedsTwenty() {
        val body = JSONObject(MovieBoxMobile.listBody(1, "", 1, 40))
        assertEquals(20, body.getInt("perPage"))
    }

    @Test
    fun blankGenreIsOmittedNotSentEmpty() {
        val body = JSONObject(MovieBoxMobile.listBody(1, "  ", 1, 20))
        assertFalse(body.has("genre"))
        assertFalse(body.has("channelId"))
        assertEquals(1, body.getInt("subjectType"))
    }

    @Test
    fun realGenreIsSent() {
        val body = JSONObject(MovieBoxMobile.listBody(2, "Erotic", 3, 20))
        assertEquals("Erotic", body.getString("genre"))
        assertEquals(3, body.getInt("page"))
    }

    @Test
    fun pageIsNeverZero() {
        assertEquals(1, JSONObject(MovieBoxMobile.listBody(1, "", 0, 20)).getInt("page"))
    }

    // ---------------- rails from the recipe

    @Test
    fun railsFallBackWhenRecipeCarriesNone() {
        val rails = MovieBoxClient.railsOf(JSONObject("{}"))
        assertTrue(rails.isNotEmpty())
        // Nothing from the extra catalogue is on home any more: home is the gateway's own.
        assertTrue(rails.none { it.onHome })
        assertTrue(rails.any { it.adult })
        // Their sections 4 (audiobooks) and 5 (nursery rhymes) have nothing playable and
        // must not be offered by any build, fallback included.
        assertTrue(rails.none { it.subjectType == 4 || it.subjectType == 5 })
        // Real anime is a genre on their film and series sections.
        assertTrue(rails.any { it.genre == "Anime" && it.extra })
    }

    @Test
    fun aSliceKnowsWhichOfOurCategoriesItFills() {
        val rails = MovieBoxClient.railsOf(
            JSONObject(
                """{"rails":[{"id":"mb-m-action","title":"Action","subjectType":1,"genre":"Action",
                   "mapType":"movie","mapGenre":28},{"id":"mb-anime","title":"Anime","subjectType":1,
                   "genre":"Anime","extra":true}]}"""
            )
        )
        assertEquals("movie", rails[0].mapType)
        assertEquals(28, rails[0].mapGenre)
        assertFalse(rails[0].extra)
        // A slice we own no category for is a category of its own and maps to nothing.
        assertTrue(rails[1].extra)
        assertEquals("", rails[1].mapType)
        assertEquals(0, rails[1].mapGenre)
    }

    @Test
    fun deadSectionsAreDroppedEvenWhenARecipeStillListsThem() {
        val rails = MovieBoxClient.railsOf(
            JSONObject(
                """{"rails":[{"id":"mb-anime","title":"Anime","subjectType":4},
                   {"id":"mb-kids","title":"Kids","subjectType":5},
                   {"id":"mb-m","title":"Films","subjectType":1}]}"""
            )
        )
        assertEquals(listOf("mb-m"), rails.map { it.id })
    }

    @Test
    fun recipeRailsWin() {
        val rails = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"mb-x","title":"Fresh","subjectType":2,"genre":"Action"}]}""")
        )
        assertEquals(1, rails.size)
        assertEquals("mb-x", rails[0].id)
        assertEquals("Fresh", rails[0].title)
        assertEquals(2, rails[0].subjectType)
        assertEquals("Action", rails[0].genre)
        assertFalse(rails[0].onHome)
        assertFalse(rails[0].adult)
    }

    @Test
    fun everySliceIsOffHomeUnlessTheRecipeAsksForIt() {
        val off = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"a","title":"Erotic","subjectType":1,"genre":"Erotic","adult":true}]}""")
        )
        assertFalse(off[0].onHome)
        val plain = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"b","title":"Action","subjectType":1,"genre":"Action"}]}""")
        )
        assertFalse(plain[0].onHome)
    }

    @Test
    fun railsWithoutIdTitleOrSectionAreIgnored() {
        val rails = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"title":"No id","subjectType":1},{"id":"b","subjectType":1},
                {"id":"c","title":"No section"},{"id":"d","title":"Good","subjectType":2}]}""")
        )
        assertEquals(listOf("d"), rails.map { it.id })
    }

    // ---------------- adult classification

    @Test
    fun adultGenreOfTheirsCounts() {
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("Erotic", "Drama"))))
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("hot"))))
    }

    @Test
    fun romanceAloneIsNotAdult() {
        assertFalse(MovieBoxCards.isAdult(hit(genres = listOf("Romance", "Drama"))))
    }

    @Test
    fun theirKidRestrictionIsMatureNotPornographyAndNeitherIsACertificate() {
        // restrictKid stopped deciding `adult` on 2026-09-16, on a measurement: MovieBox
        // sets restrictKid=1 on plainly mainstream titles — Vinaya Vidheya Rama [Hindi]
        // (Action/Drama) carries it while the same film's plain edition carries 0 — so it
        // was stamping 18+ badges on ordinary dubbed films (the owner's report #10).
        // It still gates Family Mode through `mature`. The 18+ decision rests on the
        // gateway's published index and MovieBox's own adult genres/shelves.
        assertFalse(MovieBoxCards.isAdult(hit(restrictKid = true)))
        assertTrue(MovieBoxCards.card(hit(restrictKid = true)).mature)
        assertFalse(MovieBoxCards.card(hit(restrictKid = true)).adult)
        // The owner reported this on 2026-09-12: ordinary series carrying TV-MA or R were
        // being stamped 18+ and pushed into the 18+ category. An adults-only certificate
        // means an adult audience, which is Family Mode's business, not the 18+ category's.
        assertFalse(MovieBoxCards.isAdult(hit(rating = "R")))
        assertFalse(MovieBoxCards.isAdult(hit(rating = "tv-ma")))
        assertFalse(MovieBoxCards.isAdult(hit(rating = "PG-13")))
        assertTrue(MovieBoxCards.card(hit(rating = "R")).mature)
        assertFalse(MovieBoxCards.card(hit(rating = "R")).adult)
    }

    @Test
    fun aRowKnownToBeAdultMarksEveryTitleInIt() {
        // Their Erotic listing returns titles filed under plain genres too; the row it
        // came from is their classification and outranks the per-title fields.
        assertTrue(MovieBoxCards.isAdult(hit(genres = listOf("Romance")), fromAdultRail = true))
    }

    // ---------------- cards

    @Test
    fun cardCarriesMovieBoxIdentityAndNegativePlaceholder() {
        val c = MovieBoxCards.card(hit(subjectId = "123"))
        assertEquals(MovieBoxCards.idFor("123"), c.id)
        assertTrue(c.id < 0)
        assertTrue(c.isMovieBox)
        assertEquals("123", c.mbId)
        assertEquals("/detail/a", c.mbPath)
        assertEquals(null, c.cert)
    }

    @Test
    fun adultCardIsBlurredByFamilyMode() {
        val c = MovieBoxCards.card(hit(genres = listOf("Erotic")))
        assertTrue(c.adult)
        assertTrue(c.mature)
    }

    @Test
    fun cleanCardIsNotMarked() {
        val c = MovieBoxCards.card(hit(genres = listOf("Action")))
        assertFalse(c.adult)
        assertFalse(c.mature)
    }

    @Test
    fun theirCertificateIsPassedThroughUnchanged() {
        assertEquals("R", MovieBoxCards.card(hit(rating = "R")).cert)
    }

    @Test
    fun titlesAlreadyOnScreenAreSkipped() {
        val hits = listOf(hit("Alpha"), hit("Beta"), hit("Gamma"))
        val cards = MovieBoxCards.cards(hits, have = setOf(MovieBoxCards.norm("Beta")))
        assertEquals(listOf("Alpha", "Gamma"), cards.map { it.title })
    }

    @Test
    fun ourOwnCopyOfATitleWinsEvenWhenTheirsCarriesTheirTags() {
        // "Mandaadi[CAM]" and "Mandaadi" are the same film; ours is the one on screen.
        val cards = MovieBoxCards.cards(
            listOf(hit("Mandaadi[CAM]")), have = setOf(MovieBoxCards.norm("Mandaadi"))
        )
        assertTrue(cards.isEmpty())
    }

    @Test
    fun oneSubjectAlwaysGetsTheSameIdAndTwoSubjectsDoNotShareOne() {
        assertEquals(MovieBoxCards.idFor("2237794012843369344"), MovieBoxCards.idFor("2237794012843369344"))
        assertTrue(MovieBoxCards.idFor("2237794012843369344") != MovieBoxCards.idFor("2261339428897654528"))
        val ids = (1..500).map { MovieBoxCards.idFor("22617394128976545" + it) }
        assertEquals(500, ids.toSet().size)
        assertTrue(ids.all { it < 0 })
    }

    @Test
    fun sameTitleAndYearTwiceCollapsesButADifferentYearDoesNot() {
        val hits = listOf(hit("Animal", year = "2023"), hit("Animal", year = "2023"), hit("Animal", year = "2014"))
        val cards = MovieBoxCards.cards(hits)
        assertEquals(2, cards.size)
    }

    @Test
    fun everyTitleInAnAdultRowIsMarked() {
        val cards = MovieBoxCards.cards(listOf(hit("X", genres = listOf("Romance"))), fromAdultRail = true)
        assertTrue(cards.single().adult)
    }
}
