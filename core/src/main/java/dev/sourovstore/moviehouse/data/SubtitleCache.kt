package dev.sourovstore.moviehouse.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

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

    /** A viewer asking for this file again: forget that it failed earlier this visit. */
    fun retry(sub: SubtitleTrack) { failed.remove(key(sub)) }

    private fun key(sub: SubtitleTrack) = if (sub.src.isNotBlank()) sub.src else sub.url

    /**
     * The caption folder never grew smaller — every film watched left its .vtt files
     * behind for good (part of the owner's storage-footprint report, 2026-09-16). Kept to
     * 16 MB now, oldest files leaving first; the files being cached is a convenience, not
     * a promise, and a caption that was trimmed away is simply fetched again.
     */
    private const val MAX_DIR_BYTES = 16L * 1024 * 1024
    private fun trim(dir: File) {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_DIR_BYTES) break
            total -= f.length()
            f.delete()
        }
    }

    /**
     * The local file for this caption, downloading it if this is the first time.
     *
     * Returns null when the caption genuinely cannot be had, and remembers that, so a
     * dead entry is never retried in a loop while someone is trying to watch something.
     */
    suspend fun ensure(context: Context, sub: SubtitleTrack): Uri? = withContext(Dispatchers.IO) {
        val k = key(sub)
        ready[k]?.let { return@withContext it }
        if (failed.contains(k)) return@withContext null

        // A file from the viewer's own phone (fix round 5) is already a converted
        // caption on disk, in the app's own files folder where the cache trim can
        // never reach it. There is nothing to fetch: the file IS the caption, and
        // it attaches exactly as it did the day it was picked.
        if (sub.url.startsWith("file://")) {
            val f = runCatching { File(java.net.URI(sub.url)) }.getOrNull()
            if (f != null && f.exists() && f.length() > 0) {
                val u = Uri.fromFile(f)
                ready[k] = u
                return@withContext u
            }
            return@withContext null
        }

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
        for (u in candidates) {
            // A row of the "Download subtitle" list is not a file URL but a subtitle id,
            // turned into the file by OpenSubs (quota-free first; see OpenSubs.fetchText).
            val text = runCatching {
                if (OpenSubs.isOurs(u)) OpenSubs.fetchText(u) else fetchText(u)
            }.getOrNull() ?: continue
            val vtt = toVtt(text) ?: continue
            runCatching {
                file.writeText(vtt)
                trim(dir)
                val uri = Uri.fromFile(file)
                ready[k] = uri
                return@withContext uri
            }
        }
        failed.add(k)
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
            .header("Referer", "https://subdl.com/")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.bytes() ?: return null
            if (body.size < 64) return null
            // The gateway hands back a ready VTT, but the direct-source fallback (sub.src) is
            // usually a .zip straight from dl.subdl.com — which the phone CAN reach (200 with a
            // real archive) even when the Worker cannot (measured live 2026-08-29: the same zip
            // was 502 through the gateway and 200 to an ordinary client three times running).
            // So if what came back is a zip, unpack the first caption inside it here on the
            // handset. This makes captions work from the source alone, gateway or no gateway.
            val isZip = body.size > 4 &&
                body[0] == 0x50.toByte() && body[1] == 0x4B.toByte() &&
                (body[2] == 0x03.toByte() || body[2] == 0x05.toByte() || body[2] == 0x07.toByte())
            val bytes = if (isZip) firstSubtitleFromZip(body) ?: return null else body
            if (bytes.size < 64) return null
            return decode(bytes)
        }
    }

    /** Pull the first .srt/.vtt/.sub entry out of a subtitle archive, in the Worker's place. */
    private fun firstSubtitleFromZip(zipBytes: ByteArray): ByteArray? {
        return runCatching {
            ZipInputStream(zipBytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase()
                    // .srt/.vtt/.sub carry "-->" timing lines that toVtt() understands. .ass is
                    // skipped: toVtt() cannot read it and would only waste this entry.
                    if (!entry.isDirectory &&
                        (name.endsWith(".srt") || name.endsWith(".vtt") || name.endsWith(".sub"))
                    ) {
                        return@runCatching zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                null
            }
        }.getOrNull()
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
