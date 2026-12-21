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
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeLyrics
import dev.sourovstore.moviehouse.data.TubeChapter
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSponsorBlock
import dev.sourovstore.moviehouse.data.TubeSponsorSegment
import dev.sourovstore.moviehouse.data.TubeStream
import java.io.File
import kotlinx.coroutines.withTimeoutOrNull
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
 * A muxed stream or an audio-only track stands alone; an adaptive
 * picture-only stream is taken with a companion audio download and the
 * pair merges at offline play — see [TubeDownloadRules]. The request
 * carries a stable custom cache key (its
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
     * Queues one stream of this video: a muxed file (picture + sound), an
     * audio-only track, or an adaptive picture-only stream together with
     * its companion sound (the best audio track, as its own download the
     * shelf hides and offline play merges in) — never a picture alone,
     * which would arrive silent. One copy per video, as Flow keeps it:
     * starting a download removes the copy already saved for this video,
     * companion included, so the sheet's "Replaces the copy you already
     * downloaded" is the truth. Returns the download id, or null when the
     * stream cannot be taken — the caller says so plainly instead of
     * closing as if it had started.
     */
    fun start(
        context: Context,
        playback: TubePlayback,
        stream: TubeStream,
        collection: TubeCollectionRef? = null,
        // The sound the download sheet picked for this picture
        // (its Audio Track row); null takes the standing pick —
        // the Preferred Audio Language's track, else the original.
        companionPick: TubeStream? = null,
        // The watch page's chapters, kept in the file like
        // Flow keeps them; empty from starts with no list.
        chapters: List<TubeChapter> = emptyList(),
        // The song's album name for the file's album tag;
        // blank from video starts.
        album: String = "",
        // The song's synced lyrics as LRC text, looked up
        // once by the caller at download (lyricsText);
        // blank from video starts.
        lyrics: String = "",
    ): String? {
        if (!stream.playable) return null
        val url = stream.url ?: return null
        val companion = if (!stream.isMuxed && !stream.isAudioOnly) {
            companionPick?.takeIf { it.playable }
                ?: companionStream(playback) ?: return null
        } else {
            null
        }
        return runCatching {
            Downloads.init(context)
            val id = TubeDownloadRules.idFor(playback.videoId, stream.itag)
            val companionId = companion?.let {
                TubeDownloadRules.companionIdFor(playback.videoId, it.itag)
            }
            forVideo(context, playback.videoId)
                .filter { it.request.id != id && it.request.id != companionId }
                .forEach {
                    Downloads.remove(context, it.request.id)
                    PosterStore.forget(context, it.request.id)
                }
            fun queue(one: TubeStream, oneId: String, height: Int, bytes: Long) {
                val meta = DownloadMeta(
                    title = playback.title,
                    poster = playback.thumbnailUrl,
                    type = "tube",
                    chosenHeight = height,
                    estimatedBytes = bytes,
                    durationSec = playback.lengthSeconds
                        .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                    createdAt = System.currentTimeMillis(),
                    tubeVideoId = playback.videoId,
                    tubeChannel = playback.channelName,
                    tubeCollectionId = collection?.id ?: "",
                    tubeCollectionTitle = collection?.title ?: "",
                    tubeCollectionTotal = collection?.total ?: 0,
                    tubeChannelId = playback.channelId ?: "",
                    tubeDescription = cappedDescription(
                        playback.description,
                    ),
                    tubeViewCount = playback.viewCount,
                    tubeChapters = encodeChapters(chapters),
                    tubeAlbum = album.trim(),
                    tubeLyrics = lyrics.trim(),
                )
                val request = DownloadRequest.Builder(
                    oneId, android.net.Uri.parse(one.url!!),
                )
                    .setMimeType(one.mimeType.substringBefore(";").trim()
                        .ifBlank {
                            if (one.isAudioOnly) MimeTypes.AUDIO_MP4
                            else MimeTypes.VIDEO_MP4
                        })
                    .setData(meta.toBytes())
                    .setCustomCacheKey(oneId)
                    .build()
                DownloadShelf.claim(context, oneId)
                Downloads.add(context, request)
            }
            val ownBytes = TubeDownloadRules.estimateBytes(
                stream.bitrate, playback.lengthSeconds,
            ) ?: 0L
            val companionBytes = companion?.let {
                TubeDownloadRules.estimateBytes(it.bitrate, playback.lengthSeconds)
            } ?: 0L
            queue(
                stream, id,
                height = if (stream.isAudioOnly) 0 else stream.height,
                bytes = ownBytes + companionBytes,
            )
            PosterStore.keep(context, id, playback.thumbnailUrl)
            if (companion != null && companionId != null) {
                queue(companion, companionId, height = 0, bytes = companionBytes)
            }
            id
        }.getOrNull()
    }

    /** Flow's chapter list for a download: titled, in start
     *  order, one per start, at most 300, titles trimmed and
     *  capped at 120 chars, as one compact JSON tag. */
    private fun encodeChapters(chapters: List<TubeChapter>): String {
        val kept = chapters
            .filter { it.title.isNotBlank() && it.startSeconds >= 0 }
            .sortedBy { it.startSeconds }
            .distinctBy { it.startSeconds }
            .take(300)
        if (kept.isEmpty()) return ""
        val array = org.json.JSONArray()
        for (chapter in kept) {
            val title = chapter.title.trim()
            val capped = if (title.length <= 120) {
                title
            } else if (Character.isHighSurrogate(title[119])) {
                title.substring(0, 119)
            } else {
                title.substring(0, 120)
            }
            array.put(
                org.json.JSONObject()
                    .put("title", capped)
                    .put("startSeconds", chapter.startSeconds),
            )
        }
        return array.toString()
    }

    /**
     * A song's synced lyrics as LRC text, looked up once when
     * it is downloaded so they are written into the file and
     * play offline, as Flow's DownloadLyrics does: a 30s
     * ceiling, and no lyrics (or a failed lookup) is empty
     * text, never a blocked download. The source is the
     * caption track the player answer carries — the same
     * words the full player shows.
     */
    suspend fun lyricsText(playback: TubePlayback): String =
        withTimeoutOrNull(30_000L) {
            TubeLyrics.lrcText(TubeClient.lyrics(playback))
        } ?: ""

    /** Flow's description cap: 2000 chars, never splitting a
     *  surrogate pair. */
    private fun cappedDescription(text: String): String {
        val clean = text.trim()
        if (clean.length <= 2000) return clean
        val end = if (Character.isHighSurrogate(clean[1999])) {
            1999
        } else {
            2000
        }
        return clean.substring(0, end)
    }

    /**
     * The companion sound for an adaptive picture, as Flow picks it:
     * the track the Preferred Audio Language names when the video
     * carries it, else the original — a dub never wins by bitrate
     * alone — and inside that track the best AAC copy, because the
     * pair is joined into one MP4 for the picked folder and Opus
     * does not belong in MP4; the track's best copy of any codec
     * only when it has no AAC, so the language is never traded for
     * the container. With [trackKey], that track (the download
     * sheet's Audio Track row) instead of the standing pick. The
     * sheet sizes its adaptive tiles with this same pick, so the
     * size it prints is the size that downloads.
     */
    fun companionStream(
        playback: TubePlayback,
        trackKey: String? = null,
    ): TubeStream? {
        val pool = if (trackKey != null) {
            playback.audioStreams.filter { it.audioTrackKey == trackKey }
                .ifEmpty { playback.audioStreams }
        } else {
            playback.preferredAudioPool(
                stable = false,
                preferredLanguage = TubeSettingsStore.preferredAudioLanguage,
            )
        }.filter { it.playable }
        return pool.filter { it.mimeType.contains("mp4a") }
            .maxByOrNull { it.bitrate }
            ?: pool.maxByOrNull { it.bitrate }
    }

    /**
     * The active profile's Tube downloads, newest first — the Library
     * section. A companion sound never stands as its own row: the pair
     * is one download to the viewer.
     */
    fun all(context: Context): List<Download> {
        Downloads.init(context)
        return Downloads.forActiveProfile().filter {
            isTube(it) && !TubeDownloadRules.isCompanion(it.request.id)
        }
    }

    /** Every download of one video on this profile, companion included. */
    fun forVideo(context: Context, videoId: String): List<Download> {
        Downloads.init(context)
        return Downloads.forActiveProfile().filter {
            TubeDownloadRules.videoIdOf(it.request.id) == videoId
        }
    }

    /** The companion sound saved beside this video's picture, if any. */
    fun companionFor(context: Context, videoId: String): Download? =
        forVideo(context, videoId)
            .firstOrNull { TubeDownloadRules.isCompanion(it.request.id) }

    /**
     * The finished copy of a video, if one is saved — what offline play
     * opens. An adaptive pair counts finished only when both halves are
     * in; a picture whose sound is still coming is not yet a copy.
     */
    fun completedFor(context: Context, videoId: String): Download? {
        val main = forVideo(context, videoId).firstOrNull {
            !TubeDownloadRules.isCompanion(it.request.id) &&
                it.state == Download.STATE_COMPLETED
        } ?: return null
        val companion = companionFor(context, videoId)
        if (companion != null && companion.state != Download.STATE_COMPLETED) {
            return null
        }
        return main
    }

    /** Pause, resume and delete act on the pair together, never one half. */
    fun pause(context: Context, download: Download) {
        Downloads.pause(context, download.request.id)
        companionOf(context, download)?.let { Downloads.pause(context, it.request.id) }
    }

    fun resume(context: Context, download: Download) {
        Downloads.resumeWithFreshUrl(context, download.request.id)
        companionOf(context, download)?.let {
            Downloads.resumeWithFreshUrl(context, it.request.id)
        }
    }

    fun remove(context: Context, download: Download) {
        Downloads.remove(context, download.request.id)
        PosterStore.forget(context, download.request.id)
        TubeDownloadRules.videoIdOf(download.request.id)
            ?.let { clearSponsorSegments(context, it) }
        companionOf(context, download)?.let { Downloads.remove(context, it.request.id) }
    }

    private fun companionOf(context: Context, download: Download): Download? =
        TubeDownloadRules.videoIdOf(download.request.id)
            ?.let { companionFor(context, it) }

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
        val factory = DefaultMediaSourceFactory(Downloads.readFactory(offlineOnly = true))
        var picture = factory.createMediaSource(download.request.toMediaItem())
        // An adaptive pair: the companion sound merges over the picture,
        // exactly as the two streams merge when they play online.
        val companion = TubeDownloadRules.videoIdOf(download.request.id)
            ?.let { companionFor(context, it) }
            ?.takeIf { it.state == Download.STATE_COMPLETED }
        if (companion != null) {
            picture = MergingMediaSource(
                picture, factory.createMediaSource(companion.request.toMediaItem()),
            )
        }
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

    private fun sponsorDir(context: Context): File =
        File(context.filesDir, "tube-sponsor").apply { mkdirs() }

    /**
     * A finished Tube download keeps its SponsorBlock segments
     * beside it (Flow saves them with the download), so the saved
     * copy skips the same parts offline. Only while SponsorBlock
     * stands on: otherwise no video id is sent to its API at all.
     * An empty list is stored too, so a video with no segments
     * is not asked about again.
     */
    fun onDownloadCompleted(context: Context, download: Download) {
        if (TubeDownloadRules.isCompanion(download.request.id)) return
        val videoId = TubeDownloadRules.videoIdOf(download.request.id)
            ?: return
        if (!TubeSettingsStore.sponsorBlockEnabled) return
        Thread {
            runCatching {
                val segments = kotlinx.coroutines.runBlocking {
                    TubeSponsorBlock.segments(videoId)
                }
                storeSponsorSegments(context, videoId, segments)
            }
        }.start()
    }

    /** Keeps [segments] beside this video's download. */
    fun storeSponsorSegments(
        context: Context,
        videoId: String,
        segments: List<TubeSponsorSegment>,
    ) {
        runCatching {
            File(sponsorDir(context), "$videoId.json")
                .writeText(TubeSponsorBlock.serializeSegments(segments))
        }
    }

    /**
     * The segments kept beside this video's download, or null
     * when none were ever stored — the caller then asks the API
     * and stores the answer, as Flow backfills older downloads.
     */
    fun savedSponsorSegments(
        context: Context,
        videoId: String,
    ): List<TubeSponsorSegment>? {
        val file = File(
            File(context.filesDir, "tube-sponsor"), "$videoId.json",
        )
        if (!file.isFile) return null
        return TubeSponsorBlock.parseSavedSegments(
            runCatching { file.readText() }.getOrNull(),
        )
    }

    private fun clearSponsorSegments(context: Context, videoId: String) {
        runCatching {
            File(
                File(context.filesDir, "tube-sponsor"), "$videoId.json",
            ).delete()
        }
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

/**
 * The playlist a Download-all copy belongs to: its id, title, and how
 * many videos the list held. Carried into [DownloadMeta] so the
 * Downloads page can group the copies as one collection item.
 */
data class TubeCollectionRef(val id: String, val title: String, val total: Int)
