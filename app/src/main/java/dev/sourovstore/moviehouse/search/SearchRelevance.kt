package dev.sourovstore.moviehouse.search

/**
 * How well a title answers what was typed. The gateway hands back TMDB's popularity
 * order, which is right for a shelf and wrong for a search box: for "sister in law f"
 * it put three titles that merely contain the words above the one whose name literally
 * starts with them, and MovieBox hits were appended after all of it, so an exact match
 * sat twelfth.
 *
 * Ordered here by what the typist can see: whether the whole query appears in the
 * title and where it appears. Ties keep the order they arrived in, so within one tier
 * TMDB's popularity and MovieBox's own ranking still decide. A query that matches
 * nothing in particular leaves every tier equal and the incoming order stands.
 */
internal fun relevance(title: String, query: String): Int {
    val t = title.lowercase().trim()
    val q = query.lowercase().trim()
    if (q.isEmpty()) return 0
    // Separators people leave out: "sister in law" must match "Sister-in-Law".
    val ts = t.filter { it.isLetterOrDigit() }
    val qs = q.filter { it.isLetterOrDigit() }
    if (t == q || ts == qs) return 0                        // exactly what was typed
    if (t.startsWith(q) || ts.startsWith(qs)) return 1      // title begins with it
    if (wordStart(t, q) || wordStart(ts, qs)) return 2      // begins at a word inside
    if (t.contains(q) || ts.contains(qs)) return 3          // appears somewhere
    // Nothing contiguous matched, so fall back to the words: how many typed words are
    // missing, and how deep into the title the first one lands.
    val tw = words(t)
    val qw = words(q)
    if (qw.isEmpty()) return 4
    val missing = qw.count { w -> tw.none { it == w || it.startsWith(w) } }
    val depth = tw.indexOfFirst { it.startsWith(qw[0]) }.let { if (it < 0) 5 else minOf(it, 5) }
    return 4 + missing * 3 + depth
}

/** True when the query starts at a word boundary inside the title. */
internal fun wordStart(t: String, q: String): Boolean {
    var i = t.indexOf(q)
    if (i == 0) return true
    while (i > 0) {
        if (!t[i - 1].isLetterOrDigit()) return true
        i = t.indexOf(q, i + 1)
    }
    return false
}

/** Title split on anything that is not a letter or digit, so hyphens stop mattering. */
internal fun words(s: String): List<String> =
    s.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(" ").filter { it.isNotEmpty() }

