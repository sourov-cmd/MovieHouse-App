package dev.sourovstore.moviehouse.ui.mode

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** Title, artist and album a file carries inside itself; null where it has none. */
data class TubeEmbeddedText(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
)

/**
 * MH TUBE — MATROSKA / WEBM EMBEDDED TEXT (own code)
 * =============================================================================
 * MediaStore's title/artist/album come from the phone's metadata reader,
 * which some vendors damage, so a file's own words win where it carries
 * them. Media3 drops Matroska Title and Tags, so the EBML header area is
 * walked here: Segment/Info/Title, plus the SimpleTags that describe the
 * whole file (a tag aimed at one track is not the file's). Tags written
 * after the clusters are reached through the SeekHead. Only the header
 * area is read; anything doubtful returns what was safely found, and a
 * file that is not Matroska returns null.
 */
object TubeMatroskaTags {

    private class Element(
        val id: Long,
        val dataStart: Long,
        val dataSize: Long,
        val unknownSize: Boolean,
    ) {
        val end: Long get() = dataStart + dataSize
    }

    fun read(channel: FileChannel): TubeEmbeddedText? {
        val fileSize = channel.size()
        val ebml = elementAt(channel, 0, fileSize)
            ?.takeIf { it.id == EBML } ?: return null
        val segment = elementAt(channel, ebml.end, fileSize)
            ?.takeIf { it.id == SEGMENT } ?: return TubeEmbeddedText()
        val segmentEnd = if (segment.unknownSize) {
            fileSize
        } else {
            minOf(segment.end, fileSize)
        }
        val found = mutableMapOf<Long, Element>()
        val seeks = mutableMapOf<Long, Long>()
        var position = segment.dataStart
        var scanned = 0
        while (position < segmentEnd && scanned++ < 32) {
            val child = elementAt(channel, position, segmentEnd) ?: break
            if (child.id == CLUSTER) break
            if (child.id == SEEK_HEAD) {
                body(channel, child, 64 * 1024)?.let { seeks.putAll(seekPositions(it)) }
            }
            if (child.id == INFO || child.id == TAGS) {
                found.putIfAbsent(child.id, child)
            }
            if (child.unknownSize) break
            position = child.end
        }
        for (id in listOf(INFO, TAGS)) {
            if (id in found) continue
            val target = seeks[id]?.let { segment.dataStart + it } ?: continue
            elementAt(channel, target, segmentEnd)
                ?.takeIf { it.id == id }?.let { found[id] = it }
        }
        val texts = linkedMapOf<String, String>()
        found[INFO]?.let { body(channel, it, 64 * 1024) }?.let { info ->
            children(info).firstOrNull { it.id == INFO_TITLE }
                ?.let { text(info, it) }?.let { texts["TITLE"] = it }
        }
        found[TAGS]?.let { body(channel, it, 1024 * 1024) }?.let { tags ->
            globalTags(tags).forEach { (name, value) ->
                texts.putIfAbsent(name, value)
            }
        }
        return TubeEmbeddedText(
            title = clean(texts["TITLE"]),
            artist = clean(texts["ARTIST"]),
            album = clean(texts["ALBUM"]),
        )
    }

    private fun clean(value: String?): String? =
        value?.trimEnd('\u0000')?.trim()?.ifEmpty { null }

    /** File-wide tags, most specific target level first. */
    private fun globalTags(tags: ByteArray): List<Pair<String, String>> =
        children(tags)
            .filter { it.id == TAG }
            .mapNotNull { tag ->
                val fields = children(tags, tag)
                val targets = fields.firstOrNull { it.id == TARGETS }
                    ?.let { children(tags, it) }.orEmpty()
                if (targets.any { it.id in TARGET_UIDS && uint(tags, it) != 0L }) {
                    return@mapNotNull null
                }
                val level = targets.firstOrNull { it.id == TARGET_TYPE_VALUE }
                    ?.let { uint(tags, it) } ?: 50L
                level to fields.filter { it.id == SIMPLE_TAG }
                    .mapNotNull { simple ->
                        val parts = children(tags, simple)
                        val name = parts.firstOrNull { it.id == TAG_NAME }
                            ?.let { text(tags, it) } ?: return@mapNotNull null
                        val value = parts.firstOrNull { it.id == TAG_STRING }
                            ?.let { text(tags, it) } ?: return@mapNotNull null
                        name.uppercase() to value
                    }
            }
            .sortedBy { it.first }
            .flatMap { it.second }

