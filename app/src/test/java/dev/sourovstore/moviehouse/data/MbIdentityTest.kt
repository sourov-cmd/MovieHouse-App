package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The owner's rule, in tests: one title's video must never be served under another
 * title's name.
 *
 * Every case here is either a shape measured live against the origin library on
 * 2026-09-14 or a collision that the old matcher really would have let through.
 */
class MbIdentityTest {

    private fun film(title: String, year: String? = null, dur: Int = 0, st: Int = 1) =
        MbIdentity.Candidate("100", title, st, year, dur)

    private fun series(title: String, seasons: Set<Int> = emptySet()) =
        MbIdentity.Candidate("200", title, 2, null, 0, seasons)

    private fun accepted(v: MbIdentity.Verdict) = v is MbIdentity.Verdict.Accept

    // ---------------------------------------------------------------- gate 1: the subject

    @Test
    fun `an exact title of the right kind is accepted`() {
        val want = MbIdentity.Want("The Conjuring", "movie", "2013")
        assertTrue(accepted(MbIdentity.accepts(want, film("The Conjuring", "2013"))))
    }

    @Test
    fun `a language edition is the same work`() {
        val want = MbIdentity.Want("The Conjuring", "movie", "2013")
        assertTrue(accepted(MbIdentity.accepts(want, film("The Conjuring [Hindi]", "2013"))))
    }

    /**
     * The collisions the old `cn.contains(wn) && cn.length - wn.length <= 2` rule allowed.
     * Each of these is a different film or show being offered under the opened one.
     */
    @Test
    fun `a title that merely contains the query is refused`() {
        val up = MbIdentity.Want("Up", "movie", "2009")
        assertFalse(accepted(MbIdentity.accepts(up, film("Ups", "2013"))))
        val her = MbIdentity.Want("Her", "movie", "2013")
        assertFalse(accepted(MbIdentity.accepts(her, film("Hero", "2002"))))
        val it = MbIdentity.Want("It", "movie", "2017")
        assertFalse(accepted(MbIdentity.accepts(it, film("It 2", "2019"))))
        val rrr = MbIdentity.Want("RRR", "movie", "2022")
        assertFalse(accepted(MbIdentity.accepts(rrr, film("RRR 2", "2027"))))
    }

    @Test
    fun `a film may not answer for a series and the other way round`() {
        val show = MbIdentity.Want("Game of Thrones", "tv")
        assertFalse(accepted(MbIdentity.accepts(show, film("Game of Thrones", "2019"))))
        val movie = MbIdentity.Want("Game of Thrones", "movie", "2019")
        assertFalse(accepted(MbIdentity.accepts(movie, series("Game of Thrones"))))
    }

    @Test
    fun `two films of one name are separated by their year`() {
        val want = MbIdentity.Want("The Mummy", "movie", "1999")
        assertTrue(accepted(MbIdentity.accepts(want, film("The Mummy", "1999"))))
        assertFalse(accepted(MbIdentity.accepts(want, film("The Mummy", "2017"))))
    }

    /**
     * Casablanca, measured: the origin dates it 1943-01-23, TMDB says 1942. Same picture,
     * and the running time proves it, so a year a little out must not lose the title.
     */
    @Test
    fun `a year one out is still the same film`() {
        val want = MbIdentity.Want("Casablanca", "movie", "1942")
        assertTrue(accepted(MbIdentity.accepts(want, film("Casablanca", "1943"))))
    }

    @Test
    fun `a far year is forgiven only when the running time agrees`() {
        val want = MbIdentity.Want("Casablanca", "movie", "1942", runtimeMin = 102)
        // Same length, so the re-release date does not lose the film.
        assertTrue(accepted(MbIdentity.accepts(want, film("Casablanca", "1955", dur = 102 * 60))))
        // A different length at a different year is a different film.
        assertFalse(accepted(MbIdentity.accepts(want, film("Casablanca", "2016", dur = 28 * 60))))
    }

    @Test
    fun `a grossly different running time is refused even at the right year`() {
        val want = MbIdentity.Want("Animal", "movie", "2023", runtimeMin = 201)
        assertFalse(accepted(MbIdentity.accepts(want, film("Animal", "2023", dur = 12 * 60))))
        assertTrue(accepted(MbIdentity.accepts(want, film("Animal", "2023", dur = 12078))))
    }

    @Test
    fun `the original-language title is accepted too`() {
        val want = MbIdentity.Want("Parasite", "movie", "2019", originalTitle = "기생충")
        assertTrue(accepted(MbIdentity.accepts(want, film("기생충", "2019"))))
    }

