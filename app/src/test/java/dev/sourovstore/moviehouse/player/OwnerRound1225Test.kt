package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.PlaybackHost
import dev.sourovstore.moviehouse.ui.player.advertisedRung
import dev.sourovstore.moviehouse.ui.player.backFromFullscreenReturnsToPage
import dev.sourovstore.moviehouse.ui.player.backShrinksToWindow
import dev.sourovstore.moviehouse.ui.player.buildQualityMenu
import dev.sourovstore.moviehouse.ui.player.qualityPillLabel
import dev.sourovstore.moviehouse.ui.player.snapToRung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE OWNER'S ROUND OF 2026-09-25, EACH REPORT AS A TEST
 * =============================================================================
 * Everything here is anchored to something measured that day — his two recordings of
 * MovieBox and MovieHouse side by side, and the live answers of MovieBox's own API — so a
 * later change that quietly undoes one of these fails here rather than on his handset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnerRound1225Test {

    // ------------------------------------------------------------------ the signed folder

    /** Taken verbatim from `play-info/v2` for `Don't Be Shy [Hindi]` on 2026-09-25. */
    private val liveCookie =
        "Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9zYmNkbjUuaGFrdW5heW1hdGF0YS5jb20vZGFzaC84MzU0ODMxNDQy" +
            "NDkyNDIwMzI4XzBfMF8xMDgwX2gyNjVfMjQ4Lw:sign=c6a819851161369194fe3279e5b296e6:t=1790373334"

    @Test
    fun `their current signature names the folder the film is in`() {
        assertEquals(
            "https://sbcdn5.hakunaymatata.com/dash/8354831442492420328_0_0_1080_h265_248/",
            MovieBoxMobile.policyFolder(liveCookie),
        )
    }

    @Test
    fun `the folder they sign today is one we would play`() {
        val folder = MovieBoxMobile.policyFolder(liveCookie)!!
        assertTrue(MovieBoxMobile.policyFolder(liveCookie)!!.contains("/dash/"))
        assertTrue(
            dev.sourovstore.moviehouse.data.MbIdentity.streamBelongs(
                folder, "8354831442492420328", 0, 0,
            )
        )
        assertTrue(dev.sourovstore.moviehouse.data.MbIdentity.folderPlayable(folder))
    }

    @Test
    fun `an episode's folder still has to be that episode's`() {
        // Money Heist S1E1, live the same day.
        val cookie = "Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9zYmNkbjUuaGFrdW5heW1hdGF0YS5jb20vZGFzaC83" +
            "MTQ3MjEzNjUxMjQwNjk5NTkyXzFfMV83MjBfaDI2NV81MTUv:sign=8973501566ef9d5bb6282d300b73551b:t=1790372513"
        val folder = MovieBoxMobile.policyFolder(cookie)!!
        assertTrue(
            dev.sourovstore.moviehouse.data.MbIdentity.streamBelongs(folder, "7147213651240699592", 1, 1)
        )
        assertFalse(
            dev.sourovstore.moviehouse.data.MbIdentity.streamBelongs(folder, "7147213651240699592", 1, 2)
        )
    }

    @Test
    fun `the older CloudFront signature still works`() {
        // A CloudFront policy in AWS's own alphabet, built the way they used to send it.
        val policy = """{"Statement":[{"Resource":"https://sacdn.hakunaymatata.com/dash/1_0_0_1080_h265_9/*"}]}"""
        val raw = MovieBoxMobile.B64.encode(policy.toByteArray())
            .map { c -> when (c) { '+' -> '-'; '=' -> '_'; '/' -> '~'; else -> c } }
            .joinToString("")
        assertEquals(
            "https://sacdn.hakunaymatata.com/dash/1_0_0_1080_h265_9/",
            MovieBoxMobile.policyFolder("CloudFront-Policy=$raw;CloudFront-Signature=x"),
        )
    }

    @Test
    fun `nonsense is still refused`() {
        assertNull(MovieBoxMobile.policyFolder(""))
        assertNull(MovieBoxMobile.policyFolder("Edge-Cache-Cookie=sign=abc:t=1"))
        assertNull(MovieBoxMobile.policyFolder("Edge-Cache-Cookie=urlprefix=bm90YXVybA"))
    }

    // ------------------------------------------------------------------ which rung is it

    @Test
    fun `a scope film is the rung it was published at, not the height of its picture`() {
        // His “816p”: a 1080P copy of a 2.35:1 film is encoded 1920x816.
        assertEquals(1080, snapToRung(1920, 816))
        assertEquals(720, snapToRung(1280, 544))
        assertEquals(480, snapToRung(854, 400))
    }

    @Test
    fun `their own representations are read at face value`() {
        // The three Representations in the manifest measured on 2026-09-25.
        assertEquals(1080, snapToRung(2542, 1080))
        assertEquals(720, snapToRung(1694, 720))
        assertEquals(480, snapToRung(1130, 480))
        assertEquals(1080, snapToRung(1920, 1080))
    }

    @Test
    fun `a portrait short is named by its narrow side`() {
        assertEquals(720, snapToRung(720, 1280))
    }

    @Test
    fun `inside an adaptive stream the pill follows the picture`() {
        val rows = buildQualityMenu(listOf(1080, 720, 480), emptyList(), null, cap = 0)
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.inStream })
        // Decoding the 480 rung of that stream right now.
        assertEquals("480P", qualityPillLabel(rows, 0, 1080, 1130, 480))
        // And an explicit choice is what it says it is.
        assertEquals("720P", qualityPillLabel(rows, 720, 1080, 2542, 1080))
    }

    @Test
    fun `on a single file the pill is the rung the library published`() {
        val rows = buildQualityMenu(emptyList(), emptyList(), null, cap = 0)
        assertEquals("1080P", qualityPillLabel(rows, 0, 1080, 1920, 816))
        assertEquals(1080, advertisedRung(1080, 1920, 816, adaptive = false))
    }

    // ------------------------------------------------------------------ the menu itself

    private fun file(h: Int, ep: Int = 0, label: String = "Hindi dub", ok: Boolean? = null) = PlaySource(
        id = "moviebox-mb:8354831442492420328:0:$ep:file:res$h",
        provider = "Server $h",
        label = label,
        quality = "${h}p",
        type = "mp4",
        url = "https://bcdn.hakunaymatata.com/resource/$h.mp4",
        height = h,
        ok = ok,
    )

    @Test
    fun `every rung of the same copy is offered, and nothing else is`() {
        val current = file(1080)
        val rows = buildQualityMenu(
            inStreamHeights = emptyList(),
            sources = listOf(
                current,
                file(720),
                file(480),
                file(1080, ep = 2),                     // another episode
                file(1080, label = "Tamil dub"),        // another language edition
                file(360, ok = false),                  // measured and refused
                PlaySource(id = "openweb:1", url = "https://elsewhere/1.mp4", height = 1080),
            ),
            current = current,
            cap = 0,
        )
        // Order: smallest rung first. Read frame by frame from the owner's own recording of the
        // other app (2026-09-26, "Don't Be Shy [Hindi]"): its quality panel lists 480P, 720P, 1080P
        // top to bottom. Parity with that panel is the owner's standing instruction, so the
        // earlier largest-first expectation from round 12/25 is superseded here.
        assertEquals(listOf("480P", "720P", "1080P"), rows.map { it.label })
        assertTrue(rows.none { it.inStream })
        assertTrue(rows.all { it.sourceUrl.isNotBlank() })
        assertTrue(rows.first { it.height == 1080 }.selected)
    }

    @Test
    fun `a rung the stream already carries is never repeated as a second file`() {
        // The running copy carries 720 and 480; a 1080 whole file sits beside it, which is
        // the real shape of 5 of the 49 titles that publish both families (measured
        // 2026-09-27: GoodFellas 1080 vs a 720 ladder, Deadpool 720 vs 480, Spider-Man
        // [Hindi], Pathaan and Dangal [Hindi] 1080 vs 720).
        //
        // The 480 file used to be part of this case. It is not offered any more, and that is
        // the point of the rule measured the same day: a file BELOW the stream's own floor is
        // never offered, because the stream already adapts down there. Of the 92 surveyed
        // titles with an adaptive ladder, 35 have a 360 file and not one offers 360.
        val current = file(720)
        val rows = buildQualityMenu(listOf(720, 480), listOf(current, file(1080), file(480)), current, 0)
        // Order: smallest rung first. Read frame by frame from the owner's own recording of the
        // other app (2026-09-26, "Don't Be Shy [Hindi]"): its quality panel lists 480P, 720P, 1080P
        // top to bottom. Parity with that panel is the owner's standing instruction, so the
        // earlier largest-first expectation from round 12/25 is superseded here.
        assertEquals(listOf("480P", "720P", "1080P"), rows.map { it.label })
        assertEquals(2, rows.count { it.inStream })
        assertEquals(1, rows.count { !it.inStream })
    }

    // ------------------------------------------------------------------ Back, Home, windows

    @Test
    fun `back from the full screen goes to the page, never to a window`() {
        assertTrue(backFromFullscreenReturnsToPage(true, 9001, "movie", 9001, "movie"))
        assertFalse(backFromFullscreenReturnsToPage(false, 9001, "movie", 9001, "movie"))
        assertFalse(backFromFullscreenReturnsToPage(true, 9001, "movie", 4242, "movie"))
    }

    @Test
    fun `nothing shrinks into a window before the first frame`() {
        assertTrue(backShrinksToWindow(true, 9001, "movie", 9001, "movie", started = true))
        assertFalse(backShrinksToWindow(true, 9001, "movie", 9001, "movie", started = false))
    }

    @Test
    fun `the floating window is never flatter than theirs`() {
        // His film: 2542x1080 = 2.353. Theirs measured 362x183 px = 1.98 on the same launcher.
        assertEquals(2.0f, Pip.windowAspect(2542f / 1080f), 0.001f)
        // Everything inside the range is asked for exactly as it is.
        assertEquals(16f / 9f, Pip.windowAspect(16f / 9f), 0.001f)
        assertEquals(0.5625f, Pip.windowAspect(0.5625f), 0.001f)
        // And a nonsense shape falls back to 16:9 rather than throwing at the platform.
        assertEquals(16f / 9f, Pip.windowAspect(Float.NaN), 0.001f)
        assertEquals(0.5f, Pip.windowAspect(0.2f), 0.001f)
    }

    @Test
    fun `the window's height follows that shape`() {
        // The platform caps the width, so the shape is what decides the height: at the 362 px
        // width measured in both his recordings, 2.0 gives 181 px — theirs, to the pixel the
        // measurement can resolve — where the film's own 2.35 gave the 155 px he saw.
        assertEquals(181, Math.round(362f / Pip.windowAspect(2542f / 1080f)))
    }

    // ------------------------------------------------------------------ expanding the window

    @Test
    fun `a page that does not know the subject yet adopts the running film`() {
        val running = PlaybackHost.Target(
            type = "movie", id = 9001, season = null, episode = null,
            subjectId = "8354831442492420328", editionName = "Hindi dub",
        )
        // What the page rebuilt from the floating window asks for before its own lookups land.
        val askedByRebuiltPage = PlaybackHost.Target(type = "movie", id = 9001, season = null, episode = null)
        assertTrue(askedByRebuiltPage.sameStream(running))
        // An explicit edition switch always states its subject, and is still a new stream.
        val otherEdition = running.copy(subjectId = "957873460620018352", editionName = "Tamil dub")
        assertFalse(otherEdition.sameStream(running))
        // A different episode is still a different stream.
        assertFalse(askedByRebuiltPage.copy(episode = 2).sameStream(running))
    }
}
