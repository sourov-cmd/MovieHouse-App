package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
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
    /**
     * The audio edition the viewer asked for, out of the name they tapped.
     * -------------------------------------------------------------------------
     * The owner's report, 2026-09-15: *"কিছু কিছুতে [Bengali], [Hindi] ইত্যাদি এরকম বলা
     * থাকলেও সেগুলো অন্য ভাষায় চলতেছে ... কখনো টাইটেল ধরেন Plain আছে কিন্তু Video চালু
     * করলে সেটা [Hindi],[Bengali],[Tamil] এমন হয়ে যাচ্ছে"*.
     *
     * This is why, and it was in this file. The origin keeps every dubbed edition as its
     * own subject and the app resolves them all at once so the audio menu is real — so the
     * list handed to [order] holds the Bengali file, the Hindi file and the original side
     * by side. The ordering then chose between them on reachability, origin and picture
     * shape and *never looked at which edition they were*, so the fastest one won and a
     * card marked [Bengali] could open in Hindi. Nothing was mislabelled: the wrong file
     * was simply first.
     *
     * A plain name means the original audio, which is the other half of his report: a
     * plain title must not open as a dub either.
     */
    fun wantedEdition(title: String): String {
        val tag = Regex("\\[([^\\]]+)\\]").findAll(title)
            .map { it.groupValues[1].trim().lowercase() }
            .firstOrNull { it !in FORMAT_TAGS }
        return tag ?: "original"
    }

    /** Print-quality markers describe the copy, not the audience: never an edition. */
    private val FORMAT_TAGS = setOf("cam", "hdcam", "ts", "hdts", "tc", "hdtc", "hq", "sd", "hd", "4k")

    /**
     * 0 for the edition that was asked for, 1 for anything else.
     *
     * Deliberately placed after reachability and before every preference: a viewer who
     * asked for Bengali would rather have Bengali at 720p than Hindi at 1080p, but would
     * rather have *something* than a Bengali server this phone cannot open — the owner's
     * "video must never stop" still wins over his "right language", because a stopped
     * picture is the worse failure and the audio menu is one tap away.
     */
    fun editionRank(s: PlaySource, want: String): Int {
        val label = s.label.lowercase()
        if (label.isBlank()) return 1
        if (want == "original") {
            return if (label.contains("original")) 0 else 1
        }
        return if (label.contains(want)) 0 else 1
    }

    suspend fun order(
        sources: List<PlaySource>, limit: Int = 24, budgetMs: Long = 3500,
        /** The edition the viewer asked for, from [wantedEdition]. Null means no preference. */
        want: String? = null,
    ): List<PlaySource> {
        if (sources.size < 2) return sources
        val head = sources.take(limit)
        val found = probeUntilWinner(head, budgetMs)
        // Nothing answered in the budget: the shape order still applies, because it is a
        // preference and not a measurement, and it is all there is to go on here.
        if (found.isEmpty()) return sources.sortedWith(
            compareBy(
                { want?.let { w -> editionRank(it, w) } ?: 0 },
                { deliveryRank(it) }, { originRank(it) }, { shapeRank(it) }, { -(it.height ?: 0) },
            )
        )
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
        // Reachability decides first — a server this phone could not open is not a better
        // pick for having a nicer shape. After that comes the owner's order (2026-09-12):
        // DASH with HEVC, then DASH, then HLS, then MP4, and the taller picture ahead of
        // the shorter one inside the same shape. That is why some titles used to open at
        // their worst quality: the list was left in whatever order it arrived, so a 480p
        // file that answered a few milliseconds sooner won the tap.
        /*
         * THE LANGUAGE THE ROW PROMISED COMES BEFORE THE SERVER THAT ANSWERED FIRST.
         * -------------------------------------------------------------------------
         * Measured on the lab handset 2026-09-26: `Unabomber` (a plain, original-audio
         * row) opened on “Filipino dub”, because reachability was the first key and the
         * Filipino copy happened to win the probe race. Failover already refuses to leave
         * the chosen edition (EditionLock); the FIRST pick must obey the same rule, or the
         * lock only preserves a language that was wrong to begin with. Reachability still
         * decides inside the edition, and the other editions remain in the list behind it,
         * so “something rather than nothing” is untouched.
         */
        return sources.sortedWith(
            compareBy(
                { want?.let { w -> editionRank(it, w) } ?: 0 },
                { rank(it) },
                { deliveryRank(it) },
                { originRank(it) },
                { shapeRank(it) },
                { -(it.height ?: 0) },
                { byUrl[it.url]?.ms ?: Int.MAX_VALUE },
                { index[it.url] ?: 0 },
            )
        )
    }

    /**
     * The origin library ahead of the sites that re-publish it, once reachability has had
     * its say.
     *
     * Deliberately placed *after* [rank] and before [shapeRank]. After reachability,
     * because a server this phone could not open is not a better pick for being closer to
     * the source — that would be the owner's "video must never stop" rule broken in the
     * name of a preference. Before shape, because that is what the preference is for: of
     * twenty episodes measured through the re-publishers on 2026-09-14 six had no working
     * server at all, and the origin had a 1080p HEVC copy of all six.
     */
    fun originRank(s: PlaySource): Int = if (s.origin) 0 else 1

    /**
     * WHICH DOOR OF THE ORIGIN'S CDN THIS COPY COMES THROUGH — AND HOW FAST IT IS
     * =========================================================================
     * THE OWNER, 2026-09-26: *“চলতে চলতেই লোডিং নেয় মানে আটকে আটকে চলে”*.
     *
     * The origin publishes the very same film through two DASH doors, and they are not
     * equally fast. Measured 2026-09-27, the same episode, the same minute, from this
     * sandbox AND from a Bangladeshi residential line:
     *
     *   sacdn.hakunaymatata.com/.../index_web.mpd   (what the gateway resolves)
     *       one connection: 379 Mbit/s here, 6.34 Mbit/s from Dhaka
     *   sbcdn5.hakunaymatata.com/.../index.mpd      (what the handset's own resolve gets)
     *       one connection: 0.52-0.76 Mbit/s, on twelve titles out of twelve,
     *       from both countries — their answer even names it: `cdnThrottleLevel: 1`
     *
     * The 1080p rung of those folders declares 1.6 Mbit/s, so the capped door cannot carry
     * it at all on one connection and the picture is pinned to 480p and stalls; the other
     * door carries it four times over. [LaneDataSource] lifts the capped door to 3-5
     * Mbit/s, but a door that needs no trick is still the better first pick, and that is
     * all this rank says. Everything is still in the list, so nothing is lost if the fast
     * door ever stops answering.
     *
     * WHY THIS SITS AHEAD OF [originRank] (measured 2026-09-27, and it had to be moved)
     * ---------------------------------------------------------------------------------
     * The fast door is not marked `origin` — the handset's own resolve is, the gateway's
     * is not — so with origin first, the capped copy won every single time: the lab
     * handset opened `Server 1 dash 1080p sbcdn5` on both runs of this build. Both doors
     * are the same library's own CDN (hakunaymatata), so “origin” is not what separates
     * them; how fast they deliver is, and that is the thing the viewer feels. Provenance
     * still decides everything this rank is blind to, which is every non-DASH source.
     */
    fun deliveryRank(s: PlaySource): Int {
        val t = s.type.lowercase()
        if (t != "dash" && t != "mpd") return 1
        val host = runCatching { java.net.URI(s.url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            host.startsWith("sacdn") -> 0
            host.startsWith("sbcdn") -> 2
            else -> 1
        }
    }

    /**
     * The owner's preference between shapes, lowest first: adaptive HEVC over DASH, then
     * any DASH, then HLS, then a progressive file.
     *
     * Measured reasons behind that order, not taste: DASH needs one round trip before the
     * first byte where HLS needs three (master, variant, segment — 2.35 to 5.59 s on this
     * app's own sources), an adaptive manifest can change rung mid-film where a file
     * cannot, and HEVC carries the same picture in fewer bytes, which is what a phone on a
     * mobile line runs out of first. A file still plays and still downloads, so it is kept
     * — just not chosen while something better is reachable.
     */
    fun shapeRank(s: PlaySource): Int {
        val t = s.type.lowercase()
        val hevc = (s.codec ?: "").lowercase().let { it.contains("hev") || it.contains("h265") || it.contains("hvc") }
        return when {
            t == "dash" && hevc -> 0
            t == "dash" -> 1
            t == "hls" || t == "m3u8" -> 2
            else -> 3
        }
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
        } catch (e: Throwable) {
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
