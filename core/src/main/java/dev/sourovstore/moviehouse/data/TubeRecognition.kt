package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sqrt

/**
 * MH TUBE — MUSIC RECOGNITION, FIRST PIECE (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * Flow's Recognize screen, in our own code: tap, the phone listens through
 * the microphone, and the song that is playing is named and kept in a
 * history the viewer can reopen. This file is the part that does not depend
 * on any matching service: the result shape, the local history store, and
 * the plain audio measurements the listening screen shows (how loud what
 * the microphone hears actually is, and whether it is too quiet to ever
 * match).
 *
 * The matching itself is deliberately NOT here yet. Flow matches through
 * Shazam's private discovery endpoint with a reverse-engineered audio
 * signature; their signature code is GPL and the owner's rule is that it is
 * never copied, and no keyed recognition service (AudD, ACRCloud) has been
 * chosen or paid for. Inventing a match, or pretending one happened, would
 * be worse than saying so — so the screen listens for real, measures for
 * real, and says plainly that matching is the next piece. When a matcher
 * lands it fills [TubeRecognizedSong] and calls [TubeRecognitionStore.record];
 * nothing else in this file changes.
 *
 * The history is LOCAL (SharedPreferences + Compose state, the
 * [TubeHistoryStore] pattern): MH Tube signs into no account, so there is
 * no server-side recognition history to read. Newest first, capped at
 * [TubeRecognitionStore.MAX]; recognising the same song again moves it to
 * the front instead of duplicating it.
 */

/** One recognised song, as a matcher reports it and the history keeps it. */
data class TubeRecognizedSong(
    /** The matcher's own id for the track; blank when it gives none. */
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val coverArtUrl: String? = null,
    /** The YouTube video for the song, when the matcher knows one. */
    val youtubeVideoId: String? = null,
    val recognizedAt: Long = 0L,
) {
    /** What makes two rows the same song: the track id, else title + artist. */
    val key: String
        get() = trackId.ifBlank { "${title.lowercase()}|${artist.lowercase()}" }

    /** The words a YouTube search for this song starts from. */
    val searchQuery: String
        get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
}

object TubeRecognitionStore {
    private lateinit var sp: SharedPreferences

    /** The recognised songs, newest first, as Compose state. */
    var history: List<TubeRecognizedSong> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        history = read()
    }

    /** Records a recognised song at the front; the same song moves, not duplicates. */
    fun record(song: TubeRecognizedSong) {
        if (song.title.isBlank()) return
        val entry = song.copy(
            title = song.title.trim(),
            artist = song.artist.trim(),
            album = song.album?.takeIf { it.isNotBlank() },
            coverArtUrl = song.coverArtUrl?.takeIf { it.isNotBlank() },
            youtubeVideoId = song.youtubeVideoId?.takeIf { it.isNotBlank() },
            recognizedAt = if (song.recognizedAt > 0) song.recognizedAt else System.currentTimeMillis(),
        )
        history = (listOf(entry) + history.filterNot { it.key == entry.key }).take(MAX)
        persist()
    }

    /**
     * Merges another device's recognition history in (the Sync copy,
     * version 3): a song recognised there joins the history here, the
     * newer recognition of the same song standing with its blanks
     * filled from the older row. Returns how many changed this device.
     */
    fun merge(incoming: List<TubeRecognizedSong>): Int {
        val before = history.associateBy { it.key }
        val merged = mergeRecognitionHistory(history, incoming)
        val changed = merged.count { before[it.key] != it }
        if (merged == history) return changed
        history = merged
        persist()
        return changed
    }

    /** Removes one song from the history, by its [TubeRecognizedSong.key]. */
    fun remove(key: String) {
        if (history.none { it.key == key }) return
        history = history.filterNot { it.key == key }
        persist()
    }

    /** Clears the whole recognition history. */
    fun clear() {
        if (history.isEmpty()) return
        history = emptyList()
        persist()
    }

    private fun read(): List<TubeRecognizedSong> =
        sp.getStringSet(K_ENTRIES, emptySet()).orEmpty()
            .mapNotNull { TubeRecognitionCodec.decode(it) }
            .sortedByDescending { it.recognizedAt }
            .take(MAX)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(K_ENTRIES, history.map { TubeRecognitionCodec.encode(it) }.toSet()).apply()
        }
    }

    private const val PREF = "mh_tube_recognition"
    private const val K_ENTRIES = "recognition_entries"
    const val MAX = 50
}

/**
 * One stored song is seven fields joined by a separator no title, artist or
 * URL carries: track id, title, artist, album, cover URL, YouTube video id,
 * recognised-at epoch millis. Kept apart from the store so the round-trip
 * is testable without Android.
 */
