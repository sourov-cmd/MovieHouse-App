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
 * different line (90/95/99% played, or almost finished) and count rows
 * from a YouTube history import — rows with neither a position nor a
 * duration — as watched; both picks stand in Settings > Content >
 * Watched and every watched filter here reads them through
 * [TubeWatchedLine].
 */
object TubeWatchLaterCleanup {

    /** The viewer's picked watched line, applied to one row's progress. */
    fun isWatched(positionMs: Long, durationMs: Long): Boolean =
        TubeWatchedLine.isWatched(
            TubeSettingsStore.watchedThreshold,
            positionMs,
            durationMs,
            TubeSettingsStore.countImportedAsWatched,
        )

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

/**
 * How much of a video counts as watched (Flow's WatchedThreshold, own
 * code): the options are the viewer's pick in Settings, "Almost
 * finished" is Flow's default — the last minute of a long video and at
 * least 90% of a short one, so a one-minute video is not watched the
 * moment it starts. A row with neither position nor duration came from
 * a history import (or a live stream opened here); it counts only when
 * the viewer counts imported history as watched.
 */
object TubeWatchedLine {

    const val ALMOST_FINISHED = "Almost finished (last minute)"
    const val PERCENT_99 = "99% played"
    const val PERCENT_95 = "95% played"
    const val PERCENT_90 = "90% played"

    /** Flow's dialog order. */
    val OPTIONS: List<String> =
        listOf(ALMOST_FINISHED, PERCENT_99, PERCENT_95, PERCENT_90)

    fun isWatched(
        option: String,
        positionMs: Long,
        durationMs: Long,
        countImported: Boolean,
    ): Boolean {
        if (countImported && positionMs == 0L && durationMs == 0L) return true
        if (positionMs <= 0L || durationMs <= 0L) return false
        val percent = positionMs.toFloat() / durationMs.toFloat() * 100f
        return when (option) {
            PERCENT_90 -> percent >= 90f
            PERCENT_95 -> percent >= 95f
            PERCENT_99 -> percent >= 99f
            else -> percent >= 90f && durationMs - positionMs <= 60_000L
        }
    }

    /** The watched ids among kept history rows, on the viewer's line. */
    fun watchedIds(history: List<TubeHistoryEntry>): Set<String> =
        history.filter { isWatched(
            TubeSettingsStore.watchedThreshold,
            it.positionMs,
            it.durationMs,
            TubeSettingsStore.countImportedAsWatched,
        ) }.map { it.videoId }.toSet()
}
