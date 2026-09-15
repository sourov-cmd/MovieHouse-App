package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The 1.2.1 home: what the app must read out of a v4 recipe, and what it must refuse.
 *
 * These are the rules a future change would break silently, so they are pinned here rather
 * than left to a screenshot:
 *
 *  • an unknown or newer recipe must not strip the home page — `legacyVisible` defaults to
 *    TRUE, so a phone that cannot read the recipe keeps the page it has;
 *  • `classify`, `sort` and `tab` must survive parsing, because a language shelf that loses
 *    its `classify` becomes the general catalogue under a language name;
 *  • the audio edition the viewer asked for must win the ordering, which is the bug behind
 *    "it says [Bengali] and plays in another language";
 *  • a plain title means the original audio, not whichever dub answered first.
 */
@RunWith(RobolectricTestRunner::class)
class MbHomeV4Test {

    private fun recipe(json: String) = JSONObject(json)

    @Test
    fun `rails carry classify sort and tab`() {
        val r = recipe(
            """{"version":4,"rails":[
              {"id":"b-natok","title":"Bengali Natok","subjectType":2,"classify":"Bengali dub",
               "sort":"Latest","tab":"bengali","home":false,"extra":true}]}"""
        )
        val rails = MovieBoxClient.railsOf(r)
        assertEquals(1, rails.size)
        assertEquals("Bengali dub", rails[0].classify)
        assertEquals("Latest", rails[0].sort)
        assertEquals("bengali", rails[0].tab)
        assertEquals(2, rails[0].subjectType)
    }

    @Test
    fun `a rail that names no tab still parses, it simply has none`() {
        val r = recipe("""{"version":4,"rails":[{"id":"x","title":"X","subjectType":1}]}""")
        assertEquals("", MovieBoxClient.railsOf(r)[0].tab)
    }

    @Test
    fun `tabs are read in the recipe's own order`() {
        val r = recipe(
            """{"tabs":[{"id":"home","title":"Home"},{"id":"movie","title":"Movies"},
                       {"id":"bad"},{"title":"No id"}]}"""
        )
        val tabs = MovieBoxClient.tabsOf(r)
        assertEquals(listOf("home", "movie"), tabs.map { it.id })
        assertEquals(listOf("Home", "Movies"), tabs.map { it.title })
    }

    @Test
    fun `no tabs means one plain home page`() {
        assertTrue(MovieBoxClient.tabsOf(recipe("""{"version":3}""")).isEmpty())
        assertTrue(MovieBoxClient.tabsOf(null).isEmpty())
    }

    @Test
    fun `the older home is hidden only when the recipe says so`() {
        // The whole safety of hiding it rests on this default: no recipe, or an older one,
        // must never cost a phone its home page.
        assertTrue(MovieBoxClient.legacyVisibleOf(null))
        assertTrue(MovieBoxClient.legacyVisibleOf(recipe("""{"version":3}""")))
        assertTrue(MovieBoxClient.legacyVisibleOf(recipe("""{"home":{}}""")))
        assertFalse(MovieBoxClient.legacyVisibleOf(recipe("""{"home":{"legacyVisible":false}}""")))
        // And it comes back with one field, which is the owner's condition for hiding it.
        assertTrue(MovieBoxClient.legacyVisibleOf(recipe("""{"home":{"legacyVisible":true}}""")))
    }

    @Test
    fun `poster names are off unless asked for`() {
        assertFalse(MovieBoxClient.posterTitlesOf(null))
        assertTrue(MovieBoxClient.posterTitlesOf(recipe("""{"home":{"posterTitles":true}}""")))
    }

    @Test
    fun `the edition asked for is read off the name`() {
        assertEquals("bengali", SourceRace.wantedEdition("Taandob [Bengali]"))
        assertEquals("hindi", SourceRace.wantedEdition("Toxic [Hindi]"))
        // A print-quality marker is not an edition, so a CAM copy of a plain title still
        // means the original audio.
        assertEquals("original", SourceRace.wantedEdition("Mandaadi[CAM]"))
        assertEquals("original", SourceRace.wantedEdition("Jongli"))
        // The language tag wins over a quality tag whichever way round they are written.
        assertEquals("hindi", SourceRace.wantedEdition("Spider-Man[Hindi][CAM]"))
    }

    @Test
    fun `the edition asked for outranks every other edition`() {
        val bengali = PlaySource(url = "b", label = "Bengali dub", height = 480)
        val hindi = PlaySource(url = "h", label = "Hindi dub", height = 1080)
        val original = PlaySource(url = "o", label = "Original Audio", height = 1080)
        assertEquals(0, SourceRace.editionRank(bengali, "bengali"))
        assertEquals(1, SourceRace.editionRank(hindi, "bengali"))
        // A plain title wants the original, not the dub that happens to be taller.
        assertEquals(0, SourceRace.editionRank(original, "original"))
        assertEquals(1, SourceRace.editionRank(hindi, "original"))
        // An unlabelled source is never preferred over a labelled match, but it is never
        // dropped either — ranking 1 keeps it in the list underneath.
        assertEquals(1, SourceRace.editionRank(PlaySource(url = "x"), "bengali"))
    }

    @Test
    fun `clips lean to what was watched, and nothing is dropped`() {
        ClipTaste.reset()
        val romance = Card(id = 1, title = "A", mbGenres = listOf("Romance"))
        val horror = Card(id = 2, title = "B", mbGenres = listOf("Horror"))
        val plain = Card(id = 3, title = "C")
        // Nothing known yet: every card is still there, in some order.
        assertEquals(3, ClipTaste.order(listOf(romance, horror, plain)).size)
        ClipTaste.watched(listOf("Horror"))
        ClipTaste.watched(listOf("Horror"))
        val ordered = ClipTaste.order(listOf(romance, plain, horror))
        assertEquals("B", ordered.first().title)
        assertEquals(3, ordered.size)
        ClipTaste.reset()
    }

    @Test
    fun `coming soon travels from their row to the card`() {
        val soon = MovieBoxClient.MbHit(
            subjectId = "1", detailPath = "p", title = "Later", year = "2026",
            poster = "u", type = "movie", rating = null, overview = null, hasResource = false,
        )
        val ready = soon.copy(subjectId = "2", title = "Now", hasResource = true)
        assertTrue(MovieBoxCards.card(soon).comingSoon)
        assertFalse(MovieBoxCards.card(ready).comingSoon)
    }
}
