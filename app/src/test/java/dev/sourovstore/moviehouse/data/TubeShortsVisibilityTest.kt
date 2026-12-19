package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Shorts master switch meeting each smaller switch (Flow's rules):
 * own-switch surfaces need both on, kept surfaces need either on, and
 * the Home feed hides Shorts while the master is off.
 */
class TubeShortsVisibilityTest {

    @Test
    fun `tab and shelf need master and own switch`() {
        assertTrue(TubeShortsVisibility.tab(master = true, own = true))
        assertFalse(TubeShortsVisibility.tab(master = true, own = false))
        assertFalse(TubeShortsVisibility.tab(master = false, own = true))
        assertFalse(TubeShortsVisibility.tab(master = false, own = false))
        assertTrue(TubeShortsVisibility.shelf(master = true, own = true))
        assertFalse(TubeShortsVisibility.shelf(master = false, own = true))
    }

    @Test
    fun `kept chip and channel tab stand on master or keep`() {
        assertTrue(TubeShortsVisibility.kept(master = true, keep = false))
        assertTrue(TubeShortsVisibility.kept(master = false, keep = true))
        assertTrue(TubeShortsVisibility.kept(master = true, keep = true))
        assertFalse(TubeShortsVisibility.kept(master = false, keep = false))
    }

    @Test
    fun `reel player is off while master hides shorts or by its switch`() {
        assertTrue(TubeShortsVisibility.disablePlayer(master = false, own = false))
        assertTrue(TubeShortsVisibility.disablePlayer(master = true, own = true))
        assertFalse(TubeShortsVisibility.disablePlayer(master = true, own = false))
    }

    @Test
    fun `search carries shorts on master, or only under the kept chip`() {
        assertTrue(
            TubeShortsVisibility.searchShowsShorts(
                master = true, keepChip = false, shortsType = false,
            ),
        )
        assertFalse(
            TubeShortsVisibility.searchShowsShorts(
                master = false, keepChip = true, shortsType = false,
            ),
        )
        assertTrue(
            TubeShortsVisibility.searchShowsShorts(
                master = false, keepChip = true, shortsType = true,
            ),
        )
        assertFalse(
            TubeShortsVisibility.searchShowsShorts(
                master = false, keepChip = false, shortsType = true,
            ),
        )
    }

    @Test
    fun `shorts prompt offers the reel once for a short video outside a queue`() {
        fun prompt(
            duration: Long = 60,
            inQueue: Boolean = false,
            disable: Boolean = false,
            show: Boolean = true,
            live: Boolean = false,
        ) = TubeShortsVisibility.shortsPrompt(duration, inQueue, disable, show, live)
        assertTrue(prompt(duration = 1))
        assertTrue(prompt(duration = 80))
        assertFalse(prompt(duration = 81))
        assertFalse(prompt(duration = 0))
        assertFalse(prompt(inQueue = true))
        assertFalse(prompt(disable = true))
        assertFalse(prompt(show = false))
        assertFalse(prompt(live = true))
    }

    @Test
    fun `home feed hides shorts while master is off`() {
        assertTrue(TubeShortsVisibility.hideInFeed(master = false, hide = false))
        assertTrue(TubeShortsVisibility.hideInFeed(master = true, hide = true))
        assertFalse(TubeShortsVisibility.hideInFeed(master = true, hide = false))
    }
}
