package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MbRegion
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.clips.clipTooLong
import dev.sourovstore.moviehouse.ui.home.HomeShelves
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.QualityOption
import dev.sourovstore.moviehouse.ui.player.bestOfEdition
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import dev.sourovstore.moviehouse.ui.player.editionOfTitle
import dev.sourovstore.moviehouse.ui.player.qualityLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * THE OWNER'S 1.2.7 VERDICT, AS TESTS (2026-09-18)
 * =============================================================================
 * Every case here is one line of his own report, with the measurement it was checked
 * against. Nothing in this file is a preference of mine.
 *
 *  - `Lenin [Hindi]` opened on a copy the library labels English, its Audio sheet said
 *    English, and the reference app offers no English on that title at all.
 *  - the quality pill said `720p` where his own server sheet said the running server was
 *    1080p — his 720 × 1560 panel, and Media3's default refusal of any track larger than
 *    the panel.
 *  - our Clips feed played `Summer Love Letter` Episode 1 at `1:56:16`.
 *  - `Hot Short TV` — a shelf of theirs, not of ours — was on our front page.
 *  - their shorts speak the viewer's language because their feed plays the DUB edition
 *    (`Where is Home [Bengali]`, EP01/EP70), not because of a country filter.
 */
class OwnerRound128Test {

    // ---------------------------------------------------------------- the edition of a row

    @Test
    fun `a bracketed language in the title is the edition, a print marker is not`() {
        assertEquals("Hindi", editionOfTitle("Lenin [Hindi]"))
        assertEquals("Bengali", editionOfTitle("Where is Home [Bengali]"))
        // A print marker is not a language, and a title may carry both.
        assertEquals("Hindi", editionOfTitle("Alpha [HD] [Hindi]"))
        assertNull(editionOfTitle("Mandaadi [CAM]"))
        assertNull(editionOfTitle("Reacher"))
        assertNull(editionOfTitle(null))
    }

    @Test
    fun `the row's own language wins over a proven copy of another language`() {
        // What happened on his phone: Server 5 was proven playable, so it won — and it is
        // the copy the library labels English. Server 1 is the Hindi edition of the same
        // film. The [Hindi] row must open Server 1.
        val english = PlaySource(
            id = "5", provider = "Server 5", type = "dash", url = "https://s5/x.mpd",
            origin = true, label = "English", ok = true, depth = "segment",
        )
        val hindi = PlaySource(
            id = "1", provider = "Server 1", type = "dash", url = "https://s1/x.mpd",
            origin = true, label = "Hindi dub",
        )
        val pick = bestOfEdition(listOf(english, hindi), editionOfTitle("Lenin [Hindi]"))
        assertEquals("Server 1", pick?.provider)
    }

    @Test
    fun `with no copy of that edition, something still plays`() {
        val english = PlaySource(
            id = "5", provider = "Server 5", type = "dash", url = "https://s5/x.mpd",
            origin = true, label = "English", ok = true, depth = "segment",
        )
        val pick = bestOfEdition(listOf(english), editionOfTitle("Lenin [Hindi]"))
        assertEquals("Server 5", pick?.provider)
    }

    // ---------------------------------------------------------------- what the sheet says

    private fun track(lang: String, label: String, selected: Boolean = true) =
        AudioOption(group = 0, track = 0, language = lang, label = label, channels = 2, selected = selected)

