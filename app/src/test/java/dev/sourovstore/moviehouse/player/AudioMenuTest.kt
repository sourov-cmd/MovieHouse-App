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

    private fun src(url: String, provider: String) =
        PlaySource(id = url, provider = provider, type = "dash", url = url)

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
        assertTrue(rows[1].provider.startsWith("Server 4"))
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
}
