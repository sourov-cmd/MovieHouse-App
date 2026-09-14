package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library's section numbers, and the two things that go wrong when they are guessed
 * instead of measured. Everything asserted here was read off the live API on 2026-09-14.
 */
class MbSectionsTest {

    // ---------------------------------------------------------------- section 4

    @Test
    fun `section 4 is audiobooks, not film`() {
        assertEquals(MbIdentity.Kind.AUDIO, MbIdentity.kindOf(4))
    }

    /**
     * The reason the label mattered. Section 4 carries "Unbroken" (10h 45m),
     * "Enemy at the Gates" (8h 36m) and "Three Sisters" (13h 6m) — all real film names,
     * all audiobooks. While 4 counted as a film, one of these was eligible to answer for
     * the film of the same name.
     */
    @Test
    fun `an audiobook may not answer for the film of the same name`() {
        val want = MbIdentity.Want(title = "Unbroken", type = "movie", year = "2014", runtimeMin = 137)
        val audiobook = MbIdentity.Candidate(
            subjectId = "1", title = "Unbroken", subjectType = 4,
            year = "2014", durationSec = 38700,          // 10h 45m
        )
        val verdict = MbIdentity.accepts(want, audiobook)
        assertTrue("an audiobook was accepted as a film", verdict is MbIdentity.Verdict.Reject)
    }

    @Test
    fun `the real film is still accepted`() {
        val want = MbIdentity.Want(title = "Unbroken", type = "movie", year = "2014", runtimeMin = 137)
        val film = MbIdentity.Candidate(
            subjectId = "2", title = "Unbroken", subjectType = 1,
            year = "2014", durationSec = 8220,           // 2h 17m, as they list it
        )
        assertEquals(MbIdentity.Verdict.Accept, MbIdentity.accepts(want, film))
    }

    @Test
    fun `clip sections are clips`() {
        for (st in listOf(8, 9, 10)) assertEquals(MbIdentity.Kind.CLIP, MbIdentity.kindOf(st))
        assertEquals(MbIdentity.Kind.SHORT_DRAMA, MbIdentity.kindOf(7))
        assertEquals(MbIdentity.Kind.KIDS, MbIdentity.kindOf(5))
        assertEquals(MbIdentity.Kind.MUSIC, MbIdentity.kindOf(6))
    }

    @Test
    fun `only films and series are feature kinds`() {
        assertTrue(MbIdentity.kindOf(1).isFeature)
        assertTrue(MbIdentity.kindOf(2).isFeature)
        for (st in listOf(4, 5, 6, 7, 8, 9, 10)) assertFalse(MbIdentity.kindOf(st).isFeature)
    }

    // ---------------------------------------------------------------- empty shelves

    @Test
    fun `a dash folder is playable`() {
        assertTrue(
            MbIdentity.folderPlayable(
                "https://sacdn.hakunaymatata.com/dash/2036860087691609120_1_1_1080_h265_169/"
            )
        )
    }

    /**
     * The Conjuring (2013): signed, valid, and empty. Sixteen file names were tried
     * inside it and all sixteen answered 404 while the folder itself answered 200.
     */
    @Test
    fun `an hls folder is an empty shelf and is refused`() {
        assertFalse(
            MbIdentity.folderPlayable(
                "https://sacdn.hakunaymatata.com/hls/6130398871043850488-0-0-360-968/"
            )
        )
    }

    @Test
    fun `no folder at all is refused`() {
        assertFalse(MbIdentity.folderPlayable(null))
        assertFalse(MbIdentity.folderPlayable(""))
    }

    /**
     * Refusing the empty shelf must not weaken the identity check that stops one title's
     * video appearing under another: a /dash/ folder naming a different subject is still
     * refused, playable or not.
     */
    @Test
    fun `playability does not override identity`() {
        val other = "https://sacdn.hakunaymatata.com/dash/9999999999999999999_1_1_1080_h265_169/"
        assertTrue(MbIdentity.folderPlayable(other))
        assertFalse(MbIdentity.streamBelongs(other, "2036860087691609120", 1, 1))
    }
}
