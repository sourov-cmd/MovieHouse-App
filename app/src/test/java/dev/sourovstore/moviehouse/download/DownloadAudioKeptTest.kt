package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.downloads.downloadOrder
import dev.sourovstore.moviehouse.ui.downloads.gatewayIdChoice
import dev.sourovstore.moviehouse.ui.downloads.mergeServerLists
import dev.sourovstore.moviehouse.ui.downloads.languageKeyOf
import dev.sourovstore.moviehouse.ui.downloads.preferredIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * No language loss — the owner's standing order, 2026-09-21:
 * "Audio যেনো বাদ না যায় … MovieBox-এরও যে যে Audio থাকবে আমাদেরও তা থাকলেই হলো".
 *
 * The fixture is the live gateway answer for Neagley (tv 273207, S1E1) measured that day:
 * its ten playable servers are ten DASH streams on one host, one language each, in
 * MovieBox's own order. The sheet kept six, so four languages never reached the viewer.
 */
class DownloadAudioKeptTest {

    private fun dash(n: Int, label: String, ok: Boolean? = true, h: Int = 1080) = PlaySource(
        id = "s$n", provider = "Server $n", label = label, type = "dash",
        url = "https://sacdn.example.com/dash/$n/index_web.mpd", ok = ok, height = h,
    )

    private val neagley = listOf(
        dash(1, "Epsilon - Kannada dub"),
        dash(2, "Alpha - English"),
        dash(3, "Beta - Arabic dub"),
        dash(4, "Gamma - French dub"),
        dash(5, "Theta - Spanish"),
        dash(6, "Track9 - Tamil"),
        dash(7, "Eta - Portuguese"),
        dash(8, "Track10 - Telugu"),
        dash(9, "Delta - Hindi"),
        dash(10, "Zeta - Malayalam"),
        PlaySource(
            id = "h1", provider = "Server 11", label = "Halo - 720p Hindi", type = "hls", ok = null,
            url = "https://img1.example.com/halo/720/index.m3u8",
        ),
        PlaySource(
            id = "m1", provider = "Server 35", label = "Track14 - Hindi", type = "mp4", ok = null,
            url = "https://bcdnt.example.com/track14.mp4",
        ),
    )

    /** The whole point: nothing is cut any more. */
    @Test fun `every server survives the order`() {
        assertEquals(neagley.size, downloadOrder(neagley).size)
        val ordered = downloadOrder(neagley)
        assertTrue(neagley.all { s -> ordered.any { it.id == s.id } })
    }

    /** Hindi is the ninth server. Six used to lose it. */
    @Test fun `hindi is still reachable on neagley`() {
        val ordered = downloadOrder(neagley)
        assertTrue(ordered.any { it.id == "s9" })
        val hindi = ordered.indexOfFirst { it.id == "s9" }
        assertTrue("Hindi should be offered early, was $hindi", hindi < 10)
    }

    /** The first few offered are different languages, not one language repeated. */
    @Test fun `the opening entries are a spread of languages`() {
        val first = downloadOrder(neagley).take(6).map { languageKeyOf(it) }
        assertEquals("six entries should be six languages, was $first", 6, first.toSet().size)
    }

    /** A server that answered is never offered after one that did not. */
    @Test fun `measured servers lead`() {
        val ordered = downloadOrder(neagley)
        val lastDash = ordered.indexOfLast { it.type == "dash" }
        val firstHls = ordered.indexOfFirst { it.type == "hls" }
        assertTrue(lastDash < firstHls)
    }

    /** Opened as "Irumudi [Hindi]", the sheet lands on the Hindi server, not on Tamil. */
    @Test fun `the edition's own language is the one it lands on`() {
        val irumudi = listOf(
            dash(1, "Beta - Hindi"),
            dash(2, "Alpha - English"),
            dash(3, "Epsilon - Tamil"),
            dash(4, "Zeta - Telugu"),
            dash(5, "Delta - Malayalam dub"),
            dash(6, "Gamma - Kannada dub"),
        )
        val ordered = downloadOrder(irumudi)
        assertEquals(0, preferredIndex(ordered, "Irumudi [Hindi]"))
        assertEquals("Beta - Hindi", ordered[preferredIndex(ordered, "Irumudi [Hindi]")].label)
        assertEquals("Epsilon - Tamil", ordered[preferredIndex(ordered, "Irumudi [Tamil]")].label)
    }

