package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.bestOfEdition
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * THE OPENING COPY OF A FILM THAT ONLY EXISTS AS FILES (2026-11-06)
 * =============================================================================
 * A DASH film opens on the rung the bandwidth estimate allows; a film that only
 * exists as whole files used to open on whichever copy playability alone put
 * first - the 1080 file on a 1 Mbit/s line included, which is the owner's
 * slow-start complaint in its plainest shape. bestOfEdition now steers the
 * opening pick by the line, inside the same playability tier as ever.
 *
 * The files below are a 44:39 episode (2679 s): 480p at ~0.9 Mbit/s,
 * 1080p at ~1.9 Mbit/s, from their own bytes.
 */
class OpeningCopyTest {

    private fun file(h: Int, bytes: Long, ok: Boolean? = null, depth: String? = null) = PlaySource(
        id = "moviebox-mb:4780148614284956296:1:1:file:$h",
        provider = "Server 1", label = "Original", type = "mp4",
        url = "https://cdn.example/$h.mp4?sign=x", height = h,
        bytes = bytes, seconds = 2679, ok = ok, depth = depth,
    )

    private val f480 = file(480, 301_000_000)     // ~0.90 Mbit/s
    private val f1080 = file(1080, 636_000_000)   // ~1.90 Mbit/s
    private val dash = PlaySource(
        id = "moviebox-mb:4780148614284956296:1:1:dash",
        provider = "Server 1", label = "Original", type = "dash",
        url = "https://cdn.example/dash/index.mpd", height = 1080,
    )

    @Test
    fun `a slow line opens on the file it can carry`() {
        val pick = bestOfEdition(listOf(f1080, f480), "Original", openingEstimateBps = 1_000_000)
        assertEquals(480, pick?.height)
    }

    @Test
    fun `a fast line still opens on top`() {
        val pick = bestOfEdition(listOf(f480, f1080), "Original", openingEstimateBps = 10_000_000)
        assertEquals(1080, pick?.height)
    }

    @Test
    fun `when nothing fits, the lightest file in the tier opens`() {
        val pick = bestOfEdition(listOf(f1080, f480), "Original", openingEstimateBps = 700_000)
        assertEquals(480, pick?.height)
    }

    @Test
    fun `an adaptive copy ends the steering`() {
        val pick = bestOfEdition(listOf(dash, f480), "Original", openingEstimateBps = 1_000_000)
        assertEquals("dash", pick?.type)
    }

    @Test
    fun `playability evidence outranks fit`() {
        val proven1080 = file(1080, 636_000_000, ok = true, depth = "media")
        val pick = bestOfEdition(listOf(f480, proven1080), "Original", openingEstimateBps = 1_000_000)
        assertEquals(1080, pick?.height)
    }

    @Test
    fun `no estimate, or no sizes stated, keeps the old choice`() {
        assertEquals(1080, bestOfEdition(listOf(f1080, f480), "Original")?.height)
        val unknown = file(720, 0)
        assertEquals(
            1080,
            bestOfEdition(listOf(f1080, unknown), "Original", openingEstimateBps = 1_000_000)?.height,
        )
    }
}
