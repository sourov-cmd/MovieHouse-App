package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * THE CLIPS FEED ASKS THE WAY THE BUILD THAT WORKED ASKED (owner, 2026-09-20).
 *
 * His instruction was exact — *"ঠিক যেভাবে ১.২.৪ এ শর্টস চলত সেভাবে ফিরিয়ে আনেন"* — so this
 * guards the two things that were changed away from it and one that was added on top:
 *
 *  - the feed walks one title at a time again, rather than asking six at once;
 *  - a clip longer than fifteen minutes is no longer dropped from the feed (that rule was
 *    added in 1.2.8 and 1.2.4 never had it — measured: four of the 47 clips their own
 *    Bangladesh shelf served on 2026-09-20 are longer than 900 s);
 *  - the named rule survives as a rule, so nothing here is a silent deletion.
 *
 * A source reading is a weak proof on its own and is not offered as the whole of it: the
 * behaviour is proved on the wire by MovieBoxTokenHealTest, and the feed's own size is
 * asserted against the live origin in the release report. This exists so the shape cannot
 * quietly drift back.
 */
class ClipsFeedRuleTest {

    private val src: String = listOf(
        "src/main/java/dev/sourovstore/moviehouse/ui/clips/ClipsScreen.kt",
        "app/src/main/java/dev/sourovstore/moviehouse/ui/clips/ClipsScreen.kt",
    ).map { File(it) }.first { it.exists() }.readText()

    @Test
    fun `the feed walks one title at a time`() {
        assertTrue(
            "the sequential walk the working build used must be present",
            src.contains("while (feed.size < 24 && rounds < 6)"),
        )
        assertTrue(
            "one clip per title, not a six-wide batch",
            src.contains("ClipItem(card, ") && src.contains("feed = feed + ClipItem(card,"),
        )
    }

    @Test
    fun `a title whose first file is a film enters with a shorter one`() {
        /*
         * THE OWNER RE-OPENED THIS, 2026-09-21: *“শর্টস অনেক লম্বা লম্বা আসে”*, after the
         * length line had been taken off the feed entirely. Measured inside MovieBox's own
         * API from this sandbox that morning, his complaint is fact: their short section
         * serves whole films — on the Bangladeshi shelf 4 of 47 files run past fifteen
         * minutes, the longest 1.92 hours.
         *
         * The earlier complaint was the OPPOSITE one (the feed went short because a title
         * whose only file is long was dropped whole), so both are answered at once and this
         * test pins the shape that answers both: the rule is applied to the FILE, never to
         * the title — a title is kept and given its first file that fits.
         */
        assertTrue("the named rule must survive", src.contains("fun clipTooLong("))
        assertTrue("and the declaration stays readable", src.contains("CLIP_MAX_SECONDS"))
        assertTrue(
            "the rule must be applied to the file the feed takes",
            src.contains("clips.firstOrNull { it.seconds <= 0 || !clipTooLong(it.seconds) }"),
        )
        val applications = Regex("clipTooLong\\s*\\(").findAll(src).count()
        assertEquals("declared once and applied once, to the file", 2, applications)
    }
}
