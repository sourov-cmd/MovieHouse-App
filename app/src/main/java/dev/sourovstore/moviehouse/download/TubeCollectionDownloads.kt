package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * MH TUBE — PLAYLIST "DOWNLOAD ALL" (Flow parity, round 75)
 * =============================================================================
 * Flow queues a whole playlist with no per-video dialog, at the default
 * download quality (720p until a setting says otherwise), skipping what
 * is already downloaded or queued, and the batch outlives the screen
 * that asked so leaving the playlist does not drop the rest. This is
 * the same shape in our own code: each video's player answer is asked
 * when its turn comes (signed URLs die within hours, so a long batch
 * never runs on stale ones), the stream taken is the best picture at
 * or under 720p — the smallest above it when nothing stands under —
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
                                streams.filter { it.height <= DEFAULT_HEIGHT }
                                    .maxByOrNull { it.height }
                                    ?: streams.minByOrNull { it.height }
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

    /** Flow's default download quality until MH Tube grows the setting. */
    private const val DEFAULT_HEIGHT = 720
}
