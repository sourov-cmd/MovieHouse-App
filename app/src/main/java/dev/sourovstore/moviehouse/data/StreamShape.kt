package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * What a stream really carries, read off its own manifest.
 * =============================================================================
 * Why this file exists at all: the sheet's labels are a provider's *claim*, and a claim is
 * not a measurement. Measured against the live gateway on 2026-09-09 for one title, the
 * source labelled "Beta - Arabic sub" carries an audio track tagged `und`, and the one
 * labelled "Epsilon - Portuguese" carries `und` too — while "Alpha - English" really is
 * `eng`, "Delta - Hindi" really is `hin` and "Gamma - French dub" really is `fre`. So a
 * language is only ever offered to a viewer when the manifest itself states it.
 *
 * A DASH manifest states its audio in `<AdaptationSet contentType="audio" lang="hin">`,
 * an HLS master in `#EXT-X-MEDIA:TYPE=AUDIO,LANGUAGE="hi"`. Both are a few kilobytes, so
 * reading them costs a viewer nothing noticeable and is the only honest way to fill an
 * audio menu before playback has even started.
 *
 * Nothing here invents a language. A stream that does not say what it carries comes back
 * with an empty audio list, and the app then leaves it out of the audio menu instead of
 * guessing from a file name.
 */

/** One audio track a manifest declares. `lang` is exactly the tag the manifest used. */
data class StreamAudio(
    val lang: String,
    val label: String? = null,
    val channels: Int? = null,
    val codec: String? = null,
    val isDefault: Boolean = false,
)

/** One picture size a manifest declares, with the bitrate it declares for it. */
data class StreamVideo(
    val height: Int,
    val width: Int? = null,
    val bitrate: Long? = null,
    val codec: String? = null,
)

/** How a manifest was read. `HLS_MEDIA` is a bare playlist: one muxed track, no menu. */
enum class StreamKind { DASH, HLS_MASTER, HLS_MEDIA, UNKNOWN }

/**
 * The measured shape of one source: what audio it carries and what sizes it offers.
 *
 * `durationSec` is only set when the manifest states it (DASH does, HLS's
 * `#EXT-X-ENDLIST` playlists can be summed), and it is used for nothing but working out
 * roughly how big a download will be.
 */
data class StreamShape(
    val kind: StreamKind,
    val audio: List<StreamAudio> = emptyList(),
    val video: List<StreamVideo> = emptyList(),
    val durationSec: Int? = null,
) {
    /** Languages this stream genuinely states, minus the ones that state nothing. */
    val statedLanguages: List<String>
        get() = audio.map { it.lang }.filter { it.isNotBlank() && !it.equals("und", true) && !it.equals("mul", true) }

    val heights: List<Int> get() = video.map { it.height }.distinct().sortedDescending()
}

/** `PT3H21M18.1S` → seconds. Returns null rather than a wrong number. */
internal fun parseIsoDuration(v: String?): Int? {
    val raw = v?.trim().orEmpty()
    if (!raw.startsWith("PT")) return null
    val m = Regex("""PT(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?""").matchEntire(raw)
        ?: return null
    val h = m.groupValues[1].toDoubleOrNull() ?: 0.0
    val min = m.groupValues[2].toDoubleOrNull() ?: 0.0
    val s = m.groupValues[3].toDoubleOrNull() ?: 0.0
    val total = h * 3600 + min * 60 + s
    return if (total <= 0.0) null else total.toInt()
}

