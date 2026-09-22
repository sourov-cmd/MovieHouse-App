package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.PlaySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A REVIVED DOWNLOAD IS THE SAME FILE AT THE SAME RUNG, OR NOTHING
 * =============================================================================
 * MovieBox signs a progressive file **in its URL** (`?sign=..&t=<expiry>`), and that signature dies
 * in about an hour while a 2 GB film does not arrive in one. So a failed download is resolved again
 * and re-added with the fresh URL under the same id and cache key.
 *
 * That is only safe if the fresh URL is the same film at the same quality. The old picker, written
 * for DASH, matched anything under the same CDN directory — and every MovieBox resource file lives
 * under `/resource/`, so a 1080p download could have been resumed with a 480p file's bytes. The
 * owner's rule is the opposite: *"যা ডাউনলোড দিচ্ছে ওই হিসেবে Download হচ্ছে কি না উল্টা-পাল্টা হবে
 * নাকি"*. These assert the strict rule.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class RefreshKeepsTheSameFileTest {

    private fun src(url: String, height: Int?, id: String = "", provider: String = "Server 1") =
        PlaySource(
            id = id, provider = provider, label = "", quality = "${height}p", type = "mp4",
            url = url, mime = "video/mp4", height = height,
        )

    private val meta = DownloadMeta(
        title = "Irumudi [Tamil]", type = "movie", tmdbId = -3, mbId = "7740270215694800104",
        sourceId = "mb-dl:7740270215694800104:0:0:1080:aa", chosenHeight = 1080, chosenLang = "ta",
    )

    private val oldUrl = "https://bcdn.hakunaymatata.com/resource/aaa111.mp4?sign=OLD&t=1790100000"

    @Test
    fun `the same file re-signed is the match`() {
        val fresh = listOf(
            src("https://bcdn.hakunaymatata.com/resource/bbb222.mp4?sign=NEW&t=1790199999", 480),
            src("https://bcdn.hakunaymatata.com/resource/aaa111.mp4?sign=NEW&t=1790199999", 1080),
        )
        val got = DownloadRefresher.pick(
            fresh, meta, DownloadRefresher.prefixOf(oldUrl),
            identity = DownloadRefresher.identityOf(oldUrl), wantHeight = 1080,
        )
        assertEquals("https://bcdn.hakunaymatata.com/resource/aaa111.mp4?sign=NEW&t=1790199999", got?.url)
    }

    @Test
    fun `when that file is gone only the same rung may take its place`() {
        val fresh = listOf(
            src("https://bcdn.hakunaymatata.com/resource/ccc333.mp4?sign=NEW", 480),
            src("https://bcdn.hakunaymatata.com/resource/ddd444.mp4?sign=NEW", 1080),
        )
        val got = DownloadRefresher.pick(
            fresh, meta, DownloadRefresher.prefixOf(oldUrl),
            identity = DownloadRefresher.identityOf(oldUrl), wantHeight = 1080,
        )
        assertEquals(1080, got?.height)
    }

    @Test
    fun `a rung the viewer did not ask for is never substituted`() {
        val only480 = listOf(src("https://bcdn.hakunaymatata.com/resource/ccc333.mp4?sign=NEW", 480))
        assertNull(
            DownloadRefresher.pick(
                only480, meta, DownloadRefresher.prefixOf(oldUrl),
                identity = DownloadRefresher.identityOf(oldUrl), wantHeight = 1080,
            )
        )
    }

    @Test
    fun `the sheet entry's own id still wins when the resolve returns it`() {
        val fresh = listOf(
            src("https://bcdn.hakunaymatata.com/resource/eee555.mp4?sign=NEW", 1080, id = meta.sourceId),
        )
        assertEquals(
            "https://bcdn.hakunaymatata.com/resource/eee555.mp4?sign=NEW",
            DownloadRefresher.pick(
                fresh, meta, DownloadRefresher.prefixOf(oldUrl),
                identity = DownloadRefresher.identityOf(oldUrl), wantHeight = 1080,
            )?.url,
        )
    }

    @Test
    fun `an adaptive download keeps the old directory rule`() {
        val dashMeta = meta.copy(sourceId = "moviebox-mb:1:0:0:dash", provider = "Server 2")
        val folder = "https://sacdn.hakunaymatata.com/dash/7740_0_0_1080_h264_0/"
        val fresh = listOf(src(folder + "index.mpd", 1080, provider = "Server 2"))
        val got = DownloadRefresher.pick(fresh, dashMeta, DownloadRefresher.prefixOf(folder + "index.mpd"))
        assertEquals(folder + "index.mpd", got?.url)
    }

    @Test
    fun `a file's identity is its path, never its signature`() {
        assertEquals(
            "https://bcdn.hakunaymatata.com/resource/aaa111.mp4",
            DownloadRefresher.identityOf(oldUrl),
        )
    }
}