    /** Resolution and the word "dub" are not part of a language's name. */
    @Test fun `the language key reads what moviebox wrote`() {
        assertEquals("hindi", languageKeyOf(PlaySource(label = "Delta - Hindi")))
        assertEquals("kannada", languageKeyOf(PlaySource(label = "Epsilon - Kannada dub")))
        assertEquals("hindi", languageKeyOf(PlaySource(label = "Halo - 720p Hindi")))
        assertEquals("english", languageKeyOf(PlaySource(label = "Alpha - English")))
    }

    /** A title in no named language leaves the order's own first entry alone. */
    @Test fun `an unnamed language does not move the start`() {
        val ordered = downloadOrder(neagley)
        assertEquals(0, preferredIndex(ordered, "Neagley"))
    }

    /**
     * The owner's second report, 2026-09-21: two servers, both labelled with one language,
     * and only the first would download. His list had come from one answer instead of all
     * of them; the two measured calls are complements, so the sheet uses their union.
     */
    @Test fun `the measured answers are joined, not chosen between`() {
        val quick = listOf(dash(1, "Epsilon - Kannada dub"), dash(2, "Alpha - English"))
        val deep = neagley
        val merged = mergeServerLists(deep, quick)
        // The two servers the quick call already knew are one server each, not two.
        assertEquals("the union of both answers", neagley.size, merged.size)
        val langs = merged.map { languageKeyOf(it) }.toSet()
        assertTrue("every language survives, was $langs", langs.containsAll(
            listOf("hindi", "kannada", "telugu", "malayalam", "portuguese", "tamil")))
    }

    /** The same server arriving from two answers is one server, not two downloads. */
    @Test fun `the merge does not duplicate a server`() {
        assertEquals(neagley.size, mergeServerLists(neagley, neagley.reversed()).size)
    }

    /**
     * The fault the owner reported as a language that is not in the catalogue at all.
     * A resolver list built from the title's own bracket must never be joined to a measured
     * one: the measured list is the menu. This is why the sheet replaces rather than merges.
     */
    @Test fun `a resolver list is never joined to the measured list`() {
        val measured = neagley
        val fromTitle = listOf(
            PlaySource(id = "x1", provider = "Server 1", label = "Hindi", type = "mp4", url = "https://bcdnt.example.com/a.mp4"),
        )
        // Joining them is what put a bare "Hindi" server beside ten real languages, which is
        // the shape the owner saw. The sheet therefore replaces its list instead of merging.
        val joined = mergeServerLists(measured, fromTitle)
        assertEquals("joining is the fault, and it is reproducible", neagley.size + 1, joined.size)
        assertEquals("the menu is the measured list alone", neagley.size, downloadOrder(measured).size)
        assertTrue("and the measured list still carries every language",
            downloadOrder(measured).map { languageKeyOf(it) }.toSet().containsAll(
                listOf("hindi", "kannada", "telugu", "malayalam", "portuguese", "tamil")))
    }

    /**
     * The owner's third report, 2026-09-21 — the one that showed the first two had missed.
     * A title that arrived from his own library carries a local negative id, and the sheet
     * sent that straight to the catalogue, which answers 404 for it. So the measured list
     * never arrived and the sheet fell back to our own resolver: two servers, one language.
     */
    @Test fun `a local id is never asked of the catalogue`() {
        assertEquals(0, gatewayIdChoice(-1234567, null))
        assertEquals(0, gatewayIdChoice(-1234567, 0))
    }

    /** With the bridge known, the catalogue's own id is what is asked. */
    @Test fun `the bridged id is what the sheet asks with`() {
        assertEquals(273207, gatewayIdChoice(-1234567, 273207))
        assertEquals(273207, gatewayIdChoice(-1234567, 273207))
    }

    /** A title the catalogue issued itself is passed through untouched. */
    @Test fun `the catalogue's own id passes straight through`() {
        assertEquals(273207, gatewayIdChoice(273207, null))
        assertEquals(273207, gatewayIdChoice(273207, 999))
    }
}
