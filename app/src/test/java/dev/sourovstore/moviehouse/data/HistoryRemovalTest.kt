package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ONE ROW OUT OF THE HISTORY, AND IT STAYS OUT (a viewer's ask, 2026-10-08)
 * =============================================================================================
 * Removing a row on the phone also deletes the account's copy; until that has succeeded the
 * removal is a tombstone, and a pull must not put the row back. Only a viewing newer than
 * the removal (the title was watched again on another device) beats it.
 */
class HistoryRemovalTest {

    private fun row(id: Int, at: Long, type: String = "movie", s: Int? = null, e: Int? = null) =
        HistoryEntry(type = type, id = id, season = s, episode = e, title = "T$id", poster = null, at = at, positionMs = 0L)

    @Test
    fun `a removed row does not come back from the server`() {
        val gone = mapOf(Settings.historyKey(row(7, 0L)) to 5_000L)
        val remote = listOf(row(7, at = 4_000L), row(8, at = 4_000L))
        assertEquals(listOf(8), Settings.notRemoved(remote, gone).map { it.id })
    }

    @Test
    fun `watched again after the removal, the newer viewing wins`() {
        val gone = mapOf(Settings.historyKey(row(7, 0L)) to 5_000L)
        val remote = listOf(row(7, at = 6_000L))
        assertEquals(listOf(7), Settings.notRemoved(remote, gone).map { it.id })
    }

    @Test
    fun `an episode's tombstone does not touch its neighbours`() {
        val gone = mapOf(Settings.historyKey(row(9, 0L, "tv", 1, 2)) to 5_000L)
        val remote = listOf(row(9, at = 1_000L, type = "tv", s = 1, e = 2), row(9, at = 1_000L, type = "tv", s = 1, e = 3))
        assertEquals(listOf(3), Settings.notRemoved(remote, gone).map { it.episode })
    }

    @Test
    fun `tombstones survive a round trip and the newest 300 are kept`() {
        val m = (1..320).associate { "movie:$it:0:0" to it.toLong() }
        val back = Settings.parseGone(Settings.encodeGone(m))
        assertEquals(300, back.size)
        assertTrue("movie:320:0:0" in back)
        assertTrue("movie:1:0:0" !in back)
        assertEquals(320L, back["movie:320:0:0"])
    }

    @Test
    fun `no tombstones means nothing is filtered`() {
        val remote = listOf(row(1, 1L), row(2, 2L))
        assertEquals(remote, Settings.notRemoved(remote, emptyMap()))
    }
}
