package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.AudioMenuRow
import dev.sourovstore.moviehouse.ui.player.markPlayingRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE AUDIO LIST SAYS WHICH LANGUAGE IS PLAYING
 * =============================================================================
 * THE OWNER, 2026-09-24: *“যেই অডিও দেখায় সেই অনুযায়ী অডিও না চলে অন্য ভাষায় চলা”*, and his
 * recording of 2026-09-25 shows the other half: the Audio panel lists Original / Hindi / esla
 * dub / ptbr dub / ukr dub with **no tick on any row**, while the reference app's panel in the
 * same second reads `Original Audio ✓`.
 *
 * Cause: rows built from the file's own tracks know whether they are selected, but rows that
 * stand for another file cannot — and the playing file is deliberately left out of the list, so
 * on a title whose languages live in separate files (most of them here) nothing was ever marked.
 */
class AudioTickTest {

    private fun row(label: String, url: String = "", code: String? = null, inStream: Boolean = false, sel: Boolean = false) =
        AudioMenuRow(label = label, langCode = code, inStream = inStream, sourceUrl = url, selected = sel)

    @Test
    fun `the row for the file that is playing carries the tick`() {
        val rows = listOf(
            row("Original", "https://a/original.mpd"),
            row("Hindi", "https://a/hindi.mpd", "hi"),
            row("Spanish", "https://a/es.mpd", "es"),
        )
        val marked = markPlayingRow(rows, currentUrl = "https://a/hindi.mpd", playingLanguage = null)
        assertEquals(1, marked.count { it.selected })
        assertTrue(marked[1].selected)
    }

    @Test
    fun `with no file to match, the language really coming out is ticked`() {
        // This is his frame: the playing copy is not one of the rows (it was left out), but the
        // pill already knows the film is in Hindi.
        val rows = listOf(row("Original"), row("Hindi", code = "hi"), row("Ukrainian", code = "uk"))
        val marked = markPlayingRow(rows, currentUrl = null, playingLanguage = "Hindi")
        assertEquals(1, marked.count { it.selected })
        assertTrue(marked[1].selected)
    }

    @Test
    fun `a tick the tracks already put somewhere is never moved`() {
        val rows = listOf(
            row("English", code = "en", inStream = true, sel = true),
            row("Hindi", "https://a/hindi.mpd", "hi"),
        )
        val marked = markPlayingRow(rows, currentUrl = "https://a/hindi.mpd", playingLanguage = "Hindi")
        assertTrue("the file's own track is the truth", marked[0].selected)
        assertEquals(1, marked.count { it.selected })
    }

    @Test
    fun `nothing is invented when nothing is known`() {
        val rows = listOf(row("Original"), row("Hindi", code = "hi"))
        val marked = markPlayingRow(rows, currentUrl = null, playingLanguage = null)
        assertEquals(0, marked.count { it.selected })
        // A language nobody is listening to does not get a tick either.
        assertEquals(0, markPlayingRow(rows, null, "Telugu").count { it.selected })
    }

    @Test
    fun `exactly one row is ever ticked`() {
        val rows = listOf(
            row("Hindi", "https://a/hindi.mpd", "hi"),
            row("Hindi", "https://b/hindi.mpd", "hi"),
        )
        val marked = markPlayingRow(rows, currentUrl = null, playingLanguage = "Hindi")
        assertEquals(1, marked.count { it.selected })
    }
}
