package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.audioMenuWorthShowing
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE FULL SCREEN OFFERS THE SAME LANGUAGES THE SMALL SCREEN DOES
 * =============================================================================
 * THE OWNER, 2026-09-22: *“কিছু কিছু ভিডিওর ক্ষেত্রে ছোটো পর্দায় Audio পরিবর্তনের সিস্টেম আসলেও বড়
 * পর্দায় অনেক অনেক ভিডিওতে পাওয়া যায় না”*.
 *
 * The small screen's Resources picker reads the subject's own `dubs` (`editionsOf`) and lists
 * every language edition; the full screen read only the servers measured for the running episode,
 * so on the many titles whose sibling editions were not in this sheet it had no Audio option at
 * all. The catalogue's editions are now passed in and fill exactly those gaps — last, so a
 * language reachable on an already-measured server is offered by that server, and the catalogue
 * only adds what no server here carried. See [buildAudioMenu].
 */
class AudioEditionsInFullscreenTest {

    private fun src(url: String, provider: String, origin: Boolean = true) =
        PlaySource(id = url, provider = provider, type = "dash", url = url, origin = origin)

    private fun track(lang: String, label: String, group: Int, selected: Boolean = false) =
        AudioOption(group = group, track = 0, language = lang, label = label, channels = 2, selected = selected)

    private fun dub(subjectId: String, name: String, code: String, original: Boolean = false) =
        MovieBoxMobile.Dub(subjectId = subjectId, name = name, code = code, original = original)

    @Test
    fun `catalogue editions fill in languages no server here carried`() {
        // The running file is English and this sheet has only the English server, but the
        // catalogue lists Hindi and Tamil editions — exactly what the small screen shows.
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - English", ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(playing),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editions = listOf(
                dub("sub-en", "English", "en", original = true),
                dub("sub-hi", "Hindi dub", "hi"),
                dub("sub-ta", "Tamil dub", "ta"),
            ),
        )
        // English is the running file, so its edition is not repeated; the other two appear.
        assertEquals(listOf("English", "Hindi", "Tamil"), rows.map { it.label })
        assertTrue(rows[0].inStream)
        // The catalogue rows carry their subject id and no server url — they are switched to by
        // resolving that subject's same episode.
        assertFalse(rows[1].inStream)
        assertEquals("sub-hi", rows[1].editionSubjectId)
        assertEquals("", rows[1].sourceUrl)
        assertEquals("hi", rows[1].langCode)
        assertEquals("sub-ta", rows[2].editionSubjectId)
        assertTrue(audioMenuWorthShowing(rows))
    }

    @Test
    fun `a language already reachable on a measured server is offered by that server, not the catalogue`() {
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - English", ok = true)
        val hindiServer = src("https://b/2.mpd", "Server 6").copy(label = "Delta - Hindi", ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(playing, hindiServer),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editions = listOf(dub("sub-hi", "Hindi dub", "hi")),
        )
        assertEquals(listOf("English", "Hindi"), rows.map { it.label })
        // Hindi comes from the measured server (instant), not the catalogue resolve.
        assertEquals(hindiServer.url, rows[1].sourceUrl)
        assertEquals("", rows[1].editionSubjectId)
    }

    @Test
    fun `an edition whose language the running file already has is never repeated`() {
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - Hindi", ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("hin", "Hindi", 0, selected = true)),
            sources = listOf(playing),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editions = listOf(dub("sub-hi", "Hindi dub", "hi")),
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `no editions means the menu behaves exactly as before`() {
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - English", ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(playing),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editions = emptyList(),
        )
        assertEquals(1, rows.size)
        assertFalse(audioMenuWorthShowing(rows))
    }
}
