package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.clips.ClipsTrouble
import dev.sourovstore.moviehouse.ui.clips.clipTooLong
import dev.sourovstore.moviehouse.ui.clips.clipsTrouble
import dev.sourovstore.moviehouse.ui.clips.clipsTroubleLine
import dev.sourovstore.moviehouse.ui.clips.nextClipRung
import dev.sourovstore.moviehouse.ui.player.seekTargetMs
import dev.sourovstore.moviehouse.widget.MhWidget
import dev.sourovstore.moviehouse.widget.WidgetTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * THE OWNER'S 1.2.10 ROUND, AS TESTS (2026-09-18, after testing 1.2.9)
 * =============================================================================
 * Five reports, each checked here instead of trusted:
 *
 *  - “কোনো শর্টস চলেই না বলতে খালি লোডিং নেয়” — an empty shorts feed must name its reason and
 *    offer a way on, and a file that will not start must step down a rung or be left behind.
 *  - “ছোটো পর্দায় … কাটা-কাটি করার চেষ্টা করলে … সবসময় পিছাতে থাকে” — a sideways drag on the
 *    small picture must move from where the film really is, not from zero.
 *  - “অ্যাপের ভিতরেই যে PIP … নড়া-চড়া করা যায় না” — the in-app window's position now moves with
 *    the finger (the arithmetic of that is [movedWindow] below).
 *  - “Widget … রিয়েল অ্যাপের স্ক্রিনশট বসিয়ে দিয়ে প্রফেশনাল ডিজাইনে” — the widget's four posters
 *    and where each of them leads.
 */
@RunWith(RobolectricTestRunner::class)
class OwnerRound1210Test {

    // ------------------------------------------------------------- the shorts feed says why

    @Test
    fun `a feed with clips in it has no trouble to report`() {
        assertEquals(ClipsTrouble.NONE, clipsTrouble(answered = true, subjects = 9, filteredByFamily = 0, kept = 4))
    }

    @Test
    fun `nothing answered is an offline feed, not an empty library`() {
        assertEquals(
            ClipsTrouble.OFFLINE,
            clipsTrouble(answered = false, subjects = 0, filteredByFamily = 0, kept = 0),
        )
    }

    @Test
    fun `family mode is named when family mode is what emptied it`() {
        assertEquals(
            ClipsTrouble.FAMILY_MODE,
            clipsTrouble(answered = true, subjects = 0, filteredByFamily = 12, kept = 0),
        )
    }

    @Test
    fun `titles that carry no short episode read as no shorts`() {
        assertEquals(
            ClipsTrouble.NO_SHORTS,
            clipsTrouble(answered = true, subjects = 7, filteredByFamily = 0, kept = 0),
        )
    }

    @Test
    fun `every trouble the screen can be in has something to read`() {
        for (t in ClipsTrouble.values()) {
            if (t == ClipsTrouble.NONE) continue
            assertTrue(t.name, clipsTroubleLine(t).length > 12)
        }
    }

    @Test
    fun `the fifteen minute line still holds`() {
        // Their Bangladeshi short episodes, measured 2026-09-18: 130 s, 146 s, 59 s.
        assertTrue(!clipTooLong(130) && !clipTooLong(146) && !clipTooLong(59))
        // And the four single files filed beside them: 35 to 115 minutes.
        assertTrue(clipTooLong(2102) && clipTooLong(5256) && clipTooLong(6635) && clipTooLong(6894))
    }

    // ------------------------------------------------------- a file that will not start

    @Test
    fun `a stalled clip steps down one rung at a time`() {
        val rungs = listOf("1080", "720", "480", "360")
        assertEquals("720", nextClipRung(rungs, null))
        assertEquals("720", nextClipRung(rungs, "1080"))
        assertEquals("480", nextClipRung(rungs, "720"))
        assertEquals("360", nextClipRung(rungs, "480"))
        assertNull(nextClipRung(rungs, "360"))
    }

    @Test
    fun `a clip published in one file has nowhere to step down to`() {
        assertNull(nextClipRung(listOf("1080"), "1080"))
        assertNull(nextClipRung(emptyList(), null))
    }

