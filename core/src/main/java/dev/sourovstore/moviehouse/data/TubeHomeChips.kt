package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — HOME FILTER CHIPS (owner, 2026-12-10 — Flow parity, night queue 1)
 * =============================================================================
 * The chips above the Home feed, in the arrangement the owner saw in Flow
 * (All / New to you / Recently uploaded / Live) plus Watched, which Flow
 * also carries. Pure logic over the rows the feed already loaded — no
 * network, no Android — so the rules are checked by plain unit tests.
 *
 * Honest limits, stated plainly: these chips FILTER the loaded feed, they
 * do not ask YouTube for a different one (a visitor has no such feed to
 * ask for). "New to you" therefore means "not in your local watch
 * history", "Watched" means "in it", "Live" means the row carries the
 * live badge, and "Recently uploaded" reads the relative published time
 * the row itself carries ("3 hours ago") and keeps the last seven days,
 * newest first. Flow's interest/theme chips need a recommendation
 * source MH Tube does not have — they are not faked here. The Mix
 * chips beside these are built from this phone's own history and
 * follows instead (see TubeHomeMixes).
 */
enum class TubeHomeChip(val label: String) {
    ALL("All"),
    NEW_TO_YOU("New to you"),
    RECENTLY_UPLOADED("Recently uploaded"),
    LIVE("Live"),
    WATCHED("Watched"),
}

object TubeHomeChips {

    /** How far back "Recently uploaded" reaches, in days. */
    private const val RECENT_DAYS = 7.0

    /**
     * The rows [chip] shows out of [items], given the video ids in the
     * viewer's local watch history. All keeps every row kind in feed
     * order; the other chips are video-only views of the same feed.
     */
    fun filter(
        items: List<TubeFeedItem>,
        chip: TubeHomeChip,
        watchedIds: Set<String>,
    ): List<TubeFeedItem> = when (chip) {
        TubeHomeChip.ALL -> items
        TubeHomeChip.NEW_TO_YOU -> items.videosWhere { it.videoId !in watchedIds }
        TubeHomeChip.WATCHED -> items.videosWhere { it.videoId in watchedIds }
        TubeHomeChip.LIVE -> items.videosWhere { it.isLive }
        TubeHomeChip.RECENTLY_UPLOADED -> items
            .filterIsInstance<TubeFeedItem.Video>()
            .mapNotNull { row -> ageDays(row.video.publishedText)?.let { row to it } }
            .filter { it.second <= RECENT_DAYS }
            .sortedBy { it.second }
            .map { it.first }
    }

    /**
     * The standing content filters from Settings, applied to the rows a
     * chip (or a topic) is about to show. Channel and playlist rows are
     * never hidden — the filters name video kinds only. An explicit chip
     * pick wins over its own filter: tapping Live shows live rows even
     * with "hide live" on, and Watched likewise, because the tap is the
     * viewer asking for exactly those rows.
     */
    fun applyContentFilters(
        items: List<TubeFeedItem>,
        chip: TubeHomeChip?,
        watchedIds: Set<String>,
        hideShorts: Boolean,
        hideLive: Boolean,
        hideWatched: Boolean,
    ): List<TubeFeedItem> {
        if (!hideShorts && !hideLive && !hideWatched) return items
        return items.filter { item ->
            val video = (item as? TubeFeedItem.Video)?.video ?: return@filter true
            when {
                hideShorts && video.isShort -> false
                hideLive && video.isLive && chip != TubeHomeChip.LIVE -> false
                hideWatched && video.videoId in watchedIds &&
                    chip != TubeHomeChip.WATCHED -> false
                else -> true
            }
        }
    }

    private fun List<TubeFeedItem>.videosWhere(
        keep: (TubeVideo) -> Boolean,
    ): List<TubeFeedItem> =
        filterIsInstance<TubeFeedItem.Video>().filter { keep(it.video) }

    /**
     * The age a relative published time names, in days ("45 minutes ago"
     * is a fraction of a day), or null when the text carries no age this
     * can read — a live row's "watching" line, a premiere date, an empty
     * field. A leading word ("Streamed 2 days ago") is fine: the number
     * and its unit are what is read.
     */
    internal fun ageDays(publishedText: String?): Double? {
        val text = publishedText?.trim()?.lowercase() ?: return null
        val match = AGE.find(text) ?: return null
        val count = match.groupValues[1].toDoubleOrNull() ?: return null
        val perUnit = when {
            match.groupValues[2].startsWith("minute") -> 1.0 / (24 * 60)
            match.groupValues[2].startsWith("hour") -> 1.0 / 24
            match.groupValues[2].startsWith("day") -> 1.0
            match.groupValues[2].startsWith("week") -> 7.0
            match.groupValues[2].startsWith("month") -> 30.0
            match.groupValues[2].startsWith("year") -> 365.0
            else -> return null
        }
        return count * perUnit
    }

    private val AGE = Regex("""(\d+)\s+(minute|hour|day|week|month|year)s?\s+ago""")
}