    @Test
    fun `a one-track copy is named by its edition, not by the file's wrong tag`() {
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English")),
            sources = emptyList(),
            shapes = emptyMap(),
            currentUrl = "https://s1/x.mpd",
            editionName = "Hindi",
        )
        assertEquals(1, rows.size)
        assertEquals("Hindi", rows[0].label)
        assertEquals("hi", rows[0].langCode)
    }

    @Test
    fun `5_1 and Dolby survive the rename, only the wrong language word goes`() {
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English · 5.1 · Dolby")),
            sources = emptyList(),
            shapes = emptyMap(),
            currentUrl = "https://s1/x.mpd",
            editionName = "Hindi",
        )
        assertEquals("Hindi · 5.1 · Dolby", rows[0].label)
    }

    @Test
    fun `two tracks are never renamed - there the tags are all there is`() {
        val rows = buildAudioMenu(
            audios = listOf(track("hi", "Hindi"), track("en", "English", selected = false)),
            sources = emptyList(),
            shapes = emptyMap(),
            currentUrl = "https://s1/x.mpd",
            editionName = "Hindi",
        )
        assertEquals(listOf("Hindi", "English"), rows.map { it.label })
    }

    @Test
    fun `an Original edition never renames anything`() {
        val rows = buildAudioMenu(
            audios = listOf(track("eng", "English")),
            sources = emptyList(),
            shapes = emptyMap(),
            currentUrl = "https://s1/x.mpd",
            editionName = "Original",
        )
        assertEquals("English", rows[0].label)
    }

    // ---------------------------------------------------------------- the quality pill

    @Test
    fun `the pill reports the picture that is really on the screen`() {
        val list = listOf(QualityOption(1080, "1080p", 0), QualityOption(720, "720p", 0))
        assertEquals("720p", qualityLabel(list, playingWidth = 1280, playingHeight = 720))
        // The point of the fix is that 1080p can now BE what is playing on a 720p panel:
        // the label was always honest, the track selector's own viewport limit was not.
        assertEquals("1080p", qualityLabel(list, playingWidth = 1920, playingHeight = 1080))
    }

    /**
     * A CEILING IS NO LONGER REPORTED AS THOUGH IT WERE THE PICTURE (owner, 2026-09-25)
     * -------------------------------------------------------------------------
     * *“চলতেছে এক কোয়ালিটিতে আর দেখাচ্ছে আরেক কোয়ালিটিতে”*. This test used to assert the
     * opposite — a 1080 ceiling printed “1080p” over a 720p picture — which is exactly the
     * mismatch he filmed. The pill is the picture, always; see QualityRungTest.
     */
    @Test
    fun `a chosen ceiling is never printed over the picture`() {
        val list = listOf(QualityOption(1080, "1080p", 0))
        assertEquals("720p", qualityLabel(list, playingWidth = 1280, playingHeight = 720))
    }

    @Test
    fun `nothing measured yet says neither a number nor a promise`() {
        assertEquals("Quality", qualityLabel(emptyList(), playingWidth = 0, playingHeight = 0))
        assertEquals("Auto", qualityLabel(listOf(QualityOption(720, "720p", 0)), 0, 0))
    }

    // ---------------------------------------------------------------- what a clip is

    @Test
    fun `a short drama episode is a clip and a feature film is not`() {
        assertFalse(clipTooLong(190))          // Where is Home [Bengali] EP01 = 3:10
        assertFalse(clipTooLong(0))            // not published: the file's clock decides
        assertFalse(clipTooLong(15 * 60))      // the line itself
        assertTrue(clipTooLong(15 * 60 + 1))
        assertTrue(clipTooLong(6976))          // Summer Love Letter EP1 = 1:56:16
    }

    // ---------------------------------------------------------------- the front page

    private fun rail(title: String, type: Int) = MovieBoxClient.Rail(
        id = "src1-0", title = title, subjectType = type, tab = "home", extra = true,
    )

    @Test
    fun `a short shelf stays on the front page and is the one that opens Clips`() {
        // HIS RULE ON 2026-09-18 was the opposite — *“hot short tv, late-night shorts না রাখলেই
        // মনে হয় ভালো হয়”* — and this test pinned it. On 2026-09-20 he reversed it: *“আমাদের
        // হোমপেজেও এই ক্যাটাগরিগুলো আনতে চাই, ট্যাপ করলে Clips খুলবে”*. The shelf is on the page
        // again, and what changed is where a tap goes: a short shelf seeds Clips, a film shelf
        // opens a grid. So the fact this test must hold is the CLASSIFICATION, not the filter.
        val shelves = listOf(
            rail("Trending Movies", 1),
            rail("Hot Short TV", 7),
            rail("Late-night Shorts", 7),
            rail("Trending TV Series", 2),
        )
        assertEquals(
            listOf("Trending Movies", "Hot Short TV", "Late-night Shorts", "Trending TV Series"),
            HomeShelves.forTab("home", shelves).map { it.title },
        )
        assertEquals(4, HomeShelves.forTab("indian", shelves).size)
        assertTrue(HomeShelves.isShortShelf(7))
        assertTrue(HomeShelves.isShortShelf(9))
        assertFalse(HomeShelves.isShortShelf(1))
        assertFalse(HomeShelves.isShortShelf(2))
    }

    // ---------------------------------------------------------------- the 22-hour “films”

    /**
     * MEASURED 2026-09-18 on their own season-info, through a proxy that their region gate
     * lets through:
     *
     *   Class 12 Maths (Complete CBSE Course)  subjectType 5, duration 1,758,896 -> {1: 461}
     *   Class 10 Maths (Complete CBSE Course)  subjectType 5, duration   983,153 -> {1: 310}
     *
     * So the owner's *“প্রায় ২২/২৩ ঘন্টার ... সেগুলো কেনো যেনো চলেই না”* was a label, not a
     * missing file: a course of 461 parts was being asked for as one film.
     */
    @Test
    fun `a course of parts is an episode title, so its parts can play`() {
        assertEquals("tv", MovieBoxClient.typeOf(5))
        // The two that were already right stay right, and a single clip stays a single clip.
        assertEquals("tv", MovieBoxClient.typeOf(2))
        assertEquals("tv", MovieBoxClient.typeOf(7))
        assertEquals("movie", MovieBoxClient.typeOf(1))
        assertEquals("movie", MovieBoxClient.typeOf(9))
        assertEquals("movie", MovieBoxClient.typeOf(4))
    }

    // ---------------------------------------------------------------- shorts in his language

    @Test
    fun `a language code becomes the name their titles are tagged with`() {
        assertEquals("Bengali", MbRegion.languageName("bn"))
        assertEquals("Hindi", MbRegion.languageName("hi"))
        assertEquals("", MbRegion.languageName("xx"))
        assertEquals("bn", MbRegion.languageCode(Locale("bn", "BD")))
    }

    private fun hit(title: String, id: String) = MovieBoxClient.MbHit(
        subjectId = id, detailPath = "/detail/$id", title = title, year = "2026",
        poster = "https://example.com/$id.jpg", type = "tv", rating = null, overview = null,
        genres = emptyList(), restrictKid = false, subjectType = 7,
        // A row carries its kind; a short drama is what the Clips feed asks for.
        kind = dev.sourovstore.moviehouse.data.MbIdentity.Kind.SHORT_DRAMA,
    )

    @Test
    fun `the Clips feed keeps the dub a viewer here can follow`() {
        val hits = listOf(
            hit("Where is Home", "1"),
            hit("Where is Home [Bengali]", "2"),
            hit("Where is Home [Hindi]", "3"),
        )
        val mine = MovieBoxCards.cards(
            hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
            preferLanguage = "Bengali",
        )
        assertEquals(1, mine.size)
        // A card's own title is always the plain one (that is what a poster reads), so what
        // is checked here is WHICH subject won the slot: the Bengali dub's id.
        assertEquals("2", mine[0].mbId)

        // Every other shelf is unchanged: the plain original still takes the slot.
        val shelf = MovieBoxCards.cards(
            hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
        )
        assertEquals(1, shelf.size)
        assertEquals("1", shelf[0].mbId)
    }
}
