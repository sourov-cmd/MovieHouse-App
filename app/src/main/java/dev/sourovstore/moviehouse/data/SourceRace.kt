package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * The last word on which server to use, spoken from the phone.
 *
 * Why the phone has to have the last word, measured rather than assumed. On 2026-08-22
 * every source the gateway produced for eight titles, 240 of them, was replayed from an
 * ordinary host with the same URL and the same headers. 79 that the gateway's edge check
 * had recorded as dead served a real manifest or real video bytes: 26 aoneroom DASH links
 * the edge saw as HTTP 429, 39 HLS links the edge could not open at all, 9 more DASH, and
 * 5 MP4 rejected for the shape of their URL. Cloudflare's datacentre and a handset on a
 * mobile network are simply not the same client to these CDNs, and signed URLs expire
 * between the check and the tap.
 *
 * So the gateway ranks, and this settles it: many candidates contacted at once, first one
 * that returns real video bytes wins, and the losers stay in the list in a sensible order
 * because a phone can be wrong too and a list that shrinks is a list failover cannot walk.
 */
object SourceRace {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    data class Verdict(val url: String, val ok: Boolean, val ms: Int, val reason: String)

    /** What a probe actually found, so a mislabelled source is corrected, not discarded. */
    data class Probe(val verdict: Verdict, val container: String?)

    private const val WAVE = 8

    /**
     * Contact candidates in waves and return every source in the order it should be tried.
     *
     * Proven-here first, quickest first; then everything untouched in the gateway's order;
     * then the ones this phone could not reach. Nothing is ever removed, and the wave size
     * is capped because forty sockets at once turns healthy servers into timeouts.
     *
     * [budgetMs] is the whole race, not one probe: it returns as soon as a winner appears.
     */
    suspend fun order(sources: List<PlaySource>, limit: Int = 24, budgetMs: Long = 3500): List<PlaySource> {
        if (sources.size < 2) return sources
        val head = sources.take(limit)
        val found = probeUntilWinner(head, budgetMs)
        if (found.isEmpty()) return sources
        val byUrl = found.associateBy { it.url }
        val rank = { s: PlaySource ->
            val v = byUrl[s.url]
            when {
                v == null -> 1     // never contacted: keep the gateway's opinion of it
                v.ok -> 0          // this phone got real video out of it
                else -> 2          // this phone could not, but it stays in the list
            }
        }
        val index = sources.withIndex().associate { (i, s) -> s.url to i }
        return sources.sortedWith(
            compareBy({ rank(it) }, { byUrl[it.url]?.ms ?: Int.MAX_VALUE }, { index[it.url] ?: 0 })
        )
    }

    /**
     * Race in waves and stop the moment one candidate delivers real video bytes.
     *
     * The point is the tap, not the survey: as soon as something is proven playable there
     * is nothing to gain from holding the viewer while the rest of the list answers. The
     * verdicts already collected are returned with it, so the order behind the winner is
     * still informed.
     */
    private suspend fun probeUntilWinner(list: List<PlaySource>, budgetMs: Long): List<Verdict> {
        val out = ArrayList<Verdict>()
        val lock = Mutex()
        val winner = CompletableDeferred<Unit>()
        // The probes run in a scope of their own so the race can walk away from them the
        // instant it has an answer. Waiting for a slow candidate to finish losing is the
        // same wait as never having raced at all.
        val scope = CoroutineScope(currentCoroutineContext() + SupervisorJob())
        try {
            var i = 0
            while (i < list.size) {
                val wave = list.subList(i, minOf(i + WAVE, list.size))
                i += WAVE
                for (s in wave) {
                    scope.launch(Dispatchers.IO) {
                        val p = probe(s)
                        lock.withLock { out += p.verdict }
                        if (p.verdict.ok && !winner.isCompleted) winner.complete(Unit)
                    }
                }
                // Give this wave a moment to produce a winner before opening more sockets:
                // forty at once turns healthy servers into timeouts.
                if (withTimeoutOrNull(minOf(budgetMs, 1400L)) { winner.await() } != null) break
            }
            withTimeoutOrNull(budgetMs) { winner.await() }
        } finally {
            scope.cancel()
        }
        return lock.withLock { out.toList() }
    }

