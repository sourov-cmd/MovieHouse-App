package dev.sourovstore.moviehouse.round6

import androidx.test.core.app.ApplicationProvider
import dev.sourovstore.moviehouse.data.HistoryEntry
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.detail.openingSeason
import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.nav.resumePage
import dev.sourovstore.moviehouse.update.WhatsNewDoc
import dev.sourovstore.moviehouse.update.notesAsRelease
import dev.sourovstore.moviehouse.update.notesAsText
import dev.sourovstore.moviehouse.update.pickRelease
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Round 6 (1.2.39), owner 2026-09-30:
 *  1. Continue watching / Watch history open the title's page (small player + floating
 *     window), not the full screen player — on the row's own episode.
 *  2. The What's new page never prints the server's JSON as prose.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Round6Test {

    @Before fun init() { Settings.init(ApplicationProvider.getApplicationContext()) }

    private fun repoFile(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, path).exists()) dir = dir.parentFile
        return File(requireNotNull(dir) { "$path not found" }, path)
    }

    // ---- 1. Resume rows open the watch page --------------------------------------------

    @Test fun movieRowOpensItsPage() {
        val s = resumePage(HistoryEntry("movie", 27205, null, null, "Inception", "p.jpg", 1L, 3_600_000L))
        assertEquals(Screen.Detail("movie", 27205), s)
        assertNull(s.mbCard)
        assertNull(s.startSeason); assertNull(s.startEpisode)
    }

    @Test fun seriesRowOpensOnItsEpisode() {
        val s = resumePage(HistoryEntry("tv", 71446, 2, 5, "Money Heist", null, 1L, 90_000L))
        assertEquals("tv", s.type); assertEquals(71446, s.id)
        assertEquals(2, s.startSeason); assertEquals(5, s.startEpisode)
    }

    @Test fun catalogueOnlyRowCarriesItsSubject() {
        MbRegistry.put(-4242, "8123456789", "awarapan-2-hindi-abc", "Awarapan 2 [Hindi]", "2026")
        val s = resumePage(HistoryEntry("movie", -4242, null, null, "Awarapan 2 [Hindi]", "x.jpg", 1L, 60_000L, mbId = "8123456789"))
        val c = s.mbCard!!
        assertEquals("8123456789", c.mbId)
        assertEquals("awarapan-2-hindi-abc", c.mbPath)
        assertEquals("2026", c.year)
        assertEquals("x.jpg", c.poster)
        assertEquals(-4242, c.id)
    }

    @Test fun rowWithoutKnownPathStillCarriesSubject() {
        val s = resumePage(HistoryEntry("tv", -777, 1, 3, "Some Show", null, 1L, 1L, mbId = "999"))
        assertEquals("999", s.mbCard?.mbId)
        assertEquals(1, s.startSeason); assertEquals(3, s.startEpisode)
    }

    @Test fun openingSeasonKeepsTheWatchedOneOnlyWhenItExists() {
        assertEquals(2, openingSeason(listOf(1, 2, 3), 2))
        assertEquals(1, openingSeason(listOf(1, 2, 3), 9))
        assertEquals(14, openingSeason(listOf(14, 15), null))
        assertEquals(1, openingSeason(emptyList(), 4))
    }

    @Test fun resumeRowsNoLongerOpenTheFullScreenPlayer() {
        val main = repoFile("app/src/main/java/dev/sourovstore/moviehouse/MainActivity.kt").readText()
        assertFalse(main.contains("push(Screen.Play(h.type"))
        assertEquals(2, Regex("""push\(resumePage\(h\), poster = h\.poster\)""").findAll(main).count())
        val watch = repoFile("app/src/main/java/dev/sourovstore/moviehouse/ui/player/WatchActivity.kt").readText()
        assertTrue(watch.contains("startSeason = cur.startSeason"))
        assertTrue(watch.contains("startEpisode = cur.startEpisode"))
    }

    // ---- 2. What's new never prints JSON -----------------------------------------------

    private val liveNotes: String =
        javaClass.classLoader!!.getResourceAsStream("live_release_notes_2026-09-30.txt")!!.bufferedReader().use { it.readText() }

    @Test fun liveJsonNoteReadsAsCards() {
        assertTrue(liveNotes.trim().startsWith("{\"versionCode\""))
        val r = notesAsRelease(liveNotes)
        assertEquals(26, r?.versionCode)
        assertEquals("Posters that appear at once", r?.highlights?.first()?.title)
        assertEquals("", notesAsText(liveNotes))
    }

    @Test fun plainNoteStaysText() {
        val t = "• Tap a title and it plays\n• A floating window"
        assertNull(notesAsRelease(t))
        assertEquals(t, notesAsText(t))
    }

    @Test fun brokenJsonIsNeverShown() {
        assertNull(notesAsRelease("{\"versionCode\": 26, \"highl"))
        assertEquals("", notesAsText("{ nope }"))
    }

    @Test fun wholeFileAsNoteGivesItsNewestRelease() {
        val doc = repoFile("release/whatsnew.json").readText()
        assertEquals(95, notesAsRelease(doc)?.versionCode)
    }

    @Test fun release65IsDescribedForEveryOldPhone() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        val doc = json.decodeFromString<WhatsNewDoc>(repoFile("release/whatsnew.json").readText())
        val v = repoFile("version.properties").readText()
        assertTrue(v.contains("versionCode=95")); assertTrue(v.contains("versionName=1.2.73"))
        // The update page of a 1.2.4 (26) or 1.2.43 (65) phone asks for the latest (92, 2026-11-25).
        val r = pickRelease(doc, 92)
        assertEquals(92, r?.versionCode)
        assertEquals("1.2.70", r?.versionName)
        assertTrue(r!!.highlights.size in 5..12)
        val banned = listOf("admin", "endpoint", "fallback", " D1", " KV", "worker", "versionCode", "bug", "fixed")
        r.highlights.forEach { h ->
            banned.forEach { b -> assertFalse("${h.title}: $b", (h.title + " " + h.body).contains(b, ignoreCase = true)) }
            assertTrue(h.body.isNotBlank())
        }
    }
}

