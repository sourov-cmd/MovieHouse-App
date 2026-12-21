package dev.sourovstore.moviehouse.ui.mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class TubeMatroskaTagsTest {

    private fun element(id: Long, body: ByteArray): ByteArray {
        val idBytes = mutableListOf<Byte>()
        var shift = 24
        while (shift >= 0) {
            val b = (id shr shift).toInt() and 0xFF
            if (b != 0 || idBytes.isNotEmpty()) idBytes += b.toByte()
            shift -= 8
        }
        // EBML vint size of the needed width: the marker bit
        // sits above the value bits (1 byte holds < 127,
        // 2 bytes < 16383, and so on).
        var width = 1
        while (body.size >= (1 shl (7 * width)) - 1) width++
        val sizeBytes = ByteArray(width)
        var rest = body.size
        for (index in width - 1 downTo 0) {
            sizeBytes[index] = (rest and 0xFF).toByte()
            rest = rest shr 8
        }
        sizeBytes[0] = (sizeBytes[0].toInt() or
            (0x80 shr (width - 1))).toByte()
        return idBytes.toByteArray() + sizeBytes + body
    }

    private fun textElement(id: Long, value: String): ByteArray =
        element(id, value.toByteArray(Charsets.UTF_8))

    private fun simpleTag(name: String, value: String): ByteArray =
        element(0x67C8, textElement(0x45A3, name) + textElement(0x4487, value))

    private fun read(bytes: ByteArray): TubeEmbeddedText? {
        val file = File.createTempFile("tube-matroska", ".mkv")
        try {
            file.writeBytes(bytes)
            return RandomAccessFile(file, "r").use { TubeMatroskaTags.read(it.channel) }
        } finally {
            file.delete()
        }
    }

    @Test
    fun infoTitleAndFileWideTagsAreRead() {
        val info = element(0x1549A966, textElement(0x7BA9, "Snälla"))
        val global = element(
            0x7373,
            simpleTag("ARTIST", "The Artist") + simpleTag("ALBUM", "The Album") +
                simpleTag("TITLE", "Tag Title"),
        )
        val trackTag = element(
            0x7373,
            element(0x63C0, element(0x63C5, byteArrayOf(1))) +
                simpleTag("ARTIST", "Track Artist"),
        )
        val tags = element(0x1254C367, trackTag + global)
        val segment = element(0x18538067, info + tags)
        val ebml = element(0x1A45DFA3, ByteArray(0))
        val read = read(ebml + segment)
        assertEquals("Snälla", read?.title)
        assertEquals("The Artist", read?.artist)
        assertEquals("The Album", read?.album)
    }

    @Test
    fun nonMatroskaReturnsNull() {
        assertNull(read("not a matroska file at all".toByteArray()))
    }
}
