package dev.sourovstore.moviehouse.round5

import dev.sourovstore.moviehouse.data.OpenSubs
import dev.sourovstore.moviehouse.ui.clips.swipeFrame
import dev.sourovstore.moviehouse.ui.player.audioPreferenceCode
import dev.sourovstore.moviehouse.ui.player.inlineCueSp
import dev.sourovstore.moviehouse.ui.player.windowCueSp
import dev.sourovstore.moviehouse.ui.player.fullscreenCueSp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Round 5 (1.2.38), owner 2026-09-30. Pure checks, no device: the subtitle search is built
 * exactly the way their app builds it, the rows come out as their list shows them, a
 * row can find its way back to its file, and the settings that now reach the small
 * player map to the sizes and languages they should.
 */
class Round5Test {

    private fun res(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("opensubs/$name")!!.bufferedReader().use { it.readText() }

    private val en = OpenSubs.LANGS.first { it.code == "en" }

    // ---- 1. Their query and URL -------------------------------------------------------

    @Test fun queryKeepsTheTagAndLowercases() {
        // Their rule (com.transsion.subtitle.helper.d.h): drop \ / : # * ? " < > | & , and lowercase.
        assertEquals("awarapan 2 [hindi]", OpenSubs.query("Awarapan 2 [Hindi]"))
        assertEquals("spider-man no way home", OpenSubs.query("Spider-Man: No Way Home"))
        assertEquals("tom  jerry", OpenSubs.query("Tom & Jerry"))
        assertEquals("what if", OpenSubs.query("What If...?").removeSuffix("..."))
    }

    @Test fun searchUrlIsInTheOrderTheirServerRedirectsTo() {
        // api.opensubtitles.com answers any other order with a 301 to this one (measured).
        assertEquals(
            "https://api.opensubtitles.com/api/v1/subtitles?languages=en&query=awarapan%202%20%5Bhindi%5D",
            OpenSubs.searchUrl("Awarapan 2 [Hindi]", en, null, null),
        )
        assertEquals(
            "https://api.opensubtitles.com/api/v1/subtitles?episode_number=1&languages=en&query=money%20heist&season_number=1",
            OpenSubs.searchUrl("Money Heist", en, 1, 1),
        )
    }

    @Test fun chipsAreTheirsInTheirScriptsWithTheirCodeMapping() {
        val codes = OpenSubs.LANGS.map { it.code }
        // Every entry of their assets/sub_def_la.json (identical in 3.0.13 and 4.0.03), Bangla second.
        assertEquals(
            listOf("en", "bn", "hi", "fr", "in_id", "pt", "ar", "ur", "pa", "ha", "sw", "zh", "ru"), codes,
        )
        assertEquals("हिन्दी", OpenSubs.LANGS.first { it.code == "hi" }.label)
        // Their own mapping for the search: zh→zh-cn, pt→pt-pt, in_id→id.
        assertEquals("zh-cn", OpenSubs.LANGS.first { it.code == "zh" }.os)
        assertEquals("pt-pt", OpenSubs.LANGS.first { it.code == "pt" }.os)
        assertEquals("id", OpenSubs.LANGS.first { it.code == "in_id" }.os)
        assertEquals("en", OpenSubs.defaultLang("Off").code)
        assertEquals("bn", OpenSubs.defaultLang("Bengali").code)
        assertEquals("hi", OpenSubs.defaultLang("Hindi").code)
    }

    // ---- 2. Their list ---------------------------------------------------------------

    @Test fun rowsAreTheFileNamesTheirPanelShows() {
        // Captured 2026-09-30 for "awarapan 2 [hindi]" / English — the owner's recording shows
        // these same names in their Download Subtitle panel.
        val hits = OpenSubs.parseSearch(res("search_awarapan2_en.json"), "en")
        assertEquals(12, hits.size)
        assertEquals("Awarapan.2.2026.1080p.AMZN.WEB-DL.DDP5.1.H.264-XDMovies.com", hits[0].fileName)
        assertTrue(hits.any { it.fileName == "Awarapan CD1 - DVDRip - XviD [KaMaL] - [xDR]" })
        assertEquals(14064708L, hits[0].legacyId)
        assertEquals(36300841L, hits[0].imdb)
        assertFalse(hits[0].episodeKind)
        assertTrue(hits.all { it.fileId > 0 && it.language == "en" })
    }

    @Test fun anEpisodeRowKnowsItsSeriesSeasonAndEpisode() {
        val hits = OpenSubs.parseSearch(res("search_moneyheist_s1e1_en.json"), "en")
        assertEquals(3, hits.size)
        hits.forEach {
            assertTrue(it.episodeKind)
            assertEquals(6468322L, it.parentImdb)
            assertEquals(1, it.season)
            assertEquals(1, it.episode)
        }
    }

    @Test fun legacyRowsCarryTheirOwnQuotaFreeLink() {
        val rows = OpenSubs.parseLegacy(res("legacy_imdb36300841_eng.json"), "en")
        assertEquals(1, rows.size)
        val r = rows[0]
        assertEquals(14064708L, r.legacyId)          // == legacy_subtitle_id of the first official row
        assertTrue(r.direct.startsWith("https://dl.opensubtitles.org/"))
        assertTrue(r.direct.contains("/vrf-"))       // the signed link; unsigned paths get a bot wall
        assertEquals("UTF-8", r.encoding)
        assertFalse(r.fileName.endsWith(".srt"))
    }

    @Test fun aRowBecomesATrackThatCanFindItsFileAgain() {
        val hit = OpenSubs.parseSearch(res("search_awarapan2_en.json"), "en")[0]
        val t = OpenSubs.track(hit)
        assertTrue(OpenSubs.isOurs(t.url))
        assertEquals("en", t.language)
        assertEquals(hit.fileName, t.label)
        val p = OpenSubs.params(t.url)
        assertEquals(hit.fileId.toString(), p["f"])
        assertEquals("14064708", p["l"])
        assertEquals("36300841", p["i"])
        assertEquals("eng", p["g"])
        assertNull(p["s"])

        val ep = OpenSubs.track(OpenSubs.parseSearch(res("search_moneyheist_s1e1_en.json"), "en")[0])
        val q = OpenSubs.params(ep.url)
        assertEquals("6468322", q["p"]); assertEquals("1", q["s"]); assertEquals("1", q["e"])

        val legacy = OpenSubs.track(OpenSubs.parseLegacy(res("legacy_imdb36300841_eng.json"), "en")[0])
        assertTrue(OpenSubs.params(legacy.url)["d"]!!.startsWith("https://dl.opensubtitles.org/"))
    }

    @Test fun codePagesAreReadAsTheyAreDeclared() {
        val arabic = "مرحبا بالعالم"
        val chinese = "你好，世界"
        assertEquals(arabic, OpenSubs.decodeText(arabic.toByteArray(charset("windows-1256")), "CP1256"))
        assertEquals(chinese, OpenSubs.decodeText(chinese.toByteArray(charset("GB18030")), "GB18030"))
        assertEquals("Hello", OpenSubs.decodeText("\uFEFFHello".toByteArray(Charsets.UTF_8), "UTF-8"))
    }

    // ---- 3. Settings that now reach the small player -----------------------------------

    @Test fun subtitleSizeHasFiveStepsEverywhere() {
        val steps = listOf("Smallest", "Small", "Medium", "Large", "Largest")
        val inline = steps.map { inlineCueSp(it) }
        val window = steps.map { windowCueSp(it) }
        val full = steps.map { fullscreenCueSp(it) }
        assertEquals(inline, inline.sorted())
        assertEquals(window, window.sorted())
        assertEquals(full, full.sorted())
        assertEquals(10, windowCueSp("Medium"))   // the old fixed size stays the default
    }

    @Test fun preferredAudioReachesTheAppPlayerButNeverOverridesTheRowsLanguage() {
        assertEquals("hi", audioPreferenceCode("Hindi", "", "Bangla"))
        assertEquals("bn", audioPreferenceCode(null, "", "Bangla"))
        assertEquals("en", audioPreferenceCode(null, "en", "Bangla"))
        assertNull(audioPreferenceCode(null, "", "Original"))
    }

    // ---- 4. Clips coach ----------------------------------------------------------------

    @Test fun theHandSwipesUpwardsAndDisappears() {
        val start = swipeFrame(0.14f)
        val mid = swipeFrame(0.40f)
        val top = swipeFrame(0.62f)
        assertTrue(mid.y < start.y && top.y < mid.y)
        assertEquals(1f, top.alpha, 0.01f)
        assertEquals(0f, swipeFrame(0.9f).alpha, 0.001f)
    }

    // ---- 5. No red left in any gesture read-out ----------------------------------------

    @Test fun gestureReadoutsAreDrawnInWhite() {
        val root = File("src/main/java/dev/sourovstore/moviehouse/ui/player")
        val hud = File(root, "GestureHud.kt").readText()
        listOf("MhRed", "MbAccent", "MbBarFill", "MhRedBright").forEach {
            assertFalse("$it in GestureHud.kt", Regex("\\b$it\\b").containsMatchIn(hud.substringAfter("package")))
        }
        val coach = File(root, "CoachHand.kt").readText()
        assertFalse(coach.contains("drawCircle(MhRed"))
        val player = File(root, "PlayerScreen.kt").readText()
        listOf("fun SkipBurst(", "fun GaugeReadout(", "fun ScrubPreview(", "fun HoldSpeedPill(").forEach {
            assertFalse("$it must live only in GestureHud.kt", player.contains(it))
        }
    }

    // ---- 6. One sound at a time ---------------------------------------------------------

    @Test fun clipsAsksForAudioFocusAndPausesTheFilm() {
        val clips = File("src/main/java/dev/sourovstore/moviehouse/ui/clips/ClipsScreen.kt").readText()
        val builder = clips.substringAfter("val player = remember {").substringBefore(".build().apply")
        assertTrue(builder.contains("setAudioAttributes("))
        assertTrue(builder.contains("true,"))
        assertTrue(clips.contains("PlaybackHost.pauseForClip()"))
    }
}
