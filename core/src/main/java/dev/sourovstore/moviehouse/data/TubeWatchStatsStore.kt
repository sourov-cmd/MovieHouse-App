package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — WATCH-TIME LEDGER (owner, 2026-12-10 — queue step 5, recap screen)
 * =============================================================================
 * One row per play session, in the same SharedPreferences + Compose-state
 * style as [TubeHistoryStore]: MH Tube signs into no YouTube account, so
 * there is no YouTube-side watch history to read — the Recap screen folds
 * these rows into its periods (see [TubeWatchStats]). A session is written
 * when a player leaves: the watch page when its video stops being shown,
 * a mini player when its song changes or its bar goes.
 *
 * A session under [MIN_SECONDS] is never written — opening a video and
 * closing it at once is not watching. The list is capped at [MAX]
 * sessions, oldest dropped: the ledger is a recent record, not an archive.
 * Turning "Save watch history" off in the Tube's settings stops the
 * recording as well as the History list, so one switch covers both.
 *
 * One stored session is seven fields joined by [SEP] (a separator no
 * title, channel name or URL carries): video id, title, channel, poster
 * URL, seconds watched, started-at epoch millis, "1" when it is a song.
 * The sessions are the [sessions] state, so the Recap screen recomposes
 * the moment a session lands or the list is cleared.
 */
object TubeWatchStatsStore {
    private lateinit var sp: SharedPreferences

    /** The sessions, newest first, as Compose state. */
    var sessions: List<TubeWatchSession> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        sessions = read()
    }

    /**
     * Records one play session. [startedAt] defaults to when playback
     * began (now minus the seconds played) — the callers record at the
     * end, so the session is placed where it actually happened, not
     * where it ended.
     */
    fun record(
        videoId: String,
        title: String,
        channelName: String,
        thumbnailUrl: String?,
        secondsWatched: Long,
        isSong: Boolean,
        startedAt: Long = System.currentTimeMillis() - secondsWatched * 1000,
    ) {
        if (videoId.isBlank() || secondsWatched < MIN_SECONDS) return
        val entry = TubeWatchSession(
            videoId = videoId,
            title = title.ifBlank { "Untitled video" },
            channelName = channelName,
            thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() },
            secondsWatched = secondsWatched,
            startedAt = startedAt,
            isSong = isSong,
        )
        sessions = (listOf(entry) + sessions).take(MAX)
        persist()
    }

    /** Clears every session — the Recap screen goes back to empty. */
    fun clear() {
        if (sessions.isEmpty()) return
        sessions = emptyList()
        persist()
    }

    /**
     * Merges another device's sessions in (the Sync screen, queue step 5):
     * a session is one video watched from one start time, so a session
     * this device never saw is added and one it already has is never
     * duplicated. Returns how many sessions were added — the Sync
     * screen's Done summary.
     */
    fun merge(incoming: List<TubeWatchSession>): Int {
        val before = sessions.map { it.videoId to it.startedAt }.toSet()
        val merged = (sessions + incoming.filter { it.videoId.isNotBlank() })
            .distinctBy { it.videoId to it.startedAt }
            .sortedByDescending { it.startedAt }.take(MAX)
        val changed = merged.count { it.videoId to it.startedAt !in before }
        if (changed == 0) return 0
        sessions = merged
        persist()
        return changed
    }

    private fun read(): List<TubeWatchSession> =
        sp.getStringSet(K_SESSIONS, emptySet()).orEmpty()
            .mapNotNull { decode(it) }
            .sortedByDescending { it.startedAt }
            .take(MAX)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(K_SESSIONS, sessions.map { encode(it) }.toSet()).apply()
        }
    }

    private fun encode(s: TubeWatchSession): String =
        listOf(
            s.videoId,
            s.title,
            s.channelName,
            s.thumbnailUrl ?: "",
            s.secondsWatched.toString(),
            s.startedAt.toString(),
            if (s.isSong) "1" else "0",
        ).joinToString(SEP)

    private fun decode(raw: String): TubeWatchSession? {
        val parts = raw.split(SEP)
        if (parts.size != 7) return null
        val seconds = parts[4].toLongOrNull() ?: return null
        val at = parts[5].toLongOrNull() ?: return null
        return TubeWatchSession(
            videoId = parts[0],
            title = parts[1],
            channelName = parts[2],
            thumbnailUrl = parts[3].takeIf { it.isNotBlank() },
            secondsWatched = seconds,
            startedAt = at,
            isSong = parts[6] == "1",
        )
    }

    /** A session shorter than this is an open-and-close, not a watch. */
    const val MIN_SECONDS = 5L

    private const val PREF = "mh_tube_watch_stats"
    private const val K_SESSIONS = "watch_sessions"
    private const val MAX = 500
    /** A separator no title, channel name or URL carries, between the fields of one session. */
    private const val SEP = "\u0001"
}
