package dev.sourovstore.moviehouse.data

/**
 * Warmed while the detail page is open so the Play tap has nothing to wait for. The
 * gateway also caches at the edge, so this is the second of three layers: memory here,
 * edge cache there, and only then the resolvers.
 */
object PlayCache {
    private const val TTL = 150_000L
    private val map = HashMap<String, Pair<Long, PlayResponse>>()

    fun key(type: String, id: Int, season: Int?, episode: Int?) =
        "$type:$id:${season ?: 0}:${episode ?: 0}"

    fun get(type: String, id: Int, season: Int?, episode: Int?): PlayResponse? {
        val e = map[key(type, id, season, episode)] ?: return null
        if (System.currentTimeMillis() - e.first > TTL) return null
        return e.second
    }

    fun put(type: String, id: Int, season: Int?, episode: Int?, value: PlayResponse) {
        map[key(type, id, season, episode)] = System.currentTimeMillis() to value
    }

    /** সাইন-আউটের পর — আগের ইউজারের জন্য মাপা সার্ভারের লিংকগুলো আর রাখা হয় না। */
    fun clear() { map.clear() }
}

/**
 * A live playback being handed from one surface to another: the small player on the
 * detail page to the full screen one, and back again. It carries the already measured
 * server list, which server is running and where the viewer had got to, so neither
 * direction has to look for a server again or start the film from the beginning.
 */
object Handoff {
    private var key: String? = null
    var positionMs: Long = 0L; private set
    var sources: List<PlaySource> = emptyList(); private set
    var chosenUrl: String? = null; private set
    private var at: Long = 0L

    fun put(type: String, id: Int, season: Int?, episode: Int?, positionMs: Long, sources: List<PlaySource>, chosenUrl: String?) {
        key = PlayCache.key(type, id, season, episode)
        this.positionMs = positionMs
        this.sources = sources
        this.chosenUrl = chosenUrl
        at = System.currentTimeMillis()
    }

    /** True when this exact title and episode was just handed over, within the last minute. */
    fun matches(type: String, id: Int, season: Int?, episode: Int?): Boolean =
        key == PlayCache.key(type, id, season, episode) && System.currentTimeMillis() - at < 60_000

    /** Matches the title, whichever episode: used by the detail page when the player closes. */
    fun matchesTitle(type: String, id: Int): Boolean =
        key?.startsWith("$type:$id:") == true && System.currentTimeMillis() - at < 60_000

    fun seasonEpisode(): Pair<Int?, Int?> {
        val p = key?.split(":") ?: return null to null
        if (p.size < 4) return null to null
        return p[2].toIntOrNull()?.takeIf { it > 0 } to p[3].toIntOrNull()?.takeIf { it > 0 }
    }

    fun clear() { key = null; sources = emptyList(); chosenUrl = null; positionMs = 0L }
}

/**
 * Where a MovieBox-only title keeps its own identity.
 *
 * A row that exists solely in MovieBox's catalogue has no TMDB id, so it travels
 * through the app under a negative placeholder. The gateway answers 404 for that
 * placeholder, which is correct — it has never heard of the title — but the players
 * only receive the id, not the card, so without somewhere to look the placeholder up
 * they would ask the gateway, take the 404, and report that no server has the film.
 * Registering the subject here when the card is opened lets any surface resolve the
 * real MovieBox subject from the id alone.
 */
object MbRegistry {
    data class Entry(val subjectId: String, val detailPath: String, val title: String, val year: String?)

    private val map = HashMap<Int, Entry>()

    fun put(id: Int, subjectId: String, detailPath: String, title: String, year: String?) {
        // A blank path used to drop the whole entry. The path only matters to the web
        // fallback; the subject is what everything that can actually play needs, and the
        // watch page's audio picker hands over an edition's subject with no path of its
        // own (their `dubs` list carries subject ids and names, nothing else).
        if (subjectId.isBlank()) return
        map[id] = Entry(subjectId, detailPath, title, year)
        Settings.rememberMbIdentity(id, subjectId, detailPath, title, year)
    }

    /**
     * Their identity for one of our local ids, from this run or from the last one.
     * -------------------------------------------------------------------------
     * The owner's report, 2026-09-15: *"এখানে Moviebox এর গুলো Watch History তে দেখাচ্ছে
     * ওইগুলো থেকে Play করলে আবার চলে না কিন্তু এমনিতেই অন্য যায়গা থেকে চলে"*.
     *
     * This map was the reason. A title that exists only in that library has no TMDB id, so
     * the app invents a local number for it — and everything that can actually play it (the
     * subject id and its detail path) lived here, in memory, put down when the card was
     * tapped. Watch History is on disk and outlives the process, so after a restart it held
     * a row whose number pointed at nothing: the player had no subject to ask for, fell
     * back to searching by a name it had no year for, and the row would not play. Opening
     * the same title from a shelf worked, because that put the identity back first.
     *
     * So the identity is written next to the position it belongs with, and read back here.
     */
    fun get(id: Int): Entry? = map[id] ?: Settings.mbIdentity(id)?.also { map[id] = it }

