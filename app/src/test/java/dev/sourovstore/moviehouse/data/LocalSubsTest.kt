package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSubsTest {
    private val srt = "1\r\n00:00:01,000 --> 00:00:03,500\r\nHello <i>there</i>\r\n\r\n2\r\n00:00:04,000 --> 00:00:06,000\r\nSecond line\r\n"
    private val ass = """
[Script Info]
Title: x

[V4+ Styles]
Format: Name, Fontname
Style: Default,Arial

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
Dialogue: 0,0:00:01.00,0:00:03.50,Default,,0,0,0,,{\i1}Hello, friend{\i0}\Nsecond row
Comment: 0,0:00:02.00,0:00:03.00,Default,,0,0,0,,not shown
Dialogue: 0,0:01:02.25,0:01:04.00,Default,,0,0,0,,Later
""".trimIndent()

    @Test fun srtBecomesVttWithCues() {
        val vtt = LocalSubs.toVtt(srt)
        assertNotNull(vtt)
        val cues = LocalSubs.parseVtt(vtt!!)
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Hello there", cues[0].text)
    }

    @Test fun assKeepsCommasDropsTagsAndComments() {
        val vtt = LocalSubs.toVtt(ass)!!
        val cues = LocalSubs.parseVtt(vtt)
        assertEquals(2, cues.size)
        assertEquals("Hello, friend\nsecond row", cues[0].text)
        assertEquals(62250L, cues[1].startMs)
    }

    @Test fun notACaption() {
        assertNull(LocalSubs.toVtt("just some text"))
    }

    @Test fun textAtHonoursTheShift() {
        val cues = LocalSubs.parseVtt(LocalSubs.toVtt(srt)!!)
        assertEquals("", LocalSubs.textAt(cues, 500))
        assertEquals("Hello there", LocalSubs.textAt(cues, 2000))
        assertEquals("", LocalSubs.textAt(cues, 3700))
        assertEquals("Second line", LocalSubs.textAt(cues, 5000))
        // shown 1.5 s later: at 2000 ms the film position minus the shift is 500 ms -> nothing yet
        assertEquals("", LocalSubs.textAt(cues, 2000 - 1500))
        // shown 1 s earlier: at 300 ms we read 1300 ms -> first line already
        assertEquals("Hello there", LocalSubs.textAt(cues, 300 + 1000))
    }

    @Test fun overlappingCuesShowTogether() {
        val cues = listOf(LocalSubs.TimedCue(0, 5000, "A"), LocalSubs.TimedCue(1000, 2000, "B"))
        assertEquals("A\nB", LocalSubs.textAt(cues, 1500))
    }

    @Test fun decodesUtf16AndBom() {
        val b = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Hi".toByteArray(Charsets.UTF_16LE)
        assertEquals("Hi", LocalSubs.decode(b))
        assertEquals("Hi", LocalSubs.decode("\uFEFFHi".toByteArray()))
    }

    @Test fun labels() {
        assertEquals("+1.5 s", LocalSubs.delayLabel(1500))
        assertEquals("−0.5 s", LocalSubs.delayLabel(-500))
        assertEquals("0.0 s", LocalSubs.delayLabel(0))
        assertTrue(LocalSubs.isCaptionName("Movie.2024.SRT"))
        assertTrue(!LocalSubs.isCaptionName("film.mp4"))
    }
}
