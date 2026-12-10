package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — THE MUSIC QUEUE (night queue 1, lyrics/queue piece)
 * =============================================================================
 * Pure logic, no Android: the list a song was tapped in (a Music shelf, an
 * artist's top songs, an album's tracks) becomes the queue, so a song
 * ending moves to the next one in that list instead of stopping. The
 * player owns the sound; this only decides which song is next/previous.
 *
 * Repeat is the viewer's pick in the full player: OFF stops at the end of
 * the queue, ALL wraps to the first song, ONE replays the same song when
 * it ends on its own (a manual Next still moves on — that is how every
 * music player treats repeat-one).
 */
enum class TubeRepeatMode { OFF, ALL, ONE }

data class TubeMusicQueue(
    val songs: List<TubeSong>,
    val index: Int,
) {
    val current: TubeSong? get() = songs.getOrNull(index)
    val hasNext: Boolean get() = index in 0 until songs.lastIndex
    val hasPrevious: Boolean get() = index > 0

    /**
     * The song after this one. [auto] is true when the current song ended
     * by itself: repeat-one then stays put (the player seeks to 0), and
     * repeat-off at the last song returns null (playback stops). A manual
     * Next ([auto] false) always moves when there is somewhere to move to,
     * wrapping only under repeat-all.
     */
    fun next(repeat: TubeRepeatMode, auto: Boolean): TubeMusicQueue? = when {
        songs.isEmpty() -> null
        auto && repeat == TubeRepeatMode.ONE -> this
        hasNext -> copy(index = index + 1)
        repeat == TubeRepeatMode.ALL -> copy(index = 0)
        else -> null
    }

    /** The song before this one; null at the head (the player restarts instead). */
    fun previous(): TubeMusicQueue? =
        if (hasPrevious) copy(index = index - 1) else null

    /** Jump straight to a queue row (the full player's queue list). */
    fun jumpTo(i: Int): TubeMusicQueue? =
        if (i in songs.indices) copy(index = i) else null

    companion object {
        /**
         * The queue for [song] tapped inside [list]: the whole list, with
         * the tapped song current. A song not in the list (or an empty
         * list) is a queue of itself, so Next simply has nowhere to go.
         */
        fun of(list: List<TubeSong>, song: TubeSong): TubeMusicQueue {
            val i = list.indexOfFirst { it.videoId == song.videoId }
            return if (i >= 0) TubeMusicQueue(list, i)
            else TubeMusicQueue(listOf(song), 0)
        }
    }
}
