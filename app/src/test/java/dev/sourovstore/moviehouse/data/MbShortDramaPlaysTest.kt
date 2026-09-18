package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WHY THE HOT SHORT TV CATEGORY DID NOT PLAY, AND WHAT MUST NOT COME BACK
 * =============================================================================
 * The owner, 2026-09-16: *"এখানে যে hot short tv ক্যাটাগরিটা আছে সেগুলোর ভিডিও চলে না কেনো"*.
 *
 * The whole cause was one branch in this app. Their vertical serials are `subjectType` 7,
 * and every subject that was not `2` was labelled a film — so its stream was asked for with
 * no season and no episode, which for one of these titles answers with **nothing at all**.
 *
 * Measured live on 2026-09-16, six of them (Raj Tilak, Bhikhari Boss, Golden Boy Ki Love
 * Story, Love In Paris, Fake Doctor, Too much Mr husband):
 *
 *   * a flat ask (`se=0, ep=0`)            → 0 streams, 6 titles out of 6;
 *   * season 1 episode 1                    → 3 streams (480, 720, 1080), 6 out of 6;
 *   * Raj Tilak's season list               → 1 season, `maxEp` 44, each resolution 44 deep;
 *   * episode 44 plays, episode 45 does not → their own end of the serial.
 *
 * So the fix is that a short drama is an episode title here, and these tests are what keeps
 * it one. They are deliberately about the *label*, because the label is the bug.
 */
class MbShortDramaPlaysTest {

    @Test
    fun `a short drama is an episode title, so its stream is asked for by episode`() {
        assertEquals("tv", MovieBoxClient.typeOf(7))
    }

    @Test
    fun `a series is still an episode title and a film is still a film`() {
        assertEquals("tv", MovieBoxClient.typeOf(2))
        assertEquals("movie", MovieBoxClient.typeOf(1))
    }

    /**
     * The kinds their other sections carry must not be dragged along with the fix. An
     * audiobook (4) asked for by episode would be a new way to fail, and a highlight clip
     * (9) has no episodes at all.
     */
    @Test
    fun `nothing else became an episode title`() {
        // 5 left this list on 2026-09-18, measured, not guessed: their “courses” are filed
        // under 5 and season-info gives them 461 and 310 episodes. See OwnerRound128Test and
        // the note over MovieBoxClient.typeOf.
        for (t in listOf(1, 4, 6, 8, 9, 10, 0, 99)) {
            assertEquals("subjectType $t must stay a film", "movie", MovieBoxClient.typeOf(t))
        }
    }

    /**
     * The label and the kind must agree about what a 7 is: the kind decides which shelves
     * may draw it, the label decides how it is played, and a disagreement between the two
     * is what produced a category of titles that could be opened but not watched.
     */
    @Test
    fun `the kind and the label agree about a short drama`() {
        assertEquals(MbIdentity.Kind.SHORT_DRAMA, MbIdentity.kindOf(7))
        assertEquals("tv", MovieBoxClient.typeOf(7))
        assertTrue(
            "a short drama belongs to the sections, not to the film and series pages",
            MovieBoxCards.EXTRAS.contains(MbIdentity.Kind.SHORT_DRAMA),
        )
    }
}
