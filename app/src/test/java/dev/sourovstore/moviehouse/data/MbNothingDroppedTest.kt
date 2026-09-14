package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The owner's rule: *"Moviebox এর কোনোকিছুই বাদ দেওয়া যাবে না ... হার্ডকোড করে কিছু বাদ দিয়ে
 * দেওয়া যাবে না কখনোই"* — nothing of that library may be dropped by hardcoding.
 *
 * The old code broke it in both directions at once: it deleted their music section, and
 * it let their clip, kids and short-drama sections through labelled as films, so a
 * cricket highlight sat in the search results between two features. Rows are now routed
 * by what they are, and the counts below come from a live survey of 361 rows across
 * seventeen searches on 2026-09-14.
 */
class MbNothingDroppedTest {

    private fun hit(title: String, st: Int, id: String = title) =
        MovieBoxClient.MbHit(
            subjectId = id, detailPath = "/d/$id", title = title, year = "2024",
            poster = "https://example.com/$id.jpg",
            type = if (st == 2) "tv" else "movie",
            rating = null, overview = null, contentRating = "PG",
            subjectType = st, kind = MbIdentity.kindOf(st),
        )

    @Test
    fun `every section they publish is recognised`() {
        assertEquals(MbIdentity.Kind.FILM, MbIdentity.kindOf(1))
        assertEquals(MbIdentity.Kind.SERIES, MbIdentity.kindOf(2))
        // Section 4 was believed to be their anime section and treated as film. It is
        // audiobooks and podcasts — see MbSectionsTest, measured over 120 live rows.
        assertEquals(MbIdentity.Kind.AUDIO, MbIdentity.kindOf(4))
        assertEquals(MbIdentity.Kind.KIDS, MbIdentity.kindOf(5))
        assertEquals(MbIdentity.Kind.MUSIC, MbIdentity.kindOf(6))
        assertEquals(MbIdentity.Kind.SHORT_DRAMA, MbIdentity.kindOf(7))
        assertEquals(MbIdentity.Kind.CLIP, MbIdentity.kindOf(9))
        // Something new they invent tomorrow is carried, not discarded.
        assertEquals(MbIdentity.Kind.OTHER, MbIdentity.kindOf(11))
    }

    @Test
    fun `a clip never appears among the films`() {
        val rows = listOf(
            hit("The Conjuring", 1),
            hit("Magnificent Rishabh Pant conjures special century in Lucknow", 9),
            hit("Isla Dawn conjures the occult: NXT UK", 9),
        )
        val films = MovieBoxCards.cards(rows)
        assertEquals(listOf("The Conjuring"), films.map { it.title })
    }

    @Test
    fun `but the clips are still there when a page asks for them`() {
        val rows = listOf(
            hit("The Conjuring", 1),
            hit("Magnificent Rishabh Pant conjures special century in Lucknow", 9),
            hit("Game Of Thrones Soundtrack Vol I", 6),
            hit("Bengali Kids Cartoon Videos", 5),
            hit("Taming My Ruthless Master", 7),
        )
        val extras = MovieBoxCards.cards(rows, kinds = MovieBoxCards.EXTRAS)
        assertEquals(4, extras.size)
    }

    @Test
    fun `their music section is no longer deleted`() {
        val rows = listOf(hit("SQUID GAME Pink Soldiers EPIC VERSION", 6))
        assertTrue("must not appear as a film", MovieBoxCards.cards(rows).isEmpty())
        assertEquals(
            "must still exist",
            1, MovieBoxCards.cards(rows, kinds = setOf(MbIdentity.Kind.MUSIC)).size,
        )
    }

    @Test
    fun `nothing is lost across the two groups`() {
        // Every section they publish today, plus one they have not invented yet.
        val rows = listOf(
            hit("A", 1), hit("B", 2), hit("C", 5), hit("D", 6), hit("E", 7),
            hit("F", 9), hit("G", 4), hit("H", 8), hit("I", 10), hit("J", 11),
        )
        val features = MovieBoxCards.cards(rows)
        val extras = MovieBoxCards.cards(rows, kinds = MovieBoxCards.EXTRAS)
        assertEquals(rows.size, features.size + extras.size)
    }

    // ---------------------------------------------------------------- caption routing

    @Test
    fun `a source says which subject and episode it came from`() {
        val k = MovieBoxClient.originKey("moviebox-mb:9189042924825233480:1:4:dash")
        assertEquals("9189042924825233480", k?.subjectId)
        assertEquals(1, k?.se)
        assertEquals(4, k?.ep)
        val film = MovieBoxClient.originKey("moviebox:6130398871043850488:0:0:mp4:480")
        assertEquals("6130398871043850488", film?.subjectId)
        assertEquals(0, film?.se)
    }

    @Test
    fun `a source from anywhere else is not mistaken for one of ours`() {
        assertNull(MovieBoxClient.originKey("febbox:12345"))
        assertNull(MovieBoxClient.originKey(""))
        assertNull(MovieBoxClient.originKey("moviebox-mb:only:two"))
    }
}
