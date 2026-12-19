package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — WATCH HISTORY (owner, 2026-12-10 — queue step 5, Library screen)
 * =============================================================================
 * The videos the viewer opened on the watch page, newest first — a LOCAL
 * history, in the same SharedPreferences + Compose-state style as
 * [TubeFollowStore]: MH Tube signs into no YouTube account, so there is no
 * YouTube-side history to read or write. The watch page records a video the
 * moment its player answer arrives (title, channel and poster from that
 * answer), so a row opens again even though the feed that showed it is
 * gone; a video opened twice moves to the front instead of appearing twice.
 * The list is capped at [MAX] entries — history is a recent list, not an
 * archive. Shorts are NOT recorded here: the reel plays one short after
 * another without opening the watch page, and recording every swipe would
 * flood the list; that stays a deliberate gap until the reel records a
 * short only after it has actually been watched for a while.
 *
 * One stored entry is five fields joined by [SEP] (a separator no title,
 * channel name or URL carries): id, title, channel, poster URL, watched-at
 * epoch millis. The entries are the [history] state, so the Library tab
 * recomposes the moment a video is watched, removed or cleared.
 */
data class TubeHistoryEntry(
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val watchedAt: Long,
    /** How far the video was played, and its length; 0 when never measured. */
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
) {
    /** As a feed video, so the Library's rows can reuse the feed's row shape. */
    fun toVideo(watchedText: String): TubeVideo = TubeVideo(
        videoId = videoId,
        title = title,
        channelName = channelName,
        channelId = null,
        thumbnailUrl = thumbnailUrl,
        durationText = null,
        viewCountText = null,
        publishedText = watchedText,
    )
}

object TubeHistoryStore {
    private lateinit var sp: SharedPreferences

