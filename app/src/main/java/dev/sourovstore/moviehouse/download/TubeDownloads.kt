package dev.sourovstore.moviehouse.download

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import dev.sourovstore.moviehouse.data.TubeCaptionTrack
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeStream
import java.io.File
import java.net.URL

/**
 * MH TUBE — DOWNLOADS ON THE APP'S OWN ENGINE (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * A Tube video is saved through the same Media3 engine as a MovieHouse film
 * ([Downloads]: one cache, one foreground service, one notification shape,
 * the viewer's Wi-Fi-only setting enforced by the engine), filed under a
 * `tube:<videoId>:<itag>` id with type "tube" in its [DownloadMeta] so the
 * MovieHouse shelf and the account sync never show it (see
 * [DownloadShelf.mine]) and the Tube Library is its only shelf. The active
 * profile owns it, exactly like a film download.
 *
 * Only a muxed stream (picture + sound in one file) can be taken — see
 * [TubeDownloadRules]. The request carries a stable custom cache key (its
 * own id), because the googlevideo URL is signed and dies within hours:
 * when a transfer fails on a dead URL, [DownloadRefresher] asks the player
 * door again and re-adds the same id with the fresh URL, and the bytes
 * already on disk carry on instead of starting again.
 *
 * The 30-day shelf clock applies here too ([DownloadShelf]): a finished
 * download keeps while the app is opened, the same rule YouTube itself
 * uses, and the Library row prints the days left.
 */
@UnstableApi
object TubeDownloads {

    /** True when this download is MH Tube's, by its id shape. */
    fun isTube(download: Download): Boolean =
        TubeDownloadRules.videoIdOf(download.request.id) != null

    /**
     * Queues one stream of this video: a muxed file (picture + sound) or
     * an audio-only track — never a picture-only stream, which would
     * arrive silent. One file per video, as Flow keeps it: starting a
     * download removes the copy already saved for this video, so the
     * sheet's "Replaces the copy you already downloaded" is the truth.
     * Returns the download id, or null when the stream cannot be taken —
     * the caller says so plainly instead of closing as if it had started.
     */
    fun start(context: Context, playback: TubePlayback, stream: TubeStream): String? {
        if ((!stream.isMuxed && !stream.isAudioOnly) || !stream.playable) return null
        val url = stream.url ?: return null
        return runCatching {
            Downloads.init(context)
            val id = TubeDownloadRules.idFor(playback.videoId, stream.itag)
            forVideo(context, playback.videoId)
                .filter { it.request.id != id }
                .forEach {
                    Downloads.remove(context, it.request.id)
                    PosterStore.forget(context, it.request.id)
                }
            val meta = DownloadMeta(
                title = playback.title,
                poster = playback.thumbnailUrl,
                type = "tube",
                chosenHeight = if (stream.isAudioOnly) 0 else stream.height,
                estimatedBytes = TubeDownloadRules.estimateBytes(
                    stream.bitrate, playback.lengthSeconds,
                ) ?: 0L,
                durationSec = playback.lengthSeconds.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                createdAt = System.currentTimeMillis(),
                tubeVideoId = playback.videoId,
                tubeChannel = playback.channelName,
            )
            val request = DownloadRequest.Builder(id, android.net.Uri.parse(url))
                .setMimeType(stream.mimeType.substringBefore(";").trim()
                    .ifBlank {
                        if (stream.isAudioOnly) MimeTypes.AUDIO_MP4 else MimeTypes.VIDEO_MP4
                    })
                .setData(meta.toBytes())
                .setCustomCacheKey(id)
                .build()
            DownloadShelf.claim(context, id)
            PosterStore.keep(context, id, meta.poster)
            Downloads.add(context, request)
            id
        }.getOrNull()
    }

    /** The active profile's Tube downloads, newest first — the Library section. */
    fun all(context: Context): List<Download> {
        Downloads.init(context)
        return Downloads.forActiveProfile().filter { isTube(it) }
    }

    /** Every download of one video on this profile, any quality. */
    fun forVideo(context: Context, videoId: String): List<Download> =
        all(context).filter { TubeDownloadRules.videoIdOf(it.request.id) == videoId }

