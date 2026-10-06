package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ONLY WHAT CHANGED GOES TO THE SERVER (2026-10-06)
 * =============================================================================================
 * On 2026-10-05 and 06 nobody could sign in. The cause was this file's neighbour: every app
 * start, every History open and every player close sent the whole history (up to 100 rows)
 * and the server rewrote every row, changed or not — 105,829 rows on the 5th, 119,753 on the
 * 6th, over the database's 100,000-a-day limit, after which every write failed, sessions
 * could not be created and the sign-in screen said "Could not reach MovieHouse".
 *
 * The rule now: a row goes up only when its signature (updated, position, duration) differs
 * from the one last accepted by the server. These tests pin the pure part of that rule.
 */
class HistorySyncDeltaTest {

    private fun row(id: Int, at: Long, pos: Long = 0L, type: String = "movie", s: Int? = null, e: Int? = null) =
        HistoryEntry(type = type, id = id, season = s, episode = e, title = "T$id", poster = null, at = at, positionMs = pos)

    private val dur: (HistoryEntry) -> Long = { 100_000L }

    @Test
    fun `nothing pushed yet means everything goes, newest first, capped`() {
        val all = (1..150).map { row(it, at = 1_000_000L - it) }
        val out = HistorySync.changedRows(all, emptyMap(), dur)
        assertEquals(100, out.size)
        assertEquals(1, out.first().id)
        assertEquals(100, out.last().id)
    }

    @Test
    fun `an unchanged history sends nothing at all`() {
        val all = (1..50).map { row(it, at = 5_000L + it, pos = it * 10L) }
        val pushed = all.associate { HistorySync.keyOf(it) to HistorySync.sigOf(it, dur(it)) }
        assertTrue(HistorySync.changedRows(all, pushed, dur).isEmpty())
    }

    @Test
    fun `a new position with the same updated still goes`() {
        val a = row(7, at = 9_000L, pos = 100L)
        val pushed = mapOf(HistorySync.keyOf(a) to HistorySync.sigOf(a, dur(a)))
        val moved = a.copy(positionMs = 200L)
        assertEquals(listOf(moved), HistorySync.changedRows(listOf(moved), pushed, dur))
    }

    @Test
    fun `a newer updated goes, and only that row`() {
        val a = row(1, at = 10L); val b = row(2, at = 20L); val c = row(3, at = 30L)
        val pushed = listOf(a, b, c).associate { HistorySync.keyOf(it) to HistorySync.sigOf(it, dur(it)) }
        val b2 = b.copy(at = 25L)
        assertEquals(listOf(b2), HistorySync.changedRows(listOf(c, b2, a), pushed, dur))
    }

    @Test
    fun `a changed duration goes too, because the other phone needs it`() {
        val a = row(1, at = 10L)
        val pushed = mapOf(HistorySync.keyOf(a) to HistorySync.sigOf(a, 100_000L))
        assertEquals(listOf(a), HistorySync.changedRows(listOf(a), pushed, { 120_000L }))
        assertTrue(HistorySync.changedRows(listOf(a), pushed, { 100_000L }).isEmpty())
    }

    @Test
    fun `episodes of one show are separate rows`() {
        val e1 = row(5, at = 1L, type = "tv", s = 1, e = 1)
        val e2 = row(5, at = 1L, type = "tv", s = 1, e = 2)
        assertTrue(HistorySync.keyOf(e1) != HistorySync.keyOf(e2))
        assertEquals("tv:5:1:2", HistorySync.keyOf(e2))
        assertEquals("movie:9:0:0", HistorySync.keyOf(row(9, at = 1L)))
    }

    @Test
    fun `the pushed list survives a round trip and belongs to one account`() {
        val m = linkedMapOf("movie:1:0:0" to "10:0:100", "tv:2:1:3" to "20:5:200")
        val raw = HistorySync.encodePushed("user-a", m)
        assertEquals(m, HistorySync.parsePushed(raw, "user-a"))
        assertTrue(HistorySync.parsePushed(raw, "user-b").isEmpty())
        assertTrue(HistorySync.parsePushed("", "user-a").isEmpty())
    }
}
