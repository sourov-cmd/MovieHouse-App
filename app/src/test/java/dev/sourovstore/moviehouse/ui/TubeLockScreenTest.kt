package dev.sourovstore.moviehouse.ui

import dev.sourovstore.moviehouse.ui.mode.tubeLockScreenLyricWindow
import dev.sourovstore.moviehouse.ui.mode.tubeLockScreenShouldShow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The lock screen player's one rule (night queue 1): it shows only when
 * the viewer asked for both background play and the lock screen player,
 * and a video is actually playing. Any one missing, no screen — the
 * released flow stays exactly as it was. The lyric window rule stands
 * beside it: the line being sung with one neighbour each side.
 */
class TubeLockScreenTest {

    @Test
    fun `shows only with both switches on and a video playing`() {
        assertTrue(
            tubeLockScreenShouldShow(
                backgroundPlay = true,
                lockScreenPlayer = true,
                hasPlayer = true,
                isPlaying = true,
            )
        )
    }

    @Test
    fun `each missing piece keeps it away`() {
        assertFalse(
            tubeLockScreenShouldShow(
                backgroundPlay = false,
                lockScreenPlayer = true,
                hasPlayer = true,
                isPlaying = true,
            )
        )
        assertFalse(
            tubeLockScreenShouldShow(
                backgroundPlay = true,
                lockScreenPlayer = false,
                hasPlayer = true,
                isPlaying = true,
            )
        )
        assertFalse(
            tubeLockScreenShouldShow(
                backgroundPlay = true,
                lockScreenPlayer = true,
                hasPlayer = false,
                isPlaying = true,
            )
        )
        assertFalse(
            tubeLockScreenShouldShow(
                backgroundPlay = true,
                lockScreenPlayer = true,
                hasPlayer = true,
                isPlaying = false,
            )
        )
    }

    @Test
    fun `lyric window keeps the sung line with a neighbour each side`() {
        // Mid-song: before, sung, after.
        assertEquals(listOf(3, 4, 5), tubeLockScreenLyricWindow(10, 4))
        // Before the first line and on it: the opening lines.
        assertEquals(listOf(0, 1, 2), tubeLockScreenLyricWindow(10, -1))
        assertEquals(listOf(0, 1, 2), tubeLockScreenLyricWindow(10, 0))
        // The last line still shows three, ending on it.
        assertEquals(listOf(7, 8, 9), tubeLockScreenLyricWindow(10, 9))
        // A short song shows what it has; no lines, no window.
        assertEquals(listOf(0, 1), tubeLockScreenLyricWindow(2, 1))
        assertEquals(emptyList<Int>(), tubeLockScreenLyricWindow(0, -1))
    }
}
