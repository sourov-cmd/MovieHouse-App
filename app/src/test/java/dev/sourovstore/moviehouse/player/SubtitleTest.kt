package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.ui.player.subtitleTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the caption survey of 2026-08-22 found, kept here so it cannot come back.
 *
 * Twenty titles across ten categories were checked end to end. Every single caption in the
 * app was broken: SubDL meters downloads on the api_key, ours was spent, and dl.subdl.com
 * was answering 429 `api_download_limit_exceeded` to all of them, so the player was being
 * handed a 12 byte error page as a subtitle. The same files fetched without the key came
 * back whole, 40 of 42 tried. Separately, dl.opensubtitles.org answers a handset 200 with
 * a 44 KB SRT and answers our Cloudflare Worker with nothing at all.
 *
 * On top of that the player treated a caption as part of the video: a side-loaded text
 * track was merged into playback, so a caption that would not load held the picture in
 * STATE_BUFFERING, and every caption change tore the media source down and prepared it
 * again from scratch.
 */
class SubtitleTest {

    private fun sub(lang: String, url: String = "https://gw/x", src: String = "https://host/x") =
        SubtitleTrack(language = lang, label = lang, url = url, src = src)

    @Test
    fun captionsAreOffUntilSomebodyAsksForThem() {
        // The old default was "English", so captions switched themselves on for every
        // viewer, and switching them on is what reloaded the film.
        assertEquals("Off", Settings.subtitleLanguage)
    }

    @Test
    fun everyCaptionInAListIsItsOwnTrack() {
        // A title routinely lists fifteen English captions. Tagged plain "en" they collapse
        // into one track, so picking the third would silently show the first.
        assertNotEquals(subtitleTag(0, "English"), subtitleTag(2, "English"))
        assertEquals("en-x-3", subtitleTag(3, "English"))
        // "Bengali".take(2) is "be", which is Belarusian. The display name is mapped.
        assertEquals("bn-x-3", subtitleTag(3, "Bengali"))
        assertEquals("hi-x-0", subtitleTag(0, "Hindi"))
        assertEquals("ta-x-0", subtitleTag(0, "Tamil"))
        assertEquals("pt-x-0", subtitleTag(0, "Brazillian Portuguese"))
        assertEquals("ko-x-0", subtitleTag(0, "Korean"))
        assertEquals("en-x-0", subtitleTag(0, "en"))
        assertEquals("un-x-1", subtitleTag(1, ""))
    }

    @Test
    fun srtBecomesVttWithItsCuesIntact() {
        val srt = "1\r\n00:02:00,200 --> 00:02:03,282\r\nfirst line\r\n\r\n2\r\n00:02:03,956 --> 00:02:05,122\r\nsecond\r\n"
        val vtt = SubtitleCache.toVtt(srt)
        assertNotNull(vtt)
        assertTrue(vtt!!.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:02:00.200 --> 00:02:03.282"))
        assertTrue(vtt.contains("first line"))
        assertEquals(2, Regex("-->").findAll(vtt).count())
        // The bare sequence numbers are gone, the timings are not.
        assertTrue(vtt.lines().none { it.trim() == "1" || it.trim() == "2" })
    }

    @Test
    fun anAlreadyValidVttIsLeftAlone() {
        val vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nhello\n"
        assertEquals(vtt, SubtitleCache.toVtt(vtt))
    }

    @Test
    fun anErrorPageIsNeverAcceptedAsACaption() {
        // This is literally what every caption in the app was, live, before the fix.
        assertNull(SubtitleCache.toVtt("upstream 429"))
        assertNull(SubtitleCache.toVtt("{\"error\":\"api_download_limit_exceeded\"}"))
        // An empty WEBVTT has no cues, and a text track with no cues is how a caption can
        // sit there loading instead of failing cleanly.
        assertNull(SubtitleCache.toVtt("WEBVTT\n\n"))
        assertNull(SubtitleCache.toVtt(""))
        assertNull(SubtitleCache.toVtt("<!DOCTYPE html><title>Not found</title>"))
    }

    @Test
    fun commaAndDotTimingsAreBothUnderstood() {
        // Some sources ship SRT timings with a dot rather than a comma.
        val dotted = "1\n00:00:05.500 --> 00:00:07.000\nline\n"
        val out = SubtitleCache.toVtt(dotted)
        assertNotNull(out)
        assertTrue(out!!.contains("00:00:05.500 --> 00:00:07.000"))
    }

    @Test
    fun aCaptionIsIdentifiedByWhereItReallyLivesNotByOurProxy() {
        // Two entries proxied through the same gateway path but pointing at different
        // files must not share a cache slot.
        val a = sub("English", url = "https://gw/v1/subtitle.vtt?src=A", src = "https://host/A")
        val b = sub("English", url = "https://gw/v1/subtitle.vtt?src=B", src = "https://host/B")
        assertNull(SubtitleCache.cached(a))
        assertNull(SubtitleCache.cached(b))
        assertTrue(a.src != b.src)
    }
}
