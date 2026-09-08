package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The manifest readers, against manifests taken off the live CDNs on 2026-09-09.
 *
 * These are not invented fixtures. `moviebox-1080-hin.mpd` is the manifest a MovieBox 1080p
 * edition really served (three video representations, one Hindi audio track), and
 * `redflix-hi-en.m3u8` is a real master playlist that really does carry Hindi and English
 * side by side. If either of these readers ever stops seeing what is in these files, the
 * audio menu starts lying to viewers, which is the one thing it must never do.
 */
class StreamShapeTest {

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/streams/$name")!!.bufferedReader().readText()

    @Test
    fun `dash manifest reports its one real audio track and every picture size`() {
        val shape = parseMpd(fixture("moviebox-1080-hin.mpd"))
        assertEquals(StreamKind.DASH, shape.kind)
        assertEquals(listOf(1080, 720, 480), shape.heights)
        assertEquals(1, shape.audio.size)
        assertEquals("hin", shape.audio[0].lang)
        assertEquals(2, shape.audio[0].channels)
        assertEquals(listOf("hin"), shape.statedLanguages)
        // PT3H21M18.1S
        assertEquals(12078, shape.durationSec)
        // Bitrates are needed for an honest size estimate, so they must survive the read.
        assertEquals(813588L, shape.video.first { it.height == 1080 }.bitrate)
    }

    @Test
    fun `hls master reports both languages it really carries`() {
        val shape = parseHlsPlaylist(fixture("redflix-hi-en.m3u8"))
        assertEquals(StreamKind.HLS_MASTER, shape.kind)
        assertEquals(listOf("hi", "en"), shape.audio.map { it.lang })
        assertTrue(shape.audio[0].isDefault)
        assertEquals("English", shape.audio[1].label)
        assertEquals(2, shape.audio[0].channels)
        assertTrue(shape.heights.contains(480))
    }

    @Test
    fun `a bare media playlist claims no language at all`() {
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.0,
            seg1.ts
            #EXTINF:10.0,
            seg2.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val shape = parseHlsPlaylist(playlist)
        assertEquals(StreamKind.HLS_MEDIA, shape.kind)
        assertTrue(shape.audio.isEmpty())
        assertTrue(shape.statedLanguages.isEmpty())
        assertEquals(20, shape.durationSec)
    }

    @Test
    fun `und and mul are not languages, so they are never offered as one`() {
        val mpd = """
            <?xml version="1.0"?>
            <MPD mediaPresentationDuration="PT1H0M0.0S">
              <Period>
                <AdaptationSet contentType="video">
                  <Representation id="0" mimeType="video/mp4" codecs="avc1" bandwidth="1000000" width="1280" height="720"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" lang="und">
                  <Representation id="1" mimeType="audio/mp4" codecs="mp4a.40.2" bandwidth="128000"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val shape = parseMpd(mpd)
        assertEquals(1, shape.audio.size)
        assertTrue(shape.statedLanguages.isEmpty())
        assertEquals(listOf(720), shape.heights)
        assertEquals(3600, shape.durationSec)
    }

    @Test
    fun `a manifest is routed by what the bytes are, never by a file name`() {
        assertEquals(StreamKind.DASH, parseManifest(fixture("moviebox-1080-hin.mpd")).kind)
        assertEquals(StreamKind.HLS_MASTER, parseManifest(fixture("redflix-hi-en.m3u8")).kind)
        assertEquals(StreamKind.UNKNOWN, parseManifest("<html>429 Too Many Requests</html>").kind)
    }

    @Test
    fun `a broken duration is left empty rather than turned into a wrong number`() {
        assertNull(parseIsoDuration("3h"))
        assertNull(parseIsoDuration(null))
        assertNull(parseIsoDuration("PT0S"))
        assertEquals(90, parseIsoDuration("PT1M30S"))
    }

    @Test
    fun `only manifests are worth probing`() {
        assertTrue(StreamProbe.readable(PlaySource(type = "dash", url = "https://x/a.mpd")))
        assertTrue(StreamProbe.readable(PlaySource(type = "hls", url = "https://x/master.m3u8")))
        assertTrue(!StreamProbe.readable(PlaySource(type = "mp4", url = "https://x/a.mp4")))
        assertTrue(!StreamProbe.readable(PlaySource(type = "mkv", url = "https://x/a.mkv")))
    }
}