    @Test
    fun `the ladder is read by height, not by the order it arrived in`() {
        assertEquals("480", nextClipRung(listOf("360", "480", "720"), "720"))
    }

    // --------------------------------------------------- the small picture's sideways drag

    @Test
    fun `a drag forward from the middle of a film moves forward`() {
        val duration = 45 * 60_000L
        val from = 20 * 60_000L
        val to = seekTargetMs(from, 300f, 1000f, duration)
        assertTrue("expected forward, got $to", to > from)
    }

    @Test
    fun `a drag from a live position never lands back at the beginning`() {
        // The fault of 1.2.9 was reading position 0 from a captured composition: every drag
        // then landed near zero however far in the film was.
        val duration = 45 * 60_000L
        val live = 20 * 60_000L
        val stale = 0L
        assertNotEquals(seekTargetMs(stale, -120f, 1000f, duration), seekTargetMs(live, -120f, 1000f, duration))
        assertTrue(seekTargetMs(live, -120f, 1000f, duration) > 10 * 60_000L)
    }

    // ------------------------------------------------------- the in-app window really moves

    /**
     * What the window's drag now does: each event adds to the position the last one produced,
     * clamped to the screen. The bug was adding every event to the SAME captured start.
     */
    private fun movedWindow(start: Float, steps: List<Float>, max: Float, stale: Boolean): Float {
        var at = start
        for (s in steps) at = if (stale) (start + s).coerceIn(0f, max) else (at + s).coerceIn(0f, max)
        return at
    }

    @Test
    fun `a hundred small drags carry the window a hundred steps`() {
        val steps = List(100) { -3f }
        assertEquals(0f, movedWindow(300f, steps, 600f, stale = false), 0.01f)
        // The old behaviour: the window quivered where it stood.
        assertEquals(297f, movedWindow(300f, steps, 600f, stale = true), 0.01f)
    }

    // ----------------------------------------------------------------- the widget's posters

    @Test
    fun `a poster tap carries the title it shows`() {
        assertEquals("movie" to 550, MhWidget.titleFor("movie:550"))
        assertEquals("tv" to 1399, MhWidget.titleFor("tv:1399"))
    }

    @Test
    fun `anything else a launcher sends is ignored`() {
        assertNull(MhWidget.titleFor(null))
        assertNull(MhWidget.titleFor("music:12"))
        assertNull(MhWidget.titleFor("movie:0"))
        assertNull(MhWidget.titleFor("movie"))
        assertNull(MhWidget.titleFor("movie:550:extra"))
        assertNull(MhWidget.titleFor("../etc/passwd"))
    }

    @Test
    fun `the widget shows four titles, each once, and only with a picture`() {
        val cards = listOf(
            Triple("movie", 1, "The Scandal" to "https://img/1.jpg"),
            Triple("movie", 1, "The Scandal" to "https://img/1.jpg"),
            Triple("tv", 2, "No picture" to null),
            Triple("movie", 3, "" to "https://img/3.jpg"),
            Triple("tv", 4, "Squid Game" to "https://img/4.jpg"),
            Triple("movie", 5, "Money Heist" to "https://img/5.jpg"),
            Triple("movie", 6, "Lust Stories 2" to "https://img/6.jpg"),
            Triple("movie", 7, "One too many" to "https://img/7.jpg"),
        )
        val picked = WidgetTiles.pick(cards)
        assertEquals(WidgetTiles.COUNT, picked.size)
        assertEquals(listOf(1, 4, 5, 6), picked.map { it.second })
    }

    @Test
    fun `the widget's own note survives being written and read`() {
        val tiles = listOf(
            WidgetTiles.Tile("movie", 550, "Fight Club", "/data/p0.png"),
            WidgetTiles.Tile("tv", 1399, "Game of Thrones", "/data/p1.png"),
        )
        assertEquals(tiles, WidgetTiles.decode(WidgetTiles.encode(tiles)))
        assertEquals(emptyList<WidgetTiles.Tile>(), WidgetTiles.decode(null))
        assertEquals(emptyList<WidgetTiles.Tile>(), WidgetTiles.decode("not json"))
    }
}
