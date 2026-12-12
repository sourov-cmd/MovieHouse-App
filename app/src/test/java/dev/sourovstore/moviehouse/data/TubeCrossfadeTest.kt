package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The music crossfade's decisions, checked directly — no Android, no
 * network: how long a fade a song can carry, when the next song is
 * owed and when the overlap starts, and the two volumes through it
 * are pure decisions (TubeCrossfade).
 */
class TubeCrossfadeTest {

    @Test
    fun `off, unknown length and a fade under a second do not fade`() {
        assertEquals(0L, TubeCrossfade.effectiveFadeMs(180_000, 0))
        assertEquals(0L, TubeCrossfade.effectiveFadeMs(0, 5_000))
        assertEquals(0L, TubeCrossfade.effectiveFadeMs(-1, 5_000))
        // A quarter of a three-second song is under the minimum.
        assertEquals(0L, TubeCrossfade.effectiveFadeMs(3_000, 8_000))
    }

    @Test
    fun `the pick stands, capped at a quarter of the song`() {
        assertEquals(5_000L, TubeCrossfade.effectiveFadeMs(180_000, 5_000))
        assertEquals(8_000L, TubeCrossfade.effectiveFadeMs(180_000, 8_000))
        // A twenty-second song carries five seconds of an eight pick.
        assertEquals(5_000L, TubeCrossfade.effectiveFadeMs(20_000, 8_000))
        assertEquals(1_000L, TubeCrossfade.effectiveFadeMs(4_000, 3_000))
    }

    @Test
    fun `the next song is owed ahead of the fade, the overlap inside it`() {
        assertTrue(TubeCrossfade.shouldPreload(25_000, 5_000))
        assertTrue(TubeCrossfade.shouldPreload(5_000, 5_000))
        assertFalse(TubeCrossfade.shouldPreload(25_001, 5_000))
        assertFalse(TubeCrossfade.shouldPreload(0, 5_000))
        assertFalse(TubeCrossfade.shouldPreload(5_000, 0))

        assertTrue(TubeCrossfade.shouldStart(5_000, 5_000))
        assertTrue(TubeCrossfade.shouldStart(1, 5_000))
        assertFalse(TubeCrossfade.shouldStart(5_001, 5_000))
        assertFalse(TubeCrossfade.shouldStart(0, 5_000))
        assertFalse(TubeCrossfade.shouldStart(1_000, 0))
    }

    @Test
    fun `progress runs from the fade window's start to the song's end`() {
        assertEquals(0f, TubeCrossfade.progress(5_000, 5_000), 0.0001f)
        assertEquals(0.5f, TubeCrossfade.progress(2_500, 5_000), 0.0001f)
        assertEquals(1f, TubeCrossfade.progress(0, 5_000), 0.0001f)
        // Past either end clamps instead of overshooting the volumes.
        assertEquals(0f, TubeCrossfade.progress(9_000, 5_000), 0.0001f)
        assertEquals(1f, TubeCrossfade.progress(-500, 5_000), 0.0001f)
        assertEquals(1f, TubeCrossfade.progress(1_000, 0), 0.0001f)
    }

    @Test
    fun `gains are equal-power, full at the ends and level in the middle`() {
        val (outStart, inStart) = TubeCrossfade.gains(0f)
        assertEquals(1f, outStart, 0.0001f)
        assertEquals(0f, inStart, 0.0001f)

        val (outEnd, inEnd) = TubeCrossfade.gains(1f)
        assertEquals(0f, outEnd, 0.0001f)
        assertEquals(1f, inEnd, 0.0001f)

        // The middle: both near 0.707, so the pair's power (the sum
        // of squares) stays at one instead of dipping to a half.
        val (outMid, inMid) = TubeCrossfade.gains(0.5f)
        assertTrue(abs(outMid - inMid) < 0.0001f)
        assertEquals(1f, outMid * outMid + inMid * inMid, 0.0001f)

        // Out-of-range progress clamps to the ends.
        assertEquals(TubeCrossfade.gains(0f), TubeCrossfade.gains(-1f))
        assertEquals(TubeCrossfade.gains(1f), TubeCrossfade.gains(2f))
    }
}