private fun attr(tag: String, name: String): String? =
    Regex("""\b$name="([^"]*)"""").find(tag)?.groupValues?.get(1)

/** Reads a DASH manifest. Audio and video are taken from the AdaptationSets themselves. */
fun parseMpd(text: String): StreamShape {
    val audio = ArrayList<StreamAudio>()
    val video = ArrayList<StreamVideo>()
    for (set in Regex("""<AdaptationSet\b.*?</AdaptationSet>""", RegexOption.DOT_MATCHES_ALL).findAll(text)) {
        val block = set.value
        val head = block.substring(0, block.indexOf('>') + 1)
        val contentType = attr(head, "contentType") ?: ""
        val setMime = attr(head, "mimeType") ?: ""
        val isAudio = contentType.equals("audio", true) || setMime.startsWith("audio") ||
            (contentType.isBlank() && setMime.isBlank() && block.contains("mimeType=\"audio"))
        val isVideo = contentType.equals("video", true) || setMime.startsWith("video") ||
            (contentType.isBlank() && setMime.isBlank() && block.contains("mimeType=\"video"))
        if (isAudio) {
            val lang = attr(head, "lang").orEmpty()
            val label = Regex("""<Label[^>]*>([^<]+)</Label>""").find(block)?.groupValues?.get(1)?.trim()
            val role = Regex("""<Role[^>]*value="([^"]+)"""").find(block)?.groupValues?.get(1)
            val rep = Regex("""<Representation\b[^>]*>""").find(block)?.value.orEmpty()
            val channels = Regex("""AudioChannelConfiguration[^>]*value="(\d+)"""")
                .find(block)?.groupValues?.get(1)?.toIntOrNull()
            audio.add(
                StreamAudio(
                    lang = lang,
                    label = label,
                    channels = channels,
                    codec = attr(rep, "codecs") ?: attr(head, "codecs"),
                    isDefault = role.equals("main", true),
                )
            )
        }
        if (isVideo) {
            for (rep in Regex("""<Representation\b[^>]*>""").findAll(block)) {
                val r = rep.value
                val h = attr(r, "height")?.toIntOrNull() ?: continue
                video.add(
                    StreamVideo(
                        height = h,
                        width = attr(r, "width")?.toIntOrNull(),
                        bitrate = attr(r, "bandwidth")?.toLongOrNull(),
                        codec = attr(r, "codecs") ?: attr(head, "codecs"),
                    )
                )
            }
        }
    }
    return StreamShape(
        kind = StreamKind.DASH,
        audio = audio,
        video = video.sortedByDescending { it.height },
        durationSec = parseIsoDuration(Regex("""mediaPresentationDuration="([^"]+)"""").find(text)?.groupValues?.get(1)),
    )
}

/**
 * Reads an HLS playlist.
 *
 * A master lists its audio renditions as `#EXT-X-MEDIA` lines — measured on the live sheet
 * 2026-09-09, one source really does carry `hi` and `en` side by side in one stream, which
 * is exactly the case a viewer expects an audio button for. A media playlist (no
 * `#EXT-X-STREAM-INF`) carries one muxed track and says nothing about its language, so it
 * comes back with no audio and never claims one.
 */
fun parseHlsPlaylist(text: String): StreamShape {
    val isMaster = text.contains("#EXT-X-STREAM-INF")
    if (!isMaster) {
        val secs = Regex("""#EXTINF:\s*([0-9.]+)""").findAll(text)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.sum()
        return StreamShape(
            kind = StreamKind.HLS_MEDIA,
            durationSec = if (secs > 0) secs.toInt() else null,
        )
    }
    val audio = ArrayList<StreamAudio>()
    for (line in text.lineSequence()) {
        if (!line.startsWith("#EXT-X-MEDIA:") || !line.contains("TYPE=AUDIO")) continue
        fun a(name: String): String? =
            Regex("""$name=(?:"([^"]*)"|([^,\s]*))""").find(line)?.let { m ->
                (m.groupValues[1].takeIf { it.isNotEmpty() } ?: m.groupValues[2]).trim().ifBlank { null }
            }
        audio.add(
            StreamAudio(
                lang = a("LANGUAGE").orEmpty(),
                label = a("NAME"),
                channels = a("CHANNELS")?.substringBefore('/')?.toIntOrNull(),
                codec = null,
                isDefault = a("DEFAULT").equals("YES", true),
            )
        )
    }
    val video = ArrayList<StreamVideo>()
    val lines = text.lines()
    for (i in lines.indices) {
        val l = lines[i]
        if (!l.startsWith("#EXT-X-STREAM-INF")) continue
        val res = Regex("""RESOLUTION=(\d+)x(\d+)""").find(l)
        val h = res?.groupValues?.get(2)?.toIntOrNull() ?: continue
        video.add(
            StreamVideo(
                height = h,
                width = res.groupValues[1].toIntOrNull(),
                bitrate = Regex("""\bBANDWIDTH=(\d+)""").find(l)?.groupValues?.get(1)?.toLongOrNull(),
                codec = Regex("""CODECS="([^"]+)"""").find(l)?.groupValues?.get(1),
            )
        )
    }
    return StreamShape(
        kind = StreamKind.HLS_MASTER,
        audio = audio,
        video = video.sortedByDescending { it.height },
    )
}

/** Routes a downloaded manifest to the right reader by what the bytes actually are. */
fun parseManifest(body: String): StreamShape = when {
    body.contains("<MPD") -> parseMpd(body)
    body.trimStart().startsWith("#EXTM3U") -> parseHlsPlaylist(body)
    else -> StreamShape(StreamKind.UNKNOWN)
}

/**
 * Fetches and measures one source's manifest, mirrors included.
 *
 * The direct CDN URL is tried first and its mirrors after it, because a host that refuses
 * one network answers another — measured 2026-09-09: hanerix.com answered 403 directly and
 * 200 through the relay, and the relayed manifest is the one that revealed two real audio
 * languages. Failure is never an exception: a source we could not read simply has no
 * measured shape, and the app leaves it out of the audio menu.
 */
object StreamProbe {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val cache = java.util.concurrent.ConcurrentHashMap<String, StreamShape>()

    /** Only manifests are worth reading; a progressive file states nothing up front. */
    fun readable(src: PlaySource): Boolean =
        (src.type.lowercase() in setOf("hls", "m3u8", "dash", "mpd"))

    fun cached(src: PlaySource): StreamShape? = cache[src.url]

    suspend fun measure(src: PlaySource): StreamShape? = withContext(Dispatchers.IO) {
        cache[src.url]?.let { return@withContext it }
        if (!readable(src)) return@withContext null
        val urls = listOf(src.url) + src.mirrors.take(2)
        for (u in urls) {
            if (u.isBlank()) continue
            val shape = runCatching {
                val b = Request.Builder().url(u)
                    .header("User-Agent", src.headers.entries
                        .firstOrNull { it.key.equals("user-agent", true) }?.value
                        ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
                src.headers.forEach { (k, v) ->
                    if (!k.equals("user-agent", true) && v.isNotBlank()) b.header(k, v)
                }
                client.newCall(b.build()).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val body = res.body.string()
                    if (body.length > 4_000_000) return@runCatching null
                    parseManifest(body)
                }
            }.getOrNull()
            if (shape != null && shape.kind != StreamKind.UNKNOWN) {
                cache[src.url] = shape
                return@withContext shape
            }
        }
        null
    }

    /** Only for tests: the cache must not leak one title's measurements into another's. */
    fun clearCache() = cache.clear()
}
