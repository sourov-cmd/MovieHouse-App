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
}
