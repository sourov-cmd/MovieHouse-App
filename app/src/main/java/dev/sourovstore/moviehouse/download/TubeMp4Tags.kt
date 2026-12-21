package dev.sourovstore.moviehouse.download

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * MH TUBE — MP4 TAG WRITER (own code, standard iTunes-style atoms)
 * =============================================================================
 * Flow embeds what a download is into the file itself: title and artist as
 * the usual text atoms, the thumbnail as cover art, and its own fields as
 * freeform atoms under its namespace, so players show the song properly and
 * the file can be recognised later. Media3's muxer writes only mdta
 * entries, so the joined file and single-file exports get the same atoms
 * here, under our own namespace, by rewriting the moov box.
 *
 * Only moov is held in memory (capped); the media data streams through.
 * When moov sits before mdat, growing it shifts every chunk, so stco/co64
 * entries are moved by the same delta. Any doubt returns false and the
 * caller keeps the untagged file — a tag must never break a download.
 */
object TubeMp4Tags {

    const val NAMESPACE = "dev.sourovstore.moviehouse"
    const val MAX_COVER_BYTES = 1_000_000
    private const val MAX_MOOV_BYTES = 64L * 1024 * 1024

    data class Fields(
        val title: String?,
        val artist: String?,
        val custom: Map<String, String>,
        val cover: ByteArray?,
        val album: String? = null,
        val description: String? = null,
        val sourceUrl: String? = null,
        val lyrics: String? = null,
    )

    private class TopBox(val type: String, val start: Long, val size: Long)

    /** True when the file already carries our namespace in its moov. */
    fun hasOurTags(input: File): Boolean = runCatching {
        val boxes = topBoxes(input) ?: return false
        val moov = boxes.firstOrNull { it.type == "moov" } ?: return false
        if (moov.size > MAX_MOOV_BYTES) return false
        val bytes = readRange(input, moov.start, moov.size.toInt())
        String(bytes, Charsets.ISO_8859_1).contains(NAMESPACE)
    }.getOrDefault(false)

    /** Writes [input] to [output] with the tag atoms added; false = keep input. */
    fun tag(input: File, output: File, fields: Fields): Boolean {
        return runCatching {
            val boxes = topBoxes(input) ?: return false
            val moov = boxes.firstOrNull { it.type == "moov" } ?: return false
            if (moov.size > MAX_MOOV_BYTES) return false
            val moovBytes = readRange(input, moov.start, moov.size.toInt())
            var newMoov = withIlst(moovBytes, ilst(fields)) ?: return false
            val delta = newMoov.size - moovBytes.size
            val mdat = boxes.firstOrNull { it.type == "mdat" }
            if (delta != 0 && mdat != null && moov.start < mdat.start) {
                newMoov = shiftChunkOffsets(newMoov, delta.toLong())
            }
            FileOutputStream(output).use { out ->
                for (box in boxes) {
                    if (box === moov) {
                        out.write(newMoov)
                    } else {
                        copyRange(input, box.start, box.size, out)
                    }
                }
            }
            output.isFile && output.length() == input.length() + delta
        }.getOrDefault(false)
    }

    private fun topBoxes(file: File): List<TopBox>? {
        val boxes = mutableListOf<TopBox>()
        FileInputStream(file).use { stream ->
            var pos = 0L
            val total = file.length()
            while (pos + 8 <= total) {
                val header = ByteArray(16)
                stream.readFully(header, 0, 8)
                var size = u32(header, 0)
                val type = String(header, 4, 4, Charsets.ISO_8859_1)
                var headerSize = 8L
                if (size == 1L) {
                    stream.readFully(header, 8, 8)
                    size = u64(header, 8)
                    headerSize = 16L
                } else if (size == 0L) {
                    size = total - pos
                }
                if (size < headerSize || pos + size > total) return null
                boxes += TopBox(type, pos, size)
                val skip = size - headerSize
                if (skip > 0) stream.skipFully(skip)
                pos += size
            }
            if (pos != total) return null
        }
        return boxes
    }

    private fun readRange(file: File, start: Long, size: Int): ByteArray {
        val bytes = ByteArray(size)
        FileInputStream(file).use { stream ->
            stream.skipFully(start)
            stream.readFully(bytes, 0, size)
        }
        return bytes
    }

    private fun copyRange(file: File, start: Long, size: Long, out: FileOutputStream) {
        FileInputStream(file).use { stream ->
            stream.skipFully(start)
            val buffer = ByteArray(128 * 1024)
            var left = size
            while (left > 0) {
                val read = stream.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                check(read > 0) { "short read" }
                out.write(buffer, 0, read)
                left -= read
            }
        }
    }

    // --- ilst construction -------------------------------------------------

