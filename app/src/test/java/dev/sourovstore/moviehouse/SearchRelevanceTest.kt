package dev.sourovstore.moviehouse.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The order the search box shows. Pranta reported that typing "sister in law f" put
 * titles with no real match above the one that starts with exactly those words.
 */
class SearchRelevanceTest {

    // The live gateway's own order for "sister in law f" on 2026-09-06, with the two
    // MovieBox-only titles appended the way the screen used to append them.
    private val live = listOf(
        "Young Sister In Law 4",
        "Young Sister-In-Law 4",
        "True Education for Cheating Sister-in-law",
        "The First Love That Became My Sister-in-law",
        "Liao Zhai: The Flower Spirit",
        "Psycho Sister-In-Law",
        "Nice Sister-In-Law",
        "My Stepmother and Stepsisters Aren't Wicked",
        "My Brother-in-law Killed My Sister",
        "Bhabiji Ghar Par Hain! Fun on the Run",
        "Sister In Law F*cked",
        "Blonde Step Sister F*cked",
    )

    private fun ranked(q: String) = live.sortedBy { relevance(it, q) }

    @Test fun `exact prefix match comes first`() {
        assertEquals("Sister In Law F*cked", ranked("sister in law f").first())
    }

    @Test fun `hyphens do not hide a match`() {
        // "sister in law" must reach "Sister-in-Law".
        assertTrue(relevance("Psycho Sister-In-Law", "sister in law") <= 3)
    }

    @Test fun `an unrelated title sinks below every real match`() {
        val r = ranked("sister in law f")
        assertTrue(r.indexOf("Liao Zhai: The Flower Spirit") > r.indexOf("Nice Sister-In-Law"))
    }

    @Test fun `a query nothing matches leaves the incoming order alone`() {
        assertEquals(live, ranked("mirzapur"))
    }
}
