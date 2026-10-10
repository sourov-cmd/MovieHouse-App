package dev.sourovstore.moviehouse.ui.player

import androidx.media3.common.text.Cue

/**
 * NO SITE ADVERTS IN THE CAPTIONS (lab, 2026-10-10).
 *
 * Library files come as the uploader made them, and their MKVs carry a caption track of their
 * own that opens the film with the uploader's advert: "(rocket) Bookmark Our Main Site — <site>.TOP"
 * and "Downloaded from <site>.NET" over the first minutes of "Qurbani". The player showed it
 * like dialogue. A caption line is dropped here when it is an advert: it names a web address
 * together with an advert phrase, or it names one of the known uploader sites. Dialogue that
 * merely mentions a website ("check google.com") has no advert phrase and stays.
 */
object CueClean {
    private val site = Regex("""(?i)\b(?:www\.)?[a-z0-9][a-z0-9-]{1,40}\.(?:top|net|com|org|xyz|in|me|cc|io|lol|link|li|one|site|online|club|pro|fun|bond|cyou|store|shop|live|tv|co|bd|to|ws|vip)\b""")
    private val pitch = Regex("""(?i)bookmark|downloaded from|download(?:ed)? (?:at|on|from)|visit|main site|join (?:our|us)|telegram|our site|our website|for more|uploaded by|encoded by|ripped by|subscribe""")
    private val known = Regex("""(?i)cinefreak|movielinkbd|fsldownload|cinecloud""")

    /** True when a caption line is the uploader's advert, not dialogue. */
    fun isAdvert(line: String): Boolean =
        known.containsMatchIn(line) || (site.containsMatchIn(line) && pitch.containsMatchIn(line))

    /** True when a track name is a site's stamp ("CINEFREAK.TOP", "CINEFREAK SUB", "www.x.lol") rather than a description. */
    fun isSiteName(name: String): Boolean = known.containsMatchIn(name) || site.containsMatchIn(name)

    /** The caption text with every advert line removed ("" when nothing else is left). */
    fun text(raw: String?): String =
        raw.orEmpty().lines().filterNot { isAdvert(it) }.joinToString("\n").trim()

    /** The cues to draw: advert cues dropped, a mixed cue keeps its other lines. */
    fun cues(cues: List<Cue>): List<Cue> = cues.mapNotNull { c ->
        val t = c.text?.toString() ?: return@mapNotNull c       // a bitmap cue has no text to judge
        val kept = text(t)
        when {
            kept.isEmpty() -> null
            kept == t.trim() -> c
            else -> c.buildUpon().setText(kept).build()
        }
    }
}
