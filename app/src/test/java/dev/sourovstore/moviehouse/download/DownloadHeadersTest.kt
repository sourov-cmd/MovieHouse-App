package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.PlaySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Headers and revivals — the two things that decide whether a big download ever finishes.
 *
 * Measured on the live CDN 2026-09-09: a MovieBox DASH segment answers 403 without
 * `X-MB-Token`, 200 with a fresh one, and a token from earlier the same hour is already dead.
 * Every segment of a download therefore needs the right header, and a failed download needs a
 * newly signed entry from the same directory rather than a shrug.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadHeadersTest {

    @Test
    fun `every segment under a manifest inherits that manifest's headers`() {
        Downloads.registerHeaders(
            "https://cdn.example/dash/movie_1080_h265/index_web.mpd",
            mapOf("X-MB-Token" to "Edge-Cache-Cookie=first", "Referer" to "https://movie-box.co/"),
        )
        val seg = Downloads.headersFor("https://cdn.example/dash/movie_1080_h265/chunk-stream0-00042.m4s")
        assertEquals("Edge-Cache-Cookie=first", seg["X-MB-Token"])
        assertEquals("https://movie-box.co/", seg["Referer"])
        // Another film on the same CDN must not borrow this one's signature.
        assertTrue(Downloads.headersFor("https://cdn.example/dash/other_film/chunk-stream0-00001.m4s").isEmpty())
    }

    @Test
    fun `a fresh signature replaces the dead one for the same directory`() {
        val manifest = "https://cdn.example/dash/refresh_me/index_web.mpd"
        Downloads.registerHeaders(manifest, mapOf("X-MB-Token" to "dead"))
        Downloads.registerHeaders(manifest, mapOf("X-MB-Token" to "fresh"))
        assertEquals("fresh", Downloads.headersFor("https://cdn.example/dash/refresh_me/chunk-stream3-00007.m4s")["X-MB-Token"])
    }

    @Test
    fun `the longest matching prefix wins, so a deeper path is never given the wrong token`() {
        Downloads.registerHeaders("https://cdn.example/a/manifest.mpd", mapOf("X-MB-Token" to "outer"))
        Downloads.registerHeaders("https://cdn.example/a/b/manifest.mpd", mapOf("X-MB-Token" to "inner"))
        assertEquals("outer", Downloads.headersFor("https://cdn.example/a/seg1.m4s")["X-MB-Token"])
        assertEquals("inner", Downloads.headersFor("https://cdn.example/a/b/seg1.m4s")["X-MB-Token"])
    }

    @Test
    fun `blank header values are never registered`() {
        Downloads.registerHeaders("https://cdn.example/c/manifest.mpd", mapOf("X-MB-Token" to "", "Referer" to "r"))
        val h = Downloads.headersFor("https://cdn.example/c/seg.m4s")
        assertNull(h["X-MB-Token"])
        assertEquals("r", h["Referer"])
    }

    @Test
    fun `a signed URL's directory is what a download is matched on`() {
        assertEquals(
            "https://cdn.example/dash/film_1080",
            DownloadRefresher.prefixOf("https://cdn.example/dash/film_1080/index_web.mpd?t=123&sign=abc"),
        )
    }

    @Test
    fun `the same sheet entry is preferred, then the same directory, then the same provider`() {
        val meta = DownloadMeta(sourceId = "moviebox:1:0:0:dash:1080", provider = "Server 4")
        val prefix = "https://cdn.example/dash/film_1080"
        val exact = PlaySource(id = "moviebox:1:0:0:dash:1080", provider = "Server 9", url = "https://new.example/x.mpd")
        val sameDir = PlaySource(id = "other", provider = "Server 7", url = "$prefix/index_web.mpd")
        val sameProvider = PlaySource(id = "other2", provider = "Server 4", url = "https://third.example/y.mpd")

        assertEquals(exact, DownloadRefresher.pick(listOf(sameProvider, sameDir, exact), meta, prefix))
        assertEquals(sameDir, DownloadRefresher.pick(listOf(sameProvider, sameDir), meta, prefix))
        assertEquals(sameProvider, DownloadRefresher.pick(listOf(sameProvider), meta, prefix))
        assertNull(DownloadRefresher.pick(emptyList(), meta, prefix))
    }
}
