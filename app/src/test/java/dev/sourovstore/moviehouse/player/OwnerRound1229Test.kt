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
        // 816 and 544 are the same rungs as 1080 and 720 of the same film, so this manifest
        // carries TWO rungs and the sheet has two rows. It used to have three, because the
        // catalogue's declared ladder (1080, 720, 480) was added to the measured one — and
        // that is exactly the phantom row proven below: a manifest with two Representations
        // has no 480 to switch to.
        assertEquals(
            "the sheet has more rows than the film has rungs: " +
                rows.joinToString { it.label },
            2, rows.size,
        )
        assertEquals(listOf(rungLabel(720), rungLabel(1080)), rows.map { it.label })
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

    /**
     * A ROW THAT DOES NOTHING WHEN IT IS TAPPED
     * -----------------------------------------------------------------------------
     * Measured 2026-09-27 over 100 titles, every signed manifest fetched and parsed:
     * the `resolutions` string beside the stream disagrees with the manifest's real
     * Representations on 5 of the 94 that answered, in both directions.
     *
     *   Deadpool        declared 720,480       real 480
     *   Pathaan         declared 1080,720,480  real 720,480
     *   Train to Busan  declared 480           real 720,480
     *   Jawan [Hindi]   declared 720,480       real 1080,720,480
     *   Naruto          declared 720,480       real 1080,720,480
     *
     * Adding the two lists together put a rung on the sheet that the stream cannot
     * deliver: tapping it applies a cap, no such track exists, and the picture stays
     * exactly where it was while the bar now claims the higher rung. Once the tracks
     * are known they are the answer; the declared list only fills the first second.
     */
    @Test
    fun `the sheet offers the rungs the stream carries and not the ones it was promised`() {
        val declaredTooHigh = chosen.copy(rungs = listOf(1080, 720, 480), height = 1080)

        // Deadpool / Pathaan: the catalogue promises more than the manifest has.
        val short = buildQualityMenu(
            inStreamHeights = listOf(480),
            sources = listOf(declaredTooHigh),
            current = declaredTooHigh,
            cap = 0,
            playingRung = 480,
        )
        assertEquals(
            "the sheet promises rungs the stream cannot deliver: " + short.joinToString { it.label },
            listOf(rungLabel(480)), short.map { it.label },
        )
        assertTrue("every row of an adaptive stream is in-stream", short.all { it.inStream })

        // Jawan / Naruto / Train to Busan: the manifest has MORE than was declared, and
        // the extra rungs must reach the viewer rather than be held back by the string.
        val declaredTooLow = chosen.copy(rungs = listOf(720, 480), height = 720)
        val tall = buildQualityMenu(
            inStreamHeights = listOf(1080, 720, 480),
            sources = listOf(declaredTooLow),
            current = declaredTooLow,
            cap = 0,
            playingRung = 1080,
        )
        assertEquals(
            listOf(rungLabel(480), rungLabel(720), rungLabel(1080)), tall.map { it.label },
        )

        // Before the manifest is parsed the sheet is not empty: the declared ladder stands
        // in, so the viewer never opens Quality onto nothing.
        val early = buildQualityMenu(
            inStreamHeights = emptyList(),
            sources = listOf(declaredTooHigh),
            current = declaredTooHigh,
            cap = 0,
            playingRung = 0,
        )
        assertEquals(
            listOf(rungLabel(480), rungLabel(720), rungLabel(1080)), early.map { it.label },
        )
    }

    /**
     * A RUNG THE ADAPTIVE STREAM DOES NOT HAVE, BUT A WHOLE FILE DOES.
     *
     * Measured the same day: on 5 of the 49 titles that publish both families the MP4
     * ceiling is above the DASH ceiling — GoodFellas 1080 vs 720, Deadpool 720 vs 480,
     * Spider-Man [Hindi] 1080 vs 720, Pathaan 1080 vs 720, Dangal [Hindi] 1080 vs 720.
     * Cutting the sheet down to the manifest must not cost the viewer those rungs: they
     * come back as file rows, which reload on purpose because a different file is a
     * different connection.
     */
    @Test
    fun `a rung the manifest lacks still reaches the viewer as a file`() {
        val dash = chosen.copy(rungs = listOf(720, 480), height = 720)
        val file1080 = PlaySource(
            id = "moviebox-mb:5678778470160036368:0:0:file:99",
            provider = "Server 2",
            label = chosen.label,
            type = "mp4",
            url = "https://bcdn.hakunaymatata.com/resource/h265/aaa.mp4?sign=x&t=1",
            height = 1080,
        )
        val rows = buildQualityMenu(
            inStreamHeights = listOf(720, 480),
            sources = listOf(dash, file1080),
            current = dash,
            cap = 0,
            playingRung = 720,
        )
        assertEquals(listOf(rungLabel(480), rungLabel(720), rungLabel(1080)), rows.map { it.label })
        val top = rows.first { it.height == 1080 }
        assertTrue("the extra rung is a file, not a track of the running stream", !top.inStream)
        assertEquals(file1080.url, top.sourceUrl)
        // And the two the manifest does carry stay in-stream, so choosing them reloads nothing.
        assertTrue(rows.filter { it.height < 1080 }.all { it.inStream })
    }

    /**
     * NOT ONE RUNG BELOW THE STREAM'S OWN FLOOR.
     *
     * Found on the emulator on 2026-09-27 while checking this build: our sheet offered
     * `360P / 480P / 720P / 1080P` on Iron Man, whose adaptive stream is 1080/720/480 and
     * which also has a 360 whole file. The reference app offers `480,720,1080` there.
     *
     * Measured over the 100-title survey: 92 titles publish an adaptive ladder, every one
     * of them floors at 480, and 35 of those 92 have a 360 file — not one offers 360.
     * The single title with no adaptive stream offers its files in full (`360,480`).
     */
    @Test
    fun `a file below the stream's own floor is not offered`() {
        val dash = chosen.copy(rungs = listOf(1080, 720, 480), height = 1080)
        fun file(h: Int) = PlaySource(
            id = "moviebox-mb:5678778470160036368:0:0:file:$h",
            provider = "Server $h", label = chosen.label, type = "mp4",
            url = "https://bcdn.hakunaymatata.com/resource/h265/$h.mp4?sign=x&t=1", height = h,
        )
        val rows = buildQualityMenu(
            inStreamHeights = listOf(1080, 720, 480),
            sources = listOf(dash, file(360), file(1080)),
            current = dash,
            cap = 0,
            playingRung = 1080,
        )
        assertEquals(
            listOf(rungLabel(480), rungLabel(720), rungLabel(1080)), rows.map { it.label },
        )

        // With no adaptive stream there is no floor, and every file the title has is offered
        // — their own answer for `Hawa [Hindi]` is exactly `360,480`.
        val progressive = file(480)
        val noLadder = buildQualityMenu(
            inStreamHeights = emptyList(),
            sources = listOf(progressive, file(360)),
            current = progressive,
            cap = 0,
            playingRung = 480,
        )
        assertEquals(listOf(rungLabel(360), rungLabel(480)), noLadder.map { it.label })
    }

    @Test
    fun `an explicit choice names itself on the bar and on the sheet`() {
        val rung = advertisedRung(chosen.height, 1130, 480, adaptiveOf(listOf(1080, 720, 480), chosen))
        val rows = buildQualityMenu(listOf(1080, 720, 480), listOf(chosen), chosen, cap = 720, playingRung = rung)
        assertEquals("720P", qualityPillLabel(rows, 720, rung))
        assertEquals("720P", rows.first { it.selected }.label)
    }
}
