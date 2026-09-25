package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.StreamAudio
import dev.sourovstore.moviehouse.data.StreamKind
import dev.sourovstore.moviehouse.data.StreamShape
import dev.sourovstore.moviehouse.data.StreamVideo
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.audioMenuWorthShowing
import dev.sourovstore.moviehouse.ui.player.audioSwitchNote
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import dev.sourovstore.moviehouse.ui.player.editionLanguage
import dev.sourovstore.moviehouse.ui.player.wantedEditionName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The audio menu's rules, which are all about not lying.
 *
 * The shape of the problem, measured on the live sheet 2026-09-09: one edition carries one
 * audio track, the film's other languages live in other editions, and the sheet's own labels
 * are wrong often enough to be useless ("Epsilon - Portuguese" was measured carrying `und`).
 * So the menu may only name a language a manifest stated, and it must never send a viewer to
 * another server for something the file in front of them already has.
 */
class AudioMenuTest {

    private fun src(url: String, provider: String, origin: Boolean = true) =
        PlaySource(id = url, provider = provider, type = "dash", url = url, origin = origin)

    private fun shape(vararg langs: String, height: Int = 1080) = StreamShape(
        kind = StreamKind.DASH,
        audio = langs.map { StreamAudio(lang = it) },
        video = listOf(StreamVideo(height = height, bitrate = 1_000_000)),
        durationSec = 7200,
    )

    private fun track(lang: String, label: String, group: Int, selected: Boolean = false) =
        AudioOption(group = group, track = 0, language = lang, label = label, channels = 2, selected = selected)

