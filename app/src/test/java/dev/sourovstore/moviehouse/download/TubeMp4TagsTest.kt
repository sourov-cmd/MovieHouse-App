package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TubeMp4TagsTest {

    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArray(8 + payload.size)
        val size = out.size
        for (i in 0 until 4) out[i] = (size shr (24 - i * 8)).toByte()
        type.toByteArray().copyInto(out, 4)
        payload.copyInto(out, 8)
        return out
    }

    @Test
    fun tagsMoovBeforeMdatAndShiftsChunkOffsets() {
        val stcoPayload = ByteArray(8 + 4)
        stcoPayload[7] = 1 // one entry
        stcoPayload[10] = 0x10 // offset 0x1000-ish low bytes
        val moov = box(
            "moov",
            box("trak", box("mdia", box("minf", box("stbl", box("stco", stcoPayload))))),
        )
        val input = File.createTempFile("plain", ".mp4")
        val output = File.createTempFile("tagged", ".mp4")
        input.writeBytes(box("ftyp", "isom".toByteArray()) + moov + box("mdat", ByteArray(16)))
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
        val ok = TubeMp4Tags.tag(
            input,
            output,
            TubeMp4Tags.Fields("Song", "Singer - Topic", mapOf("videoId" to "abc"), jpeg),
        )
        assertTrue(ok)
        val text = String(output.readBytes(), Charsets.ISO_8859_1)
        assertTrue(text.contains("ilst"))
        assertTrue(text.contains("covr"))
        assertTrue(text.contains("Song"))
        assertTrue(text.contains("Singer"))
        assertTrue(text.contains("dev.sourovstore.moviehouse"))
        assertTrue(output.length() > input.length())
        // The stco entry moved by exactly the moov growth.
        val delta = (output.length() - input.length()).toInt()
        val bytes = output.readBytes()
        val at = text.indexOf("stco") + 4 + 8
        val value = ((bytes[at].toInt() and 0xFF) shl 24) or
            ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or
            (bytes[at + 3].toInt() and 0xFF)
        assertEquals(0x1000 + delta, value)
    }
}
