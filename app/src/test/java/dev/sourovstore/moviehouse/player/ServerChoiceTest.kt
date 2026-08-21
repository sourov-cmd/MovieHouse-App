package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.Handoff
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.PictureFit
import dev.sourovstore.moviehouse.ui.player.QualityOption
import dev.sourovstore.moviehouse.ui.player.bestOf
import dev.sourovstore.moviehouse.ui.player.fitByWidth
import dev.sourovstore.moviehouse.ui.player.qualityLabel
import dev.sourovstore.moviehouse.ui.player.showsWholeFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Playback must start on the best server that exists, not on the first one that answered. */
class ServerChoiceTest {

    private fun src(name: String, ok: Boolean?, depth: String?, ttfb: Int? = 100) =
        PlaySource(provider = name, url = "https://x/$name", ok = ok, depth = depth, ttfbMs = ttfb)

    @Test
    fun aServerProvenDownToRealVideoBeatsOneThatMerelyAnswered() {
        val list = listOf(
            src("Server 1", true, "head", 40),        // answered fast, never proved
            src("Server 2", true, "segment", 900),    // real video bytes arrived
            src("Server 3", null, null, null),        // still being checked
        )
        assertEquals("Server 2", bestOf(list)?.provider)
    }

    @Test
    fun anythingCheckedBeatsSomethingUnchecked_andNothingDeadIsEverChosen() {
        assertEquals("Server 2", bestOf(listOf(src("Server 1", null, null), src("Server 2", true, "head")))?.provider)
        assertEquals("Server 2", bestOf(listOf(src("Server 1", false, "manifest"), src("Server 2", null, null)))?.provider)
        assertNull(bestOf(listOf(src("Server 1", false, "manifest"), src("Server 2", false, "head"))))
        assertNull(bestOf(emptyList()))
    }

    @Test
    fun theHandoverCarriesTheServerAndThePositionBothWays() {
        val list = listOf(src("Server 1", true, "segment"))
        Handoff.put("tv", 1399, 1, 2, 754_000L, list, list[0].url)
        assertTrue(Handoff.matches("tv", 1399, 1, 2))
        assertTrue(Handoff.matchesTitle("tv", 1399))
        assertFalse(Handoff.matches("tv", 1399, 1, 3))
        assertEquals(754_000L, Handoff.positionMs)
        assertEquals(list[0].url, Handoff.chosenUrl)
        assertEquals(1 to 2, Handoff.seasonEpisode())
        Handoff.clear()
        assertFalse(Handoff.matches("tv", 1399, 1, 2))
    }

    @Test
    fun fitNeverCutsAnythingOff() {
        val screen = 20f / 9f                       // a landscape phone
        // A film wider than the screen is matched by width, black above and below.
        assertTrue(fitByWidth(2.39f, screen, PictureFit.FIT))
        // A squarer film is matched by height, black at the sides. Matching by width
        // here is what used to slice the top and bottom off.
        assertFalse(fitByWidth(4f / 3f, screen, PictureFit.FIT))
        assertTrue(showsWholeFrame(4f / 3f, screen, PictureFit.FIT))
        assertTrue(showsWholeFrame(2.39f, screen, PictureFit.FIT))
        // Zoom is the deliberate opposite and is allowed to run off the edge.
        assertFalse(showsWholeFrame(4f / 3f, screen, PictureFit.ZOOM))
        assertTrue(fitByWidth(4f / 3f, screen, PictureFit.ZOOM))
    }

    @Test
    fun qualityIsNamedFromWhatTheStreamCarries() {
        assertEquals("Quality", qualityLabel(emptyList(), 0))
        assertEquals("Auto", qualityLabel(listOf(QualityOption(1080, "1080p", 0)), 0))
        assertEquals("720p", qualityLabel(listOf(QualityOption(1080, "1080p", 0)), 720))
    }
}
