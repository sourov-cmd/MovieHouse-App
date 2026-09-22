package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WHY 480P WAS "NOT AVAILABLE" WHILE THE ORIGIN PUBLISHED IT (owner, 2026-09-23)
 * =============================================================================
 * *"Neagley তে [reference] এর 480p তেও ডাউনলোডের অপশন আছে কিন্তু আমাদের এইখানে 480p তে ডাউনলোডের
 * সিস্টেম কাজ করছে না"*.
 *
 * Measured the same day through his own Bangladeshi residential line: `subject-api/season-info`
 * for the **Hindi edition** of Neagley (`6710468887840180800`) answers
 * `seasons:[{se:1, maxEp:8, resolutions:[{480, epNum:8},{1080, epNum:8}]}]` — so the origin does
 * publish 480p for all eight episodes, exactly as his recording of the reference app shows. Our
 * sheet had no path that could see it: the per-episode read asked `subject-api/get` WITHOUT
 * `se`/`ep`, which answers with a movie's files, so for a series it matched nothing and only
 * `play-info` (one copy, no byte size) was left.
 *
 * These tests pin the rules of the path that replaces it. The JSON shapes are MovieBox's own field
 * names as this codebase has measured them elsewhere (`resourceDetectors[].resolutionList[]` with
 * `se`, `ep`, `resolution`, `size`, `duration`, `resourceLink`); what is asserted here is the
 * judgement applied to them, which is the part that was wrong.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpisodeDownloadListTest {

    private val cfg = MovieBoxMobile.Cfg(
        JSONObject(
            """{"hosts":["https://api6.aoneroom.com"],"signKey":"76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O",
               "userAgent":"MovieBox/4.0","minBytes":3000000,
               "rejectUrlParts":["b164fbfb4347792950bdfbfb563d39d9"]}"""
        )
    )

    /** An episode-scoped answer whose entries name their own season and episode. */
    private val labelled = JSONObject(
        """
        {"subjectId":"6710468887840180800","resourceDetectors":[
          {"codecName":"h264","resolutionList":[
            {"resolution":480,"size":"156549397","duration":3442,"se":1,"ep":1,"requireMemberType":0,
             "resourceId":"a480","resourceLink":"https://bcdn.hakunaymatata.com/resource/e1-480.mp4?sign=a&t=1"},
            {"resolution":1080,"size":"758327163","duration":3442,"se":1,"ep":1,"requireMemberType":1,
             "resourceId":"a1080","resourceLink":"https://bcdn.hakunaymatata.com/resource/e1-1080.mp4?sign=b&t=1"},
            {"resolution":480,"size":"126979554","duration":2843,"se":1,"ep":2,"requireMemberType":0,
             "resourceId":"b480","resourceLink":"https://bcdn.hakunaymatata.com/resource/e2-480.mp4?sign=c&t=1"}
          ]}]}
        """.trimIndent()
    )

    /** An episode-scoped answer that carries the episode's files without numbering them. */
    private val unlabelled = JSONObject(
        """
        {"subjectId":"6710468887840180800","resourceDetectors":[
          {"codecName":"h264","resolutionList":[
            {"resolution":480,"size":"156549397","duration":3442,"se":0,"ep":0,"requireMemberType":0,
             "resourceId":"s480","resourceLink":"https://bcdn.hakunaymatata.com/resource/scoped-480.mp4?sign=a&t=1"},
            {"resolution":1080,"size":"758327163","duration":3442,"se":0,"ep":0,"requireMemberType":0,
             "resourceId":"s1080","resourceLink":"https://bcdn.hakunaymatata.com/resource/scoped-1080.mp4?sign=b&t=1"}
          ]}]}
        """.trimIndent()
    )

    @Test
    fun `an episode's own entries give every rung the origin publishes for it`() {
        val got = MovieBoxMobile.episodeFilesFrom(labelled, subject = null, cfg = cfg, se = 1, ep = 1)
        assertEquals(listOf(480, 1080), got.mapNotNull { it.height }.sorted())
        val r480 = got.first { it.height == 480 }
        assertEquals(156_549_397L, r480.bytes)
        assertEquals(3442, r480.durationSec)
        assertEquals(1, r480.se)
        assertEquals(1, r480.ep)
        // The membership flag travels with the copy; it is never a reason to hide a rung.
        assertTrue(got.first { it.height == 1080 }.vip)
    }

    @Test
    fun `another episode's entries are never taken for this one`() {
        val got = MovieBoxMobile.episodeFilesFrom(labelled, subject = null, cfg = cfg, se = 1, ep = 1)
        assertTrue(got.none { it.url.contains("e2-480") })
        val two = MovieBoxMobile.episodeFilesFrom(labelled, subject = null, cfg = cfg, se = 1, ep = 2)
        assertEquals(1, two.size)
        assertEquals(126_979_554L, two.single().bytes)
    }

    @Test
    fun `an unnumbered entry in an episode-scoped answer is that episode's`() {
        val got = MovieBoxMobile.episodeFilesFrom(unlabelled, subject = null, cfg = cfg, se = 1, ep = 3)
        assertEquals(listOf(480, 1080), got.mapNotNull { it.height }.sorted())
        assertEquals(3, got.first().ep)
    }

    @Test
    fun `but not when the subject itself publishes that same file for everything`() {
        // Their endpoint ignoring se/ep would answer the subject-level list for every episode —
        // and one unnumbered file pinned onto all of them is the "episode 2 plays episode 1" bug.
        val got = MovieBoxMobile.episodeFilesFrom(unlabelled, subject = unlabelled, cfg = cfg, se = 1, ep = 3)
        assertTrue(got.isEmpty())
    }

    @Test
    fun `a movie still reads its own unnumbered files`() {
        val got = MovieBoxMobile.episodeFilesFrom(unlabelled, subject = null, cfg = cfg, se = 0, ep = 0)
        assertEquals(2, got.size)
        assertEquals(0, got.first().se)
    }

    @Test
    fun `a decoy and a too-small file are still dropped`() {
        val decoyed = JSONObject(
            """
            {"resourceDetectors":[{"resolutionList":[
              {"resolution":480,"size":"156549397","se":1,"ep":1,
               "resourceLink":"https://bcdn.hakunaymatata.com/resource/b164fbfb4347792950bdfbfb563d39d9.mp4?sign=a"},
              {"resolution":720,"size":"1200000","se":1,"ep":1,
               "resourceLink":"https://bcdn.hakunaymatata.com/resource/trailer.mp4?sign=b"},
              {"resolution":1080,"size":"758327163","se":1,"ep":1,
               "resourceLink":"https://bcdn.hakunaymatata.com/resource/real-1080.mp4?sign=c"}]}]}
            """.trimIndent()
        )
        val got = MovieBoxMobile.episodeFilesFrom(decoyed, subject = null, cfg = cfg, se = 1, ep = 1)
        assertEquals(listOf(1080), got.mapNotNull { it.height })
    }

    // ---------------------------------------------------------------- folding the families together

    private fun file(height: Int, bytes: Long, seconds: Int, url: String) =
        MovieBoxMobile.DownloadFile(
            se = 1, ep = 1, height = height, bytes = bytes, url = url, codec = "h264",
            vip = false, resourceId = "r", durationSec = seconds,
        )

    @Test
    fun `a rung keeps the copy that states a size and the length stated anywhere`() {
        val fromPlay = listOf(file(480, 0L, 3442, "https://cdn/play-480.mp4"))
        val fromList = listOf(file(480, 156_549_397L, 0, "https://cdn/list-480.mp4"))
        val merged = MovieBoxMobile.mergeRungs(fromPlay, fromList)
        assertEquals(1, merged.size)
        assertEquals(156_549_397L, merged.single().bytes)
        assertEquals("https://cdn/list-480.mp4", merged.single().url)
        assertEquals(3442, merged.single().durationSec)
    }

    @Test
    fun `two stated sizes at one rung keep the full copy, not the partial one`() {
        val merged = MovieBoxMobile.mergeRungs(
            listOf(file(1080, 100_000_000L, 0, "https://cdn/part.mp4")),
            listOf(file(1080, 758_327_163L, 0, "https://cdn/full.mp4")),
        )
        assertEquals(758_327_163L, merged.single().bytes)
    }

    @Test
    fun `rungs come out low to high, one row per rung`() {
        val merged = MovieBoxMobile.mergeRungs(
            listOf(file(1080, 758_327_163L, 0, "https://cdn/a.mp4"), file(360, 90_000_000L, 0, "https://cdn/b.mp4")),
            listOf(file(480, 156_549_397L, 0, "https://cdn/c.mp4")),
        )
        assertEquals(listOf(360, 480, 1080), merged.mapNotNull { it.height })
    }

    // ---------------------------------------------------------------- their web door, read defensively

    @Test
    fun `the web download list is read only where it really names a file and a rung`() {
        val answer = JSONObject(
            """
            {"hasResource":true,"freeNum":999,"captions":[],"downloads":[
              {"resolution":"480","size":"156549397","duration":"3442",
               "url":"https://bcdn.hakunaymatata.com/resource/w480.mp4?sign=a"},
              {"resolution":"1080P","fileSize":"758327163",
               "resourceLink":"https://bcdn.hakunaymatata.com/resource/w1080.mp4?sign=b"},
              {"resolution":"720","size":"250000000"},
              {"url":"https://bcdn.hakunaymatata.com/resource/nores.mp4?sign=c"}
            ]}
            """.trimIndent()
        )
        val got = MovieBoxMobile.webDownloadsFrom(
            data = answer, se = 1, ep = 1, minBytes = 3_000_000L,
            userAgent = "MovieBox/4.0", referer = "https://movie-box.co/detail/x?id=1",
        )
        assertEquals(listOf(480, 1080), got.mapNotNull { it.height })
        assertEquals(156_549_397L, got.first { it.height == 480 }.bytes)
        assertEquals(3442, got.first { it.height == 480 }.durationSec)
        assertEquals(758_327_163L, got.first { it.height == 1080 }.bytes)
        // The headers a signed web file needs travel with it, or the CDN refuses the download.
        assertEquals("https://movie-box.co/detail/x?id=1", got.first().headers["Referer"])
    }

    @Test
    fun `a size published in another unit is dropped rather than shown as bytes`() {
        val answer = JSONObject(
            """
            {"downloads":[{"resolution":"480","size":"152880",
              "url":"https://bcdn.hakunaymatata.com/resource/k.mp4?sign=a"}]}
            """.trimIndent()
        )
        val got = MovieBoxMobile.webDownloadsFrom(
            data = answer, se = 1, ep = 1, minBytes = 3_000_000L,
            userAgent = "MovieBox/4.0", referer = "https://movie-box.co/",
        )
        assertEquals(1, got.size)
        assertEquals(0L, got.single().bytes)
        assertEquals(480, got.single().height)
    }

    @Test
    fun `an empty answer from a refused egress yields nothing at all`() {
        val refused = JSONObject("""{"downloads":[],"captions":[],"hasResource":false,"freeNum":999}""")
        assertTrue(
            MovieBoxMobile.webDownloadsFrom(refused, 1, 1, 3_000_000L, "MovieBox/4.0", "https://movie-box.co/")
                .isEmpty()
        )
        assertTrue(
            MovieBoxMobile.webDownloadsFrom(null, 1, 1, 3_000_000L, "MovieBox/4.0", "https://movie-box.co/")
                .isEmpty()
        )
    }

    @Test
    fun `the measured decoy is refused at the web door too`() {
        val answer = JSONObject(
            """
            {"downloads":[{"resolution":"480","size":"156549397",
              "url":"https://bcdn.hakunaymatata.com/resource/b164fbfb4347792950bdfbfb563d39d9.mp4?sign=a"}]}
            """.trimIndent()
        )
        assertTrue(
            MovieBoxMobile.webDownloadsFrom(
                answer, 1, 1, 3_000_000L, "MovieBox/4.0", "https://movie-box.co/",
                rejectUrlParts = listOf("b164fbfb4347792950bdfbfb563d39d9"),
            ).isEmpty()
        )
    }
}
