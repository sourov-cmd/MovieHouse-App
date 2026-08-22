package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlayResponse
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.ui.player.bestOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules that came out of measuring 277 real sources across 18 titles on 2026-08-21.
 * Each one of these is a mistake the player used to make, kept here so it cannot come back.
 */
class SourceEvidenceTest {

    private fun src(
        name: String, ok: Boolean?, depth: String? = null, reason: String? = null, type: String = "dash",
    ) = PlaySource(provider = name, url = "https://host/$name", ok = ok, depth = depth, reason = reason, type = type)

    @Test
    fun onlySomethingThatIsNotAUrlIsRefusedWithoutBeingTried() {
        // Re-measured 2026-08-22. "truncated-upstream" was the wrong verdict: the tail on
        // those MovieBox links is a tab and a U+FFFD glued onto a URL whose signature is
        // complete, and once trimmed the macdn CloudFront family answered 206 with real
        // ftypisom bytes. Rejecting them by shape threw away servers that play. Now only a
        // link the gateway could not parse at all is refused unmeasured.
        val notAUrl = src("Server 1", false, reason = "not-a-url", type = "mp4").copy(skipped = "not-a-url")
        val junkTail = src("Server 2", null, reason = "network", type = "mp4")
        val good = src("Server 3", true, "segment")
        assertTrue(notAUrl.brokenUpstream)
        assertFalse(junkTail.brokenUpstream)
        assertTrue(junkTail.usable)
        assertFalse(good.brokenUpstream)
        assertEquals("Server 3", bestOf(listOf(notAUrl, good))?.provider)
        assertNull(bestOf(listOf(notAUrl)))
    }

    @Test
    fun aServerTheEdgeCouldNotJudgeIsACandidateAndNotACorpse() {
        // The measurement that forced this: all 240 sources from an eight-title survey were
        // replayed from an ordinary network with the same URL and the same headers. 79 that
        // Cloudflare's datacentre had recorded as dead served real video, among them 31 of
        // the 35 aoneroom DASH links the edge saw as HTTP 429 and 21 of the HLS links it
        // could not open at all. Burying those is why Dune Part Two reported zero working
        // servers while twelve of its servers played end to end.
        val blind = src("Server 1", null, reason = "rate-limited").copy(edgeBlind = true)
        val dead = src("Server 2", false, reason = "not-media-bytes")
        assertTrue(blind.usable)
        assertFalse(blind.brokenUpstream)
        // It is choosable, and it is chosen ahead of something measured dead.
        assertEquals("Server 1", bestOf(listOf(dead, blind))?.provider)
        assertEquals("Server 1", bestOf(listOf(blind))?.provider)
    }

    @Test
    fun realVideoBytesBeatAManifestThatMerelyAnswered() {
        val answered = src("Server 1", true, "manifest")
        val proven = src("Server 2", true, "segment")
        assertTrue(proven.proven)
        assertFalse(answered.proven)
        assertEquals("Server 2", bestOf(listOf(answered, proven))?.provider)
    }

    @Test
    fun somethingUncheckedStillBeatsSomethingMeasuredDead() {
        assertEquals("Server 2", bestOf(listOf(src("Server 1", false, "manifest"), src("Server 2", null)))?.provider)
        assertNull(bestOf(listOf(src("Server 1", false), src("Server 2", false))))
        assertNull(bestOf(emptyList()))
    }

    @Test
    fun aTwoHundredIsNotProofOfVideo() {
        // These hosts answer an anti-bot one pixel PNG, or an HTML challenge page, with
        // status 200. That is exactly how a "checked" server could still refuse to play.
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertFalse(SourceRace.isMedia(png))
        assertFalse(SourceRace.isManifest(png))
        val challenge = "<!DOCTYPE html><html><head><title>Just a moment...</title>".toByteArray()
        assertFalse(SourceRace.isManifest(challenge))
    }

    @Test
    fun realContainersAreRecognised() {
        assertTrue(SourceRace.isMedia(byteArrayOf(0x47, 0, 0, 0, 0, 0, 0, 0)))                    // MPEG-TS
        assertTrue(SourceRace.isMedia(byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))
        assertTrue(SourceRace.isMedia(byteArrayOf(0, 0, 0, 0x18, 's'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))
        assertTrue(SourceRace.isManifest("#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray()))
        assertTrue(SourceRace.isManifest("<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash\">".toByteArray()))
    }

    @Test
    fun aResolvedListGoesStaleBeforeItsSignedUrlsDo() {
        val fresh = PlayResponse(resolvedAt = System.currentTimeMillis(), ttlMs = 240_000)
        val old = PlayResponse(resolvedAt = System.currentTimeMillis() - 300_000, ttlMs = 240_000)
        assertFalse(fresh.stale())
        assertTrue(old.stale())
        // A list with no timestamp is never called stale, so an older gateway cannot make
        // the app re-resolve on a loop.
        assertFalse(PlayResponse().stale())
    }
}
