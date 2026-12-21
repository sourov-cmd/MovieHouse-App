package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlin.random.Random
import org.junit.Test

/**
 * The music queue and the synced-lyrics parser, checked directly — no
 * Android, no network: both are pure logic, so the tests run on the plain
 * JUnit runner.
 */
class TubeLyricsQueueTest {

    private fun song(id: String) = TubeSong(
        videoId = id,
        title = "Song $id",
        artist = "Artist",
        album = null,
        thumbnailUrl = null,
        durationText = null,
    )

    private val shelf = listOf(song("a"), song("b"), song("c"))

    @Test
    fun `queue starts at the tapped song in its list`() {
        val q = TubeMusicQueue.of(shelf, song("b"))
        assertEquals(1, q.index)
        assertEquals("b", q.current?.videoId)
        assertEquals("c", q.next(TubeRepeatMode.OFF, auto = true)?.current?.videoId)
        assertEquals("a", q.previous()?.current?.videoId)
    }

    @Test
    fun `a song outside the list is a queue of itself`() {
        val q = TubeMusicQueue.of(shelf, song("z"))
        assertEquals(listOf("z"), q.songs.map { it.videoId })
        assertNull(q.next(TubeRepeatMode.OFF, auto = true))
        assertNull(q.previous())
    }

    @Test
    fun `repeat off stops at the end, repeat all wraps`() {
        val last = TubeMusicQueue.of(shelf, song("c"))
        assertNull(last.next(TubeRepeatMode.OFF, auto = true))
        assertNull(last.next(TubeRepeatMode.OFF, auto = false))
        assertEquals("a", last.next(TubeRepeatMode.ALL, auto = true)?.current?.videoId)
    }

    @Test
    fun `repeat one replays on its own end but manual next moves on`() {
        val q = TubeMusicQueue.of(shelf, song("b"))
        assertEquals(1, q.next(TubeRepeatMode.ONE, auto = true)?.index)
        assertEquals("c", q.next(TubeRepeatMode.ONE, auto = false)?.current?.videoId)
        val last = TubeMusicQueue.of(shelf, song("c"))
        assertNull(last.next(TubeRepeatMode.ONE, auto = false))
    }

    @Test
    fun `jump lands only inside the queue`() {
        val q = TubeMusicQueue.of(shelf, song("a"))
        assertEquals("c", q.jumpTo(2)?.current?.videoId)
        assertNull(q.jumpTo(3))
        assertNull(q.jumpTo(-1))
    }

    @Test
    fun `shuffle keeps the playing song first and every song exactly once`() {
        val five = listOf(song("a"), song("b"), song("c"), song("d"), song("e"))
        val order = TubeMusicQueue.shuffledOrder(five, song("c"), Random(7))
        assertEquals("c", order.first().videoId)
        assertEquals(
            listOf("a", "b", "c", "d", "e"),
            order.map { it.videoId }.sorted(),
        )
        // Same seed, same order: the shuffle is made once, not re-rolled.
        assertEquals(order, TubeMusicQueue.shuffledOrder(five, song("c"), Random(7)))
        // Next walks the shuffled order, Previous walks back through it.
        val q = TubeMusicQueue.of(order, song("c"))
        assertEquals(order[1].videoId, q.next(TubeRepeatMode.OFF, auto = true)?.current?.videoId)
        assertNull(q.previous())
    }

    @Test
    fun `shuffle of a song outside the list leads with it, empty list is itself`() {
        val order = TubeMusicQueue.shuffledOrder(shelf, song("z"), Random(7))
        assertEquals("z", order.first().videoId)
        assertEquals(listOf("a", "b", "c", "z"), order.map { it.videoId }.sorted())
        assertEquals(
            listOf("z"),
            TubeMusicQueue.shuffledOrder(emptyList(), song("z"), Random(7)).map { it.videoId },
        )
    }

    @Test
    fun `same songs is order aside, duplicates counted`() {
        assertTrue(TubeMusicQueue.sameSongs(shelf, listOf(song("c"), song("a"), song("b"))))
        assertTrue(!TubeMusicQueue.sameSongs(shelf, listOf(song("a"), song("b"))))
        assertTrue(
            !TubeMusicQueue.sameSongs(
                listOf(song("a"), song("a"), song("b")),
                listOf(song("a"), song("b"), song("b")),
            ),
        )
    }

