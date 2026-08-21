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
    fun aLinkUpstreamHandedUsBrokenIsNeverOffered() {
        // 13 of 16 MovieBoxV2 MP4 links arrive truncated and answer 428 on every route.
        // Trying one costs the viewer a wait and can never succeed.
        val broken = src("Server 1", false, reason = "truncated-upstream", type = "mp4")
        val good = src("Server 2", true, "segment")
        assertTrue(broken.brokenUpstream)
        assertFalse(good.brokenUpstream)
        assertEquals("Server 2", bestOf(listOf(broken, good))?.provider)
        assertNull(bestOf(listOf(broken)))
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