    private fun ilst(fields: Fields): ByteArray {
        val atoms = mutableListOf<ByteArray>()
        fields.title?.takeIf { it.isNotBlank() }?.let {
            atoms += box(byteArrayOf(0xA9.toByte()) + "nam".toByteArray(), dataAtom(1, it.toByteArray(Charsets.UTF_8)))
        }
        fields.artist?.takeIf { it.isNotBlank() }?.let {
            val clean = it.trim().removeSuffix("- Topic").trim()
            if (clean.isNotEmpty()) {
                atoms += box(byteArrayOf(0xA9.toByte()) + "ART".toByteArray(), dataAtom(1, clean.toByteArray(Charsets.UTF_8)))
            }
        }
        fields.album?.takeIf { it.isNotBlank() }?.let {
            atoms += box(byteArrayOf(0xA9.toByte()) + "alb".toByteArray(), dataAtom(1, it.toByteArray(Charsets.UTF_8)))
        }
        fields.description?.takeIf { it.isNotBlank() }?.let {
            atoms += box("desc".toByteArray(), dataAtom(1, it.toByteArray(Charsets.UTF_8)))
        }
        fields.sourceUrl?.takeIf { it.isNotBlank() }?.let {
            atoms += box(byteArrayOf(0xA9.toByte()) + "cmt".toByteArray(), dataAtom(1, it.toByteArray(Charsets.UTF_8)))
        }
        fields.lyrics?.takeIf { it.isNotBlank() }?.let {
            atoms += box(byteArrayOf(0xA9.toByte()) + "lyr".toByteArray(), dataAtom(1, it.toByteArray(Charsets.UTF_8)))
        }
        coverType(fields.cover)?.let { type ->
            atoms += box("covr".toByteArray(), dataAtom(type, fields.cover!!))
        }
        for ((name, value) in fields.custom) {
            if (value.isBlank()) continue
            atoms += box(
                "----".toByteArray(),
                fullBox("mean", NAMESPACE.toByteArray(Charsets.UTF_8)) +
                    fullBox("name", name.toByteArray(Charsets.UTF_8)) +
                    dataAtom(1, value.toByteArray(Charsets.UTF_8)),
            )
        }
        return box("ilst".toByteArray(), atoms.fold(ByteArray(0)) { a, b -> a + b })
    }

    /** JPEG is data type 13, PNG 14; anything else or oversized is not embedded. */
    private fun coverType(bytes: ByteArray?): Int? {
        if (bytes == null || bytes.size > MAX_COVER_BYTES || bytes.size < 4) return null
        return when {
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte() -> 13
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> 14
            else -> null
        }
    }

    private fun dataAtom(type: Int, payload: ByteArray): ByteArray {
        val head = ByteArray(8)
        putU32(head, 0, type.toLong())
        return box("data".toByteArray(), head + payload)
    }

    private fun fullBox(type: String, payload: ByteArray): ByteArray =
        box(type.toByteArray(), ByteArray(4) + payload)

    private fun box(type: ByteArray, payload: ByteArray): ByteArray {
        require(type.size == 4)
        val out = ByteArray(8 + payload.size)
        putU32(out, 0, out.size.toLong())
        type.copyInto(out, 4)
        payload.copyInto(out, 8)
        return out
    }

    private fun hdlr(): ByteArray {
        // FullBox header, pre_defined, handler "mdir", reserved, name.
        val payload = ByteArray(4 + 4 + 4 + 12) + "MH Tube\u0000".toByteArray(Charsets.UTF_8)
        "mdir".toByteArray().copyInto(payload, 8)
        return box("hdlr".toByteArray(), payload)
    }

    // --- moov surgery ------------------------------------------------------

    private class Child(val type: String, val start: Int, val size: Int)

