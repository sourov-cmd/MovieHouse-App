package dev.sourovstore.moviehouse.ui.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE SHEET DOCKS UNDER THE VIDEO AND NEVER OVER IT (owner, 2026-09-22)
 * =============================================================================
 * *"ভিডিওর স্ক্রিনের উপর কখনোই যাবে না সবসময় ভিডিওর স্ক্রিনের নিচ থেকে মানে লাগা-লাগি ভাবে থাকবে
 * ... আর অনেক বেশি হলে স্ক্রোল করা যাবে"*
 *
 * The version he tested used a fixed 74% of the screen height — a number with no relationship to the
 * player, which on a short screen climbs over the picture. These assert the arithmetic that replaced
 * it, on the real dp sizes of ordinary phones.
 */
class SheetDockTest {

    @Test
    fun `the sheet starts exactly where a 16 by 9 player ends`() {
        // A 360x800 dp phone, 24 dp status bar: the picture is 360/1.777 = 202.5 dp tall.
        val top = SheetDock.topDp(topInsetDp = 24f, screenWidthDp = 360f, screenHeightDp = 800f)
        assertEquals(24f + 202.5f, top, 0.01f)
        // What is left for the sheet is the rest of the screen, and the list scrolls inside it.
        assertEquals(800f - top, SheetDock.heightDp(24f, 360f, 800f), 0.01f)
        // Touching, not overlapping: the sheet's first pixel is the player's last.
        assertEquals(SheetDock.playerBottomDp(24f, 360f), top, 0.01f)
    }

    @Test
    fun `a wide short screen keeps a usable sheet instead of a sliver`() {
        // Landscape-ish: an untouched dock would leave 800/1.777 = 450 dp of player and 50 dp of
        // sheet. The sheet is never smaller than its minimum; it overlaps the picture's lower part
        // rather than becoming unusable.
        val top = SheetDock.topDp(topInsetDp = 0f, screenWidthDp = 800f, screenHeightDp = 360f)
        assertEquals(60f, top, 0.01f)
        assertEquals(SheetDock.MIN_SHEET_DP, SheetDock.heightDp(0f, 800f, 360f), 0.01f)
        assertTrue(SheetDock.heightDp(0f, 800f, 360f) >= SheetDock.MIN_SHEET_DP)
    }

    @Test
    fun `a measured player bottom is used as it is, and clamped the same way`() {
        assertEquals(226.5f, SheetDock.clampTopDp(226.5f, 800f), 0.01f)
        assertEquals(500f, SheetDock.clampTopDp(640f, 800f), 0.01f)
        assertEquals(0f, SheetDock.clampTopDp(-12f, 800f), 0.01f)
    }

    @Test
    fun `a screen shorter than the minimum sheet never produces a negative offset`() {
        assertEquals(0f, SheetDock.topDp(24f, 360f, 200f), 0.01f)
        assertEquals(200f, SheetDock.heightDp(24f, 360f, 200f), 0.01f)
    }
}
