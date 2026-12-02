package dev.sourovstore.moviehouse.ui.player

import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import kotlin.math.abs

/**
 * Everything the player needs to know about a stream before it opens it.
 *
 * The single biggest reason a server that the gateway had proved playable still refused
 * to play in the app: Media3 works out what a URL contains from the file extension in the
 * path, and these sources almost never have one. `.../m3u8-proxy?url=...` and
 * `.../hlsproxy?embed=...` both end in a path segment with no dot, so Media3 fell back to
 * the progressive extractor, which cannot read an HLS playlist, and threw
 * UnrecognizedInputFormatException. DASH survived only because its URL happens to end in
 * `.mpd`. That is exactly the pattern reported: DASH and HEVC DASH played, HLS and MP4
 * did not.
 *
 * So the container is now stated outright, from what the gateway measured the bytes to
 * be, and if that is ever wrong the player walks the remaining containers before it
 * blames the server (R-P2, R-P11).
 */
const val PLAYER_UA =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

/**
 * The warm wash of Night Mode (owner design round, 2026-12-02): one colour, defined
 * once here in core, drawn over the picture — and under every control and caption —
 * by the phone's small and full players and by the TV, so the film looks the same
 * wherever it is playing. Core has no compose-ui artifact, so this is the raw ARGB
 * value (0xFFFF9E2C at 13% alpha = 33/255) and each UI site turns it into a Color.
 */
const val NightWashArgb: Long = 0x21FF9E2C

fun declaredMime(type: String?, mime: String?): String? {
    if (!mime.isNullOrBlank()) return mime
    return when ((type ?: "").lowercase()) {
        "hls", "m3u8" -> MimeTypes.APPLICATION_M3U8
        "dash", "mpd" -> MimeTypes.APPLICATION_MPD
        "ss", "smoothstreaming" -> MimeTypes.APPLICATION_SS
        // MKV and WebM are Matroska, not MP4. Handing Media3 VIDEO_MP4 for a .mkv forces the
        // Mp4Extractor, which cannot read a Matroska container, so a perfectly good 4K MKV
        // (FebBox's whole 4K family is MKV) threw UnrecognizedInputFormat and "would not
        // play" even when hand-picked. The correct mime routes it to the MatroskaExtractor,
        // which reads HEVC/HDR/DV tracks. The container ladder still covers a mislabel.
        "mkv", "matroska" -> MimeTypes.VIDEO_MATROSKA
        "webm" -> MimeTypes.VIDEO_WEBM
        "mp4", "m4v", "progressive", "file" -> MimeTypes.VIDEO_MP4
        else -> null
    }
}

/**
 * Ordered list of containers to try for one URL. The first is what the server said it is;
 * the rest are the only other things it could possibly be. A wrong label costs one extra
 * prepare instead of costing the viewer the whole server.
 */
fun containerLadder(type: String?, mime: String?): List<String?> =
    (listOf(
        declaredMime(type, mime),
        MimeTypes.APPLICATION_M3U8,
        MimeTypes.APPLICATION_MPD,
        MimeTypes.VIDEO_MATROSKA,
        MimeTypes.VIDEO_MP4,
        null,
    )).distinct()

/**
 * The CDNs behind these sources check Referer, Origin and signed Cookies. A browser can
 * never send them cross-origin, which is why the web player needs a proxy at all; a
 * native app can, so the app talks to the CDN directly. A source that carries its own
 * User-Agent keeps it: overriding it is what some hosts key their signature on.
 */
fun httpFactory(headers: Map<String, String>): DefaultHttpDataSource.Factory {
    val clean = headers.filterKeys { k ->
        !k.equals("host", true) && !k.equals("content-length", true) && !k.equals("accept-encoding", true)
    }
    val ua = clean.entries.firstOrNull { it.key.equals("user-agent", true) }?.value ?: PLAYER_UA
    val rest = clean.filterKeys { !it.equals("user-agent", true) }
    return DefaultHttpDataSource.Factory()
        .setUserAgent(ua)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(12_000)
        .setReadTimeoutMs(20_000)
        .apply { if (rest.isNotEmpty()) setDefaultRequestProperties(rest) }
}

/**
 * The factory the player actually reads bytes through.
 *
 * Identical to [httpFactory] for every source in the app except the origin's signed DASH
 * folders, which cap a single connection at about half a megabit — measured 2026-09-27 on
 * three titles, from two countries (see [dev.sourovstore.moviehouse.data.LaneDataSource]).
 * Those are fetched in several byte ranges at once, which is the only thing that lets the
 * 1080p rung (1.6 Mbit/s) arrive at all.
 */
fun streamFactory(headers: Map<String, String>): androidx.media3.datasource.DataSource.Factory =
    dev.sourovstore.moviehouse.data.LaneDataSource.Factory(httpFactory(headers))

/**
 * A copy whose host ignores Range (the gateway marks it `reason = "no-range"`): the MovieHouse Library's
 * Google-Drive copies, measured 2026-10-10 — a ranged GET is answered 200 with the whole file.
 */
fun isUnranged(reason: String?): Boolean = reason == "no-range"

/**
 * Where to start a source: the saved position when there is one, else past the uploader's spoken
 * opening ([PlaySource.startMs], at most 15 s), else 0. An unranged copy is never seeked (it would
 * read the file again from byte 0), so it starts at 0.
 */
fun startPosition(resume: Long, startMs: Long, reason: String?): Long = when {
    resume > 3000 -> resume
    startMs in 1..15_000 && !isUnranged(reason) -> startMs
    else -> 0L
}

/**
 * The extractors for one source. For an unranged copy the Matroska index (Cues) is NOT fetched: in these
 * files it sits at the very end (byte 1,120,466,125 of 1,120,534,484 in the file measured), and with no Range
 * the player would have to read the whole film before the first frame. Without it the film starts at once and
 * plays to the end; it cannot be seeked, which is the price of a host that does not do ranges.
 */
fun extractorsFor(reason: String?): ExtractorsFactory =
    if (isUnranged(reason)) DefaultExtractorsFactory().setMatroskaExtractorFlags(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
    else DefaultExtractorsFactory()

/** True when the failure is the container being read the wrong way, not the server dying. */
fun isContainerProblem(code: Int): Boolean = code in 3001..3004

/** How the picture is fitted to the screen. */
enum class PictureFit { FIT, ZOOM, CROP }

/**
 * Which side of the picture is matched to the screen.
 *
 * FIT must never cut anything off: a film wider than the screen is matched by width with
 * black above and below, and a film narrower than the screen is matched by height with
 * black at the sides. Matching by width in both cases, which is what the player used to
 * do, cuts the top and bottom off anything squarer than the screen.
 *
 * ZOOM is the deliberate opposite: fill the screen and accept that the overflowing side
 * runs off the edge. CROP hands the same job to the surface.
 */
fun fitByWidth(videoAspect: Float, screenAspect: Float, fit: PictureFit): Boolean = when (fit) {
    PictureFit.FIT -> videoAspect >= screenAspect
    PictureFit.ZOOM -> videoAspect < screenAspect
    PictureFit.CROP -> true
}

/** True when this combination shows the whole frame with nothing cut off. */
fun showsWholeFrame(videoAspect: Float, screenAspect: Float, fit: PictureFit): Boolean =
    fit == PictureFit.FIT || abs(videoAspect - screenAspect) < 0.001f
