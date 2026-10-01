package dev.sourovstore.moviehouse.data

/**
 * THE `[Hindi]` / `[Tamil]` BESIDE THE TITLE IS THE AUDIO THAT IS PLAYING (owner, 2026-09-22)
 * =============================================================================
 * *"আর ভাই এখানে Audio পরিবর্তন করলেতো এখানে টাইটেলটার পাশে দেওয়া দরকার সেটা কোন ভাষায় [Hindi],
 * [Tamil] এরকম করে কিন্তু এখানে পরিবর্তন হচ্ছে না"*
 *
 * He filmed it: the page opened on `Irumudi [Hindi]`, he switched the audio to Malayalam and then
 * to Tamil, the files and the sizes changed underneath (399.2MB → 421.7MB → 282.4MB, so the app
 * really did move to the other edition) and the title went on saying `[Hindi]`.
 *
 * The cause is that the tag was never derived from anything: it is part of the catalogue's own
 * title string for the subject the page was OPENED with, and an edition change swaps the subject
 * without touching that string. So the tag is computed here instead, from the chosen edition, in
 * one place — the page title, the download sheet, the player's title and the row a download is
 * filed under all call this, and they cannot disagree with each other.
 *
 * Two rules, and neither invents a language:
 *  1. The tag is the chosen edition's OWN name (MovieBox's `lanName`: "Tamil dub", "Hindi dub"),
 *     with the word "dub"/"dubbed"/"audio" removed — `[Tamil]`, the form he asked for.
 *  2. "Original Audio" is not a language, so for the original edition the title keeps whatever
 *     tag the catalogue itself put there (`Irumudi [Hindi]` stays `[Hindi]`) and a title with no
 *     tag stays untagged. Nothing is guessed from the file, the poster or the country.
 */
object EditionTitle {

    private val BRACKET = Regex("\\[[^\\]]*\\]")
    private val DUB_WORDS = Regex("(?i)\\b(dub|dubbed|dubbing|audio|version)\\b")

    /** The title with every `[...]` tag taken off, spacing tidied. Nothing else is touched. */
    fun untagged(title: String?): String =
        (title ?: "").replace(BRACKET, " ").replace(Regex("\\s+"), " ").trim()

    /** The tag the catalogue's own title carries, e.g. `Irumudi [Hindi]` → `Hindi`. */
    fun tagIn(title: String?): String? =
        BRACKET.find(title ?: "")?.value?.removePrefix("[")?.removeSuffix("]")?.trim()
            ?.takeIf { it.isNotEmpty() }

    /**
     * The language word for one edition, or null when the edition names no language.
     *
     * `original` is MovieBox's own flag on the edition. An original edition carries the film's
     * own audio, which the edition list calls "Original Audio" — a label, not a language — so the
     * caller falls back to the title's own tag for it.
     */
    fun tagFor(editionName: String?, original: Boolean): String? {
        val raw = editionName?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (original && raw.contains("original", ignoreCase = true)) return null
        if (raw.equals("original", ignoreCase = true)) return null
        val cleaned = raw.replace(DUB_WORDS, " ").replace(Regex("\\s+"), " ").trim()
        if (cleaned.isEmpty()) return null
        // "tamil" → "Tamil"; a name that is already capitalised or is a code ("ptbr") is left alone.
        val head = cleaned.first()
        return if (head.isLowerCase()) head.uppercaseChar() + cleaned.substring(1) else cleaned
    }

    /**
     * What the title should read as, for a given chosen edition.
     *
     * Used by the watch page's title row, the download sheet's header and movie row, the player's
     * title and the metadata a download is saved with, so all four say the same language at the
     * same moment.
     */
    fun display(title: String?, editionName: String?, original: Boolean): String {
        val base = untagged(title)
        val tag = tagFor(editionName, original) ?: tagIn(title)
        return if (tag.isNullOrBlank()) base else "$base [$tag]"
    }

    /** [display] for one of MovieBox's own edition records, or the plain title when none is chosen. */
    fun display(title: String?, edition: MovieBoxMobile.Dub?): String =
        if (edition == null) (title ?: "") else display(title, edition.name, edition.original)
}
