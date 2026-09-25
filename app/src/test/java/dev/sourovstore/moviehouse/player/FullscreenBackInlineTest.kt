package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.backShrinksToWindow
import dev.sourovstore.moviehouse.ui.player.fullscreenBackGoesInline
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BACK OUT OF THE FULL SCREEN LANDS ON THE SMALL PICTURE, NEVER ON A FLOATING WINDOW
 * =============================================================================
 * THE OWNER, 2026-09-24: *“বড় পর্দা থেকে Phone এর Back দিয়ে বের হলে মানে Back করলে PIP নয় কোনো
 * প্রকারে লোডিং না নিয়েই ছোটো পর্দায়েই ভিডিও চালু হবে … কিন্তু ভুলটা এইখানে বড় পর্দা থেকে Back করলে
 * PIP চালু হয় যা দেখতে আনপ্রফেশোনাল লাগে”*.
 *
 * Before this, `MainActivity.pop()` matched the leaving page on `Screen.Detail` **or**
 * `Screen.Play`, so leaving the full screen player raised `PlaybackHost.mini` and the film was
 * shrunk into the floating window on top of the very page that draws it in its hero.
 */
class FullscreenBackInlineTest {

    @Test
    fun `leaving the full screen hands the picture back to its own page`() {
        assertTrue(fullscreenBackGoesInline(true, 550, "movie", 550, "movie"))
        assertTrue(fullscreenBackGoesInline(true, 1399, "tv", 1399, "tv"))
    }

    @Test
    fun `a full screen with no page of its own underneath still shrinks`() {
        // Nothing below (the full screen player is the whole stack) or a different title
        // below: there is no inline surface to hand the picture to, so the old behaviour —
        // the floating window — is kept rather than losing the picture.
        assertFalse(fullscreenBackGoesInline(true, 550, "movie", null, null))
        assertFalse(fullscreenBackGoesInline(true, 550, "movie", 4242, "movie"))
        assertFalse(fullscreenBackGoesInline(true, 550, "movie", 550, "tv"))
    }

    @Test
    fun `leaving the watch page itself is not the full screen case`() {
        assertFalse(fullscreenBackGoesInline(false, 550, "movie", 550, "movie"))
        // …and that case is the one that still shrinks the film into the window.
        assertTrue(backShrinksToWindow(true, 550, "movie", 550, "movie"))
    }

    /**
     * The two rules must never both fire for one Back. `pop()` asks the inline rule first and
     * takes the window out of consideration when the answer is yes — the `inlineBack -> null`
     * branch. Both rules answer true for the same numbers (asserted above), so the branch is
     * the only thing keeping the window shut, and it is pinned here in the shell's own source.
     */
    @Test
    fun `pop asks the inline rule first and then stops`() {
        val src = java.io.File("src/main/java/dev/sourovstore/moviehouse/MainActivity.kt").readText()
        assertTrue("pop() must consult the inline rule", src.contains("fullscreenBackGoesInline("))
        val inlineAt = src.indexOf("val inlineBack = fullscreenBackGoesInline(")
        val shrinkAt = src.indexOf("backShrinksToWindow(\n")
        assertTrue("the inline rule is read before the window rule", inlineAt in 1 until shrinkAt)
        assertTrue(
            "leaving the full screen must not reach the window rule",
            src.contains("inlineBack -> null"),
        )
        assertTrue(
            "the floating window is lowered when the picture goes back inline",
            Regex("""if \(inlineBack\) \{?\s*PlaybackHost\.mini = false""").containsMatchIn(src),
        )
        // …and the platform's window, which since 1.2.26 is the in-app window too (PipHost).
        assertTrue("the floating window is dismissed too", src.contains("PipHost.stop()"))
    }
}
