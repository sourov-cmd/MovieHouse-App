package dev.sourovstore.moviehouse.data

import android.content.Context

/**
 * The subtitle timing shift a viewer set for one episode, KEPT (owner design round,
 * 2026-12-02). The shift itself is older (2026-10-31, see [LocalSubs]): a file made
 * for another release runs a second or two early or late, and the viewer nudges it
 * with the ±0.5s steppers in the Subtitles sheet. Until now the number lived only in
 * the player's memory, so closing the film threw the correction away and the viewer
 * had to find it again on every visit. It is stored per episode — the same key
 * [SubtitlePicks] uses — because a shift belongs to one episode's file, not to the
 * whole app; a different episode may need a different nudge or none.
 */
object SubtitleDelays {

    private const val PREFS = "subtitle_delays"
    private const val MAX_TITLES = 200

    fun get(context: Context, key: String): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key, 0L)

    /** [ms] of 0 removes the entry: no shift is the natural state, not a stored fact. */
    fun put(context: Context, key: String, ms: Long) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = sp.edit()
        if (ms == 0L) e.remove(key) else e.putLong(key, ms)
        // A bounded shelf, like SubtitlePicks: the oldest titles go first.
        val all = sp.all.keys
        if (all.size > MAX_TITLES) all.filter { it != key }.take(all.size - MAX_TITLES).forEach { e.remove(it) }
        e.apply()
    }
}
