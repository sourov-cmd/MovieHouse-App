package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.ui.player.AudioLabels
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.backReturnsToWatchPage
import dev.sourovstore.moviehouse.ui.player.backShrinksToWindow
import dev.sourovstore.moviehouse.ui.player.bestOfEdition
import dev.sourovstore.moviehouse.ui.player.bestOfEditionOf
import dev.sourovstore.moviehouse.ui.player.bestOfSubject
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import dev.sourovstore.moviehouse.ui.player.dubDisplayName
import dev.sourovstore.moviehouse.ui.player.editionLanguage
import dev.sourovstore.moviehouse.ui.player.editionOfTitle
import dev.sourovstore.moviehouse.ui.player.originSubjectOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE OWNER'S ROUND OF 2026-09-24 — WHAT IS SHOWN IS WHAT PLAYS, AND BACK IS NOT PiP
 * =============================================================================
 * *“সঠিকভাবে Audio অনুযায়ী ভিডিও চালু না হওয়া, যেই অডিও দেখায় সেই অনুযায়ী অডিও না চলে অন্য
 * ভাষায় চলা, Moviebox এ যেগুলো আছে সেগুলো না থেকে মনগড়া আনুমানিকভাবে Audio দেখানো”* and
 * *“বড় পর্দা থেকে Back করলে PIP চালু হয় যা দেখতে আনপ্রফেশোনাল লাগে”*.
 *
 * Measured against the origin on the same day (160 subjects read): every edition they publish
 * carries a plain ISO code except two — `esla` and `ptbr`, whose own name IS the code
 * (“esla dub”, “ptbr dub”) — and an edition is a separate subject, which is the only thing
 * about a copy that cannot be misread. These are the rules that follow from that.
 */
class OwnerRound1224Test {

    private fun origin(subject: String, label: String, url: String, kind: String = "dash") =
        PlaySource(
            id = "moviebox-mb:$subject:1:1:$kind", provider = "Server 1", label = label,
            type = "dash", url = url, origin = true,
        )

    private fun dub(subjectId: String, name: String, code: String, original: Boolean = false) =
        MovieBoxMobile.Dub(subjectId = subjectId, name = name, code = code, original = original)

    private fun track(lang: String, label: String, selected: Boolean = true) =
        AudioOption(group = 0, track = 0, language = lang, label = label, channels = 2, selected = selected)

    // ------------------------------------------------------- the list is theirs, exactly

    @Test
    fun `the two codes the catalogue names its editions by are read as languages`() {
        assertEquals("Spanish (Latin America)", AudioLabels.display("esla"))
        assertEquals("Portuguese (Brazil)", AudioLabels.display("ptbr"))
        assertTrue(AudioLabels.codeKnown("esla"))
        assertTrue(AudioLabels.codeKnown("ptbr"))
        assertFalse(AudioLabels.codeKnown("zzz"))
        // and an edition named by one of them is a language now, not a blank
        assertEquals("Spanish (Latin America)", editionLanguage("esla dub"))
        assertEquals("Portuguese (Brazil)", editionLanguage("ptbr dub"))
        // a name nobody can read is still nothing — never a guess
        assertNull(editionLanguage("Server 7"))
    }

    @Test
    fun `an edition is shown the way the catalogue writes it`() {
        assertEquals("Hindi dub", dubDisplayName("Hindi dub", "hi"))
        assertEquals("Original Audio", dubDisplayName("Original Audio", "en"))
        // their raw code becomes the language, in their own shape
        assertEquals("Spanish (Latin America) dub", dubDisplayName("esla dub", "esla"))
        assertEquals("Portuguese (Brazil) dub", dubDisplayName("ptbr dub", "ptbr"))
        // a subtitled edition is their word, untouched — not turned into an audio language
        assertEquals("English sub", dubDisplayName("English sub", "en"))
        // nothing is ever blank
        assertEquals("Hindi", dubDisplayName("", "hi"))
    }

    @Test
    fun `every edition they publish gets a row, none is invented`() {
        val playing = origin("s-hi", "Hindi dub", "https://a/hi.mpd").copy(ok = true)
        val rows = buildAudioMenu(
            audios = listOf(track("hin", "Hindi")),
            sources = listOf(playing),
            shapes = emptyMap(),
            currentUrl = playing.url,
            editionName = "Hindi",
            editions = listOf(
                dub("s-en", "Original Audio", "en", original = true),
                dub("s-hi", "Hindi dub", "hi"),
                dub("s-esla", "esla dub", "esla"),
                dub("s-ptbr", "ptbr dub", "ptbr"),
                dub("s-sub", "English sub", "en"),
            ),
        )
        val labels = rows.map { it.label }
        assertTrue(labels.contains("Spanish (Latin America)"))
        assertTrue(labels.contains("Portuguese (Brazil)"))
        assertTrue(labels.contains("English sub"))
        // the running file's own language is listed once, not twice
        assertEquals(1, labels.count { it == "Hindi" })
        // and each catalogue row knows which subject it is
        assertEquals("s-esla", rows.first { it.label == "Spanish (Latin America)" }.editionSubjectId)
    }

