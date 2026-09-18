package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.SubtitleSaver
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.ui.player.subtitleLanguageName
import dev.sourovstore.moviehouse.ui.player.subtitleLanguages
import dev.sourovstore.moviehouse.ui.player.subtitleMatchesLanguage
import dev.sourovstore.moviehouse.ui.player.subtitleQueryFor
import dev.sourovstore.moviehouse.ui.player.subtitleRowNote
import dev.sourovstore.moviehouse.widget.MhWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE OWNER'S 1.2.9 ROUND, AS TESTS (2026-09-18)
 * =============================================================================
 * Two things he asked for after testing 1.2.8, each checked here rather than trusted:
 *
 *  - “Moviebox এ Subtitle Download করা যায় কিন্তু আমাদের যায় না কেনো?” — a caption can now be
 *    searched for by name, switched on, and written onto the phone as a real .srt file.
 *  - “প্রথমবার অ্যাপ অপেন করলে আমরাও Widget এর সিস্টেমটা দেখাতে চাই আমাদের ব্রান্ডিং … করেই” —
 *    a home-screen widget of ours, offered once, whose taps land where they say they will.
 */
class OwnerRound129Test {

    // ------------------------------------------------------------------ the file that is saved

    @Test
    fun `a saved caption is named after the film and its language`() {
        assertEquals(
            "Lenin [Hindi].Bengali.srt",
            SubtitleSaver.subtitleFileName("Lenin [Hindi]", null, null, "Bengali"),
        )
    }

    @Test
    fun `an episode carries its season and episode number`() {
        assertEquals(
            "Money Heist.S01E04.Bengali.srt",
            SubtitleSaver.subtitleFileName("Money Heist", 1, 4, "Bengali"),
        )
        assertEquals(
            "Money Heist.S10E12.English.srt",
            SubtitleSaver.subtitleFileName("Money Heist", 10, 12, "English"),
        )
    }

    /** Fifteen English files for one film must not collapse onto one name. */
    @Test
    fun `the release name keeps two captions of one language apart`() {
        val a = SubtitleSaver.subtitleFileName("Animal", null, null, "English", "Animal.2023.1080p.WEBRip")
        val b = SubtitleSaver.subtitleFileName("Animal", null, null, "English", "Animal.2023.720p.HDTS")
        assertTrue(a != b)
        assertTrue(a.endsWith(".srt"))
    }

    @Test
    fun `a name that a file system would refuse is repaired, not dropped`() {
        val name = SubtitleSaver.subtitleFileName("Where is Home / EP01: \"Two\"", null, null, "Bengali")
        assertFalse(name.contains("/"))
        assertFalse(name.contains(":"))
        assertFalse(name.contains("\""))
        assertTrue(name.startsWith("Where is Home"))
    }

    @Test
    fun `an empty title still produces a usable file name`() {
        assertEquals("Subtitle.Unknown.srt", SubtitleSaver.subtitleFileName("", null, null, ""))
    }

    // ------------------------------------------------------------------ WebVTT back to SubRip

    @Test
    fun `vtt becomes numbered srt with comma milliseconds`() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:03.500
            Hello there

