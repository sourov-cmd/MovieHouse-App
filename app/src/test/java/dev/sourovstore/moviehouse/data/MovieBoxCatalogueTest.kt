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
    ) = MovieBoxClient.MbHit(
        subjectId = "123", detailPath = "/detail/a", title = title, year = year,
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
        assertTrue(rails.any { it.subjectType == 1 && it.onHome })
        // Adult rows exist but are never on home.
        assertTrue(rails.any { it.adult })
        assertTrue(rails.filter { it.adult }.none { it.onHome })
    }

    @Test
    fun recipeRailsWin() {
        val rails = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"mb-x","title":"Fresh","subjectType":4,"genre":"Action"}]}""")
        )
        assertEquals(1, rails.size)
        assertEquals("mb-x", rails[0].id)
        assertEquals("Fresh", rails[0].title)
        assertEquals(4, rails[0].subjectType)
        assertEquals("Action", rails[0].genre)
        assertTrue(rails[0].onHome)
        assertFalse(rails[0].adult)
    }

    @Test
    fun adultRailFromRecipeStaysOffHomeUnlessAsked() {
        val off = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"a","title":"Erotic","subjectType":1,"genre":"Erotic","adult":true}]}""")
        )
        assertFalse(off[0].onHome)
        val on = MovieBoxClient.railsOf(
            JSONObject("""{"rails":[{"id":"a","title":"E","subjectType":1,"adult":true,"home":true}]}""")
        )
        assertTrue(on[0].onHome)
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
    fun theirKidRestrictionAndCertificateCount() {
        assertTrue(MovieBoxCards.isAdult(hit(restrictKid = true)))
        assertTrue(MovieBoxCards.isAdult(hit(rating = "R")))
        assertTrue(MovieBoxCards.isAdult(hit(rating = "tv-ma")))
        assertFalse(MovieBoxCards.isAdult(hit(rating = "PG-13")))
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
        val c = MovieBoxCards.card(hit(), -1_000_000)
        assertEquals(-1_000_000, c.id)
        assertTrue(c.isMovieBox)
        assertEquals("123", c.mbId)
        assertEquals("/detail/a", c.mbPath)
        assertEquals(null, c.cert)
    }

    @Test
    fun adultCardIsBlurredByFamilyMode() {
        val c = MovieBoxCards.card(hit(genres = listOf("Erotic")), -5)
        assertTrue(c.adult)
        assertTrue(c.mature)
    }

    @Test
    fun cleanCardIsNotMarked() {
        val c = MovieBoxCards.card(hit(genres = listOf("Action")), -5)
        assertFalse(c.adult)
        assertFalse(c.mature)
    }

    @Test
    fun theirCertificateIsPassedThroughUnchanged() {
        assertEquals("R", MovieBoxCards.card(hit(rating = "R"), -5).cert)
    }

    @Test
    fun idsWalkDownwardsAndTitlesAlreadyOnScreenAreSkipped() {
        val hits = listOf(hit("Alpha"), hit("Beta"), hit("Gamma"))
        val cards = MovieBoxCards.cards(hits, seed = -2_000, have = setOf(MovieBoxCards.norm("Beta")))
        assertEquals(listOf("Alpha", "Gamma"), cards.map { it.title })
        assertEquals(listOf(-2_000, -2_001), cards.map { it.id })
    }

    @Test
    fun sameTitleAndYearTwiceCollapsesButADifferentYearDoesNot() {
        val hits = listOf(hit("Animal", year = "2023"), hit("Animal", year = "2023"), hit("Animal", year = "2014"))
        val cards = MovieBoxCards.cards(hits, seed = -1)
        assertEquals(2, cards.size)
    }

    @Test
    fun everyTitleInAnAdultRowIsMarked() {
        val cards = MovieBoxCards.cards(listOf(hit("X", genres = listOf("Romance"))), -1, fromAdultRail = true)
        assertTrue(cards.single().adult)
    }
}
