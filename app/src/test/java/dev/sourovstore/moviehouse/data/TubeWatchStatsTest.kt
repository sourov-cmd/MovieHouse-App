package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * The recap's fold, checked directly — no Android, no network: the
 * aggregation is pure logic over canned sessions, so the tests run on the
 * plain JUnit runner. "Now" is pinned to 15 December 2026, noon local,
 * so the week/month/all-time folds are the same in any timezone.
 */
class TubeWatchStatsTest {

    /** 15 December 2026, 12:00 local — the pinned "now" for every test. */
    private val now: Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 15, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun day(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun video(id: String, seconds: Long, at: Long, channel: String = "Channel A") =
        TubeWatchSession(
            videoId = id,
            title = "Video $id",
            channelName = channel,
            thumbnailUrl = "https://thumb/$id",
            secondsWatched = seconds,
            startedAt = at,
            isSong = false,
        )

    private fun song(id: String, seconds: Long, at: Long, artist: String = "Artist A") =
        TubeWatchSession(
            videoId = id,
            title = "Song $id",
            channelName = artist,
            thumbnailUrl = "https://thumb/$id",
            secondsWatched = seconds,
            startedAt = at,
            isSong = true,
        )

    /** v1 Dec 14, v2 Dec 1, v3 Nov 20; song s1 twice, Dec 14 and Dec 13. */
    private fun sessions() = listOf(
        video("v1", 600, day(2026, Calendar.DECEMBER, 14)),
        video("v2", 300, day(2026, Calendar.DECEMBER, 1)),
        video("v3", 1200, day(2026, Calendar.NOVEMBER, 20)),
        song("s1", 180, day(2026, Calendar.DECEMBER, 14)),
        song("s1", 120, day(2026, Calendar.DECEMBER, 13)),
    )

    @Test
    fun `week keeps only the last seven days, month keeps this month, all time keeps everything`() {
        val all = sessions()
        val week = TubeWatchStats.summarize(all, TubeRecapPeriod.WEEK, now)
        assertEquals(3, week.sessions)
        assertEquals(900L, week.totalSeconds)
        assertEquals(1, week.distinctVideos)
        assertEquals(1, week.distinctSongs)
        assertEquals(600L, week.videoSeconds)
        assertEquals(300L, week.songSeconds)

        val month = TubeWatchStats.summarize(all, TubeRecapPeriod.MONTH, now)
        assertEquals(4, month.sessions)
        assertEquals(1200L, month.totalSeconds)
        assertEquals(2, month.distinctVideos)

        val allTime = TubeWatchStats.summarize(all, TubeRecapPeriod.ALL_TIME, now)
        assertEquals(5, allTime.sessions)
        assertEquals(2400L, allTime.totalSeconds)
        assertEquals(3, allTime.distinctVideos)
    }

    @Test
    fun `top lists rank by seconds watched, most first, and a re-watch is one item with two sessions`() {
        val allTime = TubeWatchStats.summarize(sessions(), TubeRecapPeriod.ALL_TIME, now)
        assertEquals(listOf("v3", "v1", "v2"), allTime.topVideos.map { it.id })
        assertEquals(listOf(1200L, 600L, 300L), allTime.topVideos.map { it.secondsWatched })
        assertEquals(1, allTime.topSongs.size)
        assertEquals("s1", allTime.topSongs[0].id)
        assertEquals(300L, allTime.topSongs[0].secondsWatched)
        assertEquals(2, allTime.topSongs[0].sessions)
        assertEquals("Artist A", allTime.topSongs[0].detail)
    }

    @Test
    fun `top channels group by name with the distinct video count`() {
        val rows = listOf(
            video("v1", 600, day(2026, Calendar.DECEMBER, 14), "Channel A"),
            video("v2", 300, day(2026, Calendar.DECEMBER, 14), "Channel A"),
            video("v3", 100, day(2026, Calendar.DECEMBER, 14), "Channel B"),
        )
        val summary = TubeWatchStats.summarize(rows, TubeRecapPeriod.ALL_TIME, now)
        assertEquals(listOf("Channel A", "Channel B"), summary.topChannels.map { it.id })
        assertEquals("2 videos", summary.topChannels[0].detail)
        assertEquals(900L, summary.topChannels[0].secondsWatched)
    }

    @Test
    fun `busiest day is the day with the most seconds watched`() {
        // Dec 14 holds 600 + 180 = 780s; Nov 20 holds 1200s on its own.
        val allTime = TubeWatchStats.summarize(sessions(), TubeRecapPeriod.ALL_TIME, now)
        assertEquals(day(2026, Calendar.NOVEMBER, 20, 0), allTime.busiestDayStart)
        assertEquals(1200L, allTime.busiestDaySeconds)

        val week = TubeWatchStats.summarize(sessions(), TubeRecapPeriod.WEEK, now)
        assertEquals(day(2026, Calendar.DECEMBER, 14, 0), week.busiestDayStart)
        assertEquals(780L, week.busiestDaySeconds)
    }

    @Test
    fun `empty sessions summarize to zero with no busiest day`() {
        val summary = TubeWatchStats.summarize(emptyList(), TubeRecapPeriod.ALL_TIME, now)
        assertEquals(0, summary.sessions)
        assertEquals(0L, summary.totalSeconds)
        assertTrue(summary.topVideos.isEmpty())
        assertTrue(summary.topSongs.isEmpty())
        assertTrue(summary.topChannels.isEmpty())
        assertNull(summary.busiestDayStart)
    }

    @Test
    fun `formatWatchTime reads as minutes and hours`() {
        assertEquals("less than a minute", TubeWatchStats.formatWatchTime(30))
        assertEquals("1m", TubeWatchStats.formatWatchTime(90))
        assertEquals("42m", TubeWatchStats.formatWatchTime(2520))
        assertEquals("1h 0m", TubeWatchStats.formatWatchTime(3600))
        assertEquals("2h 5m", TubeWatchStats.formatWatchTime(7500))
    }
}
