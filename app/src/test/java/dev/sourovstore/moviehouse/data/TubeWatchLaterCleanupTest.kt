package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeWatchLaterCleanupTest {

    @Test
    fun `almost finished is the watched line`() {
        // Long video: 90% alone is not enough while over a minute remains.
        assertFalse(TubeWatchLaterCleanup.isWatched(540_000, 600_000))
        assertTrue(TubeWatchLaterCleanup.isWatched(545_000, 600_000))
        // Short video: 90% of a minute counts, the start does not.
        assertFalse(TubeWatchLaterCleanup.isWatched(1_000, 60_000))
        assertTrue(TubeWatchLaterCleanup.isWatched(54_000, 60_000))
        // Nothing measured is never watched.
        assertFalse(TubeWatchLaterCleanup.isWatched(0, 60_000))
        assertFalse(TubeWatchLaterCleanup.isWatched(60_000, 0))
    }

    @Test
    fun `sweep picks only the watched rows`() {
        val progress = mapOf(
            "done" to (545_000L to 600_000L),
            "half" to (300_000L to 600_000L),
        )
        assertEquals(
            listOf("done"),
            TubeWatchLaterCleanup.watchedIds(listOf("done", "half", "new"), progress),
        )
    }
}
