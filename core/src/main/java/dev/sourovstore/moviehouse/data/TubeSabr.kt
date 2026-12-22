package dev.sourovstore.moviehouse.data

import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * The SABR session protocol, in our own code.
 *
 * A web answer that refuses direct format URLs still carries a
 * SABR session (endpoint, ustreamer config, attested token):
 * Flow's durable playback path, and the reason its Shorts play
 * in the emulator while a direct-URL-only ladder is refused.
 * This file is the wire layer only: the UMP framing the server
 * answers in, and the protobuf request a session is opened and
 * kept alive with. Field numbers and part types are protocol
 * facts read from Flow's implementation; the code is ours.
 * The session player (segment buffer, request loop,
 * ExoPlayer data source) builds on this.
 */
object TubeSabr {

    // UMP part types (the values are the protocol's own).
    const val PART_MEDIA_HEADER = 20
    const val PART_MEDIA = 21
    const val PART_MEDIA_END = 22
    const val PART_NEXT_REQUEST_POLICY = 35
    const val PART_FORMAT_INITIALIZATION = 42
    const val PART_REDIRECT = 43
    const val PART_ERROR = 44
    const val PART_SEEK = 45
    const val PART_RELOAD = 46
    const val PART_CONTEXT_UPDATE = 57
    const val PART_STREAM_PROTECTION = 58
    const val PART_CONTEXT_SENDING_POLICY = 59
    const val PART_END_OF_TRACK = 62

    /** One framed UMP part: a type and its raw payload. */
    class Part(val type: Int, val payload: ByteArray)

    /**
     * UMP varints pack the value's low bits into the first
     * byte's free bits (the leading ones say how long it is)
     * and the rest little-endian above them. Returns the value
     * and how many bytes it took, or null when [bytes] ends
     * mid-varint, so a streaming reader can wait for more.
     */
    fun readUmpVarint(bytes: ByteArray, offset: Int): Pair<Long, Int>? {
        if (offset >= bytes.size) return null
        val first = bytes[offset].toInt() and 0xFF
        val size = when {
            first and 0x80 == 0 -> 1
            first and 0xC0 == 0x80 -> 2
            first and 0xE0 == 0xC0 -> 3
            first and 0xF0 == 0xE0 -> 4
            first and 0xF0 == 0xF0 -> 5
            else -> return null
        }
        if (offset + size > bytes.size) return null
        fun at(i: Int): Long = bytes[offset + i].toInt().toLong() and 0xFF
        val value = when (size) {
            1 -> first.toLong() and 0x7F
            2 -> (first.toLong() and 0x3F) or (at(1) shl 6)
            3 -> (first.toLong() and 0x1F) or ((at(1) or (at(2) shl 8)) shl 5)
            4 -> (first.toLong() and 0x0F) or
                ((at(1) or (at(2) shl 8) or (at(3) shl 16)) shl 4)
            else -> at(1) or (at(2) shl 8) or (at(3) shl 16) or (at(4) shl 24)
        }
        return value to size
    }

    /** The inverse of [readUmpVarint], shortest form first. */
    fun writeUmpVarint(value: Long): ByteArray {
        require(value >= 0) { "UMP varint cannot be negative" }
        return when {
            value <= 0x7F -> byteArrayOf(value.toByte())
            value <= 0x3FFF -> byteArrayOf(
                (0x80 or (value and 0x3F).toInt()).toByte(),
                ((value shr 6) and 0xFF).toByte(),
            )
            value <= 0x1FFFFF -> byteArrayOf(
                (0xC0 or (value and 0x1F).toInt()).toByte(),
                ((value shr 5) and 0xFF).toByte(),
                ((value shr 13) and 0xFF).toByte(),
            )
            value <= 0x0FFFFFFF -> byteArrayOf(
                (0xE0 or (value and 0x0F).toInt()).toByte(),
                ((value shr 4) and 0xFF).toByte(),
                ((value shr 12) and 0xFF).toByte(),
                ((value shr 20) and 0xFF).toByte(),
            )
            else -> byteArrayOf(
                0xF0.toByte(),
                (value and 0xFF).toByte(),
                ((value shr 8) and 0xFF).toByte(),
                ((value shr 16) and 0xFF).toByte(),
                ((value shr 24) and 0xFF).toByte(),
            )
        }
    }

