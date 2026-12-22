package dev.sourovstore.moviehouse.data

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * One SABR session kept alive for the player, in our own code.
 *
 * Flow's durable path: a request loop asks the session
 * endpoint for media, paced by the server's own readahead
 * policy instead of a blind timer, and the segments it
 * answers with land in two append-only byte pipes the player
 * reads as ordinary progressive streams, picture and sound
 * merged. Direct format URLs are tried first; this session
 * is the escalation when GVS refuses them, which is why the
 * emulator's Watch and Shorts play in Flow and not on direct
 * URLs alone.
 *
 * The loop's rules, read from Flow's orchestrator and stream
 * controller: ask at once, then only when the held lead
 * drops under the server's target or the heartbeat gap runs
 * out; honour the backoff; three medialess answers in a row
 * while media is still owed mean the session is wedged;
 * five failures in a row end it; an attestation demand
 * forces a fresh token mint into the live session (a
 * second demand reloads instead); a reload demand re-asks
 * the same client with its token (budget 2) and resumes
 * in place; end of track closes the
 * pipes after what is held drains. A seek rebuilds the
 * session at the new place (the pipes are append-only, so
 * there is no seeking inside one).
 */
@UnstableApi
class TubeSabrStream private constructor(
    val videoId: String,
    private val session: TubeSabrSession,
    private val userAgent: String,
    private val visitorData: String,
    /** The client that opened this session (MWEB/WEB); a
     *  reload re-asks this client and no other. */
    private val identityName: String,
    private val onFatal: (String) -> Unit,
) {
    val audioBuffer = TubeSabrBuffer()
    val videoBuffer = TubeSabrBuffer()

    @Volatile
    private var running = false

    @Volatile
    private var ended = false

    @Volatile
    private var currentCall: Call? = null

    private var thread: Thread? = null

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .tubeProxy()

    private val cpn: String = buildString {
        val alphabet =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        repeat(16) { append(alphabet.random()) }
    }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "mh-tube-sabr").apply {
            isDaemon = true
            start()
        }
    }

    /** Where playback stands, told to the server each ask. */
    fun updatePlayhead(positionMs: Long) {
        session.playheadMs = positionMs
    }

    fun stop() {
        running = false
        // Cancelling is the only teardown safe while the loop
        // thread reads the answer stream.
        runCatching { currentCall?.cancel() }
        audioBuffer.endOfStream()
        videoBuffer.endOfStream()
        if (active === this) active = null
    }

    private fun fail(message: String) {
        Log.i("MHDIAG", "sabr fail videoId=$videoId $message")
        if (!running) return
        running = false
        audioBuffer.endOfStream()
        videoBuffer.endOfStream()
        if (active === this) active = null
        onFatal(message)
    }

    private fun loop() {
        var consecutiveErrors = 0
        var medialess = 0
        var attestationRetried = false
        var reloads = 0
        var lastRequestAtMs = 0L
        var first = true
        while (running && !ended) {
            val now = System.currentTimeMillis()
            val maxGap = session.maxTimeSinceLastRequestMs
                .takeIf { it > 0 } ?: DEFAULT_MAX_REQUEST_GAP_MS
            val heartbeatDue = now - lastRequestAtMs >= maxGap
            val leadShort =
                session.bufferedAheadMs() < session.targetReadaheadMs()
            if (!first && !heartbeatDue && !leadShort) {
                sleepQuietly(POLL_MS)
                continue
            }
            val backoffWait = session.backoffDeadlineMs - now
            if (backoffWait > 0) {
                sleepQuietly(minOf(backoffWait, POLL_MS * 4))
                continue
            }
            first = false
            lastRequestAtMs = System.currentTimeMillis()
            val outcome = try {
                ask()
            } catch (e: Exception) {
                if (!running) return
                Outcome.Failed(e.message ?: "SABR request failed")
            }
            when (outcome) {
                is Outcome.Media -> {
                    Log.i("MHDIAG", "sabr media videoId=$videoId")
                    consecutiveErrors = 0
                    medialess = 0
                    attestationRetried = false
                }
                is Outcome.NoMedia -> {
                    // Empty answers are legal (policy only), but
                    // repeated ones while media is still owed
                    // mean the session is wedged.
                    if (!session.bufferedToEnd()) {
                        medialess++
                        if (medialess >= MAX_MEDIALESS) {
                            fail(
                                "No media in $medialess consecutive " +
                                    "SABR responses",
                            )
                            return
                        }
                    }
                }
                is Outcome.Attestation -> {
                    Log.i(
                        "MHDIAG",
                        "sabr attestation videoId=$videoId " +
                            "retried=$attestationRetried",
                    )
                    // Media cut for attestation (status 3):
                    // force a fresh mint — never the token
                    // just refused — and put its player
                    // token into the live session, then ask
                    // again at once (Flow's urgent refresh;
                    // a failed refresh ends the session).
                    // A second demand in this session is a
                    // reload, not a plain failure.
                    if (attestationRetried) {
                        if (reloads >= MAX_RELOADS) {
                            fail(
                                "Stream protection: " +
                                    "attestation required",
                            )
                            return
                        }
                        reloads++
                        if (!reloadSession(null)) {
                            fail(
                                "Unable to reload SABR " +
                                    "player response",
                            )
                            return
                        }
                        consecutiveErrors = 0
                        medialess = 0
                        attestationRetried = false
                        first = true
                    } else {
                        attestationRetried = true
                        val fresh = runCatching {
                            kotlinx.coroutines.runBlocking {
                                TubeClient.sabrRefreshPoToken(
                                    videoId, visitorData,
                                )
                            }
                        }.getOrNull()
                        if (!running) return
                        if (fresh.isNullOrBlank()) {
                            fail(
                                "PoToken refresh failed " +
                                    "while attestation required",
                            )
                            return
                        }
                        session.streamingPoToken = fresh
                        first = true
                    }
                }
                is Outcome.Reload -> {
                    Log.i(
                        "MHDIAG",
                        "sabr reload videoId=$videoId " +
                            "reloads=$reloads",
                    )
                    // The server wants a fresh player answer:
                    // re-ask the same client with the reload
                    // token and the session's stable cpn, then
                    // resume in place at the playhead — the
                    // pipes keep what they hold (Flow's reload,
                    // budget 2). A spent budget or a fresh
                    // answer without a session ends it plainly.
                    if (reloads >= MAX_RELOADS) {
                        fail(
                            "Server requested player response " +
                                "reload (budget spent)",
                        )
                        return
                    }
                    reloads++
                    if (!reloadSession(outcome.token)) {
                        fail(
                            "Unable to reload SABR player response",
                        )
                        return
                    }
                    consecutiveErrors = 0
                    medialess = 0
                    attestationRetried = false
                    first = true
                }
                is Outcome.Failed -> {
                    Log.i(
                        "MHDIAG",
                        "sabr ask failed videoId=$videoId " +
                            outcome.message,
                    )
                    consecutiveErrors++
                    if (consecutiveErrors >= MAX_ERRORS) {
                        fail(outcome.message)
                        return
                    }
                    sleepQuietly(1000L * consecutiveErrors)
                }
                is Outcome.Ended -> {
                    ended = true
                    audioBuffer.endOfStream()
                    videoBuffer.endOfStream()
                    return
                }
            }
        }
    }

    private sealed class Outcome {
        object Media : Outcome()
        object NoMedia : Outcome()
        object Attestation : Outcome()
        class Reload(val token: String?) : Outcome()
        object Ended : Outcome()
        class Failed(val message: String) : Outcome()
    }

    /** One ask: POST the request, read the UMP answer as it
     *  streams in, hand every finished segment to its pipe. */
    private fun ask(): Outcome {
        val (url, body) = session.nextRequest(cpn)
        val request = Request.Builder()
            .url(url)
            // The web session sends a binary body with no
            // Content-Type header.
            .post(body.toRequestBody(null))
            .header("User-Agent", userAgent)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Sec-Fetch-Dest", "empty")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Site", "cross-site")
            .header("Accept", "*/*")
            .apply {
                if (visitorData.isNotEmpty()) {
                    header("X-Goog-Visitor-Id", visitorData)
                }
            }
            .build()
        val call = http.newCall(request)
        currentCall = call
        var sawMedia = false
        var outcome: Outcome? = null
        call.execute().use { response ->
            Log.i(
                "MHDIAG",
                "sabr ask videoId=$videoId http=${response.code}",
            )
            if (!response.isSuccessful) {
                throw IOException(
                    "SABR request failed: HTTP ${response.code}",
                )
            }
            val stream = response.body?.byteStream()
                ?: throw IOException("SABR response has no body")
            val chunk = ByteArray(16_384)
            var leftover = ByteArray(0)
            while (running) {
                val read = stream.read(chunk)
                if (read == -1) break
                val bytes = leftover + chunk.copyOf(read)
                val parsed = TubeSabr.readParts(bytes)
                leftover = bytes.copyOfRange(parsed.consumed, bytes.size)
                for (event in session.accept(parsed.parts)) {
                    when (event) {
                        is TubeSabrSession.Event.SegmentReady -> {
                            sawMedia = true
                            if (event.segment.isAudio) {
                                audioBuffer.append(event.segment.data)
                            } else {
                                videoBuffer.append(event.segment.data)
                            }
                        }
                        is TubeSabrSession.Event.Failed ->
                            outcome = Outcome.Failed(
                                event.message.ifBlank {
                                    "SABR error ${event.code}"
                                },
                            )
                        is TubeSabrSession.Event.AttestationNeeded ->
                            if (event.status == 3) {
                                outcome = Outcome.Attestation
                            }
                        is TubeSabrSession.Event.ReloadRequired ->
                            outcome = Outcome.Reload(event.token)
                        is TubeSabrSession.Event.EndOfTrack ->
                            outcome = Outcome.Ended
                        else -> Unit
                    }
                }
            }
        }
        currentCall = null
        return outcome ?: if (sawMedia) Outcome.Media else Outcome.NoMedia
    }

    /**
     * One reload: fresh answer from the same client, its
     * session installed over the old one's issued state
     * (cookie, contexts, held ranges cleared; playhead
     * stands). The picked picture height and sound track
     * carry over — same itag first, then same height, then
     * closest height; same audio track, best copy. False
     * when no fresh session stands.
     */
    private fun reloadSession(token: String?): Boolean {
        val fresh = runCatching {
            kotlinx.coroutines.runBlocking {
                TubeClient.sabrReload(videoId, identityName, token, cpn)
            }
        }.getOrNull() ?: return false
        if (!running) return false
        val wantVideoItag = session.videoFormat?.itag
        val wantHeight = session.videoHeight
        val videoPool = fresh.videoStreams.filter { !it.isMuxed }
        val video = videoPool.firstOrNull { it.itag == wantVideoItag }
            ?: videoPool.filter { it.height == wantHeight }
                .maxByOrNull { it.bitrate }
            ?: videoPool.minByOrNull {
                kotlin.math.abs(it.height - wantHeight)
            }
            ?: return false
        val wantAudioItag = session.audioFormat?.itag
        val wantTrack = session.audioTrackId
        val audioPool = fresh.audioStreams
        val audio = audioPool.firstOrNull {
            it.itag == wantAudioItag &&
                (wantTrack.isEmpty() || it.audioTrackId == wantTrack)
        } ?: audioPool.filter {
            wantTrack.isNotEmpty() && it.audioTrackId == wantTrack
        }.maxByOrNull { it.bitrate }
            ?: fresh.bestAudio
            ?: return false
        val config = runCatching {
            TubeSabr.decodeBase64(fresh.ustreamerConfig!!)
        }.getOrElse { return false }
        session.reload(
            endpoint = fresh.sabrStreamingUrl!!,
            ustreamerConfig = config,
            streamingPoToken = fresh.sabrPoToken!!,
            videoFormat = TubeSabr.formatIdOf(video),
            audioFormat = TubeSabr.formatIdOf(audio),
            videoHeight = video.height,
            audioTrackId = audio.audioTrackId ?: "",
        )
        return true
    }

    private fun sleepQuietly(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    companion object {
        private const val POLL_MS = 250L
        private const val DEFAULT_MAX_REQUEST_GAP_MS = 8_000L
        private const val MAX_MEDIALESS = 3
        private const val MAX_ERRORS = 5
        private const val MAX_RELOADS = 2

        /** The one session feeding the player now; starting a
         *  new one stops the old, so pipes never mix. */
        @Volatile
        var active: TubeSabrStream? = null
            private set

        fun stopActive() {
            active?.stop()
            active = null
        }

        /** Stops the live session only while it is still
         *  this video's, so a page leaving never kills
         *  the session the next page already started. */
        fun stopActiveIf(videoId: String) {
            if (active?.videoId == videoId) stopActive()
        }

        /**
         * The merged picture+sound source for this answer's
         * session, started at [startPositionMs], or null when
         * the answer carries no session or no format pair to
         * ask for. A picked caption rides merged in, as it
         * does over a direct file.
         */
        fun sourceFor(
            pb: TubePlayback,
            video: TubeStream?,
            audio: TubeStream?,
            startPositionMs: Long = 0,
            caption: TubeCaptionTrack? = null,
            onFatal: (String) -> Unit = {},
        ): MediaSource? {
            if (!pb.hasSabrSession || video == null || audio == null) {
                return null
            }
            val identity = when (pb.sourceIdentity?.uppercase()) {
                "MWEB" -> TubeClient.TubeIdentity.MWEB
                else -> TubeClient.TubeIdentity.WEB
            }
            val session = TubeSabrSession(
                endpoint = pb.sabrStreamingUrl!!,
                ustreamerConfig = runCatching {
                    TubeSabr.decodeBase64(pb.ustreamerConfig!!)
                }.getOrElse { return null },
                streamingPoToken = pb.sabrPoToken!!,
                videoFormat = TubeSabr.formatIdOf(video),
                audioFormat = TubeSabr.formatIdOf(audio),
                videoHeight = video.height,
                audioTrackId = audio.audioTrackId ?: "",
                clientNameId = identity.clientId.toIntOrNull() ?: 1,
                clientVersion = identity.defaultVersion,
                durationMs = pb.lengthSeconds * 1000,
            )
            session.playheadMs = startPositionMs
            if (startPositionMs > 0) session.seekTo(startPositionMs)
            val stream = TubeSabrStream(
                videoId = pb.videoId,
                session = session,
                userAgent = identity.userAgent,
                visitorData = pb.sabrVisitorData ?: "",
                identityName = identity.name,
                onFatal = onFatal,
            )
            stopActive()
            active = stream
            stream.start()

            fun pipe(buffer: TubeSabrBuffer, kind: String, mime: String) =
                ProgressiveMediaSource.Factory(
                    DataSource.Factory { TubeSabrDataSource(buffer) },
                ).createMediaSource(
                    MediaItem.Builder()
                        .setUri(Uri.parse("sabr://${pb.videoId}/$kind"))
                        .setMediaId(pb.videoId)
                        .apply {
                            containerMime(mime)?.let { setMimeType(it) }
                        }
                        .build(),
                )
            var merged: MediaSource = MergingMediaSource(
                true, true,
                pipe(stream.videoBuffer, "video", video.mimeType),
                pipe(stream.audioBuffer, "audio", audio.mimeType),
            )
            if (caption != null) {
                val config = MediaItem.SubtitleConfiguration.Builder(
                    Uri.parse(caption.vttUrl()),
                )
                    .setMimeType(MimeTypes.TEXT_VTT)
                    .setLanguage(caption.languageCode)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                val text = SingleSampleMediaSource.Factory(
                    TubeProxy.httpDataSourceFactory(pb.sourceIdentity),
                ).createMediaSource(config, C.TIME_UNSET)
                merged = MergingMediaSource(merged, text)
            }
            return merged
        }

        /** A format's container as the player names it; null
         *  leaves the player to sniff the stream. */
        private fun containerMime(mimeType: String): String? {
            val mt = mimeType.lowercase()
            return when {
                mt.contains("webm") && mt.startsWith("audio") ->
                    MimeTypes.AUDIO_WEBM
                mt.contains("webm") -> MimeTypes.VIDEO_WEBM
                mt.contains("mp4") && mt.startsWith("audio") ->
                    MimeTypes.AUDIO_MP4
                mt.contains("mp4") -> MimeTypes.VIDEO_MP4
                else -> null
            }
        }
    }
}

/** The player's end of one pipe: reads wait for the session. */
@UnstableApi
class TubeSabrDataSource(
    private val buffer: TubeSabrBuffer,
) : BaseDataSource(true) {
    private var opened = false
    private var uri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        opened = true
        transferInitializing(dataSpec)
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (!opened) return C.RESULT_END_OF_INPUT
        val read = buffer.read(target, offset, length)
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (read > 0) bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
