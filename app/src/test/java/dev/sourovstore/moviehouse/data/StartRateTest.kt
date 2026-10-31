package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartRateTest {
    private val now = 1_800_000_000_000L

    @Test fun nothingMeasuredKeepsTheOldGuess() {
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(0, 0, now))
    }

    @Test fun aSlowLineOpensBelowThe1080Rung() {
        val e = StartRate.initialEstimate(1_000_000, now - 3_600_000, now)
        assertEquals(1_000_000L, e)
        // the selector uses 75% of the estimate; 1080 needs about 1.6 Mbit/s
        assertTrue(e * 0.75 < 1_600_000)
    }

    @Test fun aFastLineStillOpensOnTop() {
        assertTrue(StartRate.initialEstimate(6_000_000, now - 60_000, now) * 0.75 > 1_600_000)
    }

    @Test fun oldOrSillyNumbersAreNotTrusted() {
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(900_000, now - 4L * 86_400_000, now))
        assertEquals(StartRate.MIN_BPS, StartRate.initialEstimate(10_000, now - 1000, now))
        assertEquals(StartRate.MAX_BPS, StartRate.initialEstimate(90_000_000, now - 1000, now))
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(1_000_000, now + 99_000, now))
    }

    @Test fun theUntouchedGuessIsNotSaved() {
        assertFalse(StartRate.worthSaving(2_500_000, 2_500_000))
        assertTrue(StartRate.worthSaving(1_200_000, 2_500_000))
    }
}
