package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.QualityOption
import dev.sourovstore.moviehouse.ui.player.capForSetting
import dev.sourovstore.moviehouse.ui.player.qualityLabel
import dev.sourovstore.moviehouse.ui.player.rungHeight
import dev.sourovstore.moviehouse.ui.player.rungLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A PICTURE SIZE IS CALLED WHAT THE CATALOGUE CALLS IT, NOT ITS RAW HEIGHT
 * =============================================================================
 * THE OWNER, 2026-09-25: *“কিছু কিছু টাইটেলের ভিডিও চলতেছে এক কোয়ালিটিতে আর এখানে আরেক কোয়ালিটিতে
 * চলতেছে দেখাচ্ছে মানে মিল নাই”*, and *“Moviebox যেভাবে করে সেভাবেই করতে হবে আনুমানিক নয়”*.
 *
 * Measured the same day, from the manifests themselves: Fight Club is 2.40:1, so its 1080p
 * master is encoded 1920x800 and the rungs of the source his recording was playing are
 * 800 / 534 / 266. The reference app calls that top rung 1080p; this app printed **800p** —
 * the exact mismatch he filmed. The numbers below are those measurements.
 */
class QualityRungTest {

    @Test
    fun `a scope film's rungs carry their proper names`() {
        // Fight Club, 2.40:1 — the ladder measured on 2026-09-25.
        assertEquals(1080, rungHeight(1920, 800))
        assertEquals(720, rungHeight(1280, 534))
        assertEquals(360, rungHeight(640, 266))
        assertEquals("1080p", rungLabel(1920, 800))
    }

    @Test
    fun `an ordinary 16 by 9 film is unchanged`() {
        assertEquals(2160, rungHeight(3840, 2160))
        assertEquals(1080, rungHeight(1920, 1080))
        assertEquals(720, rungHeight(1280, 720))
        assertEquals(480, rungHeight(854, 480))
        assertEquals(360, rungHeight(640, 360))
    }

    @Test
    fun `taller than 16 by 9 is named by its own height`() {
        // A 4:3 master is 1080p, not 720p, even though its long side is only 1440.
        assertEquals(1080, rungHeight(1440, 1080))
        // A portrait short filmed 1080 wide is 1080p, not 2160p.
        assertEquals(1080, rungHeight(1080, 1920))
    }

    @Test
    fun `an encode a few lines short of the mark keeps its name`() {
        assertEquals(1080, rungHeight(1916, 798))
        assertEquals(720, rungHeight(1278, 532))
        assertEquals(2160, rungHeight(3836, 1598))
    }

    @Test
    fun `a width nobody reported still gets a sane name`() {
        assertEquals(1080, rungHeight(0, 1080))
        assertEquals(480, rungHeight(0, 480))
        assertEquals(0, rungHeight(0, 0))
        assertEquals("", rungLabel(0, 0))
    }

    @Test
    fun `the pill reads the rung of the running picture, never a ceiling`() {
        val scope = listOf(
            QualityOption(800, "1080p", 4_000_000, 1920),
            QualityOption(534, "720p", 2_000_000, 1280),
            QualityOption(266, "360p", 700_000, 640),
        )
        // This is the frame from his own recording: 1920x800 playing.
        assertEquals("1080p", qualityLabel(scope, playingWidth = 1920, playingHeight = 800))
        assertEquals("720p", qualityLabel(scope, playingWidth = 1280, playingHeight = 534))
        assertEquals("Auto", qualityLabel(scope, playingWidth = 0, playingHeight = 0))
        assertTrue("the raw height must never be printed", "800p" != qualityLabel(scope, 1920, 800))
    }

    @Test
    fun `a Settings ceiling is carried out on the rungs the stream really has`() {
        val scope = listOf(
            QualityOption(800, "1080p", 4_000_000, 1920),
            QualityOption(534, "720p", 2_000_000, 1280),
            QualityOption(266, "360p", 700_000, 640),
        )
        // “Medium” means the 720p rung, which on this film is 534 real lines.
        assertEquals(534, capForSetting(scope, 720))
        // “High” means the 1080p rung: 800 real lines, not a ceiling of 1080 that would also
        // have allowed it — the point is that the ceiling is chosen by NAME.
        assertEquals(800, capForSetting(scope, 1080))
        // “Data saver” (480) on a film whose rungs are 1080p/720p/360p lands on 360p.
        assertEquals(266, capForSetting(scope, 480))
        // No ceiling at all.
        assertEquals(0, capForSetting(scope, 0))
        // Nothing inside the ceiling: the smallest rung rather than a refusal.
        assertEquals(266, capForSetting(scope, 240))
    }

    @Test
    fun `a ceiling before the rungs are known is the ceiling itself`() {
        assertEquals(720, capForSetting(emptyList(), 720))
        assertEquals(0, capForSetting(emptyList(), 0))
    }
}