    /** The history, newest first, as Compose state. */
    var history: List<TubeHistoryEntry> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        history = read()
    }

    /** Records a watched video at the front; an old entry for it moves, not duplicates. */
    fun record(videoId: String, title: String, channelName: String, thumbnailUrl: String?) {
        if (videoId.isBlank()) return
        val before = history.firstOrNull { it.videoId == videoId }
        val entry = TubeHistoryEntry(
            videoId = videoId,
            title = title.ifBlank { "Untitled video" },
            channelName = channelName,
            thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() },
            watchedAt = System.currentTimeMillis(),
            positionMs = before?.positionMs ?: 0L,
            durationMs = before?.durationMs ?: 0L,
        )
        history = (listOf(entry) + history.filterNot { it.videoId == videoId })
            .take(MAX)
        persist()
    }

    /** Notes how far [videoId] has been played; the row keeps its place. */
    fun updateProgress(videoId: String, positionMs: Long, durationMs: Long) {
        if (positionMs <= 0L || durationMs <= 0L) return
        val row = history.firstOrNull { it.videoId == videoId } ?: return
        if (row.positionMs == positionMs && row.durationMs == durationMs) return
        history = history.map {
            if (it.videoId == videoId) {
                it.copy(positionMs = positionMs, durationMs = durationMs)
            } else {
                it
            }
        }
        persist()
    }

    /**
     * Whether [videoId] reads as watched on its card: Flow's quick-actions
     * row flips between Mark as watched and Mark as unwatched at 90% of
     * the kept progress.
     */
    fun isWatched(videoId: String): Boolean {
        val row = history.firstOrNull { it.videoId == videoId } ?: return false
        if (row.durationMs <= 0L) return false
        return row.positionMs * 10L >= row.durationMs * 9L
    }

    /**
     * Marks [videoId] fully watched, Flow's quick action: the kept
     * position becomes the whole length (the row's own length when it
     * stands, else [durationMs], else one second so the row still reads
     * watched), and a video never opened gains a history row from the
     * card's own title, channel and poster. Watch Later cleanup hears
     * about the finish the same way a played-to-the-end video reports it.
     */
    fun markWatched(
        videoId: String,
        title: String,
        channelName: String,
        thumbnailUrl: String?,
        durationMs: Long,
    ) {
        if (videoId.isBlank()) return
        val before = history.firstOrNull { it.videoId == videoId }
        val length = when {
            before != null && before.durationMs > 0L -> before.durationMs
            durationMs > 0L -> durationMs
            else -> 1000L
        }
        val entry = TubeHistoryEntry(
            videoId = videoId,
            title = before?.title ?: title.ifBlank { "Untitled video" },
            channelName = before?.channelName ?: channelName,
            thumbnailUrl = before?.thumbnailUrl ?: thumbnailUrl?.takeIf { it.isNotBlank() },
            watchedAt = before?.watchedAt ?: System.currentTimeMillis(),
            positionMs = length,
            durationMs = length,
        )
        history = if (before == null) {
            (listOf(entry) + history).take(MAX)
        } else {
            history.map { if (it.videoId == videoId) entry else it }
        }
        persist()
        TubeWatchLaterCleanup.onFinished(videoId)
    }

    /**
     * Clears the progress that makes [videoId] read as watched, Flow's
     * Mark as unwatched: the history row stays, its position returns to
     * the start, and a row with no kept length keeps a one-millisecond
     * length so it cannot read watched by accident.
     */
    fun markUnwatched(videoId: String) {
        val row = history.firstOrNull { it.videoId == videoId } ?: return
        if (row.positionMs == 0L && row.durationMs > 0L) return
        history = history.map {
            if (it.videoId == videoId) {
                it.copy(
                    positionMs = 0L,
                    durationMs = if (it.durationMs == 0L) 1L else it.durationMs,
                )
            } else {
                it
            }
        }
        persist()
    }

    /** Removes one video from the history. */
    fun remove(videoId: String) {
        if (history.none { it.videoId == videoId }) return
        history = history.filterNot { it.videoId == videoId }
        persist()
    }

    /** Puts a removed entry back (the History page Undo). */
    fun restore(entry: TubeHistoryEntry) {
        if (history.any { it.videoId == entry.videoId }) return
        history = (listOf(entry) + history)
            .sortedByDescending { it.watchedAt }
        persist()
    }

    /** Clears the whole history. */
    fun clear() {
        if (history.isEmpty()) return
        history = emptyList()
        persist()
    }

    /**
     * Merges another device's history in (the Sync screen, queue step 5):
     * a video this device never watched is added; a video both devices
     * watched keeps the newer watched time. Returns how many rows changed
     * this device — the Sync screen's Done summary.
     */
    fun merge(incoming: List<TubeHistoryEntry>): Int {
        val before = history.associateBy { it.videoId }
        val merged = (history + incoming.filter { it.videoId.isNotBlank() })
            .groupBy { it.videoId }
            .mapValues { (_, rows) -> rows.maxBy { it.watchedAt } }
            .values.sortedByDescending { it.watchedAt }.take(MAX)
        val changed = merged.count { e -> before[e.videoId] != e }
        if (changed == 0) return 0
        history = merged
        persist()
        return changed
    }

    private fun read(): List<TubeHistoryEntry> =
        sp.getStringSet(K_ENTRIES, emptySet()).orEmpty()
            .mapNotNull { decode(it) }
            .sortedByDescending { it.watchedAt }
            .take(MAX)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(K_ENTRIES, history.map { encode(it) }.toSet()).apply()
        }
    }

    private fun encode(e: TubeHistoryEntry): String =
        listOf(
            e.videoId, e.title, e.channelName, e.thumbnailUrl ?: "",
            e.watchedAt.toString(), e.positionMs.toString(),
            e.durationMs.toString(),
        ).joinToString(SEP)

    private fun decode(raw: String): TubeHistoryEntry? {
        val parts = raw.split(SEP)
        // Rows written before progress was kept carry five fields.
        if (parts.size != 5 && parts.size != 7) return null
        val at = parts[4].toLongOrNull() ?: return null
        return TubeHistoryEntry(
            videoId = parts[0],
            title = parts[1],
            channelName = parts[2],
            thumbnailUrl = parts[3].takeIf { it.isNotBlank() },
            watchedAt = at,
            positionMs = parts.getOrNull(5)?.toLongOrNull() ?: 0L,
            durationMs = parts.getOrNull(6)?.toLongOrNull() ?: 0L,
        )
    }

    private const val PREF = "mh_tube_history"
    private const val K_ENTRIES = "history_entries"
    private const val MAX = 100
    /** A separator no title, channel name or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}
