package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The Tube download rules, checked directly — no Android, no network: the
 * id shape, the size estimate, and the refresh pick that must never swap
 * the quality the viewer chose.
 */
class TubeDownloadRulesTest {

    private fun stream(
        itag: Int,
        height: Int,
        muxed: Boolean = true,
        url: String? = "https://example.invalid/v$itag",
    ) = TubeStream(
        itag = itag,
        mimeType = "video/mp4",
        qualityLabel = "${height}p",
        bitrate = 1_000_000,
        width = height * 16 / 9,
        height = height,
        url = url,
        cipher = null,
        isAudioOnly = false,
        isMuxed = muxed,
    )

    @Test
    fun `the id names the video and the quality`() {
        assertEquals("tube:abc123:22", TubeDownloadRules.idFor("abc123", 22))
        assertEquals("abc123", TubeDownloadRules.videoIdOf("tube:abc123:22"))
        assertEquals(22, TubeDownloadRules.itagOf("tube:abc123:22"))
    }

    @Test
    fun `another mode's id is not a Tube download`() {
        assertNull(TubeDownloadRules.videoIdOf("mh:movie:123:0:0:720:def"))
        assertNull(TubeDownloadRules.videoIdOf("clip:xyz"))
        assertNull(TubeDownloadRules.videoIdOf("tube:abc123"))
        assertNull(TubeDownloadRules.videoIdOf("tube::22"))
        assertNull(TubeDownloadRules.itagOf("tube:abc123:hd"))
    }

    @Test
    fun `the size estimate is the stream's own arithmetic`() {
        // 800 kbit/s for 100 seconds is 10 MB.
        assertEquals(10_000_000L, TubeDownloadRules.estimateBytes(800_000, 100))
        assertNull(TubeDownloadRules.estimateBytes(0, 100))
        assertNull(TubeDownloadRules.estimateBytes(800_000, 0))
    }

    @Test
    fun `a refresh carries on with the same itag`() {
        val streams = listOf(stream(18, 360), stream(22, 720))
        assertEquals(22, TubeDownloadRules.refreshPick(streams, 22, 720)?.itag)
    }

    @Test
    fun `a refresh falls back to the same height, never another quality`() {
        val streams = listOf(stream(18, 360), stream(59, 720))
        assertEquals(59, TubeDownloadRules.refreshPick(streams, 22, 720)?.itag)
        assertNull(TubeDownloadRules.refreshPick(streams, 22, 1080))
    }

    @Test
    fun `an audio-only refresh carries on with its own track`() {
        val audio = stream(140, 0, muxed = false).copy(isAudioOnly = true)
        val streams = listOf(stream(22, 720), audio)
        assertEquals(140, TubeDownloadRules.refreshPick(streams, 140, 0)?.itag)
        // A vanished audio track is not replaced by a video file.
        assertNull(TubeDownloadRules.refreshPick(listOf(stream(22, 720)), 140, 0))
    }

    @Test
    fun `the companion sound id names its video and track`() {
        assertEquals("tube:abc123:140:a", TubeDownloadRules.companionIdFor("abc123", 140))
        assertEquals("abc123", TubeDownloadRules.videoIdOf("tube:abc123:140:a"))
        assertEquals(140, TubeDownloadRules.itagOf("tube:abc123:140:a"))
        assertEquals(true, TubeDownloadRules.isCompanion("tube:abc123:140:a"))
        assertEquals(false, TubeDownloadRules.isCompanion("tube:abc123:140"))
        assertNull(TubeDownloadRules.videoIdOf("tube:abc123:140:b"))
    }

    @Test
    fun `an adaptive picture refreshes with its own itag, never a substitute`() {
        val streams = listOf(
            stream(137, 1080, muxed = false),
            stream(248, 1080, muxed = false),
            stream(22, 720, url = null),
        )
        // The picture half of the pair revives with itself; its companion
        // sound is a separate download.
        assertEquals(137, TubeDownloadRules.refreshPick(streams, 137, 1080)?.itag)
        // A vanished muxed quality is not replaced by a silent picture at
        // another height, and a ciphered stream is never taken.
        assertNull(TubeDownloadRules.refreshPick(streams, 22, 720))
        assertNull(TubeDownloadRules.refreshPick(listOf(stream(248, 1080, muxed = false)), 137, 1080))
    }
}
