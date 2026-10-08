package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * MovieHouse Library (2026-10-08): the catalog's second-source titles, next to MovieBox.
 * =============================================================================
 * The owner, 2026-10-08: *"আমাদের সবচেয়ে জরুরি কন্টেন্টগুলো তাদের দেওয়া ইউজারই যদি না থাকে তাহলে
 * website দিয়ে কি করবো"* — the titles MovieBox lists without a file (Pressure Cooker, Happily
 * Married) are what viewers leave over. The website's catalog (moviehouse.cyou, D1) already carries
 * them from a second source; the gateway serves them to the app through the routes it already
 * has (`/v1/title`, `/v1/season`, `/v1/play`) plus `/v1/lib/search`.
 *
 * IDENTITY. A Library title is an ordinary [Card] with [Card.source] `"lib"` and an id of
 * 2,000,000,000 or more. TMDB ids are small positives and MovieBox placeholders are negative
 * ([MovieBoxCards.idFor]), so nothing can mistake one for the other, and the pages that take a
 * TMDB id — the title page, the season list, the player's `Api.play` — take a Library id
 * unchanged. What they must not do is ask MovieBox about it by name: that is the mixing the
 * owner stopped on 2026-09-16 (one title's video under another's name), and [isLib] is the
 * check that keeps the MovieBox resolve out of it.
 *
 * NEVER MERGED. A Library row is never folded into a MovieBox row and never shown under the
 * MovieBox rows' heading: search draws it in its own "MovieHouse Library" section.
 */
object Lib {
    const val BASE = 2_000_000_000
    fun isLib(id: Int): Boolean = id >= BASE
}

/**
 * Opening a Library embed on this device.
 * =============================================================================
 * Measured 2026-10-08: the HLS hosts the source lists (luluvdo, vidhide) sign their `master.m3u8`
 * to the network that opened the embed page — a link resolved at the gateway's datacentre
 * answered 403 from every other network, and vidhide writes the `asn=` into it. So the gateway
 * hands those servers over as `type: "embed"` with the page URL, and the phone opens the page
 * itself: the link it gets back is signed for the phone's own network. The direct files
 * (multicloud, H.264/AAC) carry no such binding and arrive from the gateway already proven.
 *
 * The page carries the classic `eval(function(p,a,c,k,e,d)…)` packer; [unpack] undoes it and
 * [m3u8In] finds the playlist. The playlist is then opened once, with the Referer the host
 * expects (403 without it, measured), so a copy is only ever offered when it really answered.
 */
object LibEmbed {
    const val UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val PACKED = Regex(
        """eval\(function\(p,a,c,k,e,d\)[\s\S]*?\}\('([\s\S]*?)',(\d+),(\d+),'([^']*)'\.split\('\|'\)"""
    )
    private val M3U8 = Regex("""https?://[^"'\s]+\.m3u8[^"'\s]*""")
    private val RES = Regex("""RESOLUTION=(\d+)x(\d+)""")

    /** The packer undone, or null when the page carries none. Pure. */
    fun unpack(html: String): String? {
        val m = PACKED.find(html) ?: return null
        val p = m.groupValues[1]
        val a = m.groupValues[2].toInt()
        val c = m.groupValues[3].toInt()
        val k = m.groupValues[4].split('|')
        val digits = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        fun base(n0: Int): String {
            var n = n0
            val sb = StringBuilder()
            do { sb.insert(0, digits[n % a]); n /= a } while (n > 0)
            return sb.toString()
        }
        val dict = HashMap<String, String>(c * 2)
        for (i in 0 until c) {
            val w = base(i)
            dict[w] = k.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: w
        }
        return Regex("""\b\w+\b""").replace(p) { dict[it.value] ?: it.value }
    }

    /** The first HLS playlist named in a script, or null. Pure. */
    fun m3u8In(js: String?): String? = js?.let { M3U8.find(it)?.value }

    private fun originOf(url: String): String =
        runCatching { val u = java.net.URL(url); u.protocol + "://" + u.host + "/" }.getOrDefault(url)

    /**
     * One embed → the HLS copy the player opens, or null when the host did not answer.
     * The returned source keeps the embed's id, label and position in the sheet.
     */
    suspend fun resolve(embed: PlaySource): PlaySource? = withContext(Dispatchers.IO) {
        runCatching {
            val page = client.newCall(
                Request.Builder().url(embed.url).header("User-Agent", UA).header("Accept", "text/html,*/*").build()
            ).execute()
            val finalUrl = page.request.url.toString()
            val html = page.use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            if (html.isBlank()) return@runCatching null
            val m3u8 = m3u8In(unpack(html) ?: html) ?: return@runCatching null
            val referer = originOf(finalUrl)
            val headers = mapOf("Referer" to referer, "User-Agent" to UA)
            val master = client.newCall(
                Request.Builder().url(m3u8).header("User-Agent", UA).header("Referer", referer).header("Accept", "*/*").build()
            ).execute()
            val body = master.use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            if (!body.contains("#EXTM3U")) return@runCatching null
            val height = RES.findAll(body).map { it.groupValues[2].toInt() }.maxOrNull()
            embed.copy(
                type = "hls",
                url = m3u8,
                headers = headers,
                quality = if (height != null) "${height}p" else "Auto",
                height = height,
                verified = true,
                ok = true,
                depth = "manifest",
                edgeBlind = false,
                via = "device",
            )
        }.getOrNull()
    }

    /**
     * Every `embed` in the gateway's list opened side by side (at most [budgetMs]); the files
     * that came proven are kept as they are, **in the gateway's order** (it puts the copy a phone
     * plays best first: 720p, then 1080p, then 480p — a data-friendly default the viewer can
     * change in the quality menu), then the HLS copies. The files are proven to the bytes and
     * need no Referer, so they are what the Play tap waits on least, and the download sheet can
     * save them. An embed that did not answer is dropped. Since 2026-10-09 the Library's files
     * are all direct (our own index), so the embed path is kept only for an older gateway.
     */
    suspend fun resolveAll(sources: List<PlaySource>, budgetMs: Long = 9_000): List<PlaySource> {
        val files = sources.filter { it.type != "embed" }
        val embeds = sources.filter { it.type == "embed" }
        val resolved: List<PlaySource> = if (embeds.isEmpty()) emptyList() else
            coroutineScope {
                embeds.map { e -> async { withTimeoutOrNull(budgetMs) { resolve(e) } } }.map { it.await() }
            }.filterNotNull()
        return files + resolved.sortedByDescending { it.height ?: 0 }
    }
}
