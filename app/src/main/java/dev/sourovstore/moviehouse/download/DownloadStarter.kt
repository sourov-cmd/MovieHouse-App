package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.declaredMime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.coroutines.resume

/**
 * Reads a stream's real tracks, then downloads exactly the ones the viewer chose.
 * =============================================================================
 * This is the piece that makes "no fake downloads" true rather than promised. Media3's
 * [DownloadHelper] opens the manifest or the container, reports the tracks that are really
 * in it, and — crucially — writes the chosen tracks into the `DownloadRequest` as stream
 * keys. From then on the engine can only fetch those representations, and the offline
 * player is handed the same request back, so the file that plays is the file that was asked
 * for. There is no place left in the chain where 1080p could quietly become 480p.
 *
 * Tracks are selected by explicit override, not by a "max height" hint: a hint lets the
 * track selector pick something else for its own reasons, an override names the exact
 * representation the viewer tapped.
 */
@UnstableApi
object DownloadStarter {

    /**
     * A SINGLE FILE IS NEVER HANDED TO [DownloadHelper] AGAIN (owner, 2026-09-22)
     * =============================================================================
     * *"আর ভাই এখানে ডাউনলোড দিলে আগেরমতো করে নোটিফিকেশনও দেখাচ্ছে না আর Download Option এও দেখায় না
     * মানে এককথায় মনে হয় ডাউনলোডই হয় না"* — and he was exactly right: nothing was downloading.
     *
     * Read in the Media3 **1.11.0** source this app builds against (`DownloadHelper.java`, the
     * assertion at lines 632-636 and its definition at 1133-1137): `getTracks()` calls
     * `assertPreparedWithNonProgressiveSourceAndTracksSelected()`, which throws unless the helper
     * was prepared in `MODE_PREPARE_NON_PROGRESSIVE_SOURCE_AND_SELECT_TRACKS`. A plain `.mp4` is a
     * `ProgressiveMediaSource`, so for every MovieBox download file that call throws — and the
     * `runCatching` around it turned the throw into `null`, [open] returned null, the sheet's
     * `?: continue` skipped the entry, and the result was precisely what he filmed: no foreground
     * service, no notification, nothing in Downloads, no error either.
     *
     * A progressive file has no track selection to make — it is one video and one audio track in
     * one container — so it does not need the helper at all: the whole file IS the download. It
     * gets a `DownloadRequest` built here, with a stable `customCacheKey` (these URLs are signed
     * and expire, and without a stable key a refreshed URL would restart the film from zero) and
     * with its headers registered so the CDN answers the engine as well as the player.
     * DownloadHelper stays where it belongs: DASH and HLS, where choosing a representation is real.
     */
    fun progressiveFile(type: String, mime: String?, url: String): Boolean {
        val t = type.lowercase()
        if (t == "dash" || t == "hls" || t == "mpd" || t == "m3u8") return false
        val m = mime.orEmpty().lowercase()
        if (m.contains("dash") || m.contains("mpegurl")) return false
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (path.endsWith(".mpd") || path.endsWith(".m3u8")) return false
        if (t == "mp4" || t == "progressive" || t == "file") return true
        if (m == "video/mp4" || m == "video/webm" || m == "video/x-matroska") return true
        return path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".mkv") || path.endsWith(".webm")
    }

    /** [progressiveFile] for a source as the sheet holds it. */
    fun progressiveFile(src: PlaySource): Boolean = progressiveFile(src.type, src.mime, src.url)

    /**
     * Queues one whole file, and says whether the engine took it.
     *
     * Returns the request on success and null on failure, so the sheet can tell the viewer which
     * episode did not start instead of closing as if everything had (his other report: the sheet
     * closed and nothing was ever downloaded).
     */
    suspend fun startFile(
        context: Context,
        src: PlaySource,
        meta: DownloadMeta,
        id: String,
    ): DownloadRequest? = withContext(Dispatchers.Main) {
        runCatching {
            Downloads.init(context)
            Downloads.registerHeaders(src.url, src.headers)
            src.mirrors.forEach { Downloads.registerHeaders(it, src.headers) }
            val request = DownloadRequest.Builder(id, android.net.Uri.parse(src.url))
                .setMimeType(declaredMime(src.type, src.mime) ?: androidx.media3.common.MimeTypes.VIDEO_MP4)
                .setData(meta.toBytes())
                .setCustomCacheKey(id)
                .build()
            Downloads.add(context, request)
            request
        }.getOrNull()
    }

    class Prepared(
        val helper: DownloadHelper,
        val tracks: Tracks,
        val plan: DownloadPlan,
        val source: PlaySource,
    ) {
        fun release() = runCatching { helper.release() }
    }

    /**
     * Opens a source and measures it. Returns null when the source cannot be read at all,
     * which is an answer in itself: the caller then tries the next server rather than
     * showing a download button that would fail on tap.
     */
    suspend fun open(context: Context, src: PlaySource, durationSec: Int, timeoutMs: Long = 25_000): Prepared? =
        withContext(Dispatchers.Main) {
            Downloads.init(context)
            Downloads.registerHeaders(src.url, src.headers)
            src.mirrors.forEach { Downloads.registerHeaders(it, src.headers) }
            val item = MediaItem.Builder().setUri(src.url).apply {
                declaredMime(src.type, src.mime)?.let { setMimeType(it) }
            }.build()
            val helper = DownloadHelper.forMediaItem(
                context,
                item,
                DefaultRenderersFactory(context),
                Downloads.upstreamFactory(),
            )
            val ok = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    helper.prepare(object : DownloadHelper.Callback {
                        // Media3 hands the callback a second argument as well (whether the
                        // media turned out to be a single-window timeline); it changes nothing
                        // here, because the tracks are read from the helper either way.
                        override fun onPrepared(h: DownloadHelper, singleWindow: Boolean) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onPrepareError(h: DownloadHelper, e: IOException) {
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                }
            }
            if (ok != true) {
                runCatching { helper.release() }
                return@withContext null
            }
            val tracks = runCatching { helper.getTracks(0) }.getOrNull()
            if (tracks == null) {
                runCatching { helper.release() }
                return@withContext null
            }
            Prepared(helper, tracks, planFromTracks(tracks, durationSec), src)
        }

    /**
     * Builds the download request for one exact quality and one exact audio track.
     *
     * A stable id is used on purpose: asking for the same film, same quality, same language
     * twice is the same download, not a second copy of it.
     */
    suspend fun start(
        context: Context,
        prepared: Prepared,
        quality: QualityChoice?,
        audio: AudioChoice?,
        meta: DownloadMeta,
        id: String,
    ): DownloadRequest? = withContext(Dispatchers.Main) {
        val helper = prepared.helper
        val groups = prepared.tracks.groups
        runCatching {
            helper.clearTrackSelections(0)
            val b = TrackSelectionParameters.Builder()
            quality?.let { q ->
                groups.getOrNull(q.groupIndex)?.let { g ->
                    b.addOverride(TrackSelectionOverride(g.mediaTrackGroup, listOf(q.trackIndex)))
                }
            }
            audio?.let { a ->
                groups.getOrNull(a.groupIndex)?.let { g ->
                    b.addOverride(TrackSelectionOverride(g.mediaTrackGroup, listOf(a.trackIndex)))
                }
            }
            helper.addTrackSelection(0, b.build())
            val base = helper.getDownloadRequest(id, meta.toBytes())
            // A single file has no stream keys to pin, so it gets a stable cache key instead:
            // these URLs are signed and expire, and without a stable key a refreshed URL
            // would start the same film again from zero instead of carrying on.
            val request = if (base.streamKeys.isEmpty()) {
                DownloadRequest.Builder(id, base.uri)
                    .setMimeType(base.mimeType)
                    .setData(meta.toBytes())
                    .setCustomCacheKey(id)
                    .build()
            } else base
            Downloads.add(context, request)
            request
        }.getOrNull()
    }

    /**
     * The id a download is filed under: one per film, quality and language.
     *
     * A MovieBox-only title is keyed on MovieBox's own subject id, never on the placeholder
     * that stands in for a TMDB id: the placeholder is minted per app start, so keying on it
     * would file the same episode under a new id every session — the shelf would show
     * duplicates and a half-finished film would start again from zero.
     */
    fun idFor(meta: DownloadMeta, height: Int, lang: String): String =
        listOf(
            "mh", meta.type,
            if (meta.mbId.isNotBlank()) "mb" + meta.mbId else meta.tmdbId.toString(),
            (meta.season ?: 0).toString(),
            (meta.episode ?: 0).toString(), height.toString(), lang.ifBlank { "def" },
        ).joinToString(":")
}
