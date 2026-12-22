package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The SABR wire layer, pinned against the protocol's own
 * shapes: UMP varint boundaries, part framing with a cut
 * tail, and a session request that names its choice as
 * preferred until the server initializes the format.
 */
class TubeSabrTest {

    @Test
    fun `ump varints round trip at every size boundary`() {
        val values = listOf(
            0L, 1L, 0x7FL, 0x80L, 0x3FFFL, 0x4000L,
            0x1FFFFFL, 0x200000L, 0x0FFFFFFFL, 0x10000000L,
            0xFFFFFFFFL,
        )
        for (value in values) {
            val encoded = TubeSabr.writeUmpVarint(value)
            val decoded = TubeSabr.readUmpVarint(encoded, 0)
            assertEquals(value, decoded?.first)
            assertEquals(encoded.size, decoded?.second)
        }
        // A cut varint waits for more bytes instead of guessing.
        assertNull(TubeSabr.readUmpVarint(byteArrayOf(0x80.toByte()), 0))
        assertNull(TubeSabr.readUmpVarint(ByteArray(0), 0))
    }

    @Test
    fun `parts split by framing and a cut tail is kept`() {
        val media = TubeSabr.writeUmpVarint(7) + byteArrayOf(1, 2, 3)
        val answer =
            TubeSabr.writeUmpVarint(TubeSabr.PART_MEDIA.toLong()) +
                TubeSabr.writeUmpVarint(media.size.toLong()) + media +
                TubeSabr.writeUmpVarint(TubeSabr.PART_END_OF_TRACK.toLong()) +
                TubeSabr.writeUmpVarint(0) +
                byteArrayOf(0x15, 0x40, 9) // next part, payload cut
        val read = TubeSabr.readParts(answer)
        assertEquals(2, read.parts.size)
        assertEquals(TubeSabr.PART_MEDIA, read.parts[0].type)
        assertEquals(answer.size - 3, read.consumed)
        val payload = TubeSabr.mediaPayload(read.parts[0])
        assertEquals(7, payload?.first)
        assertArrayEquals(byteArrayOf(1, 2, 3), payload?.second)
    }

    @Test
    fun `request prefers first and selects only once initialized`() {
        val video = TubeSabr.FormatId(248, 1700000000000000L, "")
        val audio = TubeSabr.FormatId(251, 1700000000000001L, "eHRhZ3M=")
        fun request(initialized: Set<Int>): List<TubeSabr.ProtoField> =
            TubeSabr.readProto(
                TubeSabr.buildRequest(
                    playheadMs = 0,
                    preferredVideo = video,
                    preferredAudio = audio,
                    initializedItags = initialized,
                    buffered = emptyList(),
                    ustreamerConfig = TubeSabr.decodeBase64("dXN0cmVhbWVy"),
                    identity = TubeSabr.ClientIdentity(version = "2.20261222.00.00"),
                    streamingPoToken = byteArrayOf(9, 8, 7),
                    playbackCookie = ByteArray(0),
                ),
            )

        val first = request(emptySet())
        // Nothing selected before initialization metadata.
        assertTrue(first.none { it.number == 2 })
        assertEquals(
            251,
            TubeSabr.FormatId.decode(
                first.first { it.number == 16 }.bytes!!,
            ).itag,
        )
        assertEquals(
            248,
            TubeSabr.FormatId.decode(
                first.first { it.number == 17 }.bytes!!,
            ).itag,
        )
        assertEquals(
            "ustreamer",
            first.first { it.number == 5 }.bytes!!.toString(Charsets.UTF_8),
        )
        // The streaming token rides raw in the streamer context.
        val context = TubeSabr.readProto(first.first { it.number == 19 }.bytes!!)
        assertArrayEquals(
            byteArrayOf(9, 8, 7),
            context.first { it.number == 2 }.bytes,
        )

        val later = request(setOf(248, 251))
        assertEquals(2, later.count { it.number == 2 })
    }

    @Test
    fun `server parts parse back`() {
        val header = TubeSabr.ProtoWriter().apply {
            int32(1, 3)
            int32(3, 248)
            bool(8, true)
            int64(12, 5000)
            bytes(13, TubeSabr.FormatId(248, 42L, "").encode())
        }.build()
        val parsedHeader = TubeSabr.parseMediaHeader(header)
        assertEquals(3, parsedHeader.headerId)
        assertEquals(248, parsedHeader.itag)
        assertTrue(parsedHeader.isInitSegment)
        assertEquals(5000L, parsedHeader.durationMs)
        assertEquals(42L, parsedHeader.format?.lmt)

        val policy = TubeSabr.ProtoWriter().apply {
            int64(4, 250)
            bytes(7, byteArrayOf(5, 6))
        }.build()
        val parsedPolicy = TubeSabr.parseNextRequestPolicy(policy)
        assertEquals(250L, parsedPolicy.backoffMs)
        assertArrayEquals(byteArrayOf(5, 6), parsedPolicy.playbackCookie)

        val error = TubeSabr.ProtoWriter().apply {
            string(1, "nope")
            int32(2, 400)
        }.build()
        assertEquals("nope", TubeSabr.parseError(error).message)
        assertEquals(400, TubeSabr.parseError(error).code)
    }
}
