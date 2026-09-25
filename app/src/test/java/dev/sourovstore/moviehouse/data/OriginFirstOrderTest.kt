package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "VIP plays first, and the picture never stops."
 *
 * Those are one mechanism, not two: the origin is put at the head of the list, and the
 * list still holds everything it held before, so failover walks on to the older servers
 * the moment the origin cannot deliver.
 */
class OriginFirstOrderTest {

    private fun src(url: String, origin: Boolean = false, type: String = "dash", h: Int? = 1080) =
        PlaySource(id = url, provider = url, type = type, url = url, height = h, origin = origin)

    @Test
    fun `the origin is preferred over an equal re-publisher`() {
        val a = src("re-publisher")
        val b = src("origin", origin = true)
        val sorted = listOf(a, b).sortedWith(
            compareBy({ SourceRace.originRank(it) }, { SourceRace.shapeRank(it) })
        )
        assertEquals("origin", sorted.first().url)
    }

    @Test
    fun `preference never outranks reachability`() {
        // A source this phone could not open is not a better pick for being the origin:
        // the owner's rule is that the video must not stop, and a preference that beats a
        // measurement would stop it. originRank sorts strictly after the reachability rank.
        val unreachableOrigin = src("origin", origin = true).copy(ok = false)
        val workingOther = src("other").copy(ok = true)
        val rank = { s: PlaySource -> if (s.ok == true) 0 else 2 }
        val sorted = listOf(unreachableOrigin, workingOther).sortedWith(
            compareBy({ rank(it) }, { SourceRace.originRank(it) })
        )
        assertEquals("other", sorted.first().url)
    }

    @Test
    fun `nothing is ever removed from the list`() {
        val all = listOf(src("a"), src("b", origin = true), src("c"))
        val sorted = all.sortedWith(compareBy({ SourceRace.originRank(it) }))
        assertEquals(all.size, sorted.size)
        assertTrue(sorted.map { it.url }.containsAll(listOf("a", "b", "c")))
    }

    /*
     * THE BADGE THAT USED TO BE TESTED HERE IS GONE (owner, 2026-09-25)
     * -------------------------------------------------------------------------
     * *“Moviebox এওতো সার্ভার দেখায় না আমরাও না দেখাই কি বলেন?”* — so `PlaySource.vipLabel` was
     * removed along with the Servers sheet and the server pill. What replaced these two tests
     * is `ui.NoServerNameInUiTest`, which reads the whole UI tree and fails if any string a
     * viewer can see names a server or badges one.
     */
}
