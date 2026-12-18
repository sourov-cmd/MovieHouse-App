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
    fun `home feed hides shorts while master is off`() {
        assertTrue(TubeShortsVisibility.hideInFeed(master = false, hide = false))
        assertTrue(TubeShortsVisibility.hideInFeed(master = true, hide = true))
        assertFalse(TubeShortsVisibility.hideInFeed(master = true, hide = false))
    }
}
