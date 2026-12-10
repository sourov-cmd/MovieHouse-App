package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
