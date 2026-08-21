package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * The last word on which server to use, spoken from the phone.
 *
 * The gateway measures from Cloudflare's datacentre. That is the right place to rank
 * candidates, and the wrong place to make the final decision: measured live on
 * 2026-08-21, Redflix's proxy answers a datacentre with Cloudflare's "Just a moment"
 * challenge and hanerix answers 403, while both are ordinary hosts to a phone on a mobile
 * network. Signed CloudFront URLs also expire between the check and the tap.
 *
 * So the gateway hands over a short `race` list and the device settles it: a few range
 * requests in parallel, first real video bytes wins, and the result is reported back so
 * the ranking learns which hosts real viewers can actually reach.
 */
object SourceRace {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    data class Verdict(val url: String, val ok: Boolean, val ms: Int, val reason: String)

    /**
     * Contact up to [limit] candidates at once and return them in the order they should be
     * tried: everything that answered with a real manifest or real video first, quickest
     * first, then everything else in the order the gateway gave.
     *
     * This costs a few hundred milliseconds and only ever reorders. It never removes a
     * server, because a phone can be wrong too, and a list that shrinks is a list failover
     * cannot walk.
     */
    suspend fun order(sources: List<PlaySource>, limit: Int = 4): List<PlaySource> {
        val head = sources.filter { it.ok != false }.take(limit)
        if (head.size < 2) return sources
        val verdicts = probeAll(head)
        val byUrl = verdicts.associateBy { it.url }
        val rank = { s: PlaySource ->
            val v = byUrl[s.url]
            when {
                v == null -> 1
                v.ok -> 0
                else -> 2
            }
        }
        return sources.sortedWith(
            compareBy({ rank(it) }, { byUrl[it.url]?.ms ?: Int.MAX_VALUE }, { sources.indexOf(it) })
        )
    }

    suspend fun probeAll(list: List<PlaySource>): List<Verdict> = coroutineScope {
        list.map { s -> async(Dispatchers.IO) { probe(s) } }.map { it.await() }
    }

    /** One candidate: does this phone, on this network, get real bytes from it right now. */
    suspend fun probe(s: PlaySource): Verdict = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        try {
            val b = Request.Builder().url(s.url).header("Range", "bytes=0-65535")
            b.header("User-Agent", s.headers.entries.firstOrNull { it.key.equals("user-agent", true) }?.value
                ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            for ((k, v) in s.headers) if (!k.equals("user-agent", true) && !k.equals("host", true)) b.header(k, v)
            client.newCall(b.build()).execute().use { res ->
                val ms = (System.currentTimeMillis() - t0).toInt()
                if (res.code != 200 && res.code != 206) return@withContext Verdict(s.url, false, ms, "http-" + res.code)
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
                val ok = isManifest(bytes) || isMedia(bytes)
                Verdict(s.url, ok, ms, if (ok) "media" else "not-media")
            }
        } catch (e: Throwable) {
            Verdict(s.url, false, (System.currentTimeMillis() - t0).toInt(), e.javaClass.simpleName)
        }
    }

    /** A playlist or a manifest, which is what a stream URL is supposed to answer with. */
    fun isManifest(b: ByteArray): Boolean {
        if (b.size < 7) return false
        val head = String(b, 0, minOf(b.size, 400), Charsets.ISO_8859_1)
        if (head.contains("Just a moment", true) || head.trimStart().startsWith("<!")) return false
        return head.contains("#EXTM3U") || head.contains("<MPD") || head.contains("<SmoothStreamingMedia")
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
