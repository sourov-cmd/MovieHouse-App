package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — HOME-SCREEN WIDGETS, THE PURE RULES (night queue 1)
 * =============================================================================
 * Flow ships nine home-screen widgets (now playing, turntable, quick
 * actions, recognize, continue watching, on repeat, playlist, your week,
 * downloads — measured from their tree). MH Tube's first set is the three
 * that need no playing session and no configuration screen: quick actions,
 * continue watching (the local history) and recognize. The rest land with
 * their own pieces; nothing here pretends at them.
 *
 * This file is only the decisions, kept pure so they are tested without a
 * launcher: which destination a widget tap asked for, whether a video id
 * carried by a tap is one we follow, and which history rows the continue
 * widget shows. The drawing lives in the app module's widget package, in
 * the same RemoteViews shape as the MovieHouse widget — no new widget
 * library, and the widget never touches the network.
 *
 * A widget tap arrives as an intent extra, and a stranger's launcher can
 * send that intent, so the parsing is deliberately strict (the MovieHouse
 * widget's own rule): an unknown destination is ignored, and a video id is
 * followed only when it is exactly the shape YouTube ids carry.
 */
enum class TubeWidgetDestination(val id: String) {
    HOME("tube_home"),
    SEARCH("tube_search"),
    SHORTS("tube_shorts"),
    MUSIC("tube_music"),
    SUBSCRIPTIONS("tube_subscriptions"),
    LIBRARY("tube_library"),
    RECOGNIZE("tube_recognize"),
}

object TubeWidgetRules {

    /** Which MH Tube place a widget tap asked for, or null when it asked for none we serve. */
    fun destinationFor(extra: String?): TubeWidgetDestination? =
        TubeWidgetDestination.entries.firstOrNull { it.id == extra }

    /**
     * The video a continue-watching row asked for, or null. YouTube ids are
     * letters, digits, '-' and '_' (eleven characters today; a small band
     * either side so a future length does not break the widget, and nothing
     * outside that alphabet is ever followed).
     */
    fun videoIdFor(extra: String?): String? {
        val id = extra?.trim() ?: return null
        if (id.length !in 6..20) return null
        if (!id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        return id
    }

    /** A title hint from a tap, capped: it is only ever shown while the video loads. */
    fun titleFor(extra: String?): String = extra?.trim()?.take(200).orEmpty()

    /**
     * The rows the continue-watching widget shows: the newest history
     * entries, at most [max], a video never twice and never without an id
     * the tap could follow.
     */
    fun recentRows(history: List<TubeHistoryEntry>, max: Int = 3): List<TubeHistoryEntry> =
        history
            .filter { videoIdFor(it.videoId) != null }
            .distinctBy { it.videoId }
            .take(max.coerceAtLeast(0))
}