    private fun seekPositions(seekHead: ByteArray): Map<Long, Long> =
        children(seekHead)
            .filter { it.id == SEEK }
            .mapNotNull { seek ->
                val parts = children(seekHead, seek)
                val id = parts.firstOrNull { it.id == SEEK_ID }
                    ?.let { uint(seekHead, it) } ?: return@mapNotNull null
                val pos = parts.firstOrNull { it.id == SEEK_POSITION }
                    ?.let { uint(seekHead, it) } ?: return@mapNotNull null
                id to pos
            }.toMap()

    private fun elementAt(
        channel: FileChannel,
        position: Long,
        limit: Long,
    ): Element? {
        val available = minOf(12L, limit - position).toInt()
        if (available < 2) return null
        val buffer = ByteBuffer.allocate(available)
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, position + buffer.position()) < 0) break
        }
        return header(buffer.array(), 0, buffer.position(), position)
    }

    private fun header(
        bytes: ByteArray,
        offset: Int,
        available: Int,
        absoluteStart: Long,
    ): Element? {
        val idLength = vintLength(bytes, offset, available)
            ?.takeIf { it <= 4 } ?: return null
        val id = number(bytes, offset, idLength, keepMarker = true)
        val sizeLength = vintLength(bytes, offset + idLength, available - idLength)
            ?: return null
        val size = number(bytes, offset + idLength, sizeLength, keepMarker = false)
        val unknown = size == (1L shl (7 * sizeLength)) - 1
        return Element(
            id,
            absoluteStart + idLength + sizeLength,
            if (unknown) 0L else size,
            unknown,
        )
    }

    private fun vintLength(bytes: ByteArray, offset: Int, available: Int): Int? {
        if (available < 1) return null
        val first = bytes[offset].toInt() and 0xFF
        if (first == 0) return null
        val length = Integer.numberOfLeadingZeros(first) - 24 + 1
        return length.takeIf { it in 1..8 && it <= available }
    }

    private fun number(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        keepMarker: Boolean,
    ): Long {
        val first = bytes[offset].toInt() and 0xFF
        var value = (if (keepMarker) first else first and (0xFF shr length)).toLong()
        for (index in 1 until length) {
            value = (value shl 8) or (bytes[offset + index].toLong() and 0xFF)
        }
        return value
    }

    private fun body(
        channel: FileChannel,
        element: Element,
        maxBytes: Int,
    ): ByteArray? {
        if (element.unknownSize || element.dataSize > maxBytes) return null
        val buffer = ByteBuffer.allocate(element.dataSize.toInt())
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, element.dataStart + buffer.position()) < 0) {
                return null
            }
        }
        return buffer.array()
    }

    private fun children(
        bytes: ByteArray,
        parent: Element? = null,
    ): List<Element> {
        val from = parent?.dataStart?.toInt() ?: 0
        val to = parent?.end?.toInt() ?: bytes.size
        val elements = mutableListOf<Element>()
        var position = from
        while (position < to) {
            val child = header(bytes, position, to - position, position.toLong())
                ?: break
            if (child.unknownSize || child.end > to) break
            elements += child
            position = child.end.toInt()
        }
        return elements
    }

    private fun uint(bytes: ByteArray, element: Element): Long? {
        if (element.dataSize !in 1..8) return null
        var value = 0L
        for (index in 0 until element.dataSize.toInt()) {
            value = (value shl 8) or
                (bytes[element.dataStart.toInt() + index].toLong() and 0xFF)
        }
        return value
    }

    private fun text(bytes: ByteArray, element: Element): String? =
        String(
            bytes,
            element.dataStart.toInt(),
            element.dataSize.toInt(),
            Charsets.UTF_8,
        ).trimEnd('\u0000').trim().ifEmpty { null }

    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val SEEK_HEAD = 0x114D9B74L
    private const val SEEK = 0x4DBBL
    private const val SEEK_ID = 0x53ABL
    private const val SEEK_POSITION = 0x53ACL
    private const val INFO = 0x1549A966L
    private const val INFO_TITLE = 0x7BA9L
    private const val TAGS = 0x1254C367L
    private const val TAG = 0x7373L
    private const val TARGETS = 0x63C0L
    private const val TARGET_TYPE_VALUE = 0x68CAL
    private const val SIMPLE_TAG = 0x67C8L
    private const val TAG_NAME = 0x45A3L
    private const val TAG_STRING = 0x4487L
    private const val CLUSTER = 0x1F43B675L
    private val TARGET_UIDS = setOf(0x63C5L, 0x63C9L, 0x63C4L, 0x63C6L)
}
