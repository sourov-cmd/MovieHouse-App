package dev.sourovstore.moviehouse.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * REMOVED ON ONE DEVICE, GONE ON EVERY DEVICE (owner, 2026-10-08)
 * =============================================================================================
 * The server keeps a tombstone for every removal and sends them with the history. A local
 * row older than its tombstone (or than a "clear all") is dropped, with its resume position;
 * a row watched again since the removal stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteRemovalTest {

    @Before fun init() {
        Settings.init(ApplicationProvider.getApplicationContext())
        Settings.clearHistory()
        Settings.forgetHistoryGone(Settings.historyGone().keys)
        Settings.updateKeepHistory(true)
    }

    private fun keys() = Settings.history().map { Settings.historyKey(it) }

    @Test
    fun `a row older than its tombstone goes, with its resume position`() {
        Settings.recordHistory("movie", 155, "The Dark Knight", null, null, null)
        Settings.saveProgress("movie", 155, null, null, 600_000L, 9_000_000L)
        val at = Settings.history().single().at
        val dropped = Settings.applyRemoteRemovals(mapOf("movie:155:0:0" to at + 1), 0L)
        assertEquals(listOf("movie:155:0:0"), dropped)
        assertTrue(Settings.history().isEmpty())
        assertEquals(0L, Settings.loadProgress("movie", 155, null, null))
    }

    @Test
    fun `a row watched again after the removal stays`() {
        Settings.recordHistory("movie", 155, "The Dark Knight", null, null, null)
        val at = Settings.history().single().at
        val dropped = Settings.applyRemoteRemovals(mapOf("movie:155:0:0" to at - 1), 0L)
        assertTrue(dropped.isEmpty())
        assertEquals(listOf("movie:155:0:0"), keys())
    }

    @Test
    fun `a clear-all elsewhere empties everything older than it`() {
        Settings.recordHistory("movie", 1, "A", null, null, null)
        Settings.recordHistory("tv", 2, "B", null, 1, 3)
        val at = Settings.history().maxOf { it.at }
        val dropped = Settings.applyRemoteRemovals(emptyMap(), at)
        assertEquals(2, dropped.size)
        assertTrue(Settings.history().isEmpty())
    }

    @Test
    fun `an episode's tombstone leaves the other episodes alone`() {
        Settings.recordHistory("tv", 9, "S", null, 1, 2)
        Settings.recordHistory("tv", 9, "S", null, 1, 3)
        val at = Settings.history().maxOf { it.at }
        Settings.applyRemoteRemovals(mapOf("tv:9:1:2" to at + 1), 0L)
        assertEquals(listOf("tv:9:1:3"), keys())
    }

    @Test
    fun `a tombstone for a row this device never had changes nothing`() {
        Settings.recordHistory("movie", 1, "A", null, null, null)
        assertTrue(Settings.applyRemoteRemovals(mapOf("movie:999:0:0" to Long.MAX_VALUE), 0L).isEmpty())
        assertEquals(listOf("movie:1:0:0"), keys())
    }

    @Test
    fun `the local tombstone is released once the server confirms the removal`() {
        Settings.recordHistory("movie", 5, "E", null, null, null)
        val h = Settings.history().single()
        Settings.removeHistory(h)                 // local removal, server not yet told
        Settings.recordHistory("movie", 5, "E", null, null, null)  // watched again (clears the tombstone)
        Settings.removeHistory(Settings.history().single())
        assertTrue("movie:5:0:0" in Settings.historyGone())
        Settings.recordHistory("movie", 5, "E", null, null, null)
        val at = Settings.history().single().at
        // Another device removed it later than this viewing.
        Settings.applyRemoteRemovals(mapOf("movie:5:0:0" to at + 1), 0L)
        assertTrue(Settings.history().isEmpty())
        assertTrue("movie:5:0:0" !in Settings.historyGone())
    }

    /* The server's tombstones, as the phone reads them (HistorySync.removalsOf; org.json needs Robolectric). */

    @Test
    fun `server removals are read with their time, bad rows skipped`() {
        val (gone, clearedAt) = HistorySync.removalsOf(
            """{"ok":true,"count":0,"items":[],"clearedAt":0,"removed":[
               {"type":"movie","id":155,"season":null,"episode":null,"removed":5000},
               {"type":"tv","id":1396,"season":2,"episode":4,"removed":6000},
               {"type":"music","id":1,"removed":7000},
               {"type":"movie","id":2,"removed":0}]}""",
        )
        assertEquals(mapOf("movie:155:0:0" to 5_000L, "tv:1396:2:4" to 6_000L), gone)
        assertEquals(0L, clearedAt)
    }

    @Test
    fun `a clear-all on another device arrives as clearedAt`() {
        val (gone, clearedAt) = HistorySync.removalsOf("""{"ok":true,"count":0,"items":[],"clearedAt":9000,"removed":[]}""")
        assertTrue(gone.isEmpty())
        assertEquals(9_000L, clearedAt)
    }

    @Test
    fun `an answer from the old server has no removals`() {
        val (gone, clearedAt) = HistorySync.removalsOf("""{"ok":true,"count":0,"items":[]}""")
        assertTrue(gone.isEmpty())
        assertEquals(0L, clearedAt)
    }

}
