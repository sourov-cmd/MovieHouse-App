package dev.sourovstore.moviehouse.data

import android.content.Context

/**
 * The subtitle choice a viewer made for ONE title, kept (owner, fix round 5,
 * 2026-12-04: "কোন ভিডিওতে শেষবার কোন সাবটাইটেল বেছেছিলেন, সেটাও মনে থাকবে").
 *
 * The app already remembered the last LANGUAGE picked anywhere
 * ([Settings.subtitlePick]) — one pick for the whole app. This store is the
 * per-title layer above it: the value is the chosen track's own URL (a server
 * caption, a downloaded one, or the viewer's own file), or [OFF] when the
 * viewer turned captions off for this title. A title with an entry here opens
 * the way its viewer left it; a title without one follows the app-wide pick,
 * exactly as before.
 *
 * Stored per episode — the same key [SubtitlePicks] uses — because a choice
 * belongs to the episode it was made on, never to the whole series by force.
 */
object SubtitleTitlePicks {

    /** The stored value for "captions off for this title". Never a real URL. */
    const val OFF = "off"

    private const val PREFS = "subtitle_title_picks"
    private const val MAX_TITLES = 200

    /** The stored choice for [key]: a track URL, [OFF], or null when none was kept. */
    fun get(context: Context, key: String): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)

    fun put(context: Context, key: String, value: String) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = sp.edit().putString(key, value)
        // A bounded shelf, like its neighbours: the oldest titles go first.
        val all = sp.all.keys
        if (all.size > MAX_TITLES) all.filter { it != key }.take(all.size - MAX_TITLES).forEach { e.remove(it) }
        e.apply()
    }
}
