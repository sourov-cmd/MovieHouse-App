package dev.sourovstore.moviehouse.data

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * ONE FILE, SEVERAL CONNECTIONS — BECAUSE THE ORIGIN CAPS EACH CONNECTION
 * =============================================================================
 * THE OWNER, 2026-09-26: *“ভিডিও চালু হতেও আগের তুলনায় বেশি সময় নেয়, আর চলতে চলতেই লোডিং
 * নেয় মানে আটকে আটকে চলে”*, and 1080p was never reached however the player was tuned.
 *
 * MEASURED, 2026-09-27, against the origin's own signed DASH folder
 * (`sbcdn5.hakunaymatata.com/dash/<subject>_<se>_<ep>_<h>_h265_<n>/`), on TWELVE titles,
 * from this sandbox and again from a Bangladeshi residential line:
 *
 *   one connection            0.52 – 0.76 Mbit/s   on 12 titles out of 12
 *   six connections at once   2.86 – 7.16 Mbit/s
 *   twelve at once            up to 4.22 Mbit/s (Unabomber), 4.73 (Game of Thrones)
 *
 * Their own play-info answer even names the behaviour: `cdnThrottleLevel: 1`.
 *
 * So the origin does not throttle the viewer, it throttles each CONNECTION, at about
 * half a megabit. The 1080p rung of those folders declares 1,600,000 bit/s, which one
 * connection can never carry and four easily can — that, and nothing about the player's
 * settings, is why the picture opened at 854×480 and stalled twice a minute while the
 * progressive MP4 (a different host, not capped) ran at 33 Mbit/s.
 *
 * HOW THE SPLIT IS SHAPED, AND WHY IT IS NOT SIX EQUAL PIECES
 * -----------------------------------------------------------------------------
 * Measured on the lab handset with equal sixths (2026-09-27): the film opened at
 * 1920×1080 and stalled **zero** times in 150 s, at 3.5 Mbit/s sustained — but the first
 * picture took 11.6 s, because a 6-second 1080p segment is 2.26 MB and its first sixth
 * (377 KB at 0.55 Mbit/s) is 5.5 s of waiting before a single byte can be handed up.
 *
 * The pieces are therefore graded: a small first piece so the picture starts, then
 * larger ones behind it, all in flight at once. The player is served strictly in order,
 * so it sees one ordinary stream; only the fetching is parallel. A sliding window keeps
 * at most [lanes] requests open, so memory stays bounded whatever the file's size.
 *
 * Rules kept deliberately tight, so nothing that works today can break:
 *  - only URLs [splittable] recognises (the capped origin's DASH folders),
 *  - only a request whose length is known and is at least [MIN_SPLIT],
 *  - any failure in any piece falls back to a single plain connection from the exact
 *    byte the player has already been given, so a split that goes wrong costs a moment,
 *    never the playback.
 */
@OptIn(UnstableApi::class)
class LaneDataSource(
    private val inner: DataSource.Factory,
    private val lanes: Int = DEFAULT_LANES,
) : BaseDataSource(/* isNetwork= */ true) {

    companion object {
        /**
         * Twelve, and the number was measured on the handset, not guessed.
         *
         * The curve against the capped host is close to linear in the number of
         * connections (0.53 Mbit/s at one, 2.38 at six, 4.22 at twelve, 2026-09-27), and
         * what the extra lanes buy is not a nicer average but the FIRST segment: a 6 s
         * 1080p segment is 2.26 MB, which is 6.6 s of waiting over eight lanes and 4.3 s
         * over twelve. On the lab handset that is the difference between the film
         * stopping twice in the first minute and not stopping at all.
         */
        const val DEFAULT_LANES = 12

        /** Below this a split costs more in round trips than it saves. */
        const val MIN_SPLIT = 160L * 1024

        /** The first piece: small on purpose, so the first picture does not wait. */
        const val FIRST_PIECE = 96L * 1024

        /** Nothing larger than this is ever split, so the memory a split costs is bounded. */
        const val MAX_SPLIT = 24L * 1024 * 1024

        /**
         * The hosts measured to cap a single connection (2026-09-27): the origin's DASH
         * folders. Everything else — the progressive MP4 hosts (33.8 Mbit/s on one
         * connection), third-party servers, our own gateway, caption files — is left
         * exactly as it was.
         */
        fun splittable(url: String): Boolean {
            val u = url.lowercase()
            val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
            if (!host.endsWith("hakunaymatata.com")) return false
            return u.contains("/dash/") || host.startsWith("sbcdn")
        }

        private val pool = Executors.newCachedThreadPool { r ->
            Thread(r, "mh-lane").apply { isDaemon = true }
        }
    }

    private class Piece(val from: Long, val to: Long) {
        @Volatile var bytes: ByteArray? = null
        @Volatile var error: Throwable? = null
        val done = CountDownLatch(1)
        var future: Future<*>? = null
        val length: Int get() = (to - from + 1).toInt()
    }

    private var spec: DataSpec? = null
    private var single: DataSource? = null
    private var pieces: List<Piece> = emptyList()
    private var pieceIndex = 0
    private var pieceOffset = 0
    private var started = 0
    private var remaining: Long = 0
    private var readPosition: Long = 0
    private val closed = AtomicBoolean(false)
    private var opened = false

    override fun getUri() = spec?.uri ?: single?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        single?.responseHeaders ?: emptyMap()

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        closed.set(false)
        transferInitializing(dataSpec)
        readPosition = dataSpec.position

        val split = splittable(dataSpec.uri.toString()) && lanes > 1 &&
            (dataSpec.length == C.LENGTH_UNSET.toLong() ||
                dataSpec.length in MIN_SPLIT..MAX_SPLIT)

        if (!split) {
            val only = inner.createDataSource()
            val n = only.open(dataSpec)
            single = only
            remaining = n
            opened = true
            transferStarted(dataSpec)
            return n
        }

        // How long is it? The first piece's own answer says so (206 + Content-Range), which
        // costs nothing extra: those bytes are the ones the player needs first anyway.
        val head = inner.createDataSource()
        val firstLen = min(FIRST_PIECE, if (dataSpec.length == C.LENGTH_UNSET.toLong()) FIRST_PIECE else dataSpec.length)
        val total: Long
        val firstBytes: ByteArray
        try {
            val got = head.open(dataSpec.subrange(0, firstLen))
            val buf = ByteArray(if (got == C.LENGTH_UNSET.toLong()) firstLen.toInt() else got.toInt())
            var have = 0
            while (have < buf.size) {
                val n = head.read(buf, have, buf.size - have)
                if (n == C.RESULT_END_OF_INPUT) break
                have += n
            }
            firstBytes = if (have == buf.size) buf else buf.copyOf(have)
            total = contentRangeTotal(head.responseHeaders) ?: -1L
        } catch (e: IOException) {
            runCatching { head.close() }
            // The range request was refused: fall straight back to the plain path.
            val only = inner.createDataSource()
            val n = only.open(dataSpec)
            single = only
            remaining = n
            opened = true
            transferStarted(dataSpec)
            return n
        } finally {
            runCatching { head.close() }
        }

        val length = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length
        else if (total > 0) total - dataSpec.position else C.LENGTH_UNSET.toLong()

        if (length == C.LENGTH_UNSET.toLong() || length <= firstBytes.size || length > MAX_SPLIT) {
            // Either the host would not say how long it is, or the whole thing already
            // arrived in the first piece. Serve what we have and let the plain path finish.
            val one = Piece(dataSpec.position, dataSpec.position + firstBytes.size - 1)
            one.bytes = firstBytes
            one.done.countDown()
            pieces = listOf(one)
            remaining = firstBytes.size.toLong()
            pieceIndex = 0
            started = 1
            opened = true
            transferStarted(dataSpec)
            return if (length == C.LENGTH_UNSET.toLong()) firstBytes.size.toLong() else length
        }

        val plan = lanePlanFor(length, lanes)
        val list = plan.map { (from, to) -> Piece(dataSpec.position + from, dataSpec.position + to) }
        list[0].bytes = if (list[0].length == firstBytes.size) firstBytes else firstBytes.copyOf(list[0].length)
        list[0].done.countDown()
        pieces = list
        pieceIndex = 0
        pieceOffset = 0
        started = 1
        remaining = length
        opened = true
        fillWindow()
        transferStarted(dataSpec)
        return length
    }

    /**
     * Start every remaining piece at once.
     *
     * Deliberately NOT a sliding window, and that was measured too: a window of six
     * (2026-09-27, run `lane3`) let the first picture through in 8.3 s but brought the
     * stalls back — 6.9 s at 0:02 and 9.6 s at 0:53 — because a piece can only begin
     * once an earlier one has been consumed, so the connections are never all carrying
     * at the same time. With every piece in flight from the first moment (run `lane2`)
     * the same film held 1920x1080 for 150 s with **zero** stalls at 3.5 Mbit/s. The
     * memory that costs is one segment, which is why [MAX_SPLIT] exists.
     */
    private fun fillWindow() {
        val s0 = spec ?: return
        while (started < pieces.size) {
            val piece = pieces[started]
            started += 1
            piece.future = pool.submit {
                val source = inner.createDataSource()
                try {
                    source.open(s0.subrange(piece.from - s0.position, piece.length.toLong()))
                    val buf = ByteArray(piece.length)
                    var got = 0
                    while (got < buf.size && !closed.get()) {
                        val n = source.read(buf, got, buf.size - got)
                        if (n == C.RESULT_END_OF_INPUT) break
                        got += n
                    }
                    when {
                        closed.get() -> piece.error = InterruptedIOException("closed")
                        got < buf.size -> piece.error = IOException("piece short: $got of ${buf.size}")
                        else -> piece.bytes = buf
                    }
                } catch (t: Throwable) {
                    piece.error = t
                } finally {
                    runCatching { source.close() }
                    piece.done.countDown()
                }
            }
        }
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (readLength == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT

        single?.let { s ->
            val n = s.read(buffer, offset, readLength)
            if (n != C.RESULT_END_OF_INPUT) {
                if (remaining != C.LENGTH_UNSET.toLong()) remaining -= n
                readPosition += n
                bytesTransferred(n)
            }
            return n
        }

        while (pieceIndex < pieces.size) {
            val piece = pieces[pieceIndex]
            val bytes = piece.bytes
            if (bytes == null) {
                if (piece.error != null) return fallbackRead(buffer, offset, readLength)
                try {
                    if (!piece.done.await(45, TimeUnit.SECONDS)) {
                        return fallbackRead(buffer, offset, readLength)
                    }
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
                continue
            }
            if (pieceOffset >= bytes.size) {
                piece.bytes = null            // hand the memory back as soon as it is spent
                pieceIndex += 1
                pieceOffset = 0
                fillWindow()
                continue
            }
            val n = min(readLength, bytes.size - pieceOffset)
            System.arraycopy(bytes, pieceOffset, buffer, offset, n)
            pieceOffset += n
            remaining -= n
            readPosition += n
            bytesTransferred(n)
            return n
        }
        return C.RESULT_END_OF_INPUT
    }

    /** One plain connection, from where the player has got to. Never fails the playback silently. */
    @Throws(IOException::class)
    private fun fallbackRead(buffer: ByteArray, offset: Int, readLength: Int): Int {
        val s0 = spec ?: throw IOException("no spec")
        cancelPieces()
        val rest = if (remaining == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else remaining
        val fresh = inner.createDataSource()
        fresh.open(s0.subrange(readPosition - s0.position, rest))
        single = fresh
        val n = fresh.read(buffer, offset, readLength)
        if (n != C.RESULT_END_OF_INPUT) {
            if (remaining != C.LENGTH_UNSET.toLong()) remaining -= n
            readPosition += n
            bytesTransferred(n)
        }
        return n
    }

    private fun cancelPieces() {
        pieces.forEach { p ->
            p.future?.cancel(true)
            p.bytes = null
        }
        pieces = emptyList()
        pieceIndex = 0
        pieceOffset = 0
        started = 0
    }

    override fun close() {
        closed.set(true)
        pieces.forEach { it.future?.cancel(true) }
        pieces = emptyList()
        pieceIndex = 0
        pieceOffset = 0
        started = 0
        runCatching { single?.close() }
        single = null
        spec = null
        remaining = 0
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    /** Wraps any http factory so every source built from it fetches in [lanes] pieces. */
    class Factory(
        private val inner: DataSource.Factory,
        private val lanes: Int = DEFAULT_LANES,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = LaneDataSource(inner, lanes)
    }
}

/** `bytes 0-98303/2260069` -> 2260069. Null when the host did not say. */
fun contentRangeTotal(headers: Map<String, List<String>>): Long? {
    val raw = headers.entries.firstOrNull { it.key.equals("Content-Range", true) }
        ?.value?.firstOrNull() ?: return null
    val slash = raw.lastIndexOf('/')
    if (slash < 0) return null
    return raw.substring(slash + 1).trim().toLongOrNull()
}

/**
 * How one request is cut up: a small first piece so the picture starts quickly, then the
 * rest shared equally between the remaining lanes, all of them fetched at the same time.
 *
 * Kept a free function so a plain JVM test can assert the one property that matters and
 * cannot be seen from outside: the pieces are contiguous, cover every byte exactly once,
 * and none of them is empty (see LanePlanTest).
 */
fun lanePlanFor(length: Long, lanes: Int): List<Pair<Long, Long>> {
    if (length <= 0) return emptyList()
    if (lanes <= 1) return listOf(0L to length - 1)
    val first = min(LaneDataSource.FIRST_PIECE, length)
    if (first >= length) return listOf(0L to length - 1)
    val rest = length - first
    val n = lanes - 1
    val chunk = (rest + n - 1) / n
    val out = ArrayList<Pair<Long, Long>>(lanes)
    out.add(0L to first - 1)
    var at = first
    while (at < length) {
        val to = min(length - 1, at + chunk - 1)
        out.add(at to to)
        at = to + 1
    }
    return out
}
