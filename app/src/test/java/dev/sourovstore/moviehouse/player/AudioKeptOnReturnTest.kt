package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.adoptsRunningStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE AUDIO A VIEWER LEAVES THE FULL SCREEN ON IS THE AUDIO THE PAGE COMES BACK TO
 * =============================================================================
 * THE OWNER, 2026-09-22: *“Audio পরিবর্তন করে … বড় পর্দা থেকে ছোটো পর্দায় ফিরত আসলে দেখি ভিডিও
 * চালু হওয়ার সময় যে Audio টা ছিলো ঠিক সেটা দিয়েই চলতে থাকে … একটু লোডিং নিয়ে চালু হয়”*, and
 * again on 2026-09-27: *“ফিরে আসলে সেটাই থাকা উচিৎ না বলেন জোর করে পরিবর্তন করে দেওয়া হচ্ছে
 * কেনো এর ফলে মনে হয় লোডিংও নিচ্ছে”*.
 *
 * Returning from the full screen player re-composes the detail page from nothing, and the page
 * used to start its own film again from its reset state — re-resolving the title's opening
 * edition and reverting the audio with a reload. It now adopts the film that is already live for
 * this page instead. See [adoptsRunningStream].
 */
class AudioKeptOnReturnTest {

    private val page = 5001

    private fun adopts(
        hostLive: Boolean = true,
        hostType: String? = "tv",
        hostId: Int? = page,
        hostSeason: Int? = 1,
        hostEpisode: Int? = 3,
        pageType: String = "tv",
        pageId: Int = page,
        pageSeason: Int? = 1,
        pageEpisode: Int? = 3,
    ) = adoptsRunningStream(
        hostLive, hostType, hostId, hostSeason, hostEpisode,
        pageType, pageId, pageSeason, pageEpisode,
    )

    @Test
    fun `coming back from full screen adopts the running film, it does not re-resolve`() {
        assertTrue(adopts())
    }

    @Test
    fun `it still adopts long after the hand-over note would have expired`() {
        // The old test also required a note with a sixty second life. Watching the full screen
        // for longer than a minute used to revert the audio; nothing here is time dependent now.
        assertTrue(adopts())
    }

    @Test
    fun `a recomposition carrying a late detail refetch never restarts the film`() {
        // The page effect is keyed on values that arrive late (episodeRuntime, subjectKey). Its
        // second firing used to fall through and restart the film with the page's original
        // edition. The answer must not depend on how many times the effect has run.
        repeat(3) { assertTrue(adopts()) }
    }

    @Test
    fun `an episode the viewer taps still starts`() {
        // Same series, different episode number: this is a real request, not the page coming
        // forward, so it must NOT be adopted.
        assertFalse(adopts(hostEpisode = 3, pageEpisode = 4))
        assertFalse(adopts(hostSeason = 1, pageSeason = 2))
    }

    @Test
    fun `a fresh page with nothing running starts its own film`() {
        assertFalse(adopts(hostLive = false, hostType = null, hostId = null, hostSeason = null, hostEpisode = null))
    }

    @Test
    fun `a film live for another title is never adopted here`() {
        assertFalse(adopts(hostId = 9999))
        assertFalse(adopts(hostType = "movie", pageType = "tv"))
        // A host that is not live is not a film to adopt either, whatever it points at.
        assertFalse(adopts(hostLive = false))
    }

    @Test
    fun `a movie with no season or episode adopts on the title alone`() {
        assertTrue(
            adopts(
                hostType = "movie", hostSeason = null, hostEpisode = null,
                pageType = "movie", pageSeason = null, pageEpisode = null,
            )
        )
    }
}
