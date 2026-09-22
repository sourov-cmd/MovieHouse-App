package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.adoptsRunningStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE AUDIO A VIEWER LEAVES THE FULL SCREEN ON IS THE AUDIO THE PAGE COMES BACK TO
 * =============================================================================
 * THE OWNER, 2026-09-22: *“Audio পরিবর্তন করে … বড় পর্দা থেকে ছোটো পর্দায় ফিরত আসলে দেখি ভিডিও
 * চালু হওয়ার সময় যে Audio টা ছিলো ঠিক সেটা দিয়েই চলতে থাকে … একটু লোডিং নিয়ে চালু হয় … ছোটো পর্দা
 * থেকে audio পরিবর্তন করে বড় পর্দায় ঢুকলে আবার Audio পরিবর্তন হয়ে যায় না”*.
 *
 * Returning from the full screen player re-composes the detail page from nothing, and the page
 * used to start its own film again from its reset state — re-resolving the title's opening
 * edition and reverting the audio with a reload. It now adopts the film that is already live for
 * this page instead. See [adoptsRunningStream].
 */
class AudioKeptOnReturnTest {

    // The one page id both the page and the running film are about.
    private val page = 5001

    @Test
    fun `coming back from full screen adopts the running film, it does not re-resolve`() {
        // Fresh composition after the full screen player closed: not yet checked, a hand-over is
        // fresh for this title, and the host is live on this exact id. The page must adopt.
        assertTrue(
            adoptsRunningStream(
                alreadyChecked = false,
                handoffMatchesTitle = true,
                hostLive = true,
                hostId = page,
                pageId = page,
            )
        )
    }

    @Test
    fun `a later episode or edition tap still starts, because the page was already checked`() {
        // Same live film, but the page has already made its once-per-composition decision, so a
        // key change from the viewer's own tap is a real request and runs normally.
        assertFalse(
            adoptsRunningStream(
                alreadyChecked = true,
                handoffMatchesTitle = true,
                hostLive = true,
                hostId = page,
                pageId = page,
            )
        )
    }

    @Test
    fun `a fresh page with nothing handed over starts its own film`() {
        assertFalse(
            adoptsRunningStream(
                alreadyChecked = false,
                handoffMatchesTitle = false,
                hostLive = false,
                hostId = null,
                pageId = page,
            )
        )
    }

    @Test
    fun `a hand-over that belongs to another title is never adopted here`() {
        // The film live in the window is a different title (its id is not this page's), so this
        // page has no running film to adopt and starts nothing off the back of it.
        assertFalse(
            adoptsRunningStream(
                alreadyChecked = false,
                handoffMatchesTitle = true,
                hostLive = true,
                hostId = 9999,
                pageId = page,
            )
        )
        // And a stale hand-over flag with no live host is not a film to adopt either.
        assertFalse(
            adoptsRunningStream(
                alreadyChecked = false,
                handoffMatchesTitle = true,
                hostLive = false,
                hostId = page,
                pageId = page,
            )
        )
    }
}
