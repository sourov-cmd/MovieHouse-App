package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.instantStart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * THE PICTURE STARTS BEFORE THE MEASURING, NOT AFTER IT
 * =============================================================================
 * THE OWNER, 2026-09-24: *“Moviebox এর চেয়ে বেশি লোডিং নিয়ে ভিডিও চালু হওয়া”*.
 *
 * Measured 2026-09-25: the reference app is at first bytes in 0.5–0.9 s because it has one file
 * and asks for it. This app waited for `SourceRace.order` first — a 3,500 ms budget spent
 * contacting up to 24 candidates from the handset — before it started anything, because the
 * gateway's `ok` flags are measured from a datacentre where those hosts answer 429 and from a
 * phone they play.
 *
 * The catalogue's own copy is the file the reference app itself plays, so it needs no proving.
 * The film starts on it and the race runs behind the picture, ordering the copies kept for
 * failover. Everything else still waits to be measured, and no other language is substituted.
 */
class InstantStartTest {

    private fun src(
        url: String,
        label: String = "",
        origin: Boolean = false,
        ok: Boolean? = null,
    ) = PlaySource(id = url, provider = "p", label = label, type = "dash", url = url, ok = ok, origin = origin)

    @Test
    fun `the catalogue's own copy is started without waiting`() {
        val theirs = src("https://third/party.m3u8", ok = true)
        val ours = src("https://origin/film.mpd", origin = true)
        assertEquals(ours.url, instantStart(listOf(theirs, ours), null)?.url)
    }

    @Test
    fun `a third-party copy is never started unmeasured`() {
        val a = src("https://third/a.m3u8", ok = true)
        val b = src("https://third/b.m3u8")
        assertNull(instantStart(listOf(a, b), null))
        assertNull(instantStart(emptyList(), "Hindi"))
    }

    @Test
    fun `the asked language's own copy is the one started`() {
        val hindi = src("https://origin/hindi.mpd", "Hindi dub", origin = true)
        val telugu = src("https://origin/telugu.mpd", "Telugu dub", origin = true)
        assertEquals(hindi.url, instantStart(listOf(telugu, hindi), "Hindi")?.url)
        assertEquals(telugu.url, instantStart(listOf(telugu, hindi), "Telugu")?.url)
    }

    @Test
    fun `no other language is ever substituted here`() {
        // The owner, 2026-09-25: Original must mean Original. When the asked edition has no copy
        // of its own, this returns nothing and the race decides — it does not quietly hand the
        // viewer a different language to save three seconds.
        val telugu = src("https://origin/telugu.mpd", "Telugu dub", origin = true)
        assertNull(instantStart(listOf(telugu), "Hindi"))
    }

    @Test
    fun `a copy the catalogue itself marked dead is not started`() {
        val dead = src("https://origin/dead.mpd", origin = true, ok = false)
        assertNull(instantStart(listOf(dead), null))
        val alive = src("https://origin/live.mpd", origin = true, ok = true)
        assertEquals(alive.url, instantStart(listOf(dead, alive), null)?.url)
    }

    @Test
    fun `Original asks for no particular edition`() {
        val original = src("https://origin/original.mpd", "Original Audio", origin = true)
        val hindi = src("https://origin/hindi.mpd", "Hindi dub", origin = true)
        assertEquals(original.url, instantStart(listOf(original, hindi), "Original")?.url)
    }
}