            00:00:04.000 --> 00:00:06.000
            Second line
        """.trimIndent()
        val srt = SubtitleSaver.vttToSrt(vtt)
        assertEquals(
            listOf(
                "1",
                "00:00:01,000 --> 00:00:03,500",
                "Hello there",
                "",
                "2",
                "00:00:04,000 --> 00:00:06,000",
                "Second line",
            ),
            srt.trimEnd().split("\n"),
        )
    }

    /** VTT allows `mm:ss.mmm`; .srt does not, and a player that is given it shows nothing. */
    @Test
    fun `a short vtt timestamp is grown to hours`() {
        assertEquals("00:00:01,000", SubtitleSaver.srtTime("00:01.000"))
        assertEquals("01:02:03,500", SubtitleSaver.srtTime("1:02:03.500"))
        assertEquals("00:00:00,000", SubtitleSaver.srtTime("00:00.0"))
    }

    @Test
    fun `cue names and vtt-only tags do not end up in the text`() {
        val vtt = "WEBVTT\n\ncue-7\n00:00:01.000 --> 00:00:02.000 line:90%\n<c.yellow>Bright</c> word\n"
        val srt = SubtitleSaver.vttToSrt(vtt)
        assertTrue(srt.contains("Bright word"))
        assertFalse(srt.contains("cue-7"))
        assertFalse(srt.contains("line:90%"))
        assertTrue(srt.contains("00:00:01,000 --> 00:00:02,000"))
    }

    @Test
    fun `a file with no cues converts to nothing rather than to a broken caption`() {
        assertTrue(SubtitleSaver.vttToSrt("WEBVTT\n\nnothing here\n").trim().isEmpty())
    }

    // ------------------------------------------------------------------ the search panel

    @Test
    fun `the search starts from the title without its edition tag`() {
        assertEquals("Lenin", subtitleQueryFor("Lenin [Hindi]"))
        assertEquals("Where is Home", subtitleQueryFor("Where is Home [Bengali]"))
        assertEquals("Animal", subtitleQueryFor("Animal (2023)"))
        assertEquals("Money Heist", subtitleQueryFor("Money Heist"))
    }

    @Test
    fun `a title that is only a tag is left alone rather than emptied`() {
        assertEquals("[Hindi]", subtitleQueryFor("[Hindi]"))
    }

    @Test
    fun `the language chips are the languages present, commonest first`() {
        val list = listOf(
            track("English", "a"), track("English", "b"), track("Bengali", "c"),
            track("English", "d"), track("Bengali", "e"), track("Hindi", "f"),
        )
        assertEquals(listOf("English", "Bengali", "Hindi"), subtitleLanguages(list))
    }

    /**
     * Measured against our own gateway on 2026-09-18: one episode of Money Heist answered
     * with `Arabic` AND `arabic`, plus `english`, `bengali`, `french`. One language is one
     * chip, whichever way the resolver spelled it.
     */
    @Test
    fun `two spellings of one language are one chip`() {
        val list = listOf(
            track("Arabic", "a"), track("arabic", "b"), track("english", "c"), track("English", "d"),
        )
        assertEquals(listOf("Arabic", "English"), subtitleLanguages(list))
    }

    @Test
    fun `a language name is shown the same way however it arrived`() {
        assertEquals("English", subtitleLanguageName("english"))
        assertEquals("Arabic", subtitleLanguageName("ARABIC"))
        assertEquals("Bengali", subtitleLanguageName("bn"))
        assertEquals("Unknown", subtitleLanguageName("  "))
    }

    @Test
    fun `a saved file is named the same however the language arrived`() {
        assertEquals(
            "Animal.English.srt",
            SubtitleSaver.subtitleFileName("Animal", null, null, "english"),
        )
    }

    @Test
    fun `a chip matches on the language code, not on the first two letters of a name`() {
        assertTrue(subtitleMatchesLanguage(track("Bengali", "a"), "Bengali"))
        assertTrue(subtitleMatchesLanguage(track("bn", "a"), "Bengali"))
        // “Bengali”.take(2) is “be”, which is Belarusian: the old bug, kept out by test.
        assertFalse(subtitleMatchesLanguage(track("Belarusian", "a"), "Bengali"))
        // No chip chosen means every row.
        assertTrue(subtitleMatchesLanguage(track("Tamil", "a"), ""))
    }

    @Test
    fun `a hearing-impaired file says so on its row`() {
        assertEquals("English  ·  SDH", subtitleRowNote(track("English", "a", hi = true)))
        assertEquals("English", subtitleRowNote(track("English", "a")))
        assertEquals("Unknown", subtitleRowNote(track("", "a")))
    }

    // ------------------------------------------------------------------ the home-screen widget

    @Test
    fun `a widget tap says which part of the app it wants`() {
        assertEquals("home", MhWidget.destinationFor(MhWidget.OPEN_HOME))
        assertEquals("search", MhWidget.destinationFor(MhWidget.OPEN_SEARCH))
        assertEquals("clips", MhWidget.destinationFor(MhWidget.OPEN_CLIPS))
    }

    /** The download notification uses the same extra; it must not read as a widget tap. */
    @Test
    fun `another intent on the same extra is not a widget tap`() {
        assertNull(MhWidget.destinationFor("downloads"))
        assertNull(MhWidget.destinationFor(null))
        assertNull(MhWidget.destinationFor(""))
    }

    private fun track(language: String, url: String, hi: Boolean = false) =
        SubtitleTrack(language = language, label = "release.$url", hearingImpaired = hi, url = url, src = url)
}