object TubeRecognitionCodec {
    private const val SEP = "\u0001"

    fun encode(s: TubeRecognizedSong): String = listOf(
        s.trackId, s.title, s.artist, s.album ?: "", s.coverArtUrl ?: "",
        s.youtubeVideoId ?: "", s.recognizedAt.toString(),
    ).joinToString(SEP)

    fun decode(raw: String): TubeRecognizedSong? {
        val parts = raw.split(SEP)
        if (parts.size != 7) return null
        if (parts[1].isBlank()) return null
        val at = parts[6].toLongOrNull() ?: return null
        return TubeRecognizedSong(
            trackId = parts[0],
            title = parts[1],
            artist = parts[2],
            album = parts[3].takeIf { it.isNotBlank() },
            coverArtUrl = parts[4].takeIf { it.isNotBlank() },
            youtubeVideoId = parts[5].takeIf { it.isNotBlank() },
            recognizedAt = at,
        )
    }
}


/**
 * The recognition-history merge itself, pure so the Sync codec's plan
 * counts exactly what [TubeRecognitionStore.merge] would change: a
 * union by [TubeRecognizedSong.key], the newer recognition standing
 * with its blank fields filled from the older row (an equal-time row
 * this device holds stands the same way), a blank title arriving
 * never, newest first, capped like the store itself.
 */
fun mergeRecognitionHistory(
    current: List<TubeRecognizedSong>,
    incoming: List<TubeRecognizedSong>,
    cap: Int = TubeRecognitionStore.MAX,
): List<TubeRecognizedSong> {
    val merged = LinkedHashMap<String, TubeRecognizedSong>()
    current.forEach { song ->
        if (song.title.isNotBlank()) merged.putIfAbsent(song.key, song)
    }
    incoming.forEach { song ->
        if (song.title.isBlank()) return@forEach
        val ours = merged[song.key]
        merged[song.key] = when {
            ours == null -> song
            song.recognizedAt > ours.recognizedAt -> song.copy(
                artist = song.artist.ifBlank { ours.artist },
                album = song.album?.takeIf { it.isNotBlank() } ?: ours.album,
                coverArtUrl = song.coverArtUrl?.takeIf { it.isNotBlank() }
                    ?: ours.coverArtUrl,
                youtubeVideoId = song.youtubeVideoId?.takeIf { it.isNotBlank() }
                    ?: ours.youtubeVideoId,
            )
            else -> ours.copy(
                artist = ours.artist.ifBlank { song.artist },
                album = ours.album?.takeIf { it.isNotBlank() } ?: song.album,
                coverArtUrl = ours.coverArtUrl?.takeIf { it.isNotBlank() }
                    ?: song.coverArtUrl,
                youtubeVideoId = ours.youtubeVideoId?.takeIf { it.isNotBlank() }
                    ?: song.youtubeVideoId,
            )
        }
    }
    return merged.values.sortedByDescending { it.recognizedAt }.take(cap)
}

/**
 * Plain measurements over 16-bit mono samples — what the listening screen
 * draws and what decides "too quiet to match". Pure, so it is testable
 * without a microphone: the screen feeds it each chunk the recorder reads.
 */
object TubeAudioLevel {
    /** Root-mean-square level of [samples] (the first [count]), 0..1. */
    fun rms(samples: ShortArray, count: Int = samples.size): Float {
        val n = count.coerceIn(0, samples.size)
        if (n == 0) return 0f
        var sum = 0.0
        for (i in 0 until n) {
            val v = samples[i].toDouble() / 32768.0
            sum += v * v
        }
        return sqrt(sum / n).toFloat().coerceIn(0f, 1f)
    }

    /** The loudest single sample in [samples] (the first [count]), 0..1. */
    fun peak(samples: ShortArray, count: Int = samples.size): Float {
        val n = count.coerceIn(0, samples.size)
        var loudest = 0
        for (i in 0 until n) {
            val v = kotlin.math.abs(samples[i].toInt())
            if (v > loudest) loudest = v
        }
        return (loudest / 32768f).coerceIn(0f, 1f)
    }

    /**
     * A level a finger can see: quiet room sound still moves the bars a
     * little, ordinary music fills them. Square-root shaped, because raw
     * RMS of real music sits low on a linear scale.
     */
    fun display(rms: Float): Float = sqrt(rms.coerceIn(0f, 1f))

    /**
     * Whether a whole capture was too quiet to ever match: even its loudest
     * moment stayed under [QUIET_PEAK] (about -34 dBFS — a silent room, or
     * the microphone covered). The screen says so instead of asking a
     * matcher to name silence.
     */
    fun tooQuiet(peakOverCapture: Float): Boolean = peakOverCapture < QUIET_PEAK

    const val QUIET_PEAK = 0.02f
}
