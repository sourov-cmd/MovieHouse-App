package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — THE PLAYLIST QUEUE (2026-12-11, playlists parity gap)
 * =============================================================================
 * Pure logic, no Android: a playlist opened as a list — a YouTube playlist
 * or one of the viewer's own local lists — plays in its own order. The
 * watch page asks this queue what comes after (or before) the video on
 * screen, so a finished video moves to the next row of the list instead
 * of stopping, or wandering off into related videos.
 *
 * The position is derived from the video id, never stored as an index:
 * the watch pages stack (Next pushes the next video, Back walks back
 * through them), and an index remembered on the side would point at the
 * wrong video the moment Back returns to an earlier page. Deriving it
 * makes every page in the stack agree about where it stands. The price
 * is that a list carrying the same video twice keeps only its first
 * place — [start] drops later copies, which the playlist screens
 * already do when paging (rows are de-duplicated by id there too).
 *
 * A remote playlist longer than the pages loaded so far grows through
 * [extended] as the watch page fetches the next page near the end, so
 * "play the whole list" is the whole list, not the first page of it.
 */
data class TubePlaylistQueue(
    val name: String,
    val videos: List<TubeVideo>,
) {
    /** Where [videoId] stands in the list, or -1 when it is not in it. */
    fun indexOf(videoId: String): Int =
        videos.indexOfFirst { it.videoId == videoId }

    /** The row after [videoId]; null at the end, or when not in the list. */
    fun nextAfter(videoId: String): TubeVideo? {
        val i = indexOf(videoId)
        return if (i >= 0) videos.getOrNull(i + 1) else null
    }

    /** The row before [videoId]; null at the head, or when not in the list. */
    fun previousBefore(videoId: String): TubeVideo? {
        val i = indexOf(videoId)
        return if (i > 0) videos[i - 1] else null
    }

    /**
     * This queue grown by a freshly fetched page: rows already in the
     * list are dropped by id (a page can repeat the last row of the one
     * before it), the rest keep their order behind what is here.
     */
    fun extended(more: List<TubeVideo>): TubePlaylistQueue {
        val have = videos.map { it.videoId }.toSet()
        val fresh = more.filterNot { it.videoId in have }
            .distinctBy { it.videoId }
        return if (fresh.isEmpty()) this else copy(videos = videos + fresh)
    }

    companion object {
        /**
         * The queue for a playlist tapped open: the whole list in its
         * own order, later copies of a video dropped (see above). Null
         * for an empty list — there is nothing to play in order.
         */
        fun start(name: String, videos: List<TubeVideo>): TubePlaylistQueue? {
            val ordered = videos.distinctBy { it.videoId }
            return if (ordered.isEmpty()) null
            else TubePlaylistQueue(name, ordered)
        }
    }
}
