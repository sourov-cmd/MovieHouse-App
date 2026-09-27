package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE OWNER'S 2026-09-22 VERDICT, AS PINS
 * =============================================================================
 * Three faults he filmed on his own handset, and the two rules that fix them. A pin is a
 * source rule rather than a behaviour here on purpose: both faults are about ONE thing
 * happening where TWO were allowed (two surfaces on one player, a surface wiped on the way
 * back), and neither can be observed from a JVM unit test — but both are visible in the
 * code, which is what he asked to be checked.
 */
class OwnerRound22Test {

    private fun ui(rel: String) = File("src/main/java/dev/sourovstore/moviehouse/ui/$rel")
        .readText()

    /**
     * His words: *"বড়ো পর্দায় ভিডিও চালু করে Back করার কারণে যে ছোটো পর্দায় ভিডিও চালু হয়ে যায়
     * তখন পর্দাটা কেনো যেনো কালো হয়ে যায় কিন্তু সাউন্ড ঠিকই আসে."* Measured on his recording:
     * the picture band goes black and stays black while the audio runs.
     *
     * `takeBack()` is called from the full screen player's `onDispose`, and Back brings the
     * watch page forward in the same frame — so its attach and this call interleave, and
     * clearing the surface here left one ExoPlayer drawing nowhere. Nothing is cleared.
     */
    @Test
    fun `coming back from the full screen never wipes the picture`() {
        val host = ui("player/PlaybackHost.kt")
        val body = host.substringAfter("fun takeBack()").substringBefore("\n    }")
        assertFalse(
            "takeBack() clears the video surface, which blacks the small screen while sound " +
                "continues:\n$body",
            body.contains("clearVideoSurface"),
        )
        assertTrue(
            "takeBack() no longer re-confirms the page's own surface",
            body.contains("setVideoSurfaceView"),
        )
    }

    /**
     * One ExoPlayer, one surface. The page used to draw its own small player whenever the
     * floating window held a DIFFERENT title, so after Back from the full screen — where the
     * window holds exactly this page's film — both drew at once and only the last one
     * attached had a picture: a black rectangle with sound, which is the fault above.
     */
    @Test
    fun `the page draws its own player only when the host is holding this page's film here`() {
        val detail = ui("detail/DetailScreen.kt")
        // The question the branch asks was widened on 2026-09-27: a host that is holding
        // NOTHING must also fall to artwork, or the page draws a player over an empty host
        // and its spinner can never finish (owner: "খালি লোডিং নেয়").
        assertTrue(
            "the picture branch no longer asks whether the host is on this page's film",
            detail.contains("PlaybackHost.target?.id == d.id && !PlaybackHost.mini"),
        )
        assertFalse(
            "the picture branch still lets the page draw its own surface while the floating " +
                "window holds the same film — two surfaces on one player",
            detail.contains("PlaybackHost.mini && PlaybackHost.live && PlaybackHost.target?.id != d.id"),
        )
        assertFalse(
            "the branch is back to asking only whether the window is up, which draws a " +
                "player over a host with no film in it",
            detail.contains("if (PlaybackHost.mini && PlaybackHost.live) {"),
        )
    }

    /**
     * His words: *"ছোটো পর্দা থেকে Audio পাল্টালেও সেই অনুযায়ী Audio পরিবর্তন হয় না কিন্তু বড়
     * পর্দায় আবার ঠিকই হয়."* The chip is choosing an EDITION, and an edition is a different
     * file; the pick was made from the title's bracket alone, so the chosen edition never
     * reached the player.
     */
    @Test
    fun `the chosen edition reaches the player, so the small screen hears it`() {
        val host = ui("player/PlaybackHost.kt")
        assertTrue(
            "the play target carries no edition",
            host.contains("val editionName: String? = null"),
        )
        assertTrue(
            "the edition is not part of what makes two playbacks the same stream",
            host.contains("o.editionName == editionName"),
        )
        assertTrue(
            "the resolver ignores the edition the page asked for",
            host.contains("wantedEditionName(want.editionName"),
        )
        assertTrue(
            "the watch page never hands its chosen edition to the player",
            ui("detail/DetailScreen.kt").contains("editionName = editions.getOrNull(editionAt)?.name"),
        )
    }

    /**
     * His words: *"Moviebox এ এবংকি আমাদের ছোটো পর্দায়েও Audio থাকলেও বড়ো পর্দায় এটার Audio অপশন
     * নাই."* Measured live: the gateway's own server labels carry the ten languages
     * (\"Delta - Hindi\", \"Epsilon - Kannada dub\"), each measured 200/206, none of them
     * flagged `origin` — so the origin-only rule offered nothing and the button vanished.
     */
    @Test
    fun `the catalogue's own per-language servers are not filtered out by the origin flag`() {
        /*
         * Behaviour, not source text, since 2026-09-27: the menu was rebuilt around
         * languages rather than servers (owner's *“Audio নির্দিষ্ট একটা সার্ভার ধরিয়ে দেওয়া
         * হচ্ছে কেনো”*), so the old pin — a literal `continue` line — no longer exists while
         * the two rules it stood for both do. They are checked here as what they are.
         */
        val playing = PlaySource(
            id = "a", provider = "Server 1", label = "Alpha - English", type = "dash",
            url = "https://a/1.mpd", ok = true, origin = false,
        )
        val hindi = PlaySource(
            id = "b", provider = "Server 6", label = "Delta - Hindi", type = "dash",
            url = "https://b/2.mpd", ok = true, origin = false,
        )
        val refused = PlaySource(
            id = "c", provider = "Server 9", label = "Epsilon - Kannada dub", type = "dash",
            url = "https://c/3.mpd", ok = false, origin = false,
        )
        val rows = buildAudioMenu(
            audios = emptyList(),
            sources = listOf(playing, hindi, refused),
            shapes = emptyMap(),
            currentUrl = playing.url,
            playingLanguage = "Alpha - English",
        )
        assertTrue(
            "the audio menu still requires an origin flag for a server to be listed",
            rows.any { it.label == "Hindi" },
        )
        assertFalse(
            "a server the catalogue measured and refused could still be offered",
            rows.any { it.label == "Kannada" },
        )
    }
}