    /**
     * Splits a whole UMP answer into its parts. A truncated
     * tail (a part whose payload has not fully arrived) stops
     * the walk instead of failing it: [consumed] says how many
     * bytes the returned parts account for, so a streaming
     * reader keeps the rest for the next chunk.
     */
    class Parts(val parts: List<Part>, val consumed: Int)

    fun readParts(bytes: ByteArray): Parts {
        val out = mutableListOf<Part>()
        var at = 0
        while (at < bytes.size) {
            val type = readUmpVarint(bytes, at) ?: break
            val sizeAt = at + type.second
            val size = readUmpVarint(bytes, sizeAt) ?: break
            val payloadAt = sizeAt + size.second
            val payloadEnd = payloadAt + size.first
            if (payloadEnd > bytes.size) break
            out += Part(
                type.first.toInt(),
                bytes.copyOfRange(payloadAt, payloadEnd.toInt()),
            )
            at = payloadEnd.toInt()
        }
        return Parts(out, at)
    }

    /** A MEDIA payload opens with its header id varint; the
     *  media bytes follow it. Null when even the id is cut. */
    fun mediaPayload(part: Part): Pair<Int, ByteArray>? {
        val id = readUmpVarint(part.payload, 0) ?: return null
        return id.first.toInt() to
            part.payload.copyOfRange(id.second, part.payload.size)
    }

    /** Base64 as the player answer sends it (url-safe, padding
     *  often dropped) back to the bytes a session sends. */
    fun decodeBase64(text: String): ByteArray {
        val padded = text.trim().let {
            it + "=".repeat((4 - it.length % 4) % 4)
        }
        return try {
            Base64.getUrlDecoder().decode(padded)
        } catch (e: IllegalArgumentException) {
            Base64.getDecoder().decode(padded)
        }
    }

    // ---- protobuf, the small subset SABR needs ----

    class ProtoWriter {
        private val out = ByteArrayOutputStream()

        private fun varint(value: Long) {
            var v = value
            while (true) {
                val low = (v and 0x7F).toInt()
                v = v ushr 7
                if (v == 0L) {
                    out.write(low)
                    return
                }
                out.write(low or 0x80)
            }
        }

        private fun tag(field: Int, wire: Int) =
            varint(((field shl 3) or wire).toLong())

        fun int64(field: Int, value: Long) {
            tag(field, 0)
            varint(value)
        }

        fun int32(field: Int, value: Int) = int64(field, value.toLong())

        fun bool(field: Int, value: Boolean) = int64(field, if (value) 1 else 0)

        fun float(field: Int, value: Float) {
            tag(field, 5)
            val bits = value.toRawBits()
            for (shift in 0..24 step 8) out.write((bits shr shift) and 0xFF)
        }

        fun bytes(field: Int, value: ByteArray) {
            tag(field, 2)
            varint(value.size.toLong())
            out.write(value)
        }

        fun string(field: Int, value: String) =
            bytes(field, value.toByteArray(Charsets.UTF_8))

        fun build(): ByteArray = out.toByteArray()
    }

    /** One decoded protobuf field; [bytes] set for wire type 2,
     *  [number] for varints and fixed32 alike. */
    class ProtoField(
        val number: Int,
        val wire: Int,
        val value: Long,
        val bytes: ByteArray?,
    ) {
        fun text(): String = bytes?.toString(Charsets.UTF_8) ?: ""
    }