    /**
     * Their subject for a title we only know by name, if some screen in this session
     * already opened it. Used by the TV-door retry, which must ask for one exact
     * subject and has no search path of its own; a null here simply means that retry
     * does not happen.
     */
    fun subjectOf(title: String): String? {
        if (title.isBlank()) return null
        val want = title.trim().lowercase()
        return map.values.firstOrNull { it.title.trim().lowercase() == want }?.subjectId
    }
}

/**
 * What the library has for a title, when what it has is not what was asked for.
 *
 * Written by the resolver at the moment an episode comes back with nothing, read by the
 * screen that has to tell the viewer something true. Today it carries one fact — the
 * seasons that do exist — because that is the one the owner ran into: our catalogue
 * offers Bigg Boss [Hindi] from season 1 while the library holds 14 to 20, so "season 1
 * episode 1" can never play and an error about reaching MovieHouse is the wrong thing to
 * say. In memory only: it describes this minute's answer from a library we do not own.
 */
object MbAvailability {
    private val seasons = HashMap<String, List<Int>>()
    /** subjectId -> season number -> how many episodes that season really has. */
    private val episodes = HashMap<String, Map<Int, Int>>()

    fun remember(subjectId: String, have: List<Int>) {
        if (subjectId.isBlank() || have.isEmpty()) return
        seasons[subjectId] = have
    }

    /**
     * Their whole season map for one subject, as `season-info` answered it.
     *
     * Kept so that an episode that does not exist can be *named* as such instead of being
     * reported as a network failure: *"Tohfa এটার প্রথমটা চলে আর পরেরগুলো চলে না"* (owner,
     * 2026-09-18) — measured the same day, their `season-info` for that subject says the
     * season holds one episode, so the second chip could never have played.
     */
    fun rememberEpisodes(subjectId: String, map: Map<Int, Int>) {
        if (subjectId.isBlank() || map.isEmpty()) return
        episodes[subjectId] = map
        remember(subjectId, map.keys.sorted())
    }

    /** How many episodes that season holds, or null when we have never been told. */
    fun maxEpOf(subjectId: String?, season: Int?): Int? {
        if (subjectId.isNullOrBlank() || season == null) return null
        return episodes[subjectId]?.get(season)?.takeIf { it > 0 }
    }

    fun seasonsOf(subjectId: String?): List<Int> =
        if (subjectId.isNullOrBlank()) emptyList() else seasons[subjectId].orEmpty()

    /** "Season 14-20" style summary, ready for a screen. Empty when nothing is known. */
    fun seasonSummary(subjectId: String?): String {
        val have = seasonsOf(subjectId)
        if (have.isEmpty()) return ""
        val runs = mutableListOf<Pair<Int, Int>>()
        for (n in have.sorted()) {
            val last = runs.lastOrNull()
            if (last != null && n == last.second + 1) runs[runs.size - 1] = last.first to n
            else runs.add(n to n)
        }
        return runs.joinToString(", ") { (a, b) -> if (a == b) "$a" else "$a-$b" }
    }
}

/**
 * A MovieBox-only title matched to its TMDB entry — used for captions and nothing else.
 * =============================================================================
 * CORRECTION, 2026-09-14. What this note used to say — "their four caption endpoints all
 * answer 404, `extCaptions` came back empty on all fifteen titles probed" — is wrong, and
 * it was wrong in a way that cost the app every caption that library has. That probe went
 * through their web flow, which no longer carries anything. Asked on the mobile API, with
 * the `resourceId` that play-info hands out alongside the stream, `get-ext-captions`
 * answers HTTP 200 with real signed `.srt` files: Game of Thrones season 1 episode 1
 * returns English and বাংলা, Animal returns ten languages. Without the resourceId the same
 * call returns an empty list, which is almost certainly how the original mistake was made.
 * Those captions are now fetched (see MovieBoxMobile.captions) and merged with ours.
 *
 * Our own subtitle service still runs underneath and is still keyed on TMDB ids, so a
 * title keeps every caption it already had; the match below is what lets a title that
 * exists only in that library reach it.
 *
 * This holds the match: MovieBox title to TMDB id, found through the gateway's own search.
 * It is deliberately never used for playback or for the detail page — a wrong match would
 * then mean the wrong film. A wrong caption is visible, correctable and costs nothing else,
 * and the match itself is only accepted when the normalised titles are identical.
 */
object MbTmdb {
    private val map = HashMap<Int, Int>()

    fun put(placeholderId: Int, tmdbId: Int) {
        if (tmdbId > 0) map[placeholderId] = tmdbId
    }

    /** The TMDB id to ask captions for, or null when no confident match was found. */
    fun get(placeholderId: Int): Int? = map[placeholderId]
}
