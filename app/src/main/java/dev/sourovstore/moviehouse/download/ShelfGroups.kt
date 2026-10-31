package dev.sourovstore.moviehouse.download

/**
 * SERIES DOWNLOADS AS FOLDERS (owner, 2026-10-31)
 * =============================================================================
 * *"MovieBox এ সিরিজগুলো ডাউনলোড করলে একটা ফোল্ডার হিসেবে দেখায়"*. Episodes of one show
 * are gathered under one folder row on the shelf; a film stays a row of its own. Nothing is
 * moved on disk — this is only how the shelf is drawn, so playing, resuming, deleting and the
 * 30-day clock work exactly as before, episode by episode.
 *
 * A show is recognised by MovieBox's own subject id when it has one (a MovieBox-only title's
 * tmdbId is a placeholder that changes between app starts), otherwise by its TMDB id. A show
 * with a single episode on the phone stays a plain row: a folder holding one thing is a tap
 * for nothing. Episodes inside a folder are in season/episode order.
 */
sealed class ShelfEntry<T> {
    data class Single<T>(val item: T) : ShelfEntry<T>()
    data class Folder<T>(
        val key: String,
        val title: String,
        val poster: String?,
        /** In season, then episode order. */
        val episodes: List<T>,
    ) : ShelfEntry<T>()
}

object ShelfGroups {

    /** The show a download belongs to, or null for anything that is not an episode. */
    fun showKey(meta: DownloadMeta?): String? {
        if (meta == null || meta.type != "tv") return null
        if (meta.mbId.isNotBlank()) return "mb:${meta.mbId}"
        if (meta.tmdbId != 0) return "tv:${meta.tmdbId}"
        return meta.title.trim().lowercase().takeIf { it.isNotEmpty() }?.let { "t:$it" }
    }

    /**
     * Shelf order is kept: a folder takes the place of its first episode in [items], every
     * other entry keeps its place.
     */
    fun <T> group(items: List<T>, metaOf: (T) -> DownloadMeta?): List<ShelfEntry<T>> {
        val metas = items.map { runCatching { metaOf(it) }.getOrNull() }
        val byShow = LinkedHashMap<String, MutableList<Int>>()
        metas.forEachIndexed { i, m -> showKey(m)?.let { byShow.getOrPut(it) { ArrayList() }.add(i) } }
        val out = ArrayList<ShelfEntry<T>>()
        val emitted = HashSet<String>()
        items.forEachIndexed { i, item ->
            val key = showKey(metas[i])
            val members = key?.let { byShow[it] }
            if (key == null || members == null || members.size < 2) {
                out.add(ShelfEntry.Single(item)); return@forEachIndexed
            }
            if (!emitted.add(key)) return@forEachIndexed
            val sorted = members.sortedWith(
                compareBy<Int>({ metas[it]?.season ?: Int.MAX_VALUE }, { metas[it]?.episode ?: Int.MAX_VALUE })
            )
            val first = metas[members.first()]
            out.add(
                ShelfEntry.Folder(
                    key = key,
                    title = first?.title?.ifBlank { null } ?: "Series",
                    poster = members.firstNotNullOfOrNull { metas[it]?.poster?.takeIf { p -> p.isNotBlank() } },
                    episodes = sorted.map { items[it] },
                )
            )
        }
        return out
    }

    /** "S1 E3 · The Name" — the heading of an episode inside its folder. */
    fun episodeHeading(meta: DownloadMeta?): String? {
        if (meta == null || meta.season == null || meta.episode == null) return null
        val base = "S${meta.season} E${meta.episode}"
        val name = meta.episodeTitle?.trim().orEmpty()
        return if (name.isEmpty() || name.equals(base, true)) base else "$base · $name"
    }

    /** "3 episodes · Season 1–2". */
    fun folderSummary(metas: List<DownloadMeta?>): String {
        val n = metas.size
        val seasons = metas.mapNotNull { it?.season }.distinct().sorted()
        val s = when {
            seasons.isEmpty() -> null
            seasons.size == 1 -> "Season ${seasons[0]}"
            else -> "Seasons ${seasons.joinToString(", ")}"
        }
        return listOfNotNull("$n episodes", s).joinToString("  ·  ")
    }
}
