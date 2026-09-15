package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which server the tap gets, and in which picture.
 *
 * The owner reported on 2026-09-12 that some titles opened at their worst quality. They
 * did: the list was left in whatever order the resolvers produced, so a 480p progressive
 * file that answered a few milliseconds sooner than a 1080p manifest won the tap. His order
 * is DASH with HEVC, then DASH, then HLS, then MP4 — and inside one shape, the taller
 * picture first. Reachability still comes before all of it, because a preference that
 * cannot play is not a preference, it is a spinner.
 */
class SourceShapeOrderTest {

    private fun src(
        type: String, height: Int?, codec: String? = null, url: String = type + height,
    ) = PlaySource(id = url, provider = "S", type = type, url = url, codec = codec, height = height)

    @Test
    fun ownersOrderBetweenShapes() {
        val dashHevc = src("dash", 1080, "hevc")
        val dash = src("dash", 1080, "h264")
        val hls = src("hls", 1080)
        val mp4 = src("mp4", 1080)
        // On a phone that decodes HEVC in silicon, the owner's full order stands.
        assertTrue(SourceRace.shapeRank(dashHevc, true) < SourceRace.shapeRank(dash, true))
        assertTrue(SourceRace.shapeRank(dash, true) < SourceRace.shapeRank(hls, true))
        assertTrue(SourceRace.shapeRank(hls, true) < SourceRace.shapeRank(mp4, true))
    }

    @Test
    fun hevcWinsNothingWithoutAHardwareDecoder() {
        // Software HEVC decode runs the CPU for the whole film (the owner's battery
        // measurement, 2026-09-16): on such a phone HEVC ranks as plain DASH.
        val dashHevc = src("dash", 1080, "hevc")
        val dash = src("dash", 1080, "h264")
        assertEquals(SourceRace.shapeRank(dash, false), SourceRace.shapeRank(dashHevc, false))
        assertTrue(SourceRace.shapeRank(dashHevc, false) < SourceRace.shapeRank(src("hls", 1080), false))
    }

    @Test
    fun h265AndHvc1AreTheSamePreferenceAsHevc() {
        assertEquals(0, SourceRace.shapeRank(src("dash", 720, "h265"), true))
        assertEquals(0, SourceRace.shapeRank(src("dash", 720, "hvc1"), true))
        assertEquals(1, SourceRace.shapeRank(src("dash", 720, "avc1"), true))
    }

    @Test
    fun m3u8CountsAsHls() {
        assertEquals(2, SourceRace.shapeRank(src("m3u8", 720)))
    }

    @Test
    fun tallestFirstInsideOneShape() {
        val list = listOf(src("mp4", 480), src("mp4", 2160), src("mp4", 1080))
        val sorted = list.sortedWith(compareBy({ SourceRace.shapeRank(it) }, { -(it.height ?: 0) }))
        assertEquals(listOf(2160, 1080, 480), sorted.map { it.height })
    }

    @Test
    fun aFileIsKeptNotDropped() {
        // Every MovieBox movie measured on 2026-09-12 published a progressive file and two
        // of thirty-nine published nothing else. A file is last by preference and still a
        // server: dropping it would take those two titles off the app altogether.
        assertEquals(3, SourceRace.shapeRank(src("mp4", 1080)))
        assertEquals(3, SourceRace.shapeRank(src("file", 1080)))
    }
}
