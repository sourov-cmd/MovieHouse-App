package dev.sourovstore.moviehouse.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.adaptiveOf
import dev.sourovstore.moviehouse.ui.player.advertisedRung
import dev.sourovstore.moviehouse.ui.player.buildQualityMenu
import dev.sourovstore.moviehouse.ui.player.qualityPillLabel
import dev.sourovstore.moviehouse.ui.player.readQualities
import dev.sourovstore.moviehouse.ui.player.rungLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE OWNER'S ROUND OF 2026-09-27 — THE QUALITY HALF, PROVEN HERE FIRST
 * =============================================================================
 * *“এখানে আমাদের বড় পর্দায় যদি দেখায় 480p কিন্তু বড় পর্দা থেকে আমি তখন যদি Quality Section
 * এ যাই তাহলে আবার 1080p দেখায় এমন কেনো? … কয়েকবার কোয়ালিটি পরিবর্তন করলে দেখি আবার এরকম
 * 816p বা এরকম কিছু ভুলভাল কোয়ালিটিও দেখাচ্ছে কিন্তু [reference] এ তো এমন কোনোকিছু নেই”*.
 *
 * Both halves are reproduced below out of the app's own functions, with no device and no
 * network. They FAIL on the code as it stands, which is the point: they are the evidence,
 * not the fix.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnerRound1229Test {

    /** The published ladder. Anything the sheet offers has to be one of these. */
    private val ladder = setOf(240, 360, 480, 576, 720, 1080, 1440, 2160)

    private fun videoGroup(vararg wh: Pair<Int, Int>): Tracks.Group {
        val formats = wh.map { (w, h) ->
            Format.Builder().setSampleMimeType("video/avc").setWidth(w).setHeight(h)
                .setAverageBitrate(1_000_000).build()
        }.toTypedArray()
        return Tracks.Group(
            TrackGroup(*formats),
            true,
            IntArray(formats.size) { C.FORMAT_HANDLED },
            BooleanArray(formats.size) { it == 0 },
        )
    }

    /**
     * WHAT THE FULL SCREEN LOOKS LIKE AFTER IT BORROWS THE RUNNING PLAYER.
     *
     * `PlaybackHost.lend` hands the full screen the player that is already going, and
     * `PlayerScreen` then adds its listener to it. Media3 does not replay events to a
     * listener added late, and the adopt branch of the prepare effect reads back
     * `buffering`, `duration`, `position`, `playing` and `videoAspect` — but not the
     * tracks. So `qualities` is empty on the full screen while the picture on the glass is
     * the stream's 480 rung and the copy is published as 1080.
     */
    private val chosen = PlaySource(
        id = "moviebox-mb:5678778470160036368:0:0:dash",
        provider = "Server 1",
        label = "Hindi dub",
        type = "dash",
        url = "https://sbcdnw.hakunaymatata.com/dash/5678778470160036368_0_0_1080_h265_345/index_web.mpd",
        height = 1080,
        rungs = listOf(1080, 720, 480),
    )

    @Test
    fun `the pill and the Quality sheet must never name two different rungs`() {
        // The picture being decoded this second: the stream's 480 Representation.
        val playingWidth = 1130
        val playingHeight = 480
        // The full screen borrowed the player, so its own track list is still empty.
        val qualitiesInFullScreen = emptyList<Int>()

        // Exactly what PlayerScreen does now: ONE adaptive verdict, ONE rung, given to both.
        val rung = advertisedRung(
            chosen.height, playingWidth, playingHeight,
            adaptive = adaptiveOf(qualitiesInFullScreen, chosen),
        )
        val rows = buildQualityMenu(
            inStreamHeights = qualitiesInFullScreen,
            sources = listOf(chosen),
            current = chosen,
            cap = 0,
            playingRung = rung,
        )
        val pill = qualityPillLabel(rows, 0, rung)
        val marked = rows.first { it.selected }.label

        assertEquals(
            "the bar says one rung and the sheet marks another: pill=$pill sheet=$marked",
            pill, marked,
        )
    }

    @Test
    fun `a scope film never puts a rung the library does not publish in the sheet`() {
        // A 2.35:1 film at the 1080 rung is encoded 1920x816 — the black bars are not in
        // the file. Its own tracks therefore say 816, and 544 at the 720 rung.
        val tracks = Tracks(listOf(videoGroup(1920 to 816, 1280 to 544)))
        val rows = buildQualityMenu(
            inStreamHeights = readQualities(tracks).map { it.height },
            sources = listOf(chosen),
            current = chosen,
            cap = 0,
            playingRung = advertisedRung(chosen.height, 1920, 816, adaptive = true),
        )
        val offLadder = rows.filter { it.height !in ladder }
        assertTrue(
            "the sheet offers rungs the library never published: " +
                offLadder.joinToString { it.label },
            offLadder.isEmpty(),
        )
    }

    @Test
    fun `the same rung is never offered twice under two names`() {
        val tracks = Tracks(listOf(videoGroup(1920 to 816, 1280 to 544)))
        val rows = buildQualityMenu(
            inStreamHeights = readQualities(tracks).map { it.height },
            sources = listOf(chosen),
            current = chosen,
            cap = 0,
            playingRung = advertisedRung(chosen.height, 1920, 816, adaptive = true),
        )
        // 816 and 1080 are the same rung of the same film, and so are 544 and 720. With the
        // catalogue's own ladder (1080, 720, 480) that is three rungs, not five rows.
        assertEquals(
            "the sheet has more rows than the film has rungs: " +
                rows.joinToString { it.label },
            3, rows.size,
        )
        assertEquals(listOf(rungLabel(480), rungLabel(720), rungLabel(1080)), rows.map { it.label })
    }

    @Test
    fun `the bar and the sheet agree however the picture and the catalogue disagree`() {
        // Every combination the two used to fall out of step over: a borrowed player with no
        // track list, a stream that opened on its smallest rung, a catalogue ladder, and a
        // progressive file with none. One verdict, so one answer, in all of them.
        val cases = listOf(
            Triple(emptyList<Int>(), 1130 to 480, chosen),
            Triple(listOf(1080, 720, 480), 1130 to 480, chosen),
            Triple(listOf(1080, 720, 480), 2542 to 1080, chosen),
            Triple(emptyList(), 1920 to 816, chosen.copy(rungs = emptyList(), type = "mp4")),
            Triple(emptyList(), 0 to 0, chosen),
        )
        for ((inStream, wh, src) in cases) {
            val rung = advertisedRung(src.height, wh.first, wh.second, adaptiveOf(inStream, src))
            val rows = buildQualityMenu(inStream, listOf(src), src, cap = 0, playingRung = rung)
            val pill = qualityPillLabel(rows, 0, rung)
            val marked = rows.firstOrNull { it.selected }?.label
            assertEquals("pill=$pill sheet=$marked for $inStream $wh", pill, marked)
        }
    }

    @Test
    fun `an explicit choice names itself on the bar and on the sheet`() {
        val rung = advertisedRung(chosen.height, 1130, 480, adaptiveOf(listOf(1080, 720, 480), chosen))
        val rows = buildQualityMenu(listOf(1080, 720, 480), listOf(chosen), chosen, cap = 720, playingRung = rung)
        assertEquals("720P", qualityPillLabel(rows, 720, rung))
        assertEquals("720P", rows.first { it.selected }.label)
    }
}
