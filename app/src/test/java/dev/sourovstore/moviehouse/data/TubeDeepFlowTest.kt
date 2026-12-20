package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Deep Flow's timer and writer rules, checked directly. */
class TubeDeepFlowTest {
    private val start = 1_000_000L
    private val hour = 3_600_000L

    @Test
    fun `timer runs out at the picked hour`() {
        assertTrue(TubeDeepFlow.isActive(true, start, 4, start + 4 * hour - 1))
        assertFalse(TubeDeepFlow.isActive(true, start, 4, start + 4 * hour))
        assertFalse(TubeDeepFlow.isActive(false, start, 4, start))
    }

    @Test
    fun `never and unstamped stay on`() {
        assertTrue(TubeDeepFlow.isActive(true, start, 0, start + 999 * hour))
        assertTrue(TubeDeepFlow.isActive(true, 0L, 4, start))
    }

    @Test
    fun `status line counts down like Flow's row`() {
        assertEquals(
            "Expires in 3h 30m",
            TubeDeepFlow.statusLine(true, start, 4, start + 30 * 60_000L),
        )
        assertEquals(
            "Expires in 45m",
            TubeDeepFlow.statusLine(true, start, 1, start + 15 * 60_000L),
        )
        assertEquals(
            "Deep Flow stays active until you turn it off",
            TubeDeepFlow.statusLine(true, start, 0, start),
        )
        assertNull(TubeDeepFlow.statusLine(false, start, 4, start))
    }

    @Test
    fun `writers follow the mode`() {
        assertFalse(TubeDeepFlow.allowsSearchHistory(true, deepFlowActive = true))
        assertTrue(TubeDeepFlow.allowsSearchHistory(true, deepFlowActive = false))
        assertFalse(TubeDeepFlow.allowsLearning(true, deepFlowActive = true))
        assertFalse(
            TubeDeepFlow.allowsWatchHistory(true, deepFlowActive = true, saveDuringDeepFlow = false),
        )
        assertTrue(
            TubeDeepFlow.allowsWatchHistory(true, deepFlowActive = true, saveDuringDeepFlow = true),
        )
        assertFalse(
            TubeDeepFlow.allowsWatchHistory(false, deepFlowActive = false, saveDuringDeepFlow = true),
        )
        assertFalse(TubeDeepFlow.allowsScrobble(deepFlowActive = true, scrobbleDuringDeepFlow = false))
        assertTrue(TubeDeepFlow.allowsScrobble(deepFlowActive = true, scrobbleDuringDeepFlow = true))
        assertTrue(TubeDeepFlow.allowsScrobble(deepFlowActive = false, scrobbleDuringDeepFlow = false))
    }

    @Test
    fun `duration labels read as Flow's choices`() {
        assertEquals("Never", TubeDeepFlow.durationLabel(0))
        assertEquals("1 hour", TubeDeepFlow.durationLabel(1))
        assertEquals("24 hours", TubeDeepFlow.durationLabel(24))
    }
}
