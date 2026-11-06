package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.buildQualityMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * THE PLAYING COPY STANDS FOR THE RUNG IT REALLY IS (2026-11-06)
 * =============================================================================
 * Measured live on the debug build (Dead-End Job E1, TV-door answer): the copy
 * playing was declared `1080p` and decoded at 850x480 (`host.track video
 * 850x480`). The Quality sheet believed the label and offered a phantom `1080P`
 * row whose only candidate was the copy already playing, so tapping it died
 * inside copyFromCandidates - the owner's "quality change does nothing", with
 * the pill left at the true 480P under a row promising 1080P.
 *
 * The rule proven here: when a sibling IS the playing copy, it stands for the
 * measured (playing) rung, never for its declared label. A real 1080 copy at
 * another address still earns its row.
 */
class PhantomRungTest {

    private fun file(id: String, url: String, h: Int) = PlaySource(
        id = id, provider = "Server 1", label = "Original", type = "mp4",
        url = url, height = h,
    )

    @Test
    fun `a mislabeled playing copy invents no phantom row`() {
        val playing = file(
            "moviebox-mb:4780148614284956296:1:1:file:a",
            "https://bcdnt.example/bt/shared.mp4?sign=x", 1080,
        )
        val smaller = file(
            "moviebox-mb:4780148614284956296:1:1:file:b",
            "https://bcdnt.example/bt/small.mp4?sign=y", 360,
        )
        val rows = buildQualityMenu(
            inStreamHeights = listOf(480),
            sources = listOf(playing, smaller),
            current = playing, cap = 0, playingRung = 480,
        )
        assertEquals(listOf(360, 480), rows.map { it.height })
        assertFalse(rows.any { it.height == 1080 })
    }

    @Test
    fun `a real 1080 copy at another address still earns its row`() {
        val playing = file(
            "moviebox-mb:4780148614284956296:1:1:file:a",
            "https://bcdnt.example/bt/shared.mp4?sign=x", 1080,
        )
        val real1080 = file(
            "moviebox-mb:4780148614284956296:1:1:file:c",
            "https://bcdnt.example/bt/real-1080.mp4?sign=z", 1080,
        )
        val rows = buildQualityMenu(
            inStreamHeights = listOf(480),
            sources = listOf(playing, real1080),
            current = playing, cap = 0, playingRung = 480,
        )
        assertEquals(listOf(480, 1080), rows.map { it.height })
        assertEquals(
            "https://bcdnt.example/bt/real-1080.mp4?sign=z",
            rows.first { it.height == 1080 }.sourceUrl,
        )
    }
}