    // ------------------------------------------------ what is shown is what plays

    @Test
    fun `the subject decides which copy is this edition`() {
        val hindi = origin("s-hi", "Hindi dub", "https://a/hi.mpd")
        val esla = origin("s-esla", "esla dub", "https://a/esla.mpd")
        assertEquals("s-hi", originSubjectOf(hindi))
        assertEquals(
            "s-esla",
            originSubjectOf(
                PlaySource(id = "moviebox:s-esla:1:1:dash:1080", url = "https://a/g.mpd"),
            ),
        )
        assertNull(originSubjectOf(PlaySource(id = "febbox:7", url = "https://b/x.mp4")))
        // picking the edition the viewer tapped, by subject, whatever its label reads like
        assertEquals(esla.url, bestOfSubject(listOf(hindi, esla), "s-esla")?.url)
        assertEquals(esla.url, bestOfEditionOf(listOf(hindi, esla), "s-esla", "Hindi")?.url)
        // no subject known: the language name still decides
        assertEquals(hindi.url, bestOfEditionOf(listOf(esla, hindi), null, "Hindi")?.url)
        // a subject with nothing playable never leaves the viewer with a blank screen
        assertEquals(hindi.url, bestOfEditionOf(listOf(hindi), "s-ta", "Hindi")?.url)
    }

    @Test
    fun `a plain title opens on the original audio, not on a dub`() {
        val hindi = origin("s-hi", "Hindi dub", "https://a/hi.mpd").copy(ok = true, depth = "segment")
        val original = origin("s-en", "Original Audio", "https://a/en.mpd")
        // The dub is the proven one, and the row still opens the original: an untagged row
        // is the original edition, and until now “Original” fell through to best-of-anything.
        assertEquals(original.url, bestOfEdition(listOf(hindi, original), "Original")?.url)
        assertEquals(original.url, bestOfEdition(listOf(hindi, original), "Original Audio")?.url)
        assertNull(editionOfTitle("Neagley"))
        // no original copy in the sheet at all: something still plays
        assertEquals(hindi.url, bestOfEdition(listOf(hindi), "Original")?.url)
    }

    @Test
    fun `the ordering prefers the edition the viewer picked, not the title's own`() {
        // Row is “Neagley [Hindi]”, the viewer picked Telugu on the small screen.
        assertEquals("telugu", SourceRace.wantedEditionOf("Telugu dub", "Neagley [Hindi]"))
        assertEquals("original", SourceRace.wantedEditionOf("Original Audio", "Neagley [Hindi]"))
        assertEquals("esla", SourceRace.wantedEditionOf("esla dub", "Neagley [Hindi]"))
        // nothing picked: the row's own bracket, exactly as before
        assertEquals("hindi", SourceRace.wantedEditionOf(null, "Neagley [Hindi]"))
        assertEquals("original", SourceRace.wantedEditionOf("", "Neagley"))

        val hindi = origin("s-hi", "Hindi dub", "https://a/hi.mpd")
        val esla = origin("s-esla", "esla dub", "https://a/esla.mpd")
        assertEquals(0, SourceRace.subjectRank(esla, "s-esla"))
        assertEquals(1, SourceRace.subjectRank(hindi, "s-esla"))
        // no subject asked for: nothing is penalised
        assertEquals(0, SourceRace.subjectRank(hindi, null))
        // a source that is not the origin's cannot claim to be the edition
        assertEquals(1, SourceRace.subjectRank(PlaySource(id = "febbox:2", url = "u"), "s-esla"))
    }

    // ------------------------------------------------ Back out of the full screen

    @Test
    fun `back out of the full screen lands on the watch page, never in the window`() {
        // The watch page is underneath (poster to watch page to full screen): a plain pop,
        // because that page adopts the running stream and shows it without loading.
        assertFalse(
            backReturnsToWatchPage(
                live = true, playingId = 7, playingType = "tv",
                leavingId = 7, leavingType = "tv", belowIsThisTitle = true,
            )
        )
        // Opened straight from Watch History, so there is no watch page underneath: this
        // title's page takes the full screen's place instead of the film going to a window.
        assertTrue(
            backReturnsToWatchPage(
                live = true, playingId = 7, playingType = "tv",
                leavingId = 7, leavingType = "tv", belowIsThisTitle = false,
            )
        )
        // Nothing playing, or another title playing: ordinary Back, nothing special.
        assertFalse(
            backReturnsToWatchPage(
                live = false, playingId = 7, playingType = "tv",
                leavingId = 7, leavingType = "tv", belowIsThisTitle = false,
            )
        )
        assertFalse(
            backReturnsToWatchPage(
                live = true, playingId = 9, playingType = "tv",
                leavingId = 7, leavingType = "tv", belowIsThisTitle = false,
            )
        )
        // The floating window still belongs to Back from the watch page itself.
        assertTrue(backShrinksToWindow(true, 7, "tv", 7, "tv"))
    }
}
