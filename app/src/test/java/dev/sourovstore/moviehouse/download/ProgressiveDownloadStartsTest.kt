package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "মনে হয় ডাউনলোডই হয় না" — AND IT REALLY DID NOT (owner, 2026-09-22)
 * =============================================================================
 * The build he tested queued nothing at all. Read in the Media3 **1.11.0** source this app builds
 * against (`DownloadHelper.java` lines 632-636 and 1133-1137), `getTracks()` asserts the helper was
 * prepared in `MODE_PREPARE_NON_PROGRESSIVE_SOURCE_AND_SELECT_TRACKS`; a plain `.mp4` is a
 * `ProgressiveMediaSource`, so the call threw for every MovieBox download file, `open()` came back
 * null, and the sheet's `?: continue` skipped the entry without a word: no foreground service, no
 * notification, nothing in Downloads.
 *
 * So a whole file is now queued as a whole file, and this is the rule that decides which is which.
 * It has to be exact in both directions: a DASH or HLS download still needs the helper, because
 * that is where choosing one representation out of many is real work.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ProgressiveDownloadStartsTest {

    @Test
    fun `MovieBox's own download files are recognised as whole files`() {
        // The shapes their catalogue really hands over (`resourceLink` / play-info `resources[].url`).
        assertTrue(
            DownloadStarter.progressiveFile(
                "mp4", "video/mp4",
                "https://bcdn.hakunaymatata.com/resource/0f2b8c9d1e.mp4?sign=abc&t=1790105146",
            )
        )
        // No declared type at all: the file name decides, and a signed query does not hide it.
        assertTrue(DownloadStarter.progressiveFile("", null, "https://cdn/x/movie.mp4?sign=q"))
        assertTrue(DownloadStarter.progressiveFile("", null, "https://cdn/x/movie.mkv"))
        assertTrue(DownloadStarter.progressiveFile("file", null, "https://cdn/x/movie.m4v#frag"))
        assertTrue(DownloadStarter.progressiveFile("", "video/mp4", "https://cdn/opaque/id"))
    }

    @Test
    fun `adaptive streams still go through the track-selecting helper`() {
        assertFalse(
            DownloadStarter.progressiveFile(
                "dash", null,
                "https://sacdn.hakunaymatata.com/dash/8225_1_1_1080_h264_0/index.mpd",
            )
        )
        assertFalse(DownloadStarter.progressiveFile("hls", null, "https://cdn/x/master.m3u8"))
        // The type is missing but the manifest names itself, and the other way round.
        assertFalse(DownloadStarter.progressiveFile("", null, "https://cdn/x/index.mpd?token=1"))
        assertFalse(DownloadStarter.progressiveFile("", "application/x-mpegurl", "https://cdn/x/opaque"))
        assertFalse(DownloadStarter.progressiveFile("", "application/dash+xml", "https://cdn/x/opaque"))
    }

    @Test
    fun `the download id is one per title, rung and language — the same ask is the same download`() {
        val meta = DownloadMeta(
            title = "Neagley [Tamil]", type = "tv", tmdbId = -7, mbId = "82258967610676552",
            season = 1, episode = 3,
        )
        val id = DownloadStarter.idFor(meta, 1080, "ta")
        assertEquals("mh:tv:mb82258967610676552:1:3:1080:ta", id)
        // A different rung or a different language is a different file, so a different download.
        assertTrue(DownloadStarter.idFor(meta, 480, "ta") != id)
        assertTrue(DownloadStarter.idFor(meta, 1080, "hi") != id)
        // Asked for twice, it is the same id — Media3 then resumes instead of starting a second copy.
        assertEquals(id, DownloadStarter.idFor(meta.copy(), 1080, "ta"))
    }
}
