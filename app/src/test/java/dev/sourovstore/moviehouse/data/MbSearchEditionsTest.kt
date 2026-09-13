package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The owner's two screenshots, 2026-09-14, turned into tests.
 *
 * He searched "Game of Thrones" in both apps and got the same list of `[Hindi]` season
 * packs in ours. He searched "The Conjuring" in theirs and saw `The Conjuring [Hindi]`;
 * in ours the same row was missing until he typed the bracket and the word Hindi himself.
 *
 * One line caused both: the row was keyed on the title with the brackets stripped and
 * the season left on, then dropped if that key was already on screen. "gameofthroness8"
 * matched nothing we had and survived; "theconjuring" matched our TMDB film and was
 * thrown away.
 */
class MbSearchEditionsTest {

    private fun hit(title: String, id: String, year: String? = null, type: String = "movie") =
        MovieBoxClient.MbHit(
            subjectId = id, detailPath = "/detail/$id", title = title, year = year,
            poster = "https://example.com/$id.jpg", type = type, rating = null, overview = null,
            contentRating = "R",
        )

    /** What our own catalogue is already showing, normalised the way the screen does it. */
    private fun have(vararg titles: String) =
        titles.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it)) }.toSet()

    @Test
    fun `a Hindi edition of a film we already carry is kept`() {
        val cards = MovieBoxCards.cards(
            listOf(hit("The Conjuring [Hindi]", "9043363131703133096", "2013")),
            have("The Conjuring"),
        )
        assertEquals(1, cards.size)
        assertEquals("The Conjuring [Hindi]", cards[0].title)
    }

    @Test
    fun `every language edition survives, not just the first`() {
        val cards = MovieBoxCards.cards(
            listOf(
                hit("The Conjuring [Hindi]", "1", "2013"),
                hit("The Conjuring [Tamil]", "2", "2013"),
                hit("The Conjuring [Telugu]", "3", "2013"),
                hit("The Conjuring [Bengali]", "4", "2013"),
            ),
            have("The Conjuring"),
        )
        assertEquals(4, cards.size)
    }

    @Test
    fun `the plain edition of a film we already carry is still hidden`() {
        val cards = MovieBoxCards.cards(
            listOf(hit("The Conjuring", "6130398871043850488", "2013")),
            have("The Conjuring"),
        )
        assertTrue("our own record must win a true duplicate", cards.isEmpty())
    }

    @Test
    fun `an English season pack of a show we already carry is not a second card`() {
        val cards = MovieBoxCards.cards(
            listOf(hit("Game of Thrones S8", "2036860087691609120", "2019", "tv")),
            have("Game of Thrones"),
        )
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `the Hindi season pack is kept beside it`() {
        val cards = MovieBoxCards.cards(
            listOf(
                hit("Game of Thrones S8", "2036860087691609120", "2019", "tv"),
                hit("Game of Thrones [Hindi] S8", "5683555128238899472", "2019", "tv"),
            ),
            have("Game of Thrones"),
        )
        assertEquals(1, cards.size)
        assertEquals("Game of Thrones [Hindi] S8", cards[0].title)
    }

    @Test
    fun `two rows of the same edition still fold into one`() {
        val cards = MovieBoxCards.cards(
            listOf(
                hit("The Conjuring [Hindi]", "1", "2013"),
                hit("The Conjuring [Hindi]", "2", "2013"),
            ),
            have(),
        )
        assertEquals(1, cards.size)
    }

    @Test
    fun `two seasons of one dubbed show are two rows, not one`() {
        val cards = MovieBoxCards.cards(
            listOf(
                hit("The Last of Us [Hindi] S1", "1", "2023", "tv"),
                hit("The Last of Us [Hindi] S2", "2", "2025", "tv"),
            ),
            have(),
        )
        assertEquals(2, cards.size)
    }

    @Test
    fun `a season marker is not part of the work's name`() {
        assertEquals("Wednesday", MovieBoxCards.plainTitle("Wednesday S2"))
        assertEquals("Game of Thrones", MovieBoxCards.plainTitle("Game of Thrones [Hindi] S8"))
        assertEquals("The Conjuring 2", MovieBoxCards.plainTitle("The Conjuring 2 [Hindi]"))
    }

    @Test
    fun `the edition key separates languages and seasons but nothing else`() {
        assertEquals(
            MovieBoxCards.editionKey("The Conjuring [Hindi]"),
            MovieBoxCards.editionKey("The Conjuring  [hindi] "),
        )
        assertTrue(
            MovieBoxCards.editionKey("The Conjuring [Hindi]") !=
                MovieBoxCards.editionKey("The Conjuring [Tamil]")
        )
        assertTrue(
            MovieBoxCards.editionKey("The Last of Us [Hindi] S1") !=
                MovieBoxCards.editionKey("The Last of Us [Hindi] S2")
        )
    }
}
