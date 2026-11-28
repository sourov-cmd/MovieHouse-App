package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroSkipTest {
    private val ep = 45 * 60_000L

    @Test fun onlyInTheOpeningMinutes() {
        assertFalse(IntroSkip.offer("tv", 1_000, ep, false))
        assertTrue(IntroSkip.offer("tv", 30_000, ep, false))
        assertTrue(IntroSkip.offer("tv", 4 * 60_000L, ep, false))
        assertFalse(IntroSkip.offer("tv", 6 * 60_000L, ep, false))
        assertFalse(IntroSkip.offer("movie", 4 * 60_000L, 2 * 3600_000L, false))
        assertFalse(IntroSkip.offer("tv", 30_000, ep, true))
        assertFalse(IntroSkip.offer("movie", 30_000, 3 * 60_000L, false))
    }

    @Test fun jumpsTypicalThenLearned() {
        assertEquals(30_000L + 85_000L, IntroSkip.target("tv", 30_000, 0, ep))
        assertEquals(30_000L + 60_000L, IntroSkip.target("movie", 30_000, 0, ep))
        // a taught show: the press lands ON the intro's end, from wherever it is pressed
        assertEquals(52_000L, IntroSkip.target("tv", 30_000, 52_000, ep))
        assertEquals(52_000L, IntroSkip.target("tv", 10_000, 52_000, ep))
        // a learned end already behind the viewer is no target at all: the typical jump
        assertEquals(60_000L + 85_000L, IntroSkip.target("tv", 60_000, 52_000, ep))
        // never past the end
        assertEquals(ep - 5_000L, IntroSkip.target("tv", ep - 20_000L, 0, ep))
    }

    @Test fun taughtShowOffersOnlyUntilItsIntroEnds() {
        assertTrue(IntroSkip.offer("tv", 60_000, ep, false, 90_000))
        assertFalse(IntroSkip.offer("tv", 120_000, ep, false, 90_000))
    }

    @Test fun learnsOnlyFromARealCorrection() {
        // normal playback: no correction
        assertNull(IntroSkip.correction(30_000, 116_000, 117_000))
        // went back 30 s after the jump: settled at 87 s, the intro's end itself
        assertEquals(87_000L, IntroSkip.correction(30_000, 117_000, 87_000))
        // a silly correction is ignored
        assertNull(IntroSkip.correction(30_000, 117_000, 35_000))
        assertNull(IntroSkip.correction(30_000, 117_000, 40 * 60_000L))
    }

    @Test fun keys() {
        assertEquals("mb:9", IntroSkip.showKey("tv", -3, "9"))
        assertEquals("tv:7", IntroSkip.showKey("tv", 7, null))
    }
}
