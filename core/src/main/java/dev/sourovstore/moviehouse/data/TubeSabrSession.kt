package dev.sourovstore.moviehouse.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * One SABR session's state and the segments it assembles, in
 * our own code on the [TubeSabr] wire layer.
 *
 * Flow's durable playback path keeps a session alive across
 * requests: the server hands back a playback cookie, contexts
 * to echo, a backoff before asking again, and occasionally a
 * redirect to a fresh endpoint; the client answers with what
 * it already holds (buffered ranges) and where the playhead
 * stands, so each answer continues the last instead of
 * starting over. Segments arrive as a header, media chunks,
 * and an end mark; a re-sent segment must be dropped, because
 * the byte pipe the player reads is append-only and a repeat
 * would corrupt it. A seek clears what was held; a reload
 * (fresh player answer) clears everything the old answer
 * issued, because echoing its cookie or contexts into the new
 * session draws a server refusal. Behaviour read from Flow's
 * session state and stream controller; the code is ours.
 *
 * The network request loop and the ExoPlayer data source that
 * feed and drain this state land next; nothing here touches
 * the network or Android.
 */
class TubeSabrSession(
    /** The session endpoint from the player answer. */
    var endpoint: String,
    /** The ustreamer config bytes the answer carried. */
    var ustreamerConfig: ByteArray,
    /** The streaming PoToken, base64 as minted; decoded per request. */
    var streamingPoToken: String,
    /** The video format the session is asked to serve. */
    var videoFormat: TubeSabr.FormatId?,
    /** The audio format the session is asked to serve. */
    var audioFormat: TubeSabr.FormatId?,
    /** Pixel height of the chosen video format; the sticky
     *  resolution the server serves instead of its lowest rung. */
    var videoHeight: Int = 0,
    /** The chosen audio track id, when the answer names one. */
    var audioTrackId: String = "",
) {
    /** Where playback stands, told to the server each request. */
    var playheadMs: Long = 0

    /** The cookie the server last handed back, echoed next time. */
    var playbackCookie: ByteArray = ByteArray(0)
        private set

    /** A redirect endpoint replaces [endpoint] until a reload. */
    var redirectEndpoint: String? = null
        private set

    /** Earliest moment the next request may go out. */
    var backoffDeadlineMs: Long = 0
        private set

    /** Requests sent on this session; the `rn` the endpoint sees. */
    var requestSequence: Int = 0
        private set

    /** Itags the server has initialized; only these may be
     *  named as selected in a request (Flow's rule). */
    val initializedItags = mutableSetOf<Int>()

    /** Init segment bytes per itag, as they arrived. */
    val initSegments = mutableMapOf<Int, ByteArray>()

    private val contexts = mutableMapOf<Int, ByteArray>()
    private val contextsToSend = mutableSetOf<Int>()
    private val audioBuffered = mutableListOf<TubeSabr.BufferedRange>()
    private val videoBuffered = mutableListOf<TubeSabr.BufferedRange>()
    private val consumedSegments = mutableSetOf<Long>()
    private val consumedInitSegments = mutableSetOf<Int>()
    private val openHeaders = mutableMapOf<Int, TubeSabr.MediaHeader>()
    private val openSegments = mutableMapOf<Int, ByteArrayOutputStream>()
    private var lastSeekAtMs: Long = 0

    val effectiveEndpoint: String get() = redirectEndpoint ?: endpoint

    /** One assembled segment, ready for the player's byte pipe. */
    class Segment(
        val itag: Int,
        val isAudio: Boolean,
        val isInitSegment: Boolean,
        val sequenceNumber: Int,
        val startMs: Long,
        val durationMs: Long,
        val data: ByteArray,
    )

    /** What one answer's parts meant, in the order they came. */
    sealed class Event {
        class SegmentReady(val segment: Segment) : Event()
        class FormatInitialized(val itag: Int, val mimeType: String) : Event()
        class Redirected(val url: String) : Event()
        class Failed(val message: String, val code: Int) : Event()

        /** Status 3: re-mint the attestation and ask again,
         *  at most [maxRetries] times. */
        class AttestationNeeded(val status: Int, val maxRetries: Int) : Event()
        object EndOfTrack : Event()
    }

    /**
     * The next request body, and the URL it goes to. The
     * endpoint expects `alr=yes`, the session's content
     * playback nonce when one is set, and a fresh `rn` on
     * every ask; values the answer already carried are never
     * overridden, only `rn` is refreshed.
     */
    fun nextRequest(cpn: String = ""): Pair<String, ByteArray> {
        val body = TubeSabr.buildRequest(
            playheadMs = playheadMs,
            preferredVideo = videoFormat,
            preferredAudio = audioFormat,
            initializedItags = initializedItags,
            buffered = audioBuffered + videoBuffered,
            ustreamerConfig = ustreamerConfig,
            identity = TubeSabr.ClientIdentity(),
            streamingPoToken = if (streamingPoToken.isEmpty()) {
                ByteArray(0)
            } else {
                runCatching { TubeSabr.decodeBase64(streamingPoToken) }
                    .getOrDefault(ByteArray(0))
            },
            playbackCookie = playbackCookie,
            contexts = contextsToSend.mapNotNull { type ->
                contexts[type]?.let { type to it }
            },
            unsentContextTypes = contexts.keys.filterNot { it in contextsToSend },
            stickyResolution = videoHeight,
            timeSinceSeekMs = if (lastSeekAtMs == 0L) {
                0
            } else {
                (System.currentTimeMillis() - lastSeekAtMs).coerceAtLeast(0)
            },
            audioTrackId = audioTrackId,
        )
        val url = requestUrl(effectiveEndpoint, cpn, requestSequence)
        requestSequence++
        return url to body
    }

    /**
     * Feeds one answer's parts into the session, returning
     * what they meant. Media for a format the session did not
     * ask for, a segment whose bytes do not match its
     * header's length, a repeat of one already handed over,
     * and a segment in a compression this build cannot open
     * are all dropped, never handed to the player half-right.
     */
    fun accept(parts: List<TubeSabr.Part>): List<Event> {
        val events = mutableListOf<Event>()
        for (part in parts) {
            when (part.type) {
                TubeSabr.PART_MEDIA_HEADER -> {
                    val header = TubeSabr.parseMediaHeader(part.payload)
                    openHeaders[header.headerId] = header
                    openSegments[header.headerId] = ByteArrayOutputStream(
                        if (header.contentLength > 0) {
                            header.contentLength.coerceAtMost(2_000_000).toInt()
                        } else {
                            65_536
                        },
                    )
                }
                TubeSabr.PART_MEDIA -> {
                    val payload = TubeSabr.mediaPayload(part) ?: continue
                    openSegments[payload.first]?.write(payload.second)
                }
                TubeSabr.PART_MEDIA_END -> {
                    val id = TubeSabr.readUmpVarint(part.payload, 0)?.first?.toInt()
                        ?: continue
                    finishSegment(id)?.let { events += Event.SegmentReady(it) }
                }
                TubeSabr.PART_FORMAT_INITIALIZATION -> {
                    val init = TubeSabr.parseFormatInitialization(part.payload)
                    val itag = init.format?.itag ?: continue
                    initializedItags += itag
                    events += Event.FormatInitialized(itag, init.mimeType)
                }
                TubeSabr.PART_NEXT_REQUEST_POLICY -> {
                    val policy = TubeSabr.parseNextRequestPolicy(part.payload)
                    policy.playbackCookie?.let { if (it.isNotEmpty()) playbackCookie = it }
                    if (policy.backoffMs > 0) {
                        backoffDeadlineMs =
                            System.currentTimeMillis() + policy.backoffMs
                    }
                }
                TubeSabr.PART_REDIRECT -> {
                    val url = TubeSabr.parseRedirect(part.payload)
                    if (url.isNotEmpty()) {
                        redirectEndpoint = url
                        events += Event.Redirected(url)
                    }
                }
                TubeSabr.PART_ERROR -> {
                    val error = TubeSabr.parseError(part.payload)
                    events += Event.Failed(error.message, error.code)
                }
                TubeSabr.PART_CONTEXT_UPDATE -> {
                    val update = TubeSabr.parseContextUpdate(part.payload)
                    if (update.type >= 0 && update.value.isNotEmpty()) {
                        contexts[update.type] = update.value
                        if (update.sendByDefault) contextsToSend += update.type
                    }
                }
                TubeSabr.PART_STREAM_PROTECTION -> {
                    val protection = TubeSabr.parseStreamProtection(part.payload)
                    events += Event.AttestationNeeded(
                        protection.status, protection.maxRetries,
                    )
                }
                TubeSabr.PART_END_OF_TRACK -> events += Event.EndOfTrack
                else -> Unit // a part this build does not use yet
            }
        }
        return events
    }

    private fun finishSegment(headerId: Int): Segment? {
        val header = openHeaders.remove(headerId) ?: return null
        val collected = openSegments.remove(headerId) ?: return null
        val encoded = collected.toByteArray()
        if (header.contentLength > 0 &&
            encoded.size.toLong() != header.contentLength
        ) {
            return null
        }
        val data = decodeSegment(header.compressionType, encoded) ?: return null
        val isAudio = when (header.itag) {
            audioFormat?.itag -> true
            videoFormat?.itag -> false
            else -> return null
        }
        val fresh = if (header.isInitSegment) {
            consumedInitSegments.add(header.itag)
        } else {
            consumedSegments.add(
                (header.itag.toLong() shl 32) or
                    (header.sequenceNumber.toLong() and 0xFFFF_FFFFL),
            )
        }
        if (!fresh) return null
        if (header.isInitSegment) {
            initSegments[header.itag] = data
        } else {
            rememberBuffered(
                isAudio,
                TubeSabr.BufferedRange(
                    format = TubeSabr.FormatId(
                        header.itag, header.lmt,
                        header.format?.xtags ?: "",
                    ),
                    startTimeMs = header.timeRangeStartMs,
                    durationMs = header.durationMs,
                    startSequence = header.sequenceNumber,
                    endSequence = header.sequenceNumber,
                ),
            )
        }
        return Segment(
            itag = header.itag,
            isAudio = isAudio,
            isInitSegment = header.isInitSegment,
            sequenceNumber = header.sequenceNumber,
            startMs = header.timeRangeStartMs,
            durationMs = header.durationMs,
            data = data,
        )
    }

    /** Consecutive segments of one format merge into one held
     *  range, so the server is told a span, not a list. */
    private fun rememberBuffered(
        isAudio: Boolean,
        range: TubeSabr.BufferedRange,
    ) {
        val held = if (isAudio) audioBuffered else videoBuffered
        val last = held.lastOrNull()
        if (last != null &&
            last.format.itag == range.format.itag &&
            last.format.lmt == range.format.lmt &&
            last.format.xtags == range.format.xtags &&
            range.startSequence == last.endSequence + 1
        ) {
            held[held.size - 1] = TubeSabr.BufferedRange(
                format = last.format,
                startTimeMs = last.startTimeMs,
                durationMs = last.durationMs + range.durationMs,
                startSequence = last.startSequence,
                endSequence = range.endSequence,
            )
            return
        }
        held += range
    }

    /** A seek starts the held ranges over; what was consumed
     *  may legitimately be sent again from the new place. */
    fun seekTo(positionMs: Long) {
        playheadMs = positionMs
        lastSeekAtMs = System.currentTimeMillis()
        audioBuffered.clear()
        videoBuffered.clear()
        consumedSegments.clear()
        openHeaders.clear()
        openSegments.clear()
    }

    /**
     * A fresh player answer replaces the session's issued
     * state: its cookie, contexts, redirect, and held ranges
     * belong to the old answer and must not be echoed into
     * the new one. The playhead stands, so playback resumes
     * where it stalled.
     */
    fun reload(
        endpoint: String,
        ustreamerConfig: ByteArray,
        streamingPoToken: String,
        videoFormat: TubeSabr.FormatId?,
        audioFormat: TubeSabr.FormatId?,
        videoHeight: Int,
        audioTrackId: String,
    ) {
        this.endpoint = endpoint
        this.ustreamerConfig = ustreamerConfig
        this.streamingPoToken = streamingPoToken
        this.videoFormat = videoFormat
        this.audioFormat = audioFormat
        this.videoHeight = videoHeight
        this.audioTrackId = audioTrackId
        redirectEndpoint = null
        playbackCookie = ByteArray(0)
        contexts.clear()
        contextsToSend.clear()
        backoffDeadlineMs = 0
        requestSequence = 0
        audioBuffered.clear()
        videoBuffered.clear()
        initializedItags.clear()
        openHeaders.clear()
        openSegments.clear()
    }

    companion object {
        /**
         * Segment bytes as the header's compression names
         * them: none and gzip open here; brotli (2) is not in
         * this build yet, so such a segment is dropped rather
         * than handed over unreadable, the same end Flow
         * reaches when its decoder refuses.
         */
        fun decodeSegment(compressionType: Int, data: ByteArray): ByteArray? =
            when (compressionType) {
                0 -> data
                1 -> runCatching {
                    GZIPInputStream(ByteArrayInputStream(data)).use { input ->
                        val out = ByteArrayOutputStream()
                        input.copyTo(out)
                        out.toByteArray()
                    }
                }.getOrNull()
                else -> null
            }

        /** The endpoint URL with the session query the server
         *  expects; see [nextRequest]. */
        fun requestUrl(base: String, cpn: String, sequence: Int): String {
            val fragmentAt = base.indexOf('#')
            val fragment = if (fragmentAt >= 0) base.substring(fragmentAt) else ""
            val bare = if (fragmentAt >= 0) base.substring(0, fragmentAt) else base
            val queryAt = bare.indexOf('?')
            val path = if (queryAt >= 0) bare.substring(0, queryAt) else bare
            val params = if (queryAt >= 0) {
                bare.substring(queryAt + 1).split('&')
                    .filter { it.isNotEmpty() }
                    .filterNot { it.substringBefore('=') == "rn" }
                    .toMutableList()
            } else {
                mutableListOf()
            }
            if (params.none { it.substringBefore('=') == "alr" }) {
                params += "alr=yes"
            }
            if (cpn.isNotEmpty() && params.none { it.substringBefore('=') == "cpn" }) {
                params += "cpn=$cpn"
            }
            params += "rn=$sequence"
            return "$path?${params.joinToString("&")}$fragment"
        }
    }
}