    fun readProto(data: ByteArray): List<ProtoField> {
        val out = mutableListOf<ProtoField>()
        var at = 0
        fun varint(): Long? {
            var result = 0L
            var shift = 0
            while (at < data.size && shift < 70) {
                val b = data[at++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
            }
            return null
        }
        while (at < data.size) {
            val tag = varint() ?: break
            val number = (tag ushr 3).toInt()
            when (val wire = (tag and 0x7).toInt()) {
                0 -> {
                    val v = varint() ?: return out
                    out += ProtoField(number, wire, v, null)
                }
                2 -> {
                    val len = varint() ?: return out
                    if (len < 0 || at + len > data.size) return out
                    out += ProtoField(
                        number, wire, 0,
                        data.copyOfRange(at, at + len.toInt()),
                    )
                    at += len.toInt()
                }
                5 -> {
                    if (at + 4 > data.size) return out
                    var v = 0L
                    for (i in 0..3) {
                        v = v or ((data[at + i].toInt().toLong() and 0xFF) shl (i * 8))
                    }
                    at += 4
                    out += ProtoField(number, wire, v, null)
                }
                1 -> {
                    if (at + 8 > data.size) return out
                    at += 8
                    out += ProtoField(number, wire, 0, null)
                }
                else -> return out
            }
        }
        return out
    }

    // ---- the request a session sends ----

    /** A format as a session names it: itag, last-modified,
     *  and the xtags blob that tells same-itag dubs apart. */
    class FormatId(val itag: Int, val lmt: Long, val xtags: String) {
        fun encode(): ByteArray {
            val w = ProtoWriter()
            if (itag != 0) w.int32(1, itag)
            if (lmt != 0L) w.int64(2, lmt)
            if (xtags.isNotEmpty()) w.string(3, xtags)
            return w.build()
        }

        companion object {
            fun decode(data: ByteArray): FormatId {
                var itag = 0
                var lmt = 0L
                var xtags = ""
                for (f in readProto(data)) {
                    when (f.number) {
                        1 -> itag = f.value.toInt()
                        2 -> lmt = f.value
                        3 -> xtags = f.text()
                    }
                }
                return FormatId(itag, lmt, xtags)
            }
        }
    }

    fun formatIdOf(stream: TubeStream): FormatId = FormatId(
        itag = stream.itag,
        lmt = stream.lastModified ?: 0L,
        xtags = stream.xtags ?: "",
    )

    /** What the client already holds of one format, so the
     *  server sends what follows it instead of starting over. */
    class BufferedRange(
        val format: FormatId,
        val startTimeMs: Long,
        val durationMs: Long,
        val startSequence: Int,
        val endSequence: Int,
    ) {
        fun encode(): ByteArray {
            val w = ProtoWriter()
            w.bytes(1, format.encode())
            if (startTimeMs != 0L) w.int64(2, startTimeMs)
            if (durationMs != 0L) w.int64(3, durationMs)
            if (startSequence != 0) w.int32(4, startSequence)
            if (endSequence != 0) w.int32(5, endSequence)
            if (durationMs != 0L) {
                val range = ProtoWriter()
                if (startTimeMs != 0L) range.int64(1, startTimeMs)
                range.int64(2, durationMs)
                range.int32(3, 1000)
                w.bytes(6, range.build())
            }
            return w.build()
        }
    }

    /** The web client the attested answer was minted for; the
     *  session must present the same identity (WEB = 1). */
    class ClientIdentity(
        val nameId: Int = 1,
        val version: String = "",
        val osName: String = "",
        val osVersion: String = "",
        val language: String = "en-US",
        val region: String = "US",
    ) {
        fun encode(): ByteArray {
            val w = ProtoWriter()
            w.int32(16, nameId)
            if (version.isNotEmpty()) w.string(17, version)
            if (osName.isNotEmpty()) w.string(18, osName)
            if (osVersion.isNotEmpty()) w.string(19, osVersion)
            if (language.isNotEmpty()) w.string(21, language)
            if (region.isNotEmpty()) w.string(22, region)
            return w.build()
        }
    }

    /**
     * One session request. The choice travels in the preferred
     * ids; a format is named as selected only after its
     * initialization metadata arrived, or the server skips the
     * init segment and the stream cannot be read (Flow's rule).
     * The streaming PoToken rides in the streamer context as
     * raw bytes, beside the playback cookie the server last
     * handed back and any contexts it asked to have echoed.
     */
    fun buildRequest(
        playheadMs: Long,
        preferredVideo: FormatId?,
        preferredAudio: FormatId?,
        initializedItags: Set<Int>,
        buffered: List<BufferedRange>,
        ustreamerConfig: ByteArray,
        identity: ClientIdentity,
        streamingPoToken: ByteArray,
        playbackCookie: ByteArray,
        contexts: List<Pair<Int, ByteArray>> = emptyList(),
        unsentContextTypes: List<Int> = emptyList(),
        stickyResolution: Int = 0,
        bandwidthEstimateBps: Long = 0,
        viewportWidthPx: Int = 0,
        viewportHeightPx: Int = 0,
        timeSinceSeekMs: Long = 0,
        playbackRate: Float = 1.0f,
        audioTrackId: String = "",
    ): ByteArray {
        val followUp = playheadMs > 0 || buffered.isNotEmpty()
        val state = ProtoWriter()
        if (viewportWidthPx != 0 && followUp) state.int32(18, viewportWidthPx)
        if (viewportHeightPx != 0 && followUp) state.int32(19, viewportHeightPx)
        val sticky = stickyResolution.coerceAtLeast(360)
        state.int32(21, sticky)
        if (bandwidthEstimateBps != 0L && followUp) {
            state.int64(23, bandwidthEstimateBps)
        }
        if (playheadMs != 0L) state.int64(28, playheadMs)
        if (timeSinceSeekMs != 0L) state.int64(29, timeSinceSeekMs)
        state.int32(34, 1) // visible
        state.float(35, playbackRate)
        if (audioTrackId.isNotEmpty()) state.string(69, audioTrackId)

        val context = ProtoWriter()
        context.bytes(1, identity.encode())
        if (streamingPoToken.isNotEmpty()) context.bytes(2, streamingPoToken)
        if (playbackCookie.isNotEmpty()) context.bytes(3, playbackCookie)
        for ((type, value) in contexts) {
            val c = ProtoWriter()
            if (type != 0) c.int32(1, type)
            if (value.isNotEmpty()) c.bytes(2, value)
            context.bytes(5, c.build())
        }
        for (type in unsentContextTypes) context.int32(6, type)

        val request = ProtoWriter()
        request.bytes(1, state.build())
        for (preferred in listOfNotNull(preferredVideo, preferredAudio)) {
            if (preferred.itag in initializedItags) {
                request.bytes(2, preferred.encode())
            }
        }
        for (range in buffered) request.bytes(3, range.encode())
        if (playheadMs != 0L) request.int64(4, playheadMs)
        if (ustreamerConfig.isNotEmpty()) request.bytes(5, ustreamerConfig)
        preferredAudio?.let { request.bytes(16, it.encode()) }
        preferredVideo?.let { request.bytes(17, it.encode()) }
        request.bytes(19, context.build())
        return request.build()
    }

    // ---- what the server answers with ----

    class MediaHeader(
        val headerId: Int,
        val itag: Int,
        /** The format's last-modified, as the header names it. */
        val lmt: Long,
        /** 0 none, 1 gzip, 2 brotli, as the header names it. */
        val compressionType: Int,
        val isInitSegment: Boolean,
        val sequenceNumber: Int,
        val timeRangeStartMs: Long,
        val durationMs: Long,
        val contentLength: Long,
        val format: FormatId?,
    )

    fun parseMediaHeader(payload: ByteArray): MediaHeader {
        var headerId = 0
        var itag = 0
        var lmt = 0L
        var compression = 0
        var isInit = false
        var sequence = 0
        var startMs = 0L
        var durationMs = 0L
        var contentLength = 0L
        var format: FormatId? = null
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> headerId = f.value.toInt()
                3 -> itag = f.value.toInt()
                4 -> lmt = f.value
                7 -> compression = f.value.toInt()
                8 -> isInit = f.value != 0L
                9 -> sequence = f.value.toInt()
                11 -> startMs = f.value
                12 -> durationMs = f.value
                13 -> format = f.bytes?.let { FormatId.decode(it) }
                14 -> contentLength = f.value
            }
        }
        return MediaHeader(
            headerId, itag, lmt, compression, isInit, sequence,
            startMs, durationMs, contentLength, format,
        )
    }

    class FormatInitialization(
        val format: FormatId?,
        val endTimeMs: Long,
        val endSegmentNumber: Long,
        val mimeType: String,
    )

    fun parseFormatInitialization(payload: ByteArray): FormatInitialization {
        var format: FormatId? = null
        var endTimeMs = 0L
        var endSegment = 0L
        var mime = ""
        for (f in readProto(payload)) {
            when (f.number) {
                2 -> format = f.bytes?.let { FormatId.decode(it) }
                3 -> endTimeMs = f.value
                4 -> endSegment = f.value
                5 -> mime = f.text()
            }
        }
        return FormatInitialization(format, endTimeMs, endSegment, mime)
    }

    /** How long to wait before asking again, the cookie the
     *  next request must carry back, and the lead over the
     *  playhead the server wants held before it is asked for
     *  more (its pacing, so a session asks when it needs media
     *  and not on a blind timer). */
    class NextRequestPolicy(
        val backoffMs: Long,
        val playbackCookie: ByteArray?,
        val targetAudioReadaheadMs: Long = 0,
        val targetVideoReadaheadMs: Long = 0,
        val maxTimeSinceLastRequestMs: Long = 0,
    )

    fun parseNextRequestPolicy(payload: ByteArray): NextRequestPolicy {
        var backoff = 0L
        var cookie: ByteArray? = null
        var audioAhead = 0L
        var videoAhead = 0L
        var maxGap = 0L
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> audioAhead = f.value
                2 -> videoAhead = f.value
                3 -> maxGap = f.value
                4 -> backoff = f.value
                7 -> cookie = f.bytes
            }
        }
        return NextRequestPolicy(backoff, cookie, audioAhead, videoAhead, maxGap)
    }

    /** The server's seek directive: where the playhead stands
     *  in media time, ticks over their timescale. */
    fun parseSeekTargetMs(payload: ByteArray): Long {
        var ticks = 0L
        var timescale = 0L
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> ticks = f.value
                2 -> timescale = f.value
            }
        }
        return if (timescale > 0) ticks * 1000L / timescale else ticks
    }

    /** The reload demand's token, carried into the fresh
     *  player ask so the server knows this session sent us. */
    fun parseReloadToken(payload: ByteArray): String? {
        for (f in readProto(payload)) {
            if (f.number == 1 && f.bytes != null) {
                for (inner in readProto(f.bytes)) {
                    if (inner.number == 1) return inner.text()
                }
            }
        }
        return null
    }

    /** Which held contexts start, stop, or are thrown away:
     *  the server's say over what later requests echo. Types
     *  arrive singly or packed. */
    class ContextSendingPolicy(
        val startTypes: List<Int>,
        val stopTypes: List<Int>,
        val discardTypes: List<Int>,
    )

    fun parseContextSendingPolicy(payload: ByteArray): ContextSendingPolicy {
        val start = mutableListOf<Int>()
        val stop = mutableListOf<Int>()
        val discard = mutableListOf<Int>()
        for (f in readProto(payload)) {
            val into = when (f.number) {
                1 -> start
                2 -> stop
                3 -> discard
                else -> continue
            }
            if (f.wire == 0) {
                into += f.value.toInt()
            } else if (f.bytes != null) {
                var at = 0
                while (at < f.bytes.size) {
                    var value = 0L
                    var shift = 0
                    while (at < f.bytes.size && shift < 64) {
                        val b = f.bytes[at++].toInt() and 0xFF
                        value = value or ((b and 0x7F).toLong() shl shift)
                        if (b and 0x80 == 0) break
                        shift += 7
                    }
                    into += value.toInt()
                }
            }
        }
        return ContextSendingPolicy(start, stop, discard)
    }

    fun parseRedirect(payload: ByteArray): String =
        readProto(payload).firstOrNull { it.number == 1 }?.text() ?: ""

    class SabrError(val message: String, val code: Int)

    fun parseError(payload: ByteArray): SabrError {
        var message = ""
        var code = 0
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> message = f.text()
                2 -> code = f.value.toInt()
            }
        }
        return SabrError(message, code)
    }

    /** A context the server wants echoed on later requests. */
    class ContextUpdate(
        val type: Int,
        val value: ByteArray,
        val sendByDefault: Boolean,
    )

    fun parseContextUpdate(payload: ByteArray): ContextUpdate {
        var type = 0
        var value = ByteArray(0)
        var sendByDefault = false
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> type = f.value.toInt()
                3 -> value = f.bytes ?: ByteArray(0)
                4 -> sendByDefault = f.value != 0L
            }
        }
        return ContextUpdate(type, value, sendByDefault)
    }

    /** Status 3 is the attestation demand: re-mint and retry,
     *  at most [maxRetries] times. */
    class StreamProtection(val status: Int, val maxRetries: Int)

    fun parseStreamProtection(payload: ByteArray): StreamProtection {
        var status = 0
        var maxRetries = 0
        for (f in readProto(payload)) {
            when (f.number) {
                1 -> status = f.value.toInt()
                2 -> maxRetries = f.value.toInt()
            }
        }
        return StreamProtection(status, maxRetries)
    }
}
