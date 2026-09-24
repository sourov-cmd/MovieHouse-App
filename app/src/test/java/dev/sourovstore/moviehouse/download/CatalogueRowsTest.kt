package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE CATALOGUE'S NUMBER IS THE ROW'S NUMBER (owner, 2026-09-24)
 * =============================================================================================
 * Two faults, one cause, both filmed by the owner on Neagley [Hindi]:
 *
 *   480P  our row said `249.8MB | 57:22`, theirs says `149.3MB | 57:22`
 *   1080P our row said `57:22` with no size at all, theirs says `376.9MB | 57:22`
 *
 * Measured 2026-09-24: 249.8MB is the real length of the copy our sheet can actually fetch (the
 * origin's h264 480p, 261,957,899 B — ffprobe: 960×480, aac, 3442 s), while the origin's own
 * per-rung listing publishes 156,550,284 B for that rung, which is what the reference app prints.
 * The 1080P rung is a DASH representation and a manifest states one byte count for all its
 * representations together, so there was never a number to show there at all.
 *
 * These rules put the catalogue's numbers on the row without touching the file underneath it.
 */
class CatalogueRowsTest {

    private fun rung(ep: Int, h: Int, bytes: Long, seconds: Int) =
        MovieBoxMobile.CatalogueRung(
            se = 1, ep = ep, height = h, bytes = bytes, durationSec = seconds,
            codec = "hevc", vip = false,
        )

    private val catalogue = catalogueIndex(
        listOf(
            rung(1, 480, 156_550_284L, 3442),
            rung(1, 1080, 395_236_886L, 3442),
            rung(2, 480, 126_981_948L, 2843),
            rung(2, 1080, 329_206_650L, 2843),
        )
    )

    private fun row(ep: Int, h: Int, bytes: Long, url: String, kind: String = "mp4") =
        DownloadEntry(
            se = 1, ep = ep, height = h, bytes = bytes, url = url, codec = "h264",
            vip = false, resourceId = "", durationSec = 0, kind = kind,
        )

    @Test
    fun `a measured copy no longer overrules what the origin publishes`() {
        val measuredCopy = row(1, 480, 261_957_899L, "https://bcdnt/bt/de1a61bd.mp4")
        val fixed = withCatalogue(listOf(measuredCopy), catalogue, 480).single()
        assertEquals(156_550_284L, fixed.bytes)
        assertEquals("149.3MB | 57:22", rowLine(fixed.bytes, fixed.durationSec, 0, 480, false))
        // The file itself is untouched: what is downloaded does not change, only what is said.
        assertEquals("https://bcdnt/bt/de1a61bd.mp4", fixed.url)
        assertEquals("mp4", fixed.kind)
    }

    @Test
    fun `a manifest rung gets the size the manifest could never state`() {
        val dashRow = row(1, 1080, 0L, "https://sacdn/dash/x/index.mpd", kind = "dash")
        val fixed = withCatalogue(listOf(dashRow), catalogue, 1080).single()
        assertEquals("376.9MB | 57:22", rowLine(fixed.bytes, fixed.durationSec, 0, 1080, false))
        assertEquals("dash", fixed.kind)
    }

    @Test
    fun `a rung the catalogue says nothing about keeps whatever was measured`() {
        val at720 = row(1, 720, 338_225_407L, "https://sacdn/dash/x/index.mpd", kind = "dash")
        val same = withCatalogue(listOf(at720), catalogue, 720).single()
        assertEquals(338_225_407L, same.bytes)
        // And an empty catalogue changes nothing at all.
        assertEquals(261_957_899L, withCatalogue(listOf(row(1, 480, 261_957_899L, "u")), emptyMap(), 480).single().bytes)
    }

    @Test
    fun `an episode the catalogue does not list is left exactly as it was`() {
        val ep9 = DownloadEntry(
            se = 1, ep = 9, height = 480, bytes = 12L, url = "u", codec = "", vip = false,
            resourceId = "", durationSec = 61,
        )
        assertEquals(12L, withCatalogue(listOf(ep9), catalogue, 480).single().bytes)
    }

    @Test
    fun `the tabs are the rungs the catalogue names, low to high`() {
        assertEquals(
            listOf(480, 1080),
            catalogueRungs(
                listOf(rung(1, 1080, 1L, 1), rung(1, 480, 1L, 1), rung(2, 480, 1L, 1))
            ),
        )
        assertTrue(catalogueRungs(emptyList()).isEmpty())
    }

    @Test
    fun `a file is measured only where the catalogue publishes no size`() {
        assertTrue(catalogueStatesSize(catalogue, 1, 1, 480))
        assertTrue(catalogueStatesSize(catalogue, 1, 2, 1080))
        assertFalse(catalogueStatesSize(catalogue, 1, 1, 720))
        assertFalse(catalogueStatesSize(catalogue, 1, 9, 480))
        assertFalse(catalogueStatesSize(emptyMap(), 1, 1, 480))
    }
}
