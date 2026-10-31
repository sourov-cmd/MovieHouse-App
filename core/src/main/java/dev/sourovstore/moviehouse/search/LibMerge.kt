package dev.sourovstore.moviehouse.search

import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards

/**
 * ONE LIST, EACH WORK ONCE (owner, 2026-10-10)
 * =============================================================================
 * Two reports, one fix. *"The Man from Toronto"* typed exactly: the MovieHouse Library's copy sat in its own
 * section under every MovieBox row, and those rows kept paging, so it took 17 swipes to reach. And:
 * *"একই ক্যাটাগরি এবংকি একই ভিডিও ডাবল ডাবল হবে না তো"* — a work both sources carry must not be listed twice.
 *
 * So a Library card joins the one result list, ranked by the same relevance as everything else (an exact
 * title is at the top whichever source holds it), unless MovieBox already lists the same work in the same
 * language — then MovieBox's card stands alone (it is the one with the editions, subtitles and download
 * list), and the Library copy stays its backup: the title page offers "Watch from Library" when MovieBox
 * cannot play it (DetailScreen, Api.libMatch). A Library copy in a language MovieBox does not list — the
 * Bengali dubs people come for — is a different thing to watch and is shown. So is any Library copy of a
 * work MovieBox lists only as "Coming Soon" (no file): then the Library's is the copy that plays.
 */
object LibMerge {

    /** The language(s) a card is in, as short codes; empty when the card does not say. */
    fun langs(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.lowercase()
            .replace(Regex("\\b(org|original|dubbed|dub|audio|dual|multi|clean|line|hq|esub|subs?)\\b"), " ")
            .split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            .mapNotNull { w -> if (w.length == 2) w.takeIf { it in CODES } else code(w) }.toSet()
    }

    /** Codes the origin publishes in `language` (it sends "hi", "en" as often as "Hindi"). */
    private val CODES = setOf("bn", "hi", "en", "ta", "te", "ml", "kn", "ko", "ja", "zh", "id", "es", "ru", "tr", "ur", "pa", "mr", "gu", "th", "fr", "de", "ar")

    private fun code(w: String): String? = when {
        w.startsWith("bang") || w.startsWith("beng") -> "bn"
        w.startsWith("hind") -> "hi"
        w.startsWith("eng") -> "en"
        w.startsWith("tam") -> "ta"
        w.startsWith("tel") -> "te"
        w.startsWith("mal") -> "ml"
        w.startsWith("kan") -> "kn"
        w.startsWith("kor") -> "ko"
        w.startsWith("jap") -> "ja"
        w.startsWith("chi") || w.startsWith("man") || w.startsWith("can") -> "zh"
        w.startsWith("ind") -> "id"
        w.startsWith("spa") -> "es"
        w.startsWith("rus") -> "ru"
        w.startsWith("tur") -> "tr"
        w.startsWith("urd") -> "ur"
        w.startsWith("pun") -> "pa"
        w.startsWith("mar") -> "mr"
        w.startsWith("guj") -> "gu"
        w.startsWith("tha") -> "th"
        w.startsWith("fre") || w.startsWith("fra") -> "fr"
        w.startsWith("ger") || w.startsWith("deu") -> "de"
        w.startsWith("ara") -> "ar"
        else -> null
    }

    /** The language a MovieBox card stands for: its `[Hindi]` edition tag, else the catalogue's language. */
    fun movieBoxLangs(c: Card): Set<String> {
        val tag = Regex("\\[([^\\]]+)\\]").find(c.title)?.groupValues?.get(1)
        return langs(tag).ifEmpty { langs(c.mbLang) }
    }

    private fun key(title: String): String = MovieBoxCards.norm(MovieBoxCards.plainTitle(title))

    private fun yearsClose(a: String?, b: String?): Boolean {
        val x = a?.take(4)?.toIntOrNull() ?: return true
        val y = b?.take(4)?.toIntOrNull() ?: return true
        return kotlin.math.abs(x - y) <= 1
    }

    /**
     * The Library cards worth showing beside [movieBox]: every one, except a copy of a work MovieBox lists
     * whose languages MovieBox already covers. A MovieBox copy that names no language counts as the
     * original; against it only a Bengali copy is "another language" (the dubs this library is known for).
     */
    fun keep(lib: List<Card>, movieBox: List<Card>): List<Card> {
        if (lib.isEmpty() || movieBox.isEmpty()) return lib
        val byKey = movieBox.groupBy { key(it.title) }
        return lib.filter { l ->
            // only a MovieBox copy that PLAYS covers a work: a "Coming Soon" row has no file, and hiding the
            // Library's playable copy behind it is exactly the dead end the backup exists for (Gopal Bhar, 2026-10-10)
            // the Library may know the work by another name than MovieBox does (its `aka`, 2026-10-12)
            val names = listOfNotNull(key(l.title), l.aka?.let { key(it) }?.takeIf { it.isNotEmpty() }).distinct()
            val same = names.flatMap { byKey[it].orEmpty() }.distinct()
                .filter { m -> !m.comingSoon && m.type == l.type && yearsClose(m.year, l.year) }
            if (same.isEmpty()) return@filter true
            val covered = same.flatMap { movieBoxLangs(it) }.toSet()
            val mine = langs(l.mbLang ?: l.corner)
            when {
                mine.isEmpty() -> false
                covered.isEmpty() -> "bn" in mine
                else -> !covered.containsAll(mine)
            }
        }
    }
}