    @Test
    fun `play next lands behind the playing song, moved not doubled`() {
        assertEquals(
            listOf("a", "z", "b", "c"),
            TubeMusicQueueEdit.playNext(shelf, "a", song("z")).map { it.videoId },
        )
        assertEquals(
            listOf("b", "a", "c"),
            TubeMusicQueueEdit.playNext(shelf, "b", song("a")).map { it.videoId },
        )
        assertEquals(
            shelf.map { it.videoId },
            TubeMusicQueueEdit.playNext(shelf, "b", song("b")).map { it.videoId },
        )
        assertEquals(
            listOf("z"),
            TubeMusicQueueEdit.playNext(emptyList(), null, song("z")).map { it.videoId },
        )
    }

    @Test
    fun `add to queue lands at the end, moved not doubled`() {
        assertEquals(
            listOf("a", "b", "c", "z"),
            TubeMusicQueueEdit.addToQueue(shelf, "a", song("z")).map { it.videoId },
        )
        assertEquals(
            listOf("b", "c", "a"),
            TubeMusicQueueEdit.addToQueue(shelf, "b", song("a")).map { it.videoId },
        )
        assertEquals(
            listOf("z"),
            TubeMusicQueueEdit.addToQueue(shelf, null, song("z")).map { it.videoId },
        )
    }

    @Test
    fun `a hand-made caption track beats an auto-generated one`() {
        val auto = TubeCaptionTrack("en", "English (auto-generated)", "https://x/auto", true)
        val hand = TubeCaptionTrack("en", "English", "https://x/hand", false)
        assertEquals(hand, TubeLyrics.pickTrack(listOf(auto, hand)))
        assertEquals(auto, TubeLyrics.pickTrack(listOf(auto)))
        assertNull(TubeLyrics.pickTrack(emptyList()))
    }

    @Test
    fun `vtt cues become timed lines with tags and entities stripped`() {
        val vtt = """
            WEBVTT

            NOTE this block is not a cue

            00:00:01.000 --> 00:00:03.500 align:start position:0%
            <00:00:01.000><c>First</c> line &amp; more

            00:03.500 --> 00:06.000
            Second line
            continues here
        """.trimIndent()
        val lines = TubeLyrics.parseVtt(vtt)
        assertEquals(2, lines.size)
        assertEquals(TubeLyricLine(1000, 3500, "First line & more"), lines[0])
        assertEquals(TubeLyricLine(3500, 6000, "Second line continues here"), lines[1])
    }

    @Test
    fun `rolling auto captions repeating a line merge into one`() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:02.000
            Same words

            00:00:02.000 --> 00:00:03.000
            Same words

            00:00:05.000 --> 00:00:06.000
            New words
        """.trimIndent()
        val lines = TubeLyrics.parseVtt(vtt)
        assertEquals(2, lines.size)
        assertEquals(TubeLyricLine(1000, 3000, "Same words"), lines[0])
    }

    @Test
    fun `empty and wordless vtt gives no lines`() {
        assertEquals(emptyList<TubeLyricLine>(), TubeLyrics.parseVtt(""))
        assertEquals(
            emptyList<TubeLyricLine>(),
            TubeLyrics.parseVtt("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\n<c></c>\n"),
        )
    }

    @Test
    fun `active line is the last one that has started`() {
        val lines = listOf(
            TubeLyricLine(1000, 2000, "one"),
            TubeLyricLine(3000, 4000, "two"),
        )
        assertEquals(-1, TubeLyrics.activeIndex(lines, 500))
        assertEquals(0, TubeLyrics.activeIndex(lines, 1000))
        assertEquals(0, TubeLyrics.activeIndex(lines, 2500))
        assertEquals(1, TubeLyrics.activeIndex(lines, 9000))
        assertEquals(-1, TubeLyrics.activeIndex(emptyList(), 9000))
    }

    @Test
    fun `lyric lines become lrc text for the download tag`() {
        val lines = listOf(
            TubeLyricLine(1000, 3500, "First line"),
            TubeLyricLine(62_340, 65_000, "Second line"),
            TubeLyricLine(70_000, 71_000, "  "),
        )
        assertEquals(
            "[00:01.00]First line\n[01:02.34]Second line",
            TubeLyrics.lrcText(lines),
        )
        assertEquals("", TubeLyrics.lrcText(emptyList()))
    }
}
