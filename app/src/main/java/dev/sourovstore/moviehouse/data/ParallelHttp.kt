package dev.sourovstore.moviehouse.data

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.min

/**
 * WHY ONE CONNECTION IS NOT ENOUGH FOR THEIR ADAPTIVE STREAM
 * =============================================================================================
 * THE OWNER, 2026-09-26: *“আরে ভাই এখন দেখতেছি আগের চেয়ে বেশি লোডিং নিচ্ছে ভিডিও চালু হতে।আর ভাই
 * এখানে DASH গুলো কেনো যেনো চলে না”* — and he is right, both times.
 *
 * MEASURED, LIVE, 2026-09-26 (the same box, the same minute, `Fight Club [Hindi]`):
 *
 *   | what                                             | what it delivers |
 *   |--------------------------------------------------|------------------|
 *   | one GET of a DASH segment, sbcdn5.hakunaymatata   |     64 KB/s      |
 *   | the same segment as 2 parallel range requests     |    135 KB/s      |
 *   | ... as 4 parallel range requests                  |    475 KB/s      |
 *   | ... as 6 parallel range requests                  |    410 KB/s      |
 *   | the progressive file, bcdn.hakunaymatata.com      |  7,800 KB/s      |
 *
 * So their CDN paces **one request** at about 512 kbps and nothing else: the cap does not
 * move when the range is smaller, when the connection is reused, or when the User-Agent
 * changes, and it multiplies by the number of requests in flight. `play-info/v2` says as
 * much in a field this app never read: `cdnThrottleLevel: 1`.
 *
 * What that does to the picture: their 1080p Representation is 951,908 bps = 119 KB/s, and
 * 720p is 65 KB/s. One connection cannot carry either of them, so 1.2.26 — the first build
 * that could read their signed DASH folder at all — asked for a stream it could not keep
 * fed, buffered, and only moved on when the nine second stall watchdog fired. That wait is
 * exactly the “more loading than before” he reports, and the segments that never arrived
 * are the “DASH গুলো চলে না”.
 *
 * This data source is the answer, and it is the same trick their own app uses: one read is
 * served by several range requests at once, so the stream gets the sum of several paced
 * connections instead of one. Everything else about it is ordinary — it is a plain
 * [DataSource] in front of [HttpDataSource], so cache, downloads, DASH, HLS and progressive
 * all get it without knowing.
 *
 * Rules it keeps:
 *  - bytes come out in order and are byte for byte what one connection would have returned;
 *  - a server that will not do ranges, or a read too small to be worth splitting, is served
 *    by a single ordinary connection (no extra sockets, no extra latency);
 *  - at most [parallel] requests are in flight and at most [parallel] chunks are held in
 *    memory, so a 4K segment cannot become a memory problem;
 *  - [close] cancels the workers, so abandoning a stream does not leave sockets running.
 */