    /**
     * Their season tag marks a pack, not an exclusive season: "Game of Thrones [Hindi] S8"
     * carries seasons one through eight, verified live. Refusing it season 1 was the bug
     * that left early seasons with no origin at all.
     */
    @Test
    fun `a season pack answers for the seasons below it`() {
        val want = MbIdentity.Want("Game of Thrones", "tv")
        assertTrue(accepted(MbIdentity.accepts(want, series("Game of Thrones [Hindi] S8", setOf(8)), season = 1)))
        assertTrue(accepted(MbIdentity.accepts(want, series("Game of Thrones [Hindi] S8", setOf(8)), season = 8)))
        // Season nine does not exist in a pack that stops at eight.
        assertFalse(accepted(MbIdentity.accepts(want, series("Game of Thrones [Hindi] S8", setOf(8)), season = 9)))
    }

    // ---------------------------------------------------------------- gate 2: the file

    /**
     * Both folder shapes the origin really uses, copied from live answers on 2026-09-14.
     */
    @Test
    fun `a signed folder names its own subject and episode`() {
        val a = MbIdentity.folderIdentity(
            "https://sacdn.hakunaymatata.com/dash/9189042924825233480_1_4_1080_h265_267/"
        )
        assertEquals(MbIdentity.FileId("9189042924825233480", 1, 4), a)
        val b = MbIdentity.folderIdentity(
            "https://sacdn.hakunaymatata.com/dash/6130398871043850488-0-0-360-968/"
        )
        assertEquals(MbIdentity.FileId("6130398871043850488", 0, 0), b)
    }

    @Test
    fun `another episode's file is never accepted for this episode`() {
        val folder = "https://sacdn.hakunaymatata.com/dash/5683555128238899472_1_1_720_h265_799/"
        assertTrue(MbIdentity.streamBelongs(folder, "5683555128238899472", 1, 1))
        // Episode two must not be served episode one's video.
        assertFalse(MbIdentity.streamBelongs(folder, "5683555128238899472", 1, 2))
        // Nor may another season.
        assertFalse(MbIdentity.streamBelongs(folder, "5683555128238899472", 2, 1))
    }

    @Test
    fun `another title's file is never accepted`() {
        val folder = "https://sacdn.hakunaymatata.com/dash/9043363131703133096_0_0_1080_h265_435/"
        assertTrue(MbIdentity.streamBelongs(folder, "9043363131703133096", 0, 0))
        assertFalse(MbIdentity.streamBelongs(folder, "6130398871043850488", 0, 0))
    }

    /**
     * A folder whose name carries no identity is allowed through: the library has more
     * than one naming scheme and refusing everything unrecognised would drop working
     * video, which the owner's "nothing may be lost" rule forbids.
     */
    @Test
    fun `an unrecognised folder name is not treated as evidence of anything`() {
        assertTrue(MbIdentity.streamBelongs("https://cdn.example.com/dash/abcdef/", "123", 1, 1))
        assertTrue(MbIdentity.streamBelongs(null, "123", 1, 1))
    }

    // ---------------------------------------------------------------- gate 3: length

    @Test
    fun `length confirms denies or says nothing`() {
        assertEquals(MbIdentity.Length.SAME, MbIdentity.durationVerdict(112, 6720))
        assertEquals(MbIdentity.Length.SAME, MbIdentity.durationVerdict(112, 6717))
        assertEquals(MbIdentity.Length.UNKNOWN, MbIdentity.durationVerdict(null, 6720))
        assertEquals(MbIdentity.Length.UNKNOWN, MbIdentity.durationVerdict(112, 0))
        // A 21-second trailer offered for a feature.
        assertEquals(MbIdentity.Length.DIFFERENT, MbIdentity.durationVerdict(112, 21))
        // A feature offered for a 45-minute episode.
        assertEquals(MbIdentity.Length.DIFFERENT, MbIdentity.durationVerdict(45, 8348))
    }

    @Test
    fun `an episode a few minutes long or short is still that episode`() {
        // Measured Game of Thrones episodes: 3697 s, 3317 s, 3250 s, 4716 s against a
        // nominal 60 minutes. None of these may be thrown away.
        for (d in listOf(3697, 3317, 3250, 4716)) {
            assertTrue("$d s must pass", MbIdentity.durationOk(60, d))
        }
    }

    // ---------------------------------------------------------------- titles

    @Test
    fun `edition markers are taken off but real numbers are kept`() {
        assertEquals("The Conjuring", MbIdentity.plainTitle("The Conjuring [Hindi]"))
        assertEquals("Game of Thrones", MbIdentity.plainTitle("Game of Thrones [Hindi] S8"))
        assertEquals("Wednesday", MbIdentity.plainTitle("Wednesday S2"))
        assertEquals("The Last of Us", MbIdentity.plainTitle("The Last of Us S1 - S2"))
        assertEquals("Money Heist", MbIdentity.plainTitle("Money Heist Season 3"))
        // Part of the name, not a season marker.
        assertEquals("The Conjuring 2", MbIdentity.plainTitle("The Conjuring 2 [Hindi]"))
        assertEquals("Formula 1 Drive to Survive", MbIdentity.plainTitle("Formula 1 Drive to Survive"))
    }
}
