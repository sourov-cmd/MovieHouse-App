package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * One SABR session's state, pinned to the behaviour the
 * server expects: segments assembled from header, chunks and
 * end mark; repeats and unasked formats dropped; the cookie,
 * contexts and held ranges carried into the next request; a
 * seek and a reload each clearing what they must.
 */
class TubeSabrSessionTest {

    private fun session() = TubeSabrSession(
        endpoint = "https://example.test/sabr?expire=1",
        ustreamerConfig = byteArrayOf(9),
        streamingPoToken = "",
        videoFormat = TubeSabr.FormatId(248, 111L, ""),
        audioFormat = TubeSabr.FormatId(251, 222L, ""),
        videoHeight = 720,
    )

    private fun headerPart(
        headerId: Int,
        itag: Int,
        sequence: Int,
        isInit: Boolean,
        contentLength: Int,
        compression: Int = 0,
        startMs: Long = 0,
        durationMs: Long = 5000,
    ): TubeSabr.Part {
        val w = TubeSabr.ProtoWriter()
        w.int32(1, headerId)
        w.int32(3, itag)
        w.int64(4, if (itag == 248) 111L else 222L)
        if (compression != 0) w.int32(7, compression)
        if (isInit) w.bool(8, true)
        w.int32(9, sequence)
        if (startMs != 0L) w.int64(11, startMs)
        w.int64(12, durationMs)
        w.int64(14, contentLength.toLong())
        return TubeSabr.Part(TubeSabr.PART_MEDIA_HEADER, w.build())
    }

    private fun mediaPart(headerId: Int, data: ByteArray): TubeSabr.Part =
        TubeSabr.Part(
            TubeSabr.PART_MEDIA,
            TubeSabr.writeUmpVarint(headerId.toLong()) + data,
        )

    private fun endPart(headerId: Int): TubeSabr.Part = TubeSabr.Part(
        TubeSabr.PART_MEDIA_END,
        TubeSabr.writeUmpVarint(headerId.toLong()),
    )

    private fun segmentParts(
        headerId: Int,
        itag: Int,
        sequence: Int,
        data: ByteArray,
        isInit: Boolean = false,
        startMs: Long = 0,
    ): List<TubeSabr.Part> = listOf(
        headerPart(
            headerId, itag, sequence, isInit, data.size,
            startMs = startMs,
        ),
        mediaPart(headerId, data),
        endPart(headerId),
    )

    @Test
    fun `segments assemble and repeats and unasked formats drop`() {
        val s = session()
        val events = s.accept(
            segmentParts(1, 248, 0, byteArrayOf(1, 2, 3), isInit = true) +
                segmentParts(2, 248, 1, byteArrayOf(4, 5), startMs = 0) +
                segmentParts(3, 248, 1, byteArrayOf(4, 5), startMs = 0) +
                segmentParts(4, 999, 1, byteArrayOf(7), startMs = 0) +
                segmentParts(5, 251, 1, byteArrayOf(8, 9), startMs = 0),
        )
        val ready = events.filterIsInstance<TubeSabrSession.Event.SegmentReady>()
        assertEquals(3, ready.size)
        assertTrue(ready[0].segment.isInitSegment)
        assertArrayEquals(byteArrayOf(1, 2, 3), ready[0].segment.data)
        assertArrayEquals(byteArrayOf(1, 2, 3), s.initSegments[248])
        assertEquals(false, ready[1].segment.isAudio)
        assertEquals(true, ready[2].segment.isAudio)
    }

    @Test
    fun `a length mismatch and unreadable compression drop`() {
        val s = session()
        val short = listOf(
            headerPart(1, 248, 1, false, contentLength = 10),
            mediaPart(1, byteArrayOf(1, 2)),
            endPart(1),
        )
        val brotli = listOf(
            headerPart(2, 248, 2, false, contentLength = 2, compression = 2),
            mediaPart(2, byteArrayOf(1, 2)),
            endPart(2),
        )
        assertTrue(s.accept(short + brotli).isEmpty())
    }