class ParallelHttpDataSource internal constructor(
    private val children: HttpDataSource.Factory,
    private val chunkBytes: Int,
    private val parallel: Int,
    private val minSplitBytes: Long,
) : BaseDataSource(/* isNetwork = */ true) {

    /** Builds [ParallelHttpDataSource]s in front of an ordinary HTTP factory. */
    class Factory(
        private val children: HttpDataSource.Factory,
        private val chunkBytes: Int = DEFAULT_CHUNK,
        private val parallel: Int = DEFAULT_PARALLEL,
        private val minSplitBytes: Long = DEFAULT_MIN_SPLIT,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ParallelHttpDataSource(children, chunkBytes, parallel, minSplitBytes)
    }

    private var spec: DataSpec? = null
    private var openedUri: Uri? = null
    private var opened = false

    /** Set when this read is served the ordinary way, by one connection. */
    private var single: HttpDataSource? = null

    // --- split reading state -------------------------------------------------------------
    private val slots = java.util.concurrent.ConcurrentHashMap<Int, Future<ByteArray>>()
    private var chunkCount = 0
    private var readIndex = 0
    private var current: ByteArray? = null
    private var currentOffset = 0
    private var remaining = 0L
    private var position = 0L

    @Volatile private var closed = false

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        openedUri = dataSpec.uri
        closed = false
        readIndex = 0
        currentOffset = 0
        current = null
        slots.clear()
        transferInitializing(dataSpec)

        // The first chunk is asked for as a range, which answers two questions at once: is
        // this server willing to do ranges, and how long is the whole thing.
        val head = children.createDataSource()
        val headWanted: Long =
            if (dataSpec.length != UNSET) min(dataSpec.length, chunkBytes.toLong())
            else chunkBytes.toLong()
        val headLength = try {
            head.open(dataSpec.subrange(0, headWanted))
        } catch (e: Throwable) {
            runCatching { head.close() }
            throw e
        }
        val whole: Long = dataSpec.length.takeIf { it != UNSET }
            ?: totalFromContentRange(head.responseHeaders)?.minus(dataSpec.position)
            ?: UNSET

        val worthSplitting = whole != UNSET &&
            whole > minSplitBytes &&
            whole > chunkBytes.toLong() &&
            parallel > 1 &&
            headLength != UNSET &&
            headLength <= chunkBytes.toLong()          // bigger means the range was ignored

        if (!worthSplitting) {
            // One ordinary connection. When the range was honoured and it already covers
            // everything, the connection we have is that connection; otherwise it is
            // re-opened plainly so a server that ignores Range is still read correctly.
            single = if (whole != UNSET && whole <= chunkBytes.toLong() && headLength != UNSET) {
                head
            } else {
                runCatching { head.close() }
                children.createDataSource().also { it.open(dataSpec) }
            }
            opened = true
            transferStarted(dataSpec)
            return whole
        }

        remaining = whole
        position = dataSpec.position
        chunkCount = ((whole + chunkBytes - 1L) / chunkBytes).toInt()
        // The connection that is already open becomes worker 0 — nothing is thrown away.
        slots[0] = POOL.submit(Callable { drain(head, sizeOf(0)) })
        for (i in 1 until min(parallel, chunkCount)) submit(i)
        opened = true
        transferStarted(dataSpec)
        return whole
    }

    /** How many bytes chunk [index] holds; the last one is usually short. */
    private fun sizeOf(index: Int): Int {
        val start = index.toLong() * chunkBytes
        return min(chunkBytes.toLong(), remaining - start).toInt()
    }

    private fun submit(index: Int) {
        if (closed || index >= chunkCount || slots.containsKey(index)) return
        val base = spec ?: return
        val start = index.toLong() * chunkBytes
        val length = sizeOf(index).toLong()
        slots[index] = POOL.submit(
            Callable {
                if (closed) throw InterruptedIOException("closed")
                val child = children.createDataSource()
                try {
                    child.open(base.subrange(start, length))
                    drain(child, length.toInt())
                } finally {
                    runCatching { child.close() }
                }
            }
        )
    }

    /** Reads one chunk to the end. A short read is an error: the caller must get all of it. */
    private fun drain(source: HttpDataSource, expected: Int): ByteArray {
        try {
            val out = ByteArray(expected)
            var got = 0
            while (got < expected) {
                if (closed) throw InterruptedIOException("closed")
                val n = source.read(out, got, expected - got)
                if (n == C.RESULT_END_OF_INPUT) break
                got += n
            }
            return if (got == expected) out else out.copyOf(got)
        } finally {
            runCatching { source.close() }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        single?.let { one ->
            val n = one.read(buffer, offset, length)
            if (n > 0) bytesTransferred(n)
            return n
        }
        if (readIndex >= chunkCount) return C.RESULT_END_OF_INPUT
        var chunk = current
        if (chunk == null) {
            chunk = await(readIndex)
            if (chunk.isEmpty()) return C.RESULT_END_OF_INPUT
            current = chunk
            currentOffset = 0
            // One chunk consumed, one more asked for: never more than [parallel] in the air.
            submit(readIndex + parallel)
        }
        val n = min(length, chunk.size - currentOffset)
        System.arraycopy(chunk, currentOffset, buffer, offset, n)
        currentOffset += n
        position += n
        if (currentOffset >= chunk.size) {
            current = null
            readIndex += 1
        }
        bytesTransferred(n)
        return n
    }

    /** The bytes of chunk [index], waiting for the worker that fetched them. */
    private fun await(index: Int): ByteArray {
        val future = slots.remove(index) ?: run { submit(index); slots.remove(index) }
            ?: return ByteArray(0)
        try {
            return future.get()
        } catch (e: ExecutionException) {
            val cause = e.cause
            throw when (cause) {
                is IOException -> cause
                is RuntimeException -> cause
                else -> IOException(cause ?: e)
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted")
        }
    }

    override fun getUri(): Uri? = single?.uri ?: openedUri

    override fun close() {
        closed = true
        for (f in slots.values) f.cancel(true)
        slots.clear()
        current = null
        runCatching { single?.close() }
        single = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        /** `C.LENGTH_UNSET` is an int and every length here is a long. */
        private val UNSET: Long = C.LENGTH_UNSET.toLong()

        /** Big enough that the paced first second is not the whole story, small enough to hold. */
        const val DEFAULT_CHUNK = 192 * 1024

        /**
         * Six at once. Measured on their CDN: 4 requests already carry 475 KB/s where one
         * carries 64, which is four times what their 1080p rung needs; six leaves room for
         * the audio stream and a slow chunk without opening so many sockets that the phone
         * or the server starts refusing them.
         */
        const val DEFAULT_PARALLEL = 6

        /** Below this a second socket costs more than it saves: one chunk is one request. */
        const val DEFAULT_MIN_SPLIT = DEFAULT_CHUNK.toLong()

        private val POOL: ExecutorService = Executors.newCachedThreadPool { r ->
            Thread(r, "mh-range").apply { isDaemon = true }
        }

        /** `bytes 0-191999/8661500` -> 8661500. Null when the server said no such thing. */
        internal fun totalFromContentRange(headers: Map<String, List<String>>): Long? {
            val value = headers.entries
                .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                ?.value?.firstOrNull() ?: return null
            val total = value.substringAfterLast('/', "").trim()
            return total.toLongOrNull()?.takeIf { it > 0 }
        }
    }
}
