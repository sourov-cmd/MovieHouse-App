package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One work, one card on a browsing shelf — the owner's screenshots of 2026-09-16, as tests.
 *
 * Measured that day on MovieBox's live Latest feed: Prince of Mollywood appeared six times
 * in one shelf run — plain, [Hindi], [Tamil], [Malayalam], [Kannada], [Telugu] — with one
 * poster, and the card's truncated title made all six read identically. One subjectId also
 * appeared twice outright. And between the ordinary rows sat titles MovieBox itself files
 * as adult (a hentai series, Nurse Abi) which their own app never puts on a general shelf.
 *
 * So a shelf folds editions into one card (the plain original wins the slot), repeats of
 * one subject are dropped, and adult titles are routed to the adult tab rather than shown.
 * Search is the one place editions stay separate — a typed "[Hindi]" must find its edition.
 */
class MbOneWorkOneCardTest {

    private fun hit(
        title: String, id: String, year: String? = "2026",
        genres: List<String> = emptyList(), kid: Boolean = false, type: String = "tv",
    ) = MovieBoxClient.MbHit(
        subjectId = id, detailPath = "/detail/$id", title = title, year = year,
        poster = "https://example.com/$id.jpg", type = type, rating = null, overview = null,
        genres = genres, restrictKid = kid, subjectType = if (type == "tv") 2 else 1,
    )

    private val mollywood = listOf(
        hit("Prince of Mollywood [Hindi]", "8195614084251934216"),
        hit("Prince of Mollywood [Tamil]", "2"),
        hit("Prince of Mollywood", "3"),
        hit("Prince of Mollywood [Malayalam]", "4"),
        hit("Prince of Mollywood [Kannada]", "5"),
        hit("Prince of Mollywood [Telugu]", "6"),
    )

    @Test
    fun `a shelf shows one work once, and the plain original takes the slot`() {
        val cards = MovieBoxCards.cards(mollywood, collapseEditions = true)
        assertEquals(1, cards.size)
        // The plain edition arrived third and still won the slot from [Hindi].
        assertEquals("Prince of Mollywood", cards[0].title)
        assertEquals("3", cards[0].mbId)
    }

    @Test
    fun `without a plain edition the feed's own first pick keeps the slot`() {
        val cards = MovieBoxCards.cards(mollywood.filter { it.title != "Prince of Mollywood" }, collapseEditions = true)
        assertEquals(1, cards.size)
        assertEquals("Prince of Mollywood [Hindi]", cards[0].title)
    }

    @Test
    fun `search keeps every edition separate`() {
        val cards = MovieBoxCards.cards(mollywood)
        assertEquals(6, cards.size)
    }

    @Test
    fun `season packs are different things to watch and keep their own slots`() {
        val cards = MovieBoxCards.cards(
            listOf(hit("Wednesday S1", "1"), hit("Wednesday S2", "2"), hit("Wednesday S2 [Hindi]", "3")),
            collapseEditions = true,
        )
        assertEquals(2, cards.size)
        assertEquals(listOf("Wednesday S1", "Wednesday S2"), cards.map { it.title })
    }

    @Test
    fun `the same subject twice in one answer is one card, on a shelf and in search`() {
        // Measured 2026-09-16: one subjectId arrived twice in their Latest movies feed.
        val twice = listOf(hit("Alipin", "7947227673028708824"), hit("Alipin", "7947227673028708824"))
        assertEquals(1, MovieBoxCards.cards(twice, collapseEditions = true).size)
        assertEquals(1, MovieBoxCards.cards(twice).size)
    }

    @Test
    fun `an edition of a work the screen already shows stays folded away on a shelf`() {
        val have = setOf(MovieBoxCards.norm(MovieBoxCards.plainTitle("Prince of Mollywood")))
        val cards = MovieBoxCards.cards(
            listOf(hit("Prince of Mollywood [Telugu]", "6")), have, collapseEditions = true,
        )
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `what MovieBox files as adult never sits on a general shelf`() {
        // Their own record for these, measured 2026-09-16: genre Erotic/Hot. (The hentai
        // and UllU cases carry no adult genre and are the published index's business —
        // see MovieBoxAdult.)
        val rows = listOf(
            hit("Ordinary Show", "10"),
            hit("Nurse Abi", "3470159623624296088", genres = listOf("Hot", "Romance"), kid = true, type = "movie"),
        )
        val shelf = MovieBoxCards.cards(rows, collapseEditions = true, kinds = MbIdentity.Kind.entries.toSet())
        assertEquals(listOf("Ordinary Show"), shelf.map { it.title })
        // On the adult tab it is shown, marked.
        val adultShelf = MovieBoxCards.cards(rows, fromAdultRail = true, kinds = MbIdentity.Kind.entries.toSet())
        assertTrue(adultShelf.all { it.adult })
        // And in search it appears only when the viewer's own 18+ switch says so.
        assertEquals(listOf("Ordinary Show"), MovieBoxCards.cards(rows, kinds = MbIdentity.Kind.entries.toSet()).map { it.title })
        assertEquals(2, MovieBoxCards.cards(rows, adultAllowed = true, kinds = MbIdentity.Kind.entries.toSet()).size)
    }

    @Test
    fun `a mainstream dub with restrictKid stays on the shelf, unbadged`() {
        // Vinaya Vidheya Rama [Hindi]: restrictKid=1, genre Action/Drama — mainstream.
        val vvr = hit("Vinaya Vidheya Rama [Hindi]", "698672254636409016",
            genres = listOf("Action", "Drama"), kid = true, type = "movie")
        val cards = MovieBoxCards.cards(listOf(vvr), collapseEditions = true)
        assertEquals(1, cards.size)
        assertTrue(!cards[0].adult)
        assertTrue(cards[0].mature)   // Family Mode still holds it back
    }
}
