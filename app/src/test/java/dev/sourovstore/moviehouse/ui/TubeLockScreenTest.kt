package dev.sourovstore.moviehouse.ui

import dev.sourovstore.moviehouse.ui.mode.tubeLockScreenShouldShow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The lock screen player's one rule (night queue 1): it shows only when
 * the viewer asked for both background play and the lock screen player,
 * and a video is actually playing. Any one missing, no screen — the
 * released flow stays exactly as it was.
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
}