    @Test
    fun `the running file's own tracks come first and stay switchable in place`() {
        val rows = buildAudioMenu(
            audios = listOf(track("hi", "Hindi", 0, selected = true), track("en", "English", 1)),
            sources = emptyList(),
            shapes = emptyMap(),
            currentUrl = "https://a/master.m3u8",
        )
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.inStream })
        assertEquals("Hindi", rows[0].label)
        assertTrue(rows[0].selected)
    }

    @Test
    fun `a language measured on another server is offered, and says which server`() {
        val a = src("https://a/1.mpd", "Server 1")
        val b = src("https://b/2.mpd", "Server 4")
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(a, b),
            shapes = mapOf(b.url to shape("hin")),
            currentUrl = a.url,
        )
        assertEquals(2, rows.size)
        assertEquals("Hindi", rows[1].label)
        assertFalse(rows[1].inStream)
        assertEquals("hi", rows[1].langCode)
        assertEquals(b.url, rows[1].sourceUrl)
        // A ROW IS THE LANGUAGE AND NOTHING ELSE (owner, 2026-09-25): *“শুধু কোয়ালিটি দেখাবো
        // সার্ভার নয়”*. `AudioMenuRow.provider` carried the server's name and its claimed height
        // for the sheet to print; both are gone, so the row's whole visible text is its label.
        assertEquals("Hindi", rows[1].label)
    }

    /**
     * FROM 1.2.5: only the library's own copies may add a language row.
     *
     * The owner's report of 2026-09-17 was that the audio list offered languages the
     * reference app does not have and that picking them changed nothing — those rows came
     * from re-publishers' manifests, which state a language and then play a single track
     * of whatever they really hold. A row nobody can be given is not an option.
     */
    @Test
    fun `a third-party server's stated language is not offered at all`() {
        val a = src("https://a/1.mpd", "Server 1")
        val b = src("https://b/2.mpd", "Server 4", origin = false)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(a, b),
            shapes = mapOf(b.url to shape("hin")),
            currentUrl = a.url,
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `a language already in this file is never repeated as a server switch`() {
        val a = src("https://a/1.mpd", "Server 1")
        val b = src("https://b/2.mpd", "Server 2")
        val rows = buildAudioMenu(
            audios = listOf(track("hin", "Hindi", 0, selected = true)),
            sources = listOf(a, b),
            shapes = mapOf(b.url to shape("hi")),
            currentUrl = a.url,
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `a server that states no language is not turned into one`() {
        val a = src("https://a/1.mpd", "Server 1")
        val b = src("https://b/2.mpd", "Server 2")
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(a, b),
            shapes = mapOf(b.url to shape("und", "mul")),
            currentUrl = a.url,
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `one row is not a choice, so the button stays away`() {
        assertFalse(audioMenuWorthShowing(emptyList()))
        assertFalse(
            audioMenuWorthShowing(
                buildAudioMenu(listOf(track("hi", "Hindi", 0, true)), emptyList(), emptyMap(), null)
            )
        )
        val a = src("https://a/1.mpd", "Server 1")
        val b = src("https://b/2.mpd", "Server 2")
        assertTrue(
            audioMenuWorthShowing(
                buildAudioMenu(
                    listOf(track("hi", "Hindi", 0, true)), listOf(a, b),
                    mapOf(b.url to shape("ta")), a.url,
                )
            )
        )
    }

    @Test
    fun `an origin edition is offered by the catalogue's own name, unmeasured`() {
        // The owner's example, measured 2026-09-16: Vinaya Vidheya Rama [Hindi] carries
        // dubs = Hindi dub + Telugu dub, and MovieBox's own Audio menu lists exactly
        // those. The Telugu edition's manifest has not been probed yet — the catalogue's
        // word is enough for an origin source, and the row still moves the film there.
        val hindi = src("https://a/1.mpd", "Server 1").copy(label = "Hindi dub", origin = true)
        val telugu = src("https://b/2.mpd", "Server 2").copy(label = "Telugu dub", origin = true, height = 720)
        val rows = buildAudioMenu(
            audios = listOf(track("hin", "Hindi", 0, selected = true)),
            sources = listOf(hindi, telugu),
            shapes = emptyMap(),
            currentUrl = hindi.url,
        )
        assertEquals(2, rows.size)
        assertEquals("Telugu", rows[1].label)
        assertEquals("te", rows[1].langCode)
        assertFalse(rows[1].inStream)
        assertEquals(telugu.url, rows[1].sourceUrl)
        // No claimed height on the row either (owner, 2026-09-25): 720 here was the server's
        // own claim, and claims measured that day were wrong as often as right.
        assertEquals("Telugu", rows[1].label)
        assertTrue(audioMenuWorthShowing(rows))
    }

    @Test
    fun `a third-party label is still never believed, and neither is a non-language`() {
        // "Epsilon - Portuguese" was measured carrying `und` — that rule stands for
        // everything that is not the origin catalogue speaking about its own editions.
        val a = src("https://a/1.mpd", "Server 1")
        val thirdParty = src("https://b/2.mpd", "Epsilon").copy(label = "Portuguese")
        val originNoise = src("https://c/3.mpd", "Server 3").copy(label = "Latest", origin = true)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(a, thirdParty, originNoise),
            shapes = emptyMap(),
            currentUrl = a.url,
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `a dub edition whose language this file already has is not repeated`() {
        val a = src("https://a/1.mpd", "Server 1")
        val dub = src("https://b/2.mpd", "Server 2").copy(label = "Hindi dub", origin = true)
        val rows = buildAudioMenu(
            audios = listOf(track("hin", "Hindi", 0, selected = true)),
            sources = listOf(a, dub),
            shapes = emptyMap(),
            currentUrl = a.url,
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].inStream)
    }

    @Test
    fun `what the edition label plainly names is read, the rest is refused`() {
        assertEquals("Telugu", editionLanguage("Telugu dub"))
        assertEquals("Bengali", editionLanguage("Bengali dub"))
        assertEquals("Hindi", editionLanguage("Hindi"))
        assertEquals("Original", editionLanguage("Original Audio"))
        assertEquals("Original", editionLanguage("original"))
        assertNull(editionLanguage("Latest"))
        assertNull(editionLanguage("Server 2"))
        assertNull(editionLanguage(""))
        assertNull(editionLanguage(null))
    }

    @Test
    fun `a dub switch to an untagged file is not called a broken promise`() {
        // MovieBox's dubbed editions usually carry one untagged track (measured
        // 2026-09-16). Untagged cannot contradict the ask — stay quiet.
        assertNull(audioSwitchNote("te", listOf(track("und", "Original", 0, selected = true))))
        assertNull(audioSwitchNote("te", listOf(track("", "Original", 0, selected = true))))
        // A file that plainly states another language still gets named.
        assertEquals(
            "This server plays English, not Telugu.",
            audioSwitchNote("te", listOf(track("eng", "English", 0, selected = true))),
        )
    }

    @Test
    fun `after a switch the viewer is told the truth about what is playing`() {
        // Asked for Hindi and got it: nothing to explain.
        assertNull(audioSwitchNote("hi", listOf(track("hin", "Hindi", 0, selected = true))))
        // Asked for Hindi and the file turned out to be English: say so, name the truth.
        val note = audioSwitchNote("hi", listOf(track("eng", "English", 0, selected = true)))
        assertEquals("This server plays English, not Hindi.", note)
        // Nothing asked, nothing claimed.
        assertNull(audioSwitchNote(null, listOf(track("eng", "English", 0, selected = true))))
        // Tracks not read yet: stay quiet rather than accuse a server.
        assertNull(audioSwitchNote("hi", emptyList()))
    }

    /**
     * The owner's report of 2026-09-21, and the measurement behind it. The catalogue names
     * its one-language servers itself — "Delta - Hindi", "Epsilon - Kannada dub" — and the
     * gateway vouched for each of them (ok = true, HTTP 206 measured live). The old
     * origin-only rule added none of them, so a title whose languages the small screen still
     * listed had no Audio button at all on the full screen.
     */
    @Test
    fun `the catalogue's own per-language servers become the audio list`() {
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - English", ok = true)
        val hindi = src("https://b/2.mpd", "Server 6").copy(label = "Delta - Hindi", ok = true)
        val telugu = src("https://c/3.mpd", "Server 4").copy(label = "Track10 - Telugu", ok = true)
        val kannada = src("https://d/4.mpd", "Server 7").copy(label = "Epsilon - Kannada dub", ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(playing, hindi, telugu, kannada),
            shapes = emptyMap(),
            currentUrl = playing.url,
        )
        // English is already the running file, so it is not offered a second time.
        assertEquals(listOf("English", "Hindi", "Telugu", "Kannada"), rows.map { it.label })
        assertEquals("hi", rows[1].langCode)
        assertEquals(hindi.url, rows[1].sourceUrl)
        assertFalse(rows[1].inStream)
        assertTrue(audioMenuWorthShowing(rows))
    }

    /** A source the catalogue measured and rejected is never offered as a language. */
    @Test
    fun `a server that answered with a refusal is not offered`() {
        val playing = src("https://a/1.mpd", "Server 1").copy(label = "Alpha - English", ok = true)
        val dead = src("https://b/2.mpd", "Server 11", origin = false)
            .copy(label = "Epsilon - Kannada dub", ok = false)
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English", 0, selected = true)),
            sources = listOf(playing, dead),
            shapes = emptyMap(),
            currentUrl = playing.url,
        )
        assertEquals(1, rows.size)
    }

    /** The label shapes the catalogue really writes, and the edition a page may name. */
    @Test
    fun `an edition label is read through its real shape`() {
        assertEquals("Hindi", editionLanguage("Delta - Hindi"))
        assertEquals("Kannada", editionLanguage("Epsilon - Kannada dub"))
        assertEquals("Tamil", editionLanguage("Halo - 720p Tamil"))
        assertEquals("Hindi", editionLanguage("Hindi · 3 subtitle languages"))
        assertNull(editionLanguage("Epsilon"))
        assertNull(editionLanguage("Latest"))
    }

    /**
     * The small screen's Resources chip is choosing an EDITION, and it must outrank the
     * bracket in the title — otherwise a viewer who picks the Kannada edition of a
     * `[Hindi]` title is handed the Hindi file back and hears Hindi again.
     */
    @Test
    fun `the edition the page asked for wins over the title's bracket`() {
        assertEquals("Kannada", wantedEditionName("Kannada dub", "Hindi"))
        assertEquals("Kannada", wantedEditionName("Delta - Kannada dub", "Hindi"))
        assertEquals("Hindi", wantedEditionName(null, "Hindi"))
        assertEquals("Original", wantedEditionName("Original Audio", "Hindi"))
    }
}
