package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.ParallelHttpDataSource
import dev.sourovstore.moviehouse.ui.nav.Tab
import dev.sourovstore.moviehouse.ui.nav.tabAfterReconnect
import dev.sourovstore.moviehouse.ui.player.streamFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * HIS 1.2.26 TEST, EACH REPORT AS A TEST
 * =============================================================================================
 * THE OWNER, 2026-09-26: *“আরে ভাই এখন দেখতেছি আগের চেয়ে বেশি লোডিং নিচ্ছে ভিডিও চালু হতে।আর ভাই
 * এখানে DASH গুলো কেনো যেনো চলে না … আর যেটা আপনার চোখে পরলো ওইটাও ঠিক করেন।”*
 *
 * Both reports are one fault and one oversight:
 *
 *  ১. their DASH CDN paces ONE request at about 512 kbps (measured 2026-09-26: 64 KB/s on one
 *     connection, 135 on two, 475 on four, against 7,800 KB/s from their progressive host), and
 *     their own 1080p Representation needs 119 KB/s. 1.2.26 was the first build that could read
 *     that stream, so it was the first build that could be starved by it. Film bytes are now
 *     read through [ParallelHttpDataSource], which asks for several ranges at once;
 *  ২. the app parked itself on Downloads when the line dropped and stayed there after it came
 *     back ([tabAfterReconnect]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnerRound1226Test {

    // ------------------------------------------------------- ১. the film is read on many sockets

    @Test
    fun `film bytes are read through the parallel source, not one socket`() {
        val source = streamFactory(mapOf("User-Agent" to "x", "Cookie" to "y")).createDataSource()
        assertTrue(
            "the player must read through ParallelHttpDataSource, or their pacing wins again",
            source is ParallelHttpDataSource,
        )
    }

    /**
     * Their 1080p rung is 951,908 bps = 116 KB/s and one paced request carries about 64 KB/s,
     * so nothing below two connections can play it and four is the first comfortable number.
     */
    @Test
    fun `enough connections to carry their best rung`() {
        val pacedKbPerSecond = 64
        val need1080 = 951_908 / 8 / 1024          // 116 KB/s
        assertTrue(
            "one connection cannot carry the 1080p rung — that is the whole bug",
            pacedKbPerSecond < need1080,
        )
        assertTrue(
            "the default must clear the 1080p rung with room for audio",
            ParallelHttpDataSource.DEFAULT_PARALLEL * pacedKbPerSecond > need1080 * 2,
        )
    }

    @Test
    fun `a read worth splitting is split, a small one is not`() {
        // The manifest is 2.5 KB: it must never cost more than one request.
        assertTrue(ParallelHttpDataSource.DEFAULT_MIN_SPLIT > 2_500L)
        // A 5 s segment of their 1080p rung is 370 KB–1 MB: those must be split.
        assertTrue(ParallelHttpDataSource.DEFAULT_MIN_SPLIT < 370_000L)
    }

    // ------------------------------------------------------- ২. the tab the line took away

    @Test
    fun `the connection gives back the tab it took`() {
        assertEquals(Tab.HOME, tabAfterReconnect(parkedFrom = Tab.HOME, now = Tab.DOWNLOADS, stackDepth = 1))
        assertEquals(Tab.SEARCH, tabAfterReconnect(parkedFrom = Tab.SEARCH, now = Tab.DOWNLOADS, stackDepth = 1))
    }

    @Test
    fun `nothing is taken away from a viewer who moved themselves`() {
        // They chose another tab while offline: leave them there.
        assertNull(tabAfterReconnect(parkedFrom = Tab.HOME, now = Tab.PROFILE, stackDepth = 1))
        // They opened a page on top of the shell: leave that alone too.
        assertNull(tabAfterReconnect(parkedFrom = Tab.HOME, now = Tab.DOWNLOADS, stackDepth = 2))
        // They were on Downloads before the line dropped: nothing to give back.
        assertNull(tabAfterReconnect(parkedFrom = Tab.DOWNLOADS, now = Tab.DOWNLOADS, stackDepth = 1))
        // The app was never parked by the connection at all.
        assertNull(tabAfterReconnect(parkedFrom = null, now = Tab.DOWNLOADS, stackDepth = 1))
    }
}
