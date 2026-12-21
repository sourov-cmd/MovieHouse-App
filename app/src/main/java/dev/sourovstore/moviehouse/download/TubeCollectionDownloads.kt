package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * MH TUBE — PLAYLIST "DOWNLOAD ALL" (Flow parity, round 75)
 * =============================================================================
 * Flow queues a whole playlist with no per-video dialog, at the default
 * download quality and codec from Settings > Downloads, skipping what
 * is already downloaded or queued, and the batch outlives the screen
 * that asked so leaving the playlist does not drop the rest. This is
 * the same shape in our own code: each video's player answer is asked
 * when its turn comes (signed URLs die within hours, so a long batch
 * never runs on stale ones), the stream taken is the best picture at
 * or under the download quality setting — the smallest above it when
 * nothing stands under — in the default codec when offered, else
 * Flow's download priority (VP9, then H264, then AV1),
 * and every copy carries its [TubeCollectionRef] so the Downloads
 * page can stand the playlist as one item.
 *
 * Progress is Compose state keyed by playlist id: the header shows a
 * ring while its batch runs and the done mark once every listed video
 * stands downloaded. A second tap while a batch runs does nothing.
 */
@UnstableApi
object TubeCollectionDownloads {

    /** One running batch: how many of [total] videos have been looked at. */
    data class Batch(val total: Int, val processed: Int = 0, val queued: Int = 0) {
        val finished: Boolean get() = processed >= total
        val fraction: Float get() = if (total == 0) 1f else processed.toFloat() / total
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var batches: Map<String, Batch> by mutableStateOf(emptyMap())
        private set

    fun batchFor(collectionId: String): Batch? = batches[collectionId]

    /** True when every listed video already stands in the downloads. */
    fun allPresent(context: Context, videos: List<TubeVideo>): Boolean =
        videos.isNotEmpty() && videos.all {
            TubeDownloads.forVideo(context, it.videoId).isNotEmpty()
        }

    fun queueAll(
        context: Context,
        collection: TubeCollectionRef,
        videos: List<TubeVideo>,
    ) {
        val distinct = videos.distinctBy { it.videoId }
        if (distinct.isEmpty()) return
        if (batches[collection.id]?.finished == false) return
        val app = context.applicationContext
        batches = batches + (collection.id to Batch(total = distinct.size))
        scope.launch {
            for (video in distinct) {
                var queued = false
                runCatching {
                    if (TubeDownloads.forVideo(app, video.videoId).isEmpty()) {
                        val playback = TubeClient.player(video.videoId)
                        val stream = playback?.videoStreams
                            ?.filter { it.height > 0 }
                            ?.let { streams ->
                                val cap = TubeSettingsStore
                                    .defaultDownloadHeight
                                val height = streams
                                    .filter { it.height <= cap }
                                    .maxOfOrNull { it.height }
                                    ?: streams.minOf { it.height }
                                val atHeightAll = streams
                                    .filter { it.height == height }
                                // Left to choose, the batch keeps to
                                // what this device plays smoothly
                                // when any format at the height does,
                                // as Flow's download resolver does.
                                val atHeight = atHeightAll.filter {
                                    TubeDecoderCheck.playsSmoothly(app, it)
                                }.ifEmpty { atHeightAll }
                                // Auto takes the last codec actually
                                // downloaded, as Flow's Auto promises;
                                // the rank below only breaks the tie
                                // when neither stands offered.
                                val wanted = TubeSettingsStore
                                    .defaultDownloadCodec
                                    .takeIf {
                                        it != TubeSettingsStore
                                            .DOWNLOAD_CODEC_AUTO
                                    } ?: TubeSettingsStore.lastDownloadCodec
                                // Flow's option pick takes the SDR
                                // form of the wanted codec; HDR is
                                // a manual pick, not the batch's.
                                atHeight.filterNot { it.isHdr }
                                    .ifEmpty { atHeight }
                                    .let { sdrFirst ->
                                        sdrFirst.firstOrNull {
                                            codecKey(it.mimeType) ==
                                                codecKey(wanted)
                                        } ?: sdrFirst.minByOrNull {
                                    when (codecKey(it.mimeType)) {
                                        "vp9" -> 0
                                        "h264" -> 1
                                        "av1" -> 2
                                            else -> 3
                                        }
                                    }
                                    }
                            }
                        if (playback != null && stream != null) {
                            queued = TubeDownloads.start(
                                app, playback, stream, collection,
                            ) != null
                        }
                    }
                }
                val batch = batches[collection.id] ?: return@launch
                batches = batches + (collection.id to batch.copy(
                    processed = batch.processed + 1,
                    queued = batch.queued + if (queued) 1 else 0,
                ))
            }
        }
    }

    /** True when every listed song already stands in the downloads. */
    fun allPresentSongs(context: Context, songs: List<TubeSong>): Boolean =
        songs.isNotEmpty() && songs.all {
            TubeDownloads.forVideo(context, it.videoId).isNotEmpty()
        }

    /**
     * The album / music-playlist twin of [queueAll], as Flow queues a
     * music collection: every song at the song download quality from
     * Settings > Downloads, skipping what already stands downloaded,
     * each copy carrying the collection so the Downloads page stands
     * the album as one item under Music. [onDone] hears how many songs
     * were newly queued (on the batch thread) so the page can say so.
     */
    fun queueSongs(
        context: Context,
        collection: TubeCollectionRef,
        songs: List<TubeSong>,
        onDone: (Int) -> Unit = {},
    ) {
        val distinct = songs.distinctBy { it.videoId }
        if (distinct.isEmpty()) return
        if (batches[collection.id]?.finished == false) return
        val app = context.applicationContext
        batches = batches + (collection.id to Batch(total = distinct.size))
        scope.launch {
            var queuedTotal = 0
            for (song in distinct) {
                var queued = false
                runCatching {
                    if (TubeDownloads.forVideo(app, song.videoId).isEmpty()) {
                        val playback = TubeClient.player(song.videoId)
                        val stream = playback?.let {
                            TubeSettingsStore.downloadAudioStream(it)
                        }
                        if (playback != null && stream != null) {
                            queued = TubeDownloads.start(
                                app, playback, stream, collection,
                                album = song.album
                                    ?.takeIf { it.isNotBlank() }
                                    ?: collection.title,
                                lyrics = TubeDownloads
                                    .lyricsText(playback),
                            ) != null
                        }
                    }
                }
                if (queued) queuedTotal++
                val batch = batches[collection.id] ?: return@launch
                batches = batches + (collection.id to batch.copy(
                    processed = batch.processed + 1,
                    queued = batch.queued + if (queued) 1 else 0,
                ))
            }
            onDone(queuedTotal)
        }
    }

    /** A stream's or a setting's codec as one comparable key. */
    private fun codecKey(value: String): String {
        val v = value.lowercase()
        return when {
            "av01" in v || v == "av1" -> "av1"
            "vp9" in v || "vp09" in v -> "vp9"
            "avc1" in v || "mp4v" in v || "h.264" in v -> "h264"
            else -> v
        }
    }
}
