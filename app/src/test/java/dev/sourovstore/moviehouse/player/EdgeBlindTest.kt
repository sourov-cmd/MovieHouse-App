package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.ui.player.bestOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the survey of 2026-08-22 changed, kept here so it cannot quietly come back.
 *
 * Every source the gateway produced for eight titles, 240 of them, was replayed from an
 * ordinary network with the same URL and the same headers it had handed the app:
 *
 *   the gateway said playable, and it was          28
 *   the gateway said NOT playable, and it played   79   <- the whole problem
 *   the gateway said NOT playable, and it did not 131
 *
 * Of the 79, twenty six were aoneroom DASH the edge saw as HTTP 429, thirty nine were HLS
 * the edge could not open at all, nine more were DASH, and five were MP4 rejected for the
 * shape of their URL rather than for anything measured. Following the ones that did play
 * all the way to a real media segment also settled which family is best:
 *
 *   HEVC DASH   72 sources    668 ms to real video    1080p median
 *   HLS         39 sources   1770 ms                   800p median
 *   MP4          5 sources    308 ms                  one fixed rendition
 */
class EdgeBlindTest {

    private fun src(
        name: String,
        ok: Boolean?,
        blind: Boolean = false,
        depth: String? = null,
        reason: String? = null,
        type: String = "dash",
    ) = PlaySource(
        provider = name, url = "https://host-$name/x", ok = ok, depth = depth,
        reason = reason, type = type, edgeBlind = blind,
    )

    @Test
    fun aTitleWhoseServersTheEdgeCouldNotJudgeStillPlays() {
        // Dune Part Two, live, before the fix: 22 servers, "0 working", nothing to play.
        // Twelve of those 22 served real video from an ordinary network.
        val sheet = listOf(
            src("Server 1", null, blind = true, reason = "rate-limited"),
            src("Server 2", null, blind = true, reason = "network", type = "hls"),
            src("Server 3", null, blind = true, reason = "forbidden", type = "hls"),
        )
        val pick = bestOf(sheet)
        assertNotNull("a sheet of edge-blind servers must still yield something to play", pick)
        assertEquals("Server 1", pick?.provider)
    }

    @Test
    fun failoverWalksEveryServerAndNotOnlyTheOnesTheEdgeLiked() {
        // The player used to failover across sources.filter { it.ok != false }. With a
        // third of the list wrongly marked false, that filter was throwing away most of
        // the working servers before failover had walked a single one.
        val sheet = listOf(
            src("Server 1", true, depth = "segment"),
            src("Server 2", false, reason = "not-media-bytes"),
            src("Server 3", null, blind = true, reason = "rate-limited"),
        )
        val walked = sheet.filter { it.usable }
        assertEquals(3, walked.size)
        assertTrue(walked.any { it.ok == false })
    }

    @Test
    fun theOrderIsProvenThenEdgeBlindThenUnknownThenDead() {
        val proven = src("proven", true, depth = "segment")
        val blind = src("blind", null, blind = true, reason = "rate-limited")
        val unknown = src("unknown", null, reason = "queued")
        val dead = src("dead", false, reason = "html-not-media")
        assertEquals("proven", bestOf(listOf(dead, unknown, blind, proven))?.provider)
        assertEquals("blind", bestOf(listOf(dead, blind))?.provider)
        assertEquals("unknown", bestOf(listOf(dead, unknown))?.provider)
        assertNull(bestOf(listOf(dead)))
    }

    @Test
    fun theProbeReadsWhatTheBytesReallyAreSoAMislabelledServerIsNotLost() {
        // A source labelled "hls" whose URL actually returns an MPD used to be prepared as
        // HLS, fail with UnrecognizedInputFormat and be blamed on the server.
        assertEquals("dash", SourceRace.containerOf("<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash\">".toByteArray()))
        assertEquals("hls", SourceRace.containerOf("#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray()))
        assertEquals("media", SourceRace.containerOf(byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))
        assertEquals("media", SourceRace.containerOf(ByteArray(16) { if (it == 0) 0x47 else 0 }))
    }

    @Test
    fun anAntiBotAnswerIsNeverMistakenForVideo() {
        // These hosts answer a challenge page, or a one pixel PNG, with status 200.
        assertNull(SourceRace.containerOf("<!DOCTYPE html><title>Just a moment...</title>".toByteArray()))
        assertNull(SourceRace.containerOf(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertNull(SourceRace.containerOf("{\"error\":\"Unauthorized origin\"}".toByteArray()))
        assertFalse(SourceRace.isMedia("Precondition Required.\n".toByteArray()))
    }

    @Test
    fun theRaceNeverShortensTheListItOnlyReordersIt() {
        // A phone can be wrong too: it can be on a captive network, or between towers. A
        // list that shrinks is a list failover cannot walk.
        val sheet = listOf(
            src("Server 1", null, blind = true, reason = "rate-limited"),
            src("Server 2", false, reason = "html-not-media"),
            src("Server 3", true, depth = "segment"),
        )
        val ordered = kotlinx.coroutines.runBlocking { SourceRace.order(sheet, budgetMs = 1L) }
        assertEquals(sheet.size, ordered.size)
        assertEquals(sheet.map { it.url }.toSet(), ordered.map { it.url }.toSet())
    }
}
