package dev.sourovstore.moviehouse.ui.downloads

import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.MbTmdb
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.PlaySource

/**
 * Which server gets offered first, so that no language is ever lost.
 * =============================================================================
 * The owner's order, 2026-09-21: অডিও যেনো বাদ না যায় — যে যে অডিও ওরা দেয়, আমাদেরও
 * থাকতে হবে. In other words: every language the source catalogue offers must survive
 * into the sheet. The sheet used to sort dash-first and then keep the first six. Measured live against the gateway that same day: Neagley carries
 * its languages as one DASH server each, in MovieBox's own order — Kannada, English,
 * Arabic, French, Spanish, Tamil, Portuguese, Telugu, Hindi, Malayalam. A flat six
 * therefore handed the viewer six languages and quietly dropped Hindi, Telugu,
 * Malayalam and Portuguese: the film would download in a language the viewer never
 * picked. Irumudi's Hindi is a server of its own for the same reason.
 *
 * So the order is built rather than truncated. A server that really answered is never
 * offered after one that did not; inside a group the languages take turns instead of
 * queueing, so the first few entries are a spread of languages rather than the first
 * few of one language. Nothing is cut: every server the title offers survives, which
 * is what keeps the audio menu equal to MovieBox's.
 */
internal fun typeRank(src: PlaySource): Int = when (src.type.lowercase()) {
    "dash", "mpd" -> 0
    "hls", "m3u8" -> 1
    else -> 2
}

/** 0 answered, 1 never contacted, 2 tried and failed. A measured server leads. */
internal fun okRank(src: PlaySource): Int = when (src.ok) {
    true -> 0
    null -> 1
    else -> 2
}

/**
 * The language a server carries, as a key to group by. MovieBox names the edition in
 * the server's own label ("Delta - Hindi", "Epsilon - Kannada dub", "Halo - 720p Tamil"),
 * so the tail after the dash is read, with a resolution and the word "dub" taken off.
 * A server that names no language stands alone under its own name rather than being
 * lumped in with a language it may not carry.
 */
internal fun languageKeyOf(src: PlaySource): String {
    val raw = src.label.ifBlank { src.why.orEmpty() }.ifBlank { src.provider }.trim()
    val tail = raw.substringAfterLast(" - ", raw).trim()
    val words = tail.split(' ', '\u00b7', ',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .filterNot { it.matches(Regex(".*\\d{3,4}p", RegexOption.IGNORE_CASE)) }
        .filterNot { it.equals("dub", true) }
    return (if (words.isEmpty()) tail else words.joinToString(" ")).lowercase().ifBlank { "unknown" }
}

/**
 * Every server, ordered so that the ones that answered come first and the languages
 * are spread rather than stacked. Nothing is dropped — the count in equals the count out.
 */
internal fun downloadOrder(list: List<PlaySource>): List<PlaySource> = buildList {
    for (tier in 0..2) {
        for (type in 0..2) {
            val rows = list.filter { okRank(it) == tier && typeRank(it) == type }
            if (rows.isEmpty()) continue
            val buckets = LinkedHashMap<String, MutableList<PlaySource>>()
            for (s in rows.sortedByDescending { it.height ?: 0 }) {
                buckets.getOrPut(languageKeyOf(s)) { mutableListOf() }.add(s)
            }
            var i = 0
            while (true) {
                var added = false
                for (b in buckets.values) {
                    if (i < b.size) { add(b[i]); added = true }
                }
                if (!added) break
                i += 1
            }
        }
    }
}

/** Languages a title can name in its own brackets, e.g. "Neagley [Hindi]". */
private val TITLE_LANGUAGES = listOf(
    "bengali", "hindi", "tamil", "telugu", "malayalam", "kannada", "marathi",
    "punjabi", "gujarati", "urdu", "english", "spanish", "arabic", "french",
    "portuguese", "russian", "indonesian", "thai", "vietnamese", "korean", "japanese",
    "chinese", "mandarin", "turkish", "german", "italian", "nepali", "sinhala", "odia",
)

/**
 * The language the viewer opened, read from the title MovieBox itself gave the edition:
 * "Irumudi [Hindi]" is a Hindi request, so the Hindi server is the one to land on rather
 * than whichever server happens to sort first. No match leaves the default alone.
 */
internal fun preferredIndex(candidates: List<PlaySource>, title: String): Int {
    if (candidates.isEmpty()) return 0
    val t = title.lowercase()
    val wanted = TITLE_LANGUAGES.firstOrNull { t.contains(it) } ?: return 0
    val hit = candidates.indexOfFirst { languageKeyOf(it).contains(wanted) }
    return if (hit >= 0) hit else 0
}

/**
 * Every source from every answer, none dropped, first appearance wins.
 *
 * The sheet used to take one answer as the whole truth: whatever the player had cached, or
 * whatever one call returned. Measured on the owner's screen (2026-09-21) that was two
 * servers carrying one language where the gateway holds 58 carrying ten, so nine languages
 * were never offered. The three answers are complements — the cache is instant but short,
 * the quick call is measured but not exhaustive, the deep call is exhaustive but slow — so
 * they are merged by URL and the result is the union, never the last one to arrive.
 */
internal fun mergeServerLists(vararg answers: List<PlaySource>): List<PlaySource> =
    answers.flatMap { it }.filter { it.url.isNotBlank() }.distinctBy { it.copyKey }

/**
 * The id the gateway will answer for, out of the id this screen was opened with.
 *
 * One library's titles carry the catalogue's own positive number; the other library's carry a
 * local negative one, invented here so the two spaces can never collide. The gateway only
 * knows the first kind, and asking it with the second returns 404 — measured live on
 * 2026-09-21: /v1/play/tv/273207 answers 200 with its 58 sources, /v1/play/tv/-123456 answers
 * 404. That 404 is why the download sheet fell back to our own resolver for those titles and
 * offered two servers where the catalogue measured ten, which is the fault the owner reported
 * twice. Zero means "the gateway has nothing to say"; it is never sent as an id.
 */
internal fun gatewayIdChoice(localId: Int, bridged: Int?): Int =
    if (localId > 0) localId else (bridged ?: 0)

/**
 * [gatewayIdChoice], with the bridge looked up and the title searched for as a last resort.
 *
 * The page that was reached from a shelf or from history has never run the detail page's own
 * match, so there is no bridge to read; the search is matched the same strict way that page
 * matches it — plain title, same type, same year — so a film of the same name can never hand
 * over its servers.
 */
internal suspend fun gatewayIdFor(localId: Int, title: String, type: String, year: String?): Int {
    if (localId > 0) return localId
    MbTmdb.get(localId)?.let { return it }
    val plain = MovieBoxCards.plainTitle(title)
    return runCatching {
        Api.search(plain).results.firstOrNull { c ->
            c.id > 0 && c.type == type &&
                MovieBoxCards.norm(c.title) == MovieBoxCards.norm(plain) &&
                (year == null || c.year == null || c.year == year)
        }?.id
    }.getOrNull() ?: 0
}
