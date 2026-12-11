package dev.sourovstore.moviehouse.data

import kotlin.random.Random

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
 *
 * Shuffle is the same pick's other half: turning it on keeps the playing
 * song first and shuffles the rest of the list behind it, so Next walks
 * that shuffled order and Previous walks back through it; turning it off
 * returns to the list's own order at whatever song is playing. The
 * shuffled order is made once, when shuffle is turned on (or when a
 * different list is tapped while it stays on) — never re-rolled per song,
 * so the queue the viewer sees is the queue that plays.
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

        /**
         * [list] in shuffled order with [current] first: the playing song
         * never jumps, everything behind it is shuffled. Every song of the
         * list appears exactly as many times as it did before (a list that
         * carries the same song twice keeps both copies). A [current]
         * outside the list leads the shuffled list, like [of] queues it
         * alone. [random] is injectable so tests can pin the order.
         */
        fun shuffledOrder(
            list: List<TubeSong>,
            current: TubeSong,
            random: Random = Random.Default,
        ): List<TubeSong> {
            val i = list.indexOfFirst { it.videoId == current.videoId }
            if (i < 0) return listOf(current) + list.shuffled(random)
            val rest = list.toMutableList().apply { removeAt(i) }
            return listOf(list[i]) + rest.shuffled(random)
        }

        /**
         * Whether two lists carry the same songs, order aside — how the
         * player tells "the same shelf, shuffled" from "a different shelf
         * was tapped", which is when a fresh shuffle is owed.
         */
        fun sameSongs(a: List<TubeSong>, b: List<TubeSong>): Boolean =
            a.size == b.size &&
                a.map { it.videoId }.sorted() == b.map { it.videoId }.sorted()
    }
}

/**
 * MH TUBE — MUSIC RADIO (start radio / autoplay similar)
 * =============================================================================
 * Pure logic, no Android: starting a radio replaces the tapped list with
 * the seed song followed by the similar songs YouTube Music returned;
 * when the queue runs low, the next radio page is appended behind what
 * already stands. A song never stands twice — a radio page that repeats
 * the seed (it usually does) or an earlier song drops the repeat, so
 * Next never walks back into a song just heard. The client owns the
 * fetching ([TubeClient.musicRadio]); this only decides the order.
 */
object TubeMusicRadio {

    /** The radio queue at its start: [seed] current, then [fetched]. */
    fun start(seed: TubeSong, fetched: List<TubeSong>): List<TubeSong> =
        append(listOf(seed), fetched)

    /**
     * [existing] with [fetched]'s new songs appended in their own order.
     * Songs already standing (by video id, the seed included) and repeats
     * inside [fetched] itself are dropped; the existing order never moves,
     * so the playing song's place — and Previous — stay honest.
     */
    fun append(existing: List<TubeSong>, fetched: List<TubeSong>): List<TubeSong> {
        val seen = existing.mapTo(mutableSetOf()) { it.videoId }
        return existing + fetched.filter { seen.add(it.videoId) }
    }

    /**
     * Whether the queue is close enough to its end to fetch the next
     * radio page now, so autoplay similar never waits on the network
     * between songs: the last three songs, or an empty queue.
     */
    fun needsMore(queue: TubeMusicQueue?): Boolean =
        queue == null || queue.songs.size - queue.index <= 3
}
