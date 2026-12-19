package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — WATCH LATER CLEANUP (Flow parity, round 60)
 * =============================================================================
 * Flow's "Remove watched videos" (Settings > Content > Watch later, default
 * off): a video leaves Watch Later as its progress crosses the watched
 * line, when it plays to its end, and opening Watch Later sweeps out any
 * that were watched elsewhere, with an Undo. Flow's default watched line
 * ("almost finished") is the last minute of a long video and at least 90%
 * of a short one, so a one-minute video is not watched the moment it
 * starts; that line is [isWatched] here. Flow also lets the viewer pick a
 * different line (90/95/99%) — that picker is not built yet, so the
 * default line stands for everyone.
 */
object TubeWatchLaterCleanup {

    /** Flow's default watched line: 90% played and at most a minute left. */
    fun isWatched(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs <= 0L || durationMs <= 0L) return false
        val percent = positionMs.toFloat() / durationMs.toFloat() * 100f
        return percent >= 90f && durationMs - positionMs <= 60_000L
    }

    /** The ids among [videoIds] whose kept progress counts as watched. */
    fun watchedIds(
        videoIds: List<String>,
        progress: Map<String, Pair<Long, Long>>,
    ): List<String> = videoIds.filter { id ->
        progress[id]?.let { (position, duration) -> isWatched(position, duration) } == true
    }

    /** Playback moved: the video leaves Watch Later once it counts watched. */
    fun onProgress(videoId: String, positionMs: Long, durationMs: Long) {
        if (!TubeSettingsStore.removeWatchedFromWatchLater) return
        if (!isWatched(positionMs, durationMs)) return
        TubePlaylistStore.remove(TubePlaylistStore.WATCH_LATER_ID, videoId)
    }

    /** The video played to its end. */
    fun onFinished(videoId: String) {
        if (!TubeSettingsStore.removeWatchedFromWatchLater) return
        TubePlaylistStore.remove(TubePlaylistStore.WATCH_LATER_ID, videoId)
    }

    /**
     * Opening Watch Later: takes out the ones already watched elsewhere
     * and returns the rows as they stood, so Undo can put them back.
     */
    fun sweep(): List<TubeLocalPlaylistItem> {
        if (!TubeSettingsStore.removeWatchedFromWatchLater) return emptyList()
        val rows = TubePlaylistStore.allItems()
            .filter { it.playlistId == TubePlaylistStore.WATCH_LATER_ID }
        if (rows.isEmpty()) return emptyList()
        val progress = TubeHistoryStore.history.associate {
            it.videoId to (it.positionMs to it.durationMs)
        }
        val watched = watchedIds(rows.map { it.videoId }, progress).toSet()
        if (watched.isEmpty()) return emptyList()
        val removed = rows.filter { it.videoId in watched }
        removed.forEach {
            TubePlaylistStore.remove(TubePlaylistStore.WATCH_LATER_ID, it.videoId)
        }
        return removed
    }
}
