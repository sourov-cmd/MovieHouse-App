package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AN EPISODE THAT DOES NOT EXIST MUST NOT BE OFFERED, AND MUST NOT READ AS A FAULT
 * =============================================================================
 * The owner, 2026-09-18: *"Tohfa এটার প্রথমটা চলে আর পরেরগুলো চলে না"*, and more generally
 * *"কিছু কিছুর ক্ষেত্রে প্রথম Episode বাদে আর পরেরগুলো চলে না"*.
 *
 * Measured against MovieBox's own `season-info` on 2026-09-18 (through a line in a region
 * their app API answers): the `Tohfa` series subject `4692192566903718736` holds **one**
 * episode in season 1, while `Squid Game` (`3089349649006742360`) holds 9, 7 and 6 in its
 * three seasons. So the second Tohfa chip was never a stream that failed — it was an
 * episode the library does not have, offered as if it did, and then reported to the viewer
 * as "Could not reach MovieHouse", which sends him looking for a fault in his connection.
 *
 * Two rules follow, and these tests hold them:
 *
 *  1. how many episodes a season has is whatever their `season-info` says, remembered per
 *     **subject** — an audio edition is a different subject and its count is its own
 *     (`Aah Se Aaha Tak` six, its `[Hindi]` edition two, measured 2026-09-16);
 *  2. what we never measured we never claim: an unknown subject or season answers null,
 *     so the player keeps its old wording instead of inventing a limit.
 */
class MbEpisodeTruthTest {

    @Test
    fun `their season map is remembered per subject, and read back per season`() {
        MbAvailability.rememberEpisodes("subj-tohfa", mapOf(1 to 1))
        MbAvailability.rememberEpisodes("subj-squid", mapOf(1 to 9, 2 to 7, 3 to 6))

        assertEquals(1, MbAvailability.maxEpOf("subj-tohfa", 1))
        assertEquals(9, MbAvailability.maxEpOf("subj-squid", 1))
        assertEquals(6, MbAvailability.maxEpOf("subj-squid", 3))
    }

    @Test
    fun `an audio edition keeps its own episode count`() {
        MbAvailability.rememberEpisodes("subj-original", mapOf(1 to 6))
        MbAvailability.rememberEpisodes("subj-hindi", mapOf(1 to 2))

        assertEquals(6, MbAvailability.maxEpOf("subj-original", 1))
        assertEquals(2, MbAvailability.maxEpOf("subj-hindi", 1))
    }

    @Test
    fun `nothing is claimed about a subject or a season we were never told about`() {
        assertNull(MbAvailability.maxEpOf("subj-never-asked", 1))
        MbAvailability.rememberEpisodes("subj-one-season", mapOf(1 to 4))
        assertNull(MbAvailability.maxEpOf("subj-one-season", 2))
        assertNull(MbAvailability.maxEpOf(null, 1))
        assertNull(MbAvailability.maxEpOf("subj-one-season", null))
    }

    @Test
    fun `remembering the episode map also records which seasons exist`() {
        MbAvailability.rememberEpisodes("subj-bigg-boss", mapOf(14 to 30, 15 to 40, 16 to 20))
        assertEquals(listOf(14, 15, 16), MbAvailability.seasonsOf("subj-bigg-boss"))
        assertEquals("14-16", MbAvailability.seasonSummary("subj-bigg-boss"))
    }
}
