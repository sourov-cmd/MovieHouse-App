package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

/**
 * The MH Tube widgets' pure rules, checked directly — a widget tap is an
 * intent a stranger's launcher can send, so only the destinations and the
 * video-id shape we serve are ever followed.
 */
class TubeWidgetTest {

    private fun entry(id: String, at: Long) = TubeHistoryEntry(
        videoId = id,
        title = "Video $id",
        channelName = "Channel",
        thumbnailUrl = null,
        watchedAt = at,
    )

    @Test
    fun `every widget destination parses from its own id`() {
        for (dest in TubeWidgetDestination.entries) {
            assertEquals(dest, TubeWidgetRules.destinationFor(dest.id))
        }
    }

    @Test
    fun `an unknown destination is ignored, not followed`() {
        assertNull(TubeWidgetRules.destinationFor(null))
        assertNull(TubeWidgetRules.destinationFor(""))
        assertNull(TubeWidgetRules.destinationFor("tube_settings"))
        assertNull(TubeWidgetRules.destinationFor("widget_home"))
    }

    @Test
    fun `a video id in YouTube shape is followed`() {
        assertEquals("dQw4w9WgXcQ", TubeWidgetRules.videoIdFor("dQw4w9WgXcQ"))
        assertEquals("a-b_c12345", TubeWidgetRules.videoIdFor(" a-b_c12345 "))
    }

    @Test
    fun `a video id outside that shape is refused`() {
        assertNull(TubeWidgetRules.videoIdFor(null))
        assertNull(TubeWidgetRules.videoIdFor(""))
        assertNull(TubeWidgetRules.videoIdFor("short"))
        assertNull(TubeWidgetRules.videoIdFor("waytoolongavideoid12345"))
        assertNull(TubeWidgetRules.videoIdFor("abc/def1234"))
        assertNull(TubeWidgetRules.videoIdFor("abc def1234"))
        assertNull(TubeWidgetRules.videoIdFor("movie:123"))
    }

    @Test
    fun `the title hint is trimmed and capped`() {
        assertEquals("", TubeWidgetRules.titleFor(null))
        assertEquals("Hello", TubeWidgetRules.titleFor("  Hello  "))
        assertEquals(200, TubeWidgetRules.titleFor("x".repeat(500)).length)
    }

    @Test
    fun `recent rows are the newest three, never twice, never unfollowable`() {
        val rows = TubeWidgetRules.recentRows(
            listOf(
                entry("aaaaaaaaaaa", 5),
                entry("bad/id", 4),
                entry("bbbbbbbbbbb", 3),
                entry("aaaaaaaaaaa", 2),
                entry("ccccccccccc", 1),
                entry("ddddddddddd", 0),
            ),
        )
        assertEquals(
            listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"),
            rows.map { it.videoId },
        )
    }

    @Test
    fun `recent rows of an empty history are empty`() {
        assertEquals(emptyList<TubeHistoryEntry>(), TubeWidgetRules.recentRows(emptyList()))
        assertEquals(
            emptyList<TubeHistoryEntry>(),
            TubeWidgetRules.recentRows(listOf(entry("aaaaaaaaaaa", 1)), max = 0),
        )
    }

    private fun session(
        id: String,
        channel: String,
        seconds: Long,
        at: Long,
        isSong: Boolean = false,
    ) = TubeWatchSession(
        videoId = id,
        title = "Video $id",
        channelName = channel,
        thumbnailUrl = null,
        secondsWatched = seconds,
        startedAt = at,
        isSong = isSong,
    )

    @Test
    fun `your week folds the last seven calendar days and its bars sum to its total`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 23, 7, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        fun daysAgo(days: Int, hour: Int): Long = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -days)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis
        val week = TubeWidgetRules.weekSummary(
            listOf(
                session("aaaaaaaaaaa", "Channel A", 3600, daysAgo(0, 20)),
                session("bbbbbbbbbbb", "Channel B", 600, daysAgo(0, 21), isSong = true),
                session("ccccccccccc", "Channel A", 1800, daysAgo(6, 9)),
                // The eighth calendar day: the Recap screen's rolling period
                // still holds its evening, the widget's seven days do not.
                session("ddddddddddd", "Channel A", 9999, daysAgo(7, 23)),
                // A clock moved backwards: not counted until it has happened.
                session("eeeeeeeeeee", "Channel A", 500, now + 60 * 60 * 1000),
            ),
            now,
        )
        assertEquals(6000L, week.totalSeconds)
        assertEquals(5400L, week.videoSeconds)
        assertEquals(600L, week.songSeconds)
        assertEquals(3, week.sessions)
        assertEquals("Channel A", week.topChannelName)
        assertEquals(5400L, week.topChannelSeconds)
        assertEquals(7, week.days.size)
        assertEquals(1800L, week.days[0].seconds)
        assertEquals(4200L, week.days[6].seconds)
        assertEquals(week.totalSeconds, week.days.sumOf { it.seconds })
        assertEquals(1f, week.days[6].fraction)
        assertEquals(1800f / 4200f, week.days[0].fraction)
    }

    @Test
    fun `your week of an empty ledger is seven quiet days`() {
        val week = TubeWidgetRules.weekSummary(emptyList(), 1_700_000_000_000L)
        assertEquals(0L, week.totalSeconds)
        assertEquals(0, week.sessions)
        assertNull(week.topChannelName)
        assertEquals(7, week.days.size)
        assertEquals(0L, week.days.sumOf { it.seconds })
        assertEquals(0f, week.days.maxOf { it.fraction })
    }

    private fun download(
        id: String,
        bytes: Long,
        completed: Boolean = false,
        active: Boolean = false,
    ) = TubeDownloadWidgetEntry(
        videoId = id,
        title = "Video $id",
        channelName = "Channel",
        stateText = "720p · Downloaded",
        bytesDownloaded = bytes,
        completed = completed,
        active = active,
    )

    @Test
    fun `download rows are the newest three, one per video, never unfollowable`() {
        val rows = TubeWidgetRules.downloadRows(
            listOf(
                download("aaaaaaaaaaa", 100, active = true),
                download("bad/id", 100, completed = true),
                download("bbbbbbbbbbb", 200, completed = true),
                // A second quality of the first video: the same tap, no row.
                download("aaaaaaaaaaa", 50, completed = true),
                download("ccccccccccc", 300, completed = true),
                download("ddddddddddd", 400, completed = true),
            ),
        )
        assertEquals(
            listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"),
            rows.map { it.videoId },
        )
        assertEquals(
            emptyList<TubeDownloadWidgetEntry>(),
            TubeWidgetRules.downloadRows(emptyList()),
        )
    }

    @Test
    fun `download summary counts videos once and every file's bytes`() {
        val summary = TubeWidgetRules.downloadSummary(
            listOf(
                download("aaaaaaaaaaa", 100, active = true),
                // Same video, second quality already saved: one video,
                // ready and active at once, both files' bytes held.
                download("aaaaaaaaaaa", 50, completed = true),
                download("bbbbbbbbbbb", 200, completed = true),
                download("ccccccccccc", -5),
                download("bad/id", 999, completed = true),
            ),
        )
        assertEquals(3, summary.videos)
        assertEquals(2, summary.ready)
        assertEquals(1, summary.active)
        assertEquals(350L, summary.bytesDownloaded)
        val empty = TubeWidgetRules.downloadSummary(emptyList())
        assertEquals(0, empty.videos)
        assertEquals(0L, empty.bytesDownloaded)
    }
}