    @Test
    fun `gzip segments open`() {
        val plain = byteArrayOf(10, 20, 30, 40)
        val zipped = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(plain) }
        }.toByteArray()
        val s = session()
        val events = s.accept(
            listOf(
                headerPart(
                    1, 251, 1, false, zipped.size, compression = 1,
                ),
                mediaPart(1, zipped),
                endPart(1),
            ),
        )
        val ready = events.filterIsInstance<TubeSabrSession.Event.SegmentReady>()
        assertEquals(1, ready.size)
        assertArrayEquals(plain, ready[0].segment.data)
    }

    @Test
    fun `cookie contexts and held ranges ride the next request`() {
        val s = session()
        val policy = TubeSabr.ProtoWriter().apply {
            int64(4, 2000)
            bytes(7, byteArrayOf(5, 6))
        }
        val context = TubeSabr.ProtoWriter().apply {
            int32(1, 3)
            bytes(3, byteArrayOf(7))
            bool(4, true)
        }
        val init = TubeSabr.ProtoWriter().apply {
            bytes(2, TubeSabr.FormatId(248, 111L, "").encode())
            string(5, "video/webm")
        }
        s.accept(
            listOf(
                TubeSabr.Part(
                    TubeSabr.PART_FORMAT_INITIALIZATION, init.build(),
                ),
                TubeSabr.Part(
                    TubeSabr.PART_NEXT_REQUEST_POLICY, policy.build(),
                ),
                TubeSabr.Part(TubeSabr.PART_CONTEXT_UPDATE, context.build()),
            ) + segmentParts(1, 248, 1, byteArrayOf(1), startMs = 0) +
                segmentParts(2, 248, 2, byteArrayOf(2), startMs = 5000),
        )
        assertTrue(s.backoffDeadlineMs > System.currentTimeMillis())
        val (url, body) = s.nextRequest(cpn = "abc")
        assertEquals(
            "https://example.test/sabr?expire=1&alr=yes&cpn=abc&rn=0", url,
        )
        val fields = TubeSabr.readProto(body)
        // The initialized video format is named selected (2);
        // the two consecutive segments merged into one held
        // range (3); the cookie and context ride in 19.
        assertEquals(1, fields.count { it.number == 2 })
        assertEquals(1, fields.count { it.number == 3 })
        val streamer = TubeSabr.readProto(
            fields.first { it.number == 19 }.bytes ?: ByteArray(0),
        )
        assertArrayEquals(
            byteArrayOf(5, 6),
            streamer.first { it.number == 3 }.bytes,
        )
        assertEquals(1, streamer.count { it.number == 5 })
        // rn advances; alr and cpn are not duplicated.
        val (url2, _) = s.nextRequest(cpn = "abc")
        assertTrue(url2.endsWith("&rn=1"))
    }

    @Test
    fun `redirect replaces the endpoint and reload clears issued state`() {
        val s = session()
        val redirect = TubeSabr.ProtoWriter().apply {
            string(1, "https://example.test/fresh?rn=9")
        }
        val events = s.accept(
            listOf(TubeSabr.Part(TubeSabr.PART_REDIRECT, redirect.build())),
        )
        assertEquals(1, events.size)
        assertEquals(
            "https://example.test/fresh?alr=yes&rn=0",
            s.nextRequest().first,
        )
        s.playheadMs = 42000
        s.reload(
            endpoint = "https://example.test/new",
            ustreamerConfig = byteArrayOf(1),
            streamingPoToken = "",
            videoFormat = TubeSabr.FormatId(248, 111L, ""),
            audioFormat = TubeSabr.FormatId(251, 222L, ""),
            videoHeight = 720,
            audioTrackId = "",
        )
        assertEquals(42000L, s.playheadMs)
        assertEquals(0, s.requestSequence)
        assertEquals(
            "https://example.test/new?alr=yes&rn=0",
            s.nextRequest().first,
        )
    }

    @Test
    fun `the buffer reads a continuous stream and ends clean`() {
        val buffer = TubeSabrBuffer()
        buffer.append(byteArrayOf(1, 2, 3))
        buffer.append(byteArrayOf(4, 5))
        buffer.endOfStream()
        val into = ByteArray(4)
        assertEquals(4, buffer.read(into, 0, 4))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), into)
        assertEquals(1, buffer.read(into, 0, 4))
        assertEquals(5, into[0].toInt())
        assertEquals(-1, buffer.read(into, 0, 4))
        buffer.reset()
        buffer.append(byteArrayOf(9))
        buffer.close()
        assertEquals(-1, buffer.read(into, 0, 4))
    }
}
