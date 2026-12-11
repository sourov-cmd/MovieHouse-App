package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `on repeat is only what was played twice, most played first`() {
        val now = 1_700_000_000_000L
        val rows = TubeWidgetRules.onRepeatRows(
            listOf(
                // Three plays: stands first however short they were.
                session("aaaaaaaaaaa", "Channel A", 60, now - 3000),
                session("aaaaaaaaaaa", "Channel A", 60, now - 2000),
                session("aaaaaaaaaaa", "Channel A", 60, now - 1000),
                // Two long plays of a song: second, on time over the next.
                session("bbbbbbbbbbb", "Artist B", 900, now - 5000, isSong = true),
                session("bbbbbbbbbbb", "Artist B", 900, now - 4000, isSong = true),
                // Two short plays: third.
                session("ccccccccccc", "Channel C", 30, now - 6000),
                session("ccccccccccc", "Channel C", 30, now - 500),
                // Played once: not a repeat, never padded in.
                session("ddddddddddd", "Channel D", 9999, now - 100),
                // A second play dated after now does not count yet, so
                // this one still stands at a single play.
                session("eeeeeeeeeee", "Channel E", 60, now - 100),
                session("eeeeeeeeeee", "Channel E", 60, now + 60_000),
                // An id the tap could not follow, however often played.
                session("bad/id", "Channel F", 60, now - 100),
                session("bad/id", "Channel F", 60, now - 50),
            ),
            now = now,
        )
        assertEquals(
            listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"),
            rows.map { it.videoId },
        )
        assertEquals(3, rows[0].plays)
        assertEquals(180L, rows[0].secondsWatched)
        assertEquals(now - 1000, rows[0].lastPlayedAt)
        assertEquals(false, rows[0].isSong)
        assertEquals(2, rows[1].plays)
        assertEquals(1800L, rows[1].secondsWatched)
        assertEquals(true, rows[1].isSong)
    }

    @Test
    fun `on repeat of an empty or single-play ledger is empty`() {
        val now = 1_700_000_000_000L
        assertEquals(
            emptyList<TubeOnRepeatEntry>(),
            TubeWidgetRules.onRepeatRows(emptyList(), now = now),
        )
        assertEquals(
            emptyList<TubeOnRepeatEntry>(),
            TubeWidgetRules.onRepeatRows(
                listOf(session("aaaaaaaaaaa", "Channel A", 600, now - 1000)),
                now = now,
            ),
        )
    }

    @Test
    fun `now playing names the registered item and its honest state`() {
        for (action in TubeNowPlayingAction.entries) {
            assertEquals(action, TubeWidgetRules.nowPlayingActionFor(action.id))
        }
        assertNull(TubeWidgetRules.nowPlayingActionFor("stop"))
        assertNull(TubeWidgetRules.nowPlayingActionFor(null))

        val song = TubeWidgetRules.nowPlayingState(
            videoId = "aaaaaaaaaaa", title = "A song", channelName = "Artist",
            isMusic = true, isShort = false, wantsToPlay = true, ended = false,
            hasNext = true, hasPrevious = true, backgroundPlay = true,
        )
        assertEquals("Song", song?.kindLabel)
        assertEquals("Playing", song?.stateLabel)
        assertEquals(true, song?.showPause)
        assertEquals(true, song?.canResume)

        // Ended wins over a kept play intent: Finished, Play offered again.
        val ended = TubeWidgetRules.nowPlayingState(
            videoId = "bbbbbbbbbbb", title = "", channelName = "Channel",
            isMusic = false, isShort = true, wantsToPlay = true, ended = true,
            hasNext = false, hasPrevious = false, backgroundPlay = false,
        )
        assertEquals("Short", ended?.kindLabel)
        assertEquals("Finished", ended?.stateLabel)
        assertEquals(false, ended?.showPause)
        assertEquals("MH Tube", ended?.title)
        assertEquals(false, ended?.canResume)

        // Nothing followable, nothing named.
        assertNull(
            TubeWidgetRules.nowPlayingState(
                videoId = "bad/id", title = "X", channelName = "Y",
                isMusic = false, isShort = false, wantsToPlay = true,
                ended = false, hasNext = false, hasPrevious = false,
                backgroundPlay = true,
            ),
        )
    }

    @Test
    fun `a playlist widget stands for its chosen list, or the newest`() {
        val newest = TubeLocalPlaylist("lp_new1", "Newest", 3000)
        val older = TubeLocalPlaylist("lp_old1", "Older", 2000)
        val lists = listOf(newest, older)
        // No choice, and the "always newest" choice, stand for the newest.
        assertEquals(newest, TubeWidgetRules.playlistForWidget(lists, null))
        assertEquals(newest, TubeWidgetRules.playlistForWidget(lists, ""))
        // A chosen list stands even though a newer one exists.
        assertEquals(older, TubeWidgetRules.playlistForWidget(lists, "lp_old1"))
        // A chosen list since deleted stands for nothing — never a
        // different list silently in its place.
        assertNull(TubeWidgetRules.playlistForWidget(lists, "lp_gone1"))
        assertNull(TubeWidgetRules.playlistForWidget(emptyList(), null))
        // Only our own list-id shape is followed from a tap.
        assertEquals("lp_abc_123", TubeWidgetRules.playlistIdFor(" lp_abc_123 "))
        assertNull(TubeWidgetRules.playlistIdFor(null))
        assertNull(TubeWidgetRules.playlistIdFor("PLyoutube123"))
        assertNull(TubeWidgetRules.playlistIdFor("lp_bad/id"))
        assertNull(TubeWidgetRules.playlistIdFor("lp_"))
    }

    @Test
    fun `playlist widget rows are the first videos in added order`() {
        fun item(id: String, at: Long) = TubeLocalPlaylistItem(
            playlistId = "lp_list1", videoId = id, title = "Video $id",
            channelName = "Channel", thumbnailUrl = null, addedAt = at,
        )
        val rows = TubeWidgetRules.playlistRows(
            listOf(
                item("aaaaaaaaaaa", 1000),
                item("bbbbbbbbbbb", 2000),
                // The same video again is the same tap, never a second row.
                item("aaaaaaaaaaa", 3000),
                // An id the tap could not follow is skipped, not shown.
                item("bad/id", 4000),
                item("ccccccccccc", 5000),
                item("ddddddddddd", 6000),
            ),
        )
        assertEquals(
            listOf("aaaaaaaaaaa", "bbbbbbbbbbb", "ccccccccccc"),
            rows.map { it.videoId },
        )
        assertEquals(
            emptyList<TubeLocalPlaylistItem>(),
            TubeWidgetRules.playlistRows(emptyList()),
        )
    }

    @Test
    fun `now playing never starts sound behind the background play switch`() {
        // Switch on: every control may act.
        for (action in TubeNowPlayingAction.entries) {
            assertTrue(
                TubeWidgetRules.nowPlayingControlAllowed(
                    action, wantsToPlay = false, ended = false,
                    backgroundPlay = true,
                ),
            )
        }
        // Switch off and paused: only seeking may act where it stands.
        assertFalse(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.TOGGLE, wantsToPlay = false,
                ended = false, backgroundPlay = false,
            ),
        )
        assertFalse(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.NEXT, wantsToPlay = false,
                ended = false, backgroundPlay = false,
            ),
        )
        assertTrue(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.BACK_10, wantsToPlay = false,
                ended = false, backgroundPlay = false,
            ),
        )
        // Switch off but already playing: pause and the queue walk stand.
        assertTrue(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.TOGGLE, wantsToPlay = true,
                ended = false, backgroundPlay = false,
            ),
        )
        assertTrue(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.PREVIOUS, wantsToPlay = true,
                ended = false, backgroundPlay = false,
            ),
        )
        // Finished is not playing, whatever intent it kept.
        assertFalse(
            TubeWidgetRules.nowPlayingControlAllowed(
                TubeNowPlayingAction.TOGGLE, wantsToPlay = true,
                ended = true, backgroundPlay = false,
            ),
        )
    }

    @Test
    fun `turntable record is labelled from the title and sized by state`() {
        val playing = TubeWidgetRules.turntableState(
            videoId = "aaaaaaaaaaa", title = "  blue sky", channelName = "Artist",
            isMusic = true, isShort = false, wantsToPlay = true, ended = false,
            backgroundPlay = true,
        )
        assertEquals("B", playing?.labelInitial)
        assertEquals(1000, playing?.discScalePermille)
        assertEquals("Song", playing?.nowPlaying?.kindLabel)
        assertEquals(true, playing?.nowPlaying?.showPause)
        // The same item always wears the same label colour, in range.
        val again = TubeWidgetRules.turntableState(
            videoId = "aaaaaaaaaaa", title = "blue sky", channelName = "Artist",
            isMusic = true, isShort = false, wantsToPlay = false, ended = false,
            backgroundPlay = false,
        )
        assertEquals(playing?.labelColourIndex, again?.labelColourIndex)
        assertTrue(again!!.labelColourIndex in 0..3)
        // Paused stands smaller, and starting sound still needs the switch.
        assertEquals(840, again.discScalePermille)
        assertEquals(false, again.nowPlaying.canResume)
    }

    @Test
    fun `turntable falls back for its letter and refuses a bad id`() {
        // No letter or digit in the title: the channel's stands; none
        // anywhere: "M", never an invented artwork.
        val fromChannel = TubeWidgetRules.turntableState(
            videoId = "bbbbbbbbbbb", title = "---", channelName = "zebra",
            isMusic = false, isShort = false, wantsToPlay = true, ended = true,
            backgroundPlay = true,
        )
        assertEquals("Z", fromChannel?.labelInitial)
        assertEquals("Finished", fromChannel?.nowPlaying?.stateLabel)
        assertEquals(840, fromChannel?.discScalePermille)
        val bare = TubeWidgetRules.turntableState(
            videoId = "ccccccccccc", title = "", channelName = "",
            isMusic = false, isShort = false, wantsToPlay = false, ended = false,
            backgroundPlay = true,
        )
        assertEquals("M", bare?.labelInitial)
        assertNull(
            TubeWidgetRules.turntableState(
                videoId = "bad/id", title = "X", channelName = "Y",
                isMusic = true, isShort = false, wantsToPlay = true,
                ended = false, backgroundPlay = true,
            ),
        )
    }
}