    /** The finished copy of a video, if one is saved — what offline play opens. */
    fun completedFor(context: Context, videoId: String): Download? =
        forVideo(context, videoId).firstOrNull { it.state == Download.STATE_COMPLETED }

    /**
     * Playing the saved copy: straight out of the download cache with the
     * download's own request, and never the network — this is the file that
     * was saved, nothing else (the MovieHouse offline player's shape).
     * When the download saved a subtitle file beside it, that file rides
     * merged in, so the choice made in the sheet is what plays offline.
     */
    fun offlineSource(
        context: Context,
        download: Download,
        subtitle: Pair<File, String>? = null,
    ): MediaSource {
        val picture = DefaultMediaSourceFactory(Downloads.readFactory(offlineOnly = true))
            .createMediaSource(download.request.toMediaItem())
        val (file, language) = subtitle ?: return picture
        if (!file.isFile) return picture
        val config = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
            .setMimeType(MimeTypes.TEXT_VTT)
            .setLanguage(language)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        val text = SingleSampleMediaSource.Factory(DefaultDataSource.Factory(context))
            .createMediaSource(config, C.TIME_UNSET)
        return MergingMediaSource(picture, text)
    }

    private fun subtitleDir(context: Context): File =
        File(context.filesDir, "tube-subtitles").apply { mkdirs() }

    /**
     * Saves the chosen caption track as a WebVTT file beside the downloads
     * (Flow saves the subtitle with the download the same way). Fetched on
     * its own thread because the sheet closes as the download starts.
     */
    fun startSubtitleSave(context: Context, videoId: String, track: TubeCaptionTrack) {
        Thread {
            runCatching {
                val text = URL(track.vttUrl()).openStream()
                    .bufferedReader().use { it.readText() }
                if (text.isNotBlank()) {
                    val dir = subtitleDir(context)
                    File(dir, "$videoId.vtt").writeText(text)
                    File(dir, "$videoId.lang").writeText(track.languageCode)
                }
            }
        }.start()
    }

    /** The subtitle file saved with this video's download, and its language. */
    fun savedSubtitle(context: Context, videoId: String): Pair<File, String>? {
        val dir = File(context.filesDir, "tube-subtitles")
        val file = File(dir, "$videoId.vtt")
        if (!file.isFile || file.length() == 0L) return null
        val language = runCatching {
            File(dir, "$videoId.lang").readText().trim()
        }.getOrDefault("")
        return file to language
    }

    /** Drops a saved subtitle file (the sheet's Off choice on a re-download). */
    fun clearSubtitle(context: Context, videoId: String) {
        val dir = File(context.filesDir, "tube-subtitles")
        runCatching { File(dir, "$videoId.vtt").delete() }
        runCatching { File(dir, "$videoId.lang").delete() }
    }

    /** The one line a download row prints under its title. */
    fun stateText(download: Download): String {
        val meta = DownloadMeta.fromBytes(download.request.data)
        val quality = meta?.chosenHeight?.takeIf { it > 0 }?.let { "${it}p" }
        val size = sizeText(download.bytesDownloaded)
        val line = when (download.state) {
            Download.STATE_COMPLETED -> listOfNotNull(
                "Downloaded", size, DownloadShelf.expiryText(download.request.id),
            ).joinToString(" · ")
            Download.STATE_DOWNLOADING -> {
                val pct = download.percentDownloaded
                if (!pct.isNaN() && pct >= 0f) "Downloading ${pct.toInt()}%" else "Downloading"
            }
            Download.STATE_QUEUED -> "Waiting to download"
            Download.STATE_STOPPED ->
                if (download.stopReason == Downloads.STOP_REASON_GAVE_UP) {
                    "Stopped — tap Resume to try again"
                } else "Paused"
            Download.STATE_FAILED -> "Download failed — tap Resume to try again"
            Download.STATE_REMOVING -> "Removing"
            Download.STATE_RESTARTING -> "Restarting"
            else -> "Download"
        }
        return listOfNotNull(quality, line).joinToString(" · ")
    }
}
