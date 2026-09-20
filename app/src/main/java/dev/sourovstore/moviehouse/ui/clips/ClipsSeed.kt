package dev.sourovstore.moviehouse.ui.clips

import dev.sourovstore.moviehouse.data.Card

/**
 * CLIPS, OPENED ON ONE SHELF RATHER THAN ON THE WHOLE LIBRARY
 * =============================================================================
 * THE OWNER, 2026-09-20: *“আমাদের হোমপেজেও এই ক্যাটাগরিগুলো আনতে চাই — ট্যাপ করলে Clips খুলবে,
 * আর Back করলে ঠিক আগের হোমপেজের জায়গায় ফিরবে”*.
 *
 * A short shelf on the front page holds SHORT DRAMAS, not films: tapping it must not open a
 * grid of titles. It seeds the Clips feed with that shelf's own subjects and lets the screen
 * that already knows how to play clips do the work — the same feed, the same player, the same
 * remembered position.
 *
 * [key] records which shelf is loaded so that leaving Clips for the plain tab puts the
 * library's own feed back; without it, tapping Clips in the bottom bar would keep showing the
 * shelf the viewer left behind.
 */
internal object ClipsSeed {

    /** The shelf whose subjects the feed is currently made of, or null for the plain feed. */
    private var key: String? = null

    /** True when the feed on screen belongs to a shelf rather than to the whole library. */
    val active: Boolean get() = key != null

    /**
     * Show this shelf's clips. [at] is the subject the finger landed on, so the shelf opens
     * on the very title that was tapped rather than on its first one.
     */
    fun open(shelfKey: String, cards: List<Card>, at: Int = 0) {
        if (cards.isEmpty()) return
        key = shelfKey
        ClipsMemory.subjects = cards
        ClipsMemory.feed = emptyList()
        ClipsMemory.page = 0
        ClipsMemory.nextSubject = at.coerceIn(0, cards.lastIndex)
        ClipsMemory.more = false
        // The shelf IS the source here: the library's own featured shelves must not be
        // appended behind it, which is what more = false stops.
        ClipsMemory.featuredDone = true
        ClipsMemory.at = 0
        ClipsMemory.episodes.clear()
        ClipsMemory.advanced.clear()
    }

    /** Back to the whole library's feed. A no-op when no shelf is loaded. */
    fun clear() {
        if (key == null) return
        key = null
        ClipsMemory.subjects = emptyList()
        ClipsMemory.feed = emptyList()
        ClipsMemory.page = 0
        ClipsMemory.nextSubject = 0
        ClipsMemory.more = true
        ClipsMemory.featuredDone = false
        ClipsMemory.at = 0
        ClipsMemory.episodes.clear()
        ClipsMemory.advanced.clear()
    }
}