    private fun children(bytes: ByteArray, from: Int, to: Int): List<Child>? {
        val out = mutableListOf<Child>()
        var pos = from
        while (pos + 8 <= to) {
            var size = u32(bytes, pos)
            val type = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L) {
                if (pos + 16 > to) return null
                size = u64(bytes, pos + 8)
                header = 16
            } else if (size == 0L) {
                size = (to - pos).toLong()
            }
            if (size < header || pos + size > to) return null
            out += Child(type, pos, size.toInt())
            pos += size.toInt()
        }
        return if (pos == to) out else null
    }

    /** moov with [ilst] inside udta/meta, replacing any ilst already there. */
    private fun withIlst(moov: ByteArray, ilst: ByteArray): ByteArray? {
        val moovChildren = children(moov, 8, moov.size) ?: return null
        val udta = moovChildren.firstOrNull { it.type == "udta" }
        if (udta == null) {
            val meta = box("meta".toByteArray(), ByteArray(4) + hdlr() + ilst)
            val newUdta = box("udta".toByteArray(), meta)
            return resize(moov, moov + newUdta)
        }
        val udtaChildren = children(moov, udta.start + 8, udta.start + udta.size)
            ?: return null
        val meta = udtaChildren.firstOrNull { it.type == "meta" }
        if (meta == null) {
            val newMeta = box("meta".toByteArray(), ByteArray(4) + hdlr() + ilst)
            val grown = splice(moov, udta.start + udta.size, 0, newMeta)
            return resize(moov, resizeAt(grown, udta.start, udta.size + newMeta.size))
        }
        // meta is a FullBox: children start after version/flags.
        val metaChildren = children(moov, meta.start + 12, meta.start + meta.size)
            ?: return null
        val oldIlst = metaChildren.firstOrNull { it.type == "ilst" }
        val hasHdlr = metaChildren.any { it.type == "hdlr" }
        var grown: ByteArray
        var delta: Int
        if (oldIlst != null) {
            grown = splice(moov, oldIlst.start, oldIlst.size, ilst)
            delta = ilst.size - oldIlst.size
        } else {
            grown = splice(moov, meta.start + meta.size, 0, ilst)
            delta = ilst.size
        }
        if (!hasHdlr) {
            val h = hdlr()
            grown = splice(grown, meta.start + 12, 0, h)
            delta += h.size
        }
        grown = resizeAt(grown, meta.start, meta.size + delta)
        grown = resizeAt(grown, udta.start, udta.size + delta)
        return resize(moov, grown)
    }

    private fun splice(bytes: ByteArray, at: Int, remove: Int, insert: ByteArray): ByteArray =
        bytes.copyOfRange(0, at) + insert + bytes.copyOfRange(at + remove, bytes.size)

    private fun resizeAt(bytes: ByteArray, at: Int, newSize: Int): ByteArray {
        val out = bytes.copyOf()
        putU32(out, at, newSize.toLong())
        return out
    }

    private fun resize(original: ByteArray, grown: ByteArray): ByteArray =
        resizeAt(grown, 0, grown.size).also {
            check(it.size >= original.size - MAX_COVER_BYTES - 4096)
        }

    /** Moves every stco/co64 entry by [delta] (moov grew before mdat). */
    private fun shiftChunkOffsets(moov: ByteArray, delta: Long): ByteArray {
        val out = moov.copyOf()
        fun walk(from: Int, to: Int) {
            val kids = children(out, from, to) ?: return
            for (kid in kids) {
                when (kid.type) {
                    "stco" -> {
                        val count = u32(out, kid.start + 12).toInt()
                        for (i in 0 until count) {
                            val at = kid.start + 16 + i * 4
                            if (at + 4 <= kid.start + kid.size) {
                                putU32(out, at, u32(out, at) + delta)
                            }
                        }
                    }
                    "co64" -> {
                        val count = u32(out, kid.start + 12).toInt()
                        for (i in 0 until count) {
                            val at = kid.start + 16 + i * 8
                            if (at + 8 <= kid.start + kid.size) {
                                putU64(out, at, u64(out, at) + delta)
                            }
                        }
                    }
                    "trak", "mdia", "minf", "stbl", "edts", "dinf" ->
                        walk(kid.start + 8, kid.start + kid.size)
                }
            }
        }
        walk(8, out.size)
        return out
    }

    // --- numbers -----------------------------------------------------------

    private fun u32(bytes: ByteArray, at: Int): Long =
        ((bytes[at].toLong() and 0xFF) shl 24) or
            ((bytes[at + 1].toLong() and 0xFF) shl 16) or
            ((bytes[at + 2].toLong() and 0xFF) shl 8) or
            (bytes[at + 3].toLong() and 0xFF)

    private fun u64(bytes: ByteArray, at: Int): Long =
        (u32(bytes, at) shl 32) or u32(bytes, at + 4)

    private fun putU32(bytes: ByteArray, at: Int, value: Long) {
        for (i in 0 until 4) bytes[at + i] = (value shr (24 - i * 8)).toByte()
    }

    private fun putU64(bytes: ByteArray, at: Int, value: Long) {
        for (i in 0 until 8) bytes[at + i] = (value shr (56 - i * 8)).toByte()
    }

    private fun FileInputStream.readFully(buffer: ByteArray, offset: Int, length: Int) {
        var done = 0
        while (done < length) {
            val read = read(buffer, offset + done, length - done)
            check(read > 0) { "short read" }
            done += read
        }
    }

    private fun FileInputStream.skipFully(count: Long) {
        var left = count
        while (left > 0) {
            val skipped = skip(left)
            if (skipped <= 0) {
                check(read() >= 0) { "short skip" }
                left--
            } else {
                left -= skipped
            }
        }
    }
}
