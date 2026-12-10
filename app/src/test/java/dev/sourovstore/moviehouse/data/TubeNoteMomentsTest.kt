package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The note moments' timestamp rule, checked directly — no Android, no
 * network: the moments are pure text logic, so the tests run on the plain
 * JUnit runner.
 */
class TubeNoteMomentsTest {

    @Test
    fun `finds minutes-seconds and hours-minutes-seconds in writing order`() {
        val found = TubeNoteMoments.find("intro 0:05 then 1:23:45 and 2:30 end")
        assertEquals(listOf(5_000L, 5_025_000L, 150_000L), found.map { it.positionMs })
        assertEquals("then", found[0].label)
        assertEquals("and", found[1].label)
        assertEquals("end", found[2].label)
    }

    @Test
    fun `rejects seconds and minutes of sixty and more`() {
        assertTrue(TubeNoteMoments.find("bad 1:60 and 1:2:60").isEmpty())
        assertTrue(TubeNoteMoments.find("also bad 12:99").isEmpty())
    }

    @Test
    fun `drops a time past the video end when the length is known`() {
        val found = TubeNoteMoments.find("early 0:30 late 9:59", durationMs = 120_000L)
        assertEquals(listOf(30_000L), found.map { it.positionMs })
        // Without a length, both times count.
        assertEquals(2, TubeNoteMoments.find("early 0:30 late 9:59").size)
    }

    @Test
    fun `timeline dedups and orders earliest first`() {
        val line = TubeNoteMoments.timeline("later 2:00 first 0:30 again 2:00")
        assertEquals(listOf(30_000L, 120_000L), line.map { it.positionMs })
    }

    @Test
    fun `label stops at the next time on the same line`() {
        val found = TubeNoteMoments.find("0:10 chorus 0:20 verse")
        assertEquals("chorus", found[0].label)
        assertEquals("verse", found[1].label)
    }

    @Test
    fun `format is minutes-seconds, hours past the hour`() {
        assertEquals("0:00", TubeNoteMoments.format(0L))
        assertEquals("1:05", TubeNoteMoments.format(65_000L))
        assertEquals("10:00", TubeNoteMoments.format(600_000L))
        assertEquals("1:01:01", TubeNoteMoments.format(3_661_000L))
    }

    @Test
    fun `insert at end puts the time on its own line`() {
        assertEquals("1:05 ", TubeNoteMoments.insertAtEnd("", 65_000L))
        assertEquals("first line\n1:05 ", TubeNoteMoments.insertAtEnd("first line", 65_000L))
        assertEquals("first line\n1:05 ", TubeNoteMoments.insertAtEnd("first line\n", 65_000L))
    }
}