/**
 * The append-only byte pipe between a session and the player:
 * segments go in whole, the player reads a continuous stream
 * and waits when it catches up. End of stream and close both
 * read as -1 once what is held has drained. Behaviour read
 * from Flow's segment buffer; the code is ours.
 */
class TubeSabrBuffer {
    private val queue = LinkedBlockingQueue<ByteArray>()
    private var current: ByteArray? = null
    private var currentAt = 0

    @Volatile
    private var closed = false

    @Volatile
    private var ended = false

    fun append(data: ByteArray) {
        if (closed || data.isEmpty()) return
        queue.put(data)
    }

    fun endOfStream() {
        ended = true
        queue.put(ByteArray(0))
    }

    /** Blocking read, the shape a data source hands the player. */
    fun read(into: ByteArray, offset: Int, length: Int): Int {
        if (closed) return -1
        if (length == 0) return 0
        var done = 0
        while (done < length) {
            val chunk = current
            if (chunk == null || currentAt >= chunk.size) {
                val next = if (done > 0) {
                    queue.poll()
                } else {
                    var polled: ByteArray? = null
                    while (polled == null && !closed) {
                        if (ended && queue.isEmpty()) break
                        polled = try {
                            queue.poll(250, TimeUnit.MILLISECONDS)
                        } catch (e: InterruptedException) {
                            Thread.currentThread().interrupt()
                            throw IOException(
                                "Interrupted while waiting for SABR media", e,
                            )
                        }
                    }
                    polled
                }
                if (next == null) {
                    return if (done > 0) done else -1
                }
                if (next.isEmpty()) return if (done > 0) done else -1
                current = next
                currentAt = 0
                continue
            }
            val take = minOf(chunk.size - currentAt, length - done)
            System.arraycopy(chunk, currentAt, into, offset + done, take)
            currentAt += take
            done += take
        }
        return done
    }

    fun close() {
        closed = true
        queue.clear()
        current = null
        currentAt = 0
    }

    fun reset() {
        queue.clear()
        current = null
        currentAt = 0
        closed = false
        ended = false
    }
}
