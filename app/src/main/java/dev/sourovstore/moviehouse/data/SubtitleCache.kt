package dev.sourovstore.moviehouse.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Captions, fetched and kept as local files, because a caption must never be able to hold
 * up the picture.
 *
 * It used to be side-loaded straight off the network into the media pipeline, which meant
 * the caption host became part of playback: ExoPlayer merges a side-loaded text track with
 * the video, and until that text track loads the whole thing sits in STATE_BUFFERING. Two
 * things then went wrong at once, both measured live on 2026-08-22.
 *
 * First, every caption in the app was broken. SubDL meters downloads on the api_key, and
 * ours was spent: `dl.subdl.com` answered 429 `api_download_limit_exceeded` ("Free daily
 * download limit reached (50/day)") to all 20 titles tried, so the player was being handed
 * a 12 byte error page as a subtitle. Second, the hosts that were not rate limited are
 * refused our datacentre anyway: `dl.opensubtitles.org` answers a phone 200 with a 44 KB
 * SRT and answers the Worker with nothing.
 *
 * So the file is fetched here, on the handset, before it is ever shown to the player:
 * through our gateway first, which caches and understands zips and legacy code pages, and
 * straight from the source when the gateway comes back empty handed. It is written to the
 * cache directory and handed to the player as a `file://` URI, which cannot stall, cannot
 * 429 and cannot fail halfway through a film.
 */
object SubtitleCache {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val ready = HashMap<String, Uri>()
    private val failed = HashSet<String>()

    fun cached(sub: SubtitleTrack): Uri? = ready[key(sub)]
    fun hasFailed(sub: SubtitleTrack): Boolean = failed.contains(key(sub))

    private fun key(sub: SubtitleTrack) = if (sub.src.isNotBlank()) sub.src else sub.url

    /**
     * The local file for this caption, downloading it if this is the first time.
     *
     * Returns null when the caption genuinely cannot be had, and remembers that, so a
     * dead entry is never retried in a loop while someone is trying to watch something.
     * "Genuinely" is the point: only an entry that answered and was not a caption is
     * remembered as dead. A caption that failed on the network is left retryable, because
     * blacklisting it for the life of the process meant one lost connection turned every
     * caption for that title off until the app was restarted.
     */
    suspend fun ensure(context: Context, sub: SubtitleTrack): Uri? = withContext(Dispatchers.IO) {
        val k = key(sub)
        ready[k]?.let { return@withContext it }
        if (failed.contains(k)) return@withContext null

        val dir = File(context.cacheDir, "subs").apply { mkdirs() }
        val file = File(dir, k.hashCode().toString().replace("-", "n") + ".vtt")
        if (file.exists() && file.length() > 200) {
            val u = Uri.fromFile(file)
            ready[k] = u
            return@withContext u
        }

        // Our gateway first: it caches at the edge, unpacks zips and repairs the legacy
        // code pages that Arabic, Bengali and Cyrillic captions still ship in. Then the
        // source itself, for the hosts that refuse a datacentre but not a phone.
        val candidates = listOfNotNull(sub.url.takeIf { it.isNotBlank() }, sub.src.takeIf { it.isNotBlank() })
        // True only while every candidate has answered for itself: a caption is written off
        // for what it contained, never for a network or a disk that let us down.
        var answered = true
        for (u in candidates) {
            val fetched = catching("subtitle fetch") { fetchText(u) }
            if (fetched.isFailure) { answered = false; continue }
            val vtt = fetched.getOrNull()?.let { toVtt(it) } ?: continue
            // A caption that arrives and then cannot be written to the cache directory is
            // not a dead caption, and it used to be treated as one silently: the write sat
            // inside a runCatching whose failure went nowhere.
            val written = catching("subtitle write") { file.writeText(vtt); Uri.fromFile(file) }
            val uri = written.getOrNull()
            if (uri == null) { answered = false; continue }
            ready[k] = uri
            return@withContext uri
        }
        if (answered) failed.add(k)
        null
    }

    /**
     * The first caption in [list] for [language] that can actually be had.
     *
     * Measured across 20 titles: the first English entry the resolvers list is broken for
     * six of them, and for three of those the very next English entry is a complete
     * caption with thousands of cues. Stopping at the first one is the difference between
     * "this film has no subtitles" and "this film has subtitles".
     */
    suspend fun bestFor(context: Context, list: List<SubtitleTrack>, language: String, tries: Int = 4): Pair<Int, Uri>? {
        // Matched on the real ISO code, not on the first two letters of a display name:
        // "Bengali".take(2) is "be", which is Belarusian.
        val want = dev.sourovstore.moviehouse.ui.player.langBase(language)
        val order = list.withIndex()
            .filter { dev.sourovstore.moviehouse.ui.player.langBase(it.value.language) == want }
            .map { it.index }
        var spent = 0
        for (i in order) {
            if (spent >= tries) break
            spent += 1
            val uri = ensure(context, list[i]) ?: continue
            return i to uri
        }
        return null
    }

    private fun fetchText(url: String): String? {
        val req = Request.Builder().url(url)
            .header("User-Agent", "MovieHouse-Android")
            .header("Accept", "*/*")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.bytes() ?: return null
            if (body.size < 64) return null
            return decode(body)
        }
    }

    /**
     * Captions in the wild are rarely UTF-8. Strict UTF-8 first, then the code pages the
     * languages this app actually serves still ship in, so Arabic and Bengali read as
     * words rather than as question marks.
     */
    private fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8
        for (name in listOf("windows-1256", "windows-1251", "windows-1252", "ISO-8859-1")) {
            val cs = runCatching { charset(name) }.getOrNull() ?: continue
            val t = String(bytes, cs)
            if (!t.contains('\uFFFD')) return t
        }
        return utf8
    }

    /** WEBVTT, or null when what came back is not a caption at all. */
    fun toVtt(raw: String): String? {
        val text = raw.removePrefix("\uFEFF")
        if (!text.contains("-->")) return null
        if (text.trimStart().startsWith("WEBVTT")) return text
        val body = text
            .replace("\r", "")
            .lines()
            .joinToString("\n") { line ->
                val m = SRT_TIME.find(line)
                when {
                    m != null -> "${m.groupValues[1]}.${m.groupValues[2]} --> ${m.groupValues[3]}.${m.groupValues[4]}"
                    line.trim().toIntOrNull() != null -> ""
                    else -> line
                }
            }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (!body.contains("-->")) return null
        return "WEBVTT\n\n$body\n"
    }

    private val SRT_TIME =
        Regex("""^(\d{2}:\d{2}:\d{2})[,.](\d{3})\s*-->\s*(\d{2}:\d{2}:\d{2})[,.](\d{3})""")
}
