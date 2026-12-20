package dev.sourovstore.moviehouse.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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
 * MH TUBE — QUEUE EDITS FROM A SONG'S MENU (Flow's Play next / Add to
 * queue, read in MusicQuickActionsSheet + EnhancedMusicPlayerManager)
 * =============================================================================
 * Pure logic, no Android. Play next puts the song directly behind the
 * one now playing; Add to queue puts it at the end. A song already
 * standing elsewhere in the queue is moved, never doubled — Next must
 * not walk into the same song twice. The playing song itself stays
 * where it is. With nothing playing, the queue is the song alone.
 */
object TubeMusicQueueEdit {

    fun playNext(
        queue: List<TubeSong>,
        currentVideoId: String?,
        song: TubeSong,
    ): List<TubeSong> {
        if (currentVideoId == null || queue.none { it.videoId == currentVideoId }) {
            return listOf(song)
        }
        if (song.videoId == currentVideoId) return queue
        val rest = queue.filterNot { it.videoId == song.videoId }
        val at = rest.indexOfFirst { it.videoId == currentVideoId } + 1
        return rest.toMutableList().apply { add(at, song) }
    }

    fun addToQueue(
        queue: List<TubeSong>,
        currentVideoId: String?,
        song: TubeSong,
    ): List<TubeSong> {
        if (currentVideoId == null || queue.none { it.videoId == currentVideoId }) {
            return listOf(song)
        }
        if (song.videoId == currentVideoId) return queue
        return queue.filterNot { it.videoId == song.videoId } + song
    }

    /**
     * The picked songs stand right after the playing one, in their own
     * order (Flow's selection Play next). A picked song already in the
     * queue moves up; the playing song itself never moves. With no
     * playing song standing in the queue the picked list is the queue.
     */
    fun playNextAll(
        queue: List<TubeSong>,
        currentVideoId: String?,
        songs: List<TubeSong>,
    ): List<TubeSong> {
        val picked = songs.distinctBy { it.videoId }
            .filterNot { it.videoId == currentVideoId }
        if (picked.isEmpty()) return queue
        if (currentVideoId == null || queue.none { it.videoId == currentVideoId }) {
            return picked
        }
        val ids = picked.map { it.videoId }.toSet()
        val rest = queue.filterNot { it.videoId in ids }
        val at = rest.indexOfFirst { it.videoId == currentVideoId } + 1
        return rest.toMutableList().apply { addAll(at, picked) }
    }

    /**
     * The picked songs stand at the end of the queue, in their own
     * order (Flow's selection Add to queue). A picked song already in
     * the queue moves to the end; the playing song itself never moves.
     */
    fun addAllToQueue(
        queue: List<TubeSong>,
        currentVideoId: String?,
        songs: List<TubeSong>,
    ): List<TubeSong> {
        val picked = songs.distinctBy { it.videoId }
            .filterNot { it.videoId == currentVideoId }
        if (picked.isEmpty()) return queue
        if (currentVideoId == null || queue.none { it.videoId == currentVideoId }) {
            return picked
        }
        val ids = picked.map { it.videoId }.toSet()
        return queue.filterNot { it.videoId in ids } + picked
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

/**
 * MH TUBE — MUSIC CROSSFADE (Music re-audit piece)
 * =============================================================================
 * Pure logic, no Android: when the viewer picks a crossfade length in
 * the Tube's settings, the next song is fetched and prepared ahead of
 * the current song's end, then the two overlap — the ending song's
 * volume falls while the next one's rises, on an equal-power curve so
 * the middle of the fade does not dip. The player owns the two
 * ExoPlayers and the clock; this only decides how long the fade may
 * be, when the next song is owed, and what the two volumes are.
 *
 * A fade never swallows a song: it is capped at a quarter of the
 * ending song, and a fade that would come out under a second does not
 * happen at all (the plain change between songs stands instead).
 */
object TubeCrossfade {

    /** How far ahead of the fade the next song's fetch starts. */
    const val PRELOAD_LEAD_MS = 20_000L

    /** The shortest overlap worth calling a crossfade. */
    const val MIN_FADE_MS = 1_000L

    /**
     * The fade [durationMs] of song can carry for a [fadeMs] pick:
     * the pick itself, capped at a quarter of the song, or 0 when
     * crossfade is off, the length is unknown, or what is left would
     * be under [MIN_FADE_MS].
     */
    fun effectiveFadeMs(durationMs: Long, fadeMs: Long): Long {
        if (fadeMs <= 0 || durationMs <= 0) return 0
        val capped = minOf(fadeMs, durationMs / 4)
        return if (capped >= MIN_FADE_MS) capped else 0
    }

    /** The next song is owed once the ending one is this close to its fade. */
    fun shouldPreload(remainingMs: Long, fadeMs: Long): Boolean =
        fadeMs > 0 && remainingMs in 1..(fadeMs + PRELOAD_LEAD_MS)

    /** The overlap itself starts inside the fade window, never before it. */
    fun shouldStart(remainingMs: Long, fadeMs: Long): Boolean =
        fadeMs > 0 && remainingMs in 1..fadeMs

    /** How far through the fade [remainingMs] stands, 0 at its start, 1 at the end. */
    fun progress(remainingMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0) return 1f
        return (1f - remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
    }

    /**
     * The two volumes at [progress]: the ending song first, the next
     * one second. Equal-power (cosine/sine), so the pair keeps its
     * loudness through the middle instead of dipping where a plain
     * linear pair crosses.
     */
    fun gains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        val angle = p * PI / 2
        return cos(angle).toFloat() to sin(angle).toFloat()
    }
}