    suspend fun probeAll(list: List<PlaySource>): List<Verdict> = coroutineScope {
        list.map { s -> async(Dispatchers.IO) { probe(s).verdict } }.map { it.await() }
    }

    /** One candidate: does this phone, on this network, get real bytes from it right now. */
    suspend fun probe(s: PlaySource): Probe = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        try {
            val b = Request.Builder().url(s.url).header("Range", "bytes=0-65535")
            b.header(
                "User-Agent",
                s.headers.entries.firstOrNull { it.key.equals("user-agent", true) }?.value
                    ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
            )
            for ((k, v) in s.headers) if (!k.equals("user-agent", true) && !k.equals("host", true)) b.header(k, v)
            val call = client.newCall(b.build())
            // OkHttp's execute() does not watch the coroutine, so cancelling the race would
            // otherwise leave every losing socket open until its own timeout expired.
            val handle = currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
            @Suppress("UNUSED_VARIABLE") val keepAlive = handle
            call.execute().use { res ->
                val ms = (System.currentTimeMillis() - t0).toInt()
                if (res.code != 200 && res.code != 206) {
                    return@withContext Probe(Verdict(s.url, false, ms, "http-" + res.code), null)
                }
                val bytes = res.body?.byteStream()?.use { input ->
                    val buf = ByteArray(4096)
                    var n = 0
                    while (n < buf.size) {
                        val r = input.read(buf, n, buf.size - n)
                        if (r <= 0) break
                        n += r
                    }
                    buf.copyOf(n)
                } ?: ByteArray(0)
                val container = containerOf(bytes)
                val ok = container != null
                Probe(Verdict(s.url, ok, ms, if (ok) "media" else "not-media"), container)
            }
        } catch (e: CancellationException) {
            // A cancelled probe has found nothing, and calling that a dead source is a lie
            // that outlives the race: the verdict was being written into the ranking for
            // every loser the moment a winner appeared, and for every candidate still in
            // flight when the viewer left the page. Cancellation is not a verdict.
            throw e
        } catch (e: Throwable) {
            // The socket is closed from invokeOnCompletion above, so a cancelled race
            // arrives here as OkHttp's own "Canceled" IOException rather than as
            // CancellationException. Either way there is no verdict to record.
            currentCoroutineContext().ensureActive()
            Probe(Verdict(s.url, false, (System.currentTimeMillis() - t0).toInt(), e.javaClass.simpleName), null)
        }
    }

    /** What these bytes really are: "hls", "dash", "ss", "media", or null for not-video. */
    fun containerOf(b: ByteArray): String? {
        if (b.size < 8) return null
        val head = String(b, 0, minOf(b.size, 400), Charsets.ISO_8859_1)
        if (head.contains("Just a moment", true)) return null
        if (head.trimStart().startsWith("<!")) return null
        if (head.contains("#EXTM3U")) return "hls"
        if (head.contains("<MPD")) return "dash"
        if (head.contains("<SmoothStreamingMedia")) return "ss"
        return if (isMedia(b)) "media" else null
    }

    /** A playlist or a manifest, which is what a stream URL is supposed to answer with. */
    fun isManifest(b: ByteArray): Boolean {
        val c = containerOf(b)
        return c == "hls" || c == "dash" || c == "ss"
    }

    /**
     * Real video bytes. A 200 proves nothing on its own: these hosts answer an anti-bot
     * one pixel PNG, or an HTML page, with status 200.
     */
    fun isMedia(b: ByteArray): Boolean {
        if (b.size < 8) return false
        if (b[0] == 0x47.toByte()) return true                                   // MPEG-TS
        val tag = String(b, 4, 4, Charsets.ISO_8859_1)
        if (tag in setOf("ftyp", "styp", "moof", "sidx", "moov", "free", "skip", "mdat", "emsg")) return true
        if (b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()) return true
        if (b[0] == 0xFF.toByte() && (b[1].toInt() and 0xF0) == 0xF0) return true // ADTS
        if (b[0] == 'I'.code.toByte() && b[1] == 'D'.code.toByte() && b[2] == '3'.code.toByte()) return true
        return false
    }
}
