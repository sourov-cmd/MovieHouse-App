package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — HOME MIXES (owner, 2026-12-12 — Flow parity, Home row)
 * =============================================================================
 * Flow's Home carries Mixes built from a recommendation source MH Tube
 * does not have: a visitor has no YouTube-side taste profile. These
 * mixes are therefore built only from what this phone itself knows —
 * the local watch history and the local follows — and they say so by
 * their names. Nothing is invented: a fresh phone with no history and
 * no follows gets no mix chips at all, and a channel earns its own mix
 * only by being watched at least twice or followed.
 *
 * A mix is a search door, like an onboarding topic chip: [query] goes
 * through the ordinary search call, and the Home screen drops videos
 * already in the local history from what it shows, so a mix offers
 * more from the channels the viewer already returns to instead of
 * replaying what they watched. Pure logic, no network, no Android —
 * the rules are checked by plain unit tests.
 */
data class TubeHomeMix(
    /** Stable key for the chip and its cached page. */
    val id: String,
    /** What the chip says. */
    val label: String,
    /** The words the search door is asked with. */
    val query: String,
)

object TubeHomeMixes {

    /** Chips beyond this crowd the row; the strongest mixes stand. */
    private const val MAX_MIXES = 4

    /** A channel watched once is a passing tap, not a taste. */
    private const val MIN_WATCHES = 2

    /** "Your Mix" needs a spread of taste, not one channel twice. */
    private const val YOUR_MIX_MIN_WATCHES = 3
    private const val YOUR_MIX_MIN_CHANNELS = 2
    private const val YOUR_MIX_CHANNELS = 3

    /** A follow is a stated taste, worth this many watches in the order. */
    private const val FOLLOW_WEIGHT = 2

    /**
     * The mixes for this viewer, strongest first: "Your Mix" (the top
     * channels together) when the history holds a real spread, then one
     * mix per qualifying channel. [history] is newest first, as
     * [TubeHistoryStore] keeps it; [followedNames] are the followed
     * channels' names. Channel names are matched case-insensitively
     * and shown in the spelling the newest watch (or the follow) used.
     */
    fun build(
        history: List<TubeHistoryEntry>,
        followedNames: List<String>,
        interestedCounts: Map<String, Int> = emptyMap(),
    ): List<TubeHomeMix> {
        // One row per channel: watches, where the newest watch stands
        // (lower is newer), followed or not, and the name to show.
        data class Channel(
            val name: String,
            val watches: Int,
            val newest: Int,
            val followed: Boolean,
            val interests: Int = 0,
        ) {
            val score: Int
                get() = watches + interests + if (followed) FOLLOW_WEIGHT else 0
        }

        val byKey = LinkedHashMap<String, Channel>()
        history.forEachIndexed { index, entry ->
            val name = entry.channelName.trim()
            if (name.isEmpty()) return@forEachIndexed
            val key = name.lowercase()
            val old = byKey[key]
            byKey[key] = if (old == null) {
                Channel(name, watches = 1, newest = index, followed = false)
            } else {
                old.copy(watches = old.watches + 1)
            }
        }
        followedNames.forEach { raw ->
            val name = raw.trim()
            if (name.isEmpty()) return@forEach
            val key = name.lowercase()
            val old = byKey[key]
            byKey[key] = if (old == null) {
                // Never watched here: it stands behind every watched
                // channel of the same score, by its newest place.
                Channel(name, watches = 0, newest = Int.MAX_VALUE, followed = true)
            } else {
                old.copy(followed = true)
            }
        }

        interestedCounts.forEach { (raw, count) ->
            val name = raw.trim()
            if (name.isEmpty() || count <= 0) return@forEach
            val key = name.lowercase()
            val old = byKey[key]
            byKey[key] = if (old == null) {
                // Marked but never watched here: behind watched channels
                // of the same score, like a follow.
                Channel(
                    name, watches = 0, newest = Int.MAX_VALUE,
                    followed = false, interests = count,
                )
            } else {
                old.copy(interests = old.interests + count)
            }
        }

        val qualifying = byKey.values
            .filter { it.watches + it.interests >= MIN_WATCHES || it.followed }
            .sortedWith(
                compareByDescending<Channel> { it.score }
                    .thenBy { it.newest }
                    .thenBy { it.name.lowercase() },
            )
        val mixes = mutableListOf<TubeHomeMix>()
        val watchedChannels = byKey.values.count { it.watches > 0 }
        val totalWatches = byKey.values.sumOf { it.watches }
        if (totalWatches >= YOUR_MIX_MIN_WATCHES &&
            watchedChannels >= YOUR_MIX_MIN_CHANNELS
        ) {
            // The mix draws on channels actually watched here; a
            // followed-but-never-watched channel keeps its own mix
            // below instead of standing in for taste not yet shown.
            val watched = qualifying.filter { it.watches > 0 }
                .ifEmpty {
                    byKey.values.filter { it.watches > 0 }
                        .sortedBy { it.newest }
                }
            val top = watched.take(YOUR_MIX_CHANNELS)
            val query = top.joinToString(" OR ") { it.name }
            mixes += TubeHomeMix(
                // The query rides in the id: when the top channels
                // change, this is a different mix and must not serve
                // the old mix's cached page under the same name.
                id = "mix:your:" + query.lowercase(),
                label = "Your Mix",
                query = query,
            )
        }
        qualifying.forEach { channel ->
            mixes += TubeHomeMix(
                id = "mix:" + channel.name.lowercase(),
                label = channel.name + " Mix",
                query = channel.name,
            )
        }
        return mixes.take(MAX_MIXES)
    }
}
