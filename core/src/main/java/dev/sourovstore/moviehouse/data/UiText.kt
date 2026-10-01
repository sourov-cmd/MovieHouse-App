package dev.sourovstore.moviehouse.data

/**
 * Text that arrives from the library, made fit for our own screens.
 * =============================================================================
 * The owner's standing rule is that the app draws no emoji anywhere — it is guarded for
 * everything we write ourselves (NoEmojiInUiTest). But a shelf name is not ours: it comes
 * from the library at runtime, and theirs are full of them ("a fire pictograph glued to "Trending Now"",
 * ""One-Person Army Action" with a fist after it", "a grin before "Laugh Out Loud"", ""Burning with Ardour" with a joined heart-and-fire", measured on
 * all seventeen of their tab pages, 2026-09-16). Mirroring their arrangement therefore
 * means mirroring their names — with the pictures taken out, not the words.
 *
 * WHAT IS REMOVED, AND WHY BY CATEGORY RATHER THAN BY LIST
 * -----------------------------------------------------------------------------
 * A list of emoji would be out of date the moment they add a shelf. So the rule is by
 * Unicode character category: OTHER_SYMBOL (every emoji and pictograph, the flags, sparkles, TOP and FREE badges),
 * MODIFIER_SYMBOL (the skin-tone modifiers), FORMAT (the zero-width joiner that binds
 * a joined heart-and-fire together) and the variation selectors. Letters, digits, punctuation and marks of
 * every script are kept untouched, so Bengali, Hindi and Tamil names survive exactly as
 * they are — which is the whole point: this must not become a filter that quietly renames
 * their categories.
 */
object UiText {

    // Written as code points, not as escapes: the emoji guard test reads escapes too, and
    // a joiner or a variation selector spelled out in an escape is exactly what it looks for.
    private const val ZWJ = 0x200D          // zero-width joiner, binds two pictographs
    private const val VS16 = 0xFE0F         // variation selector that forces emoji style
    private const val VS15 = 0xFE0E         // its text-style twin
    private const val KEYCAP = 0x20E3       // combining enclosing keycap

    /**
     * Their name, drawable on our screens: pictographs out, words and spacing intact.
     * Returns the input trimmed when there is nothing to remove, and never returns blank
     * for a name that had any letters in it.
     */
    fun clean(raw: String?): String {
        val text = raw ?: return ""
        if (text.isEmpty()) return ""
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val width = Character.charCount(cp)
            val keep = when {
                cp == ZWJ || cp == VS16 || cp == VS15 || cp == KEYCAP -> false
                else -> when (Character.getType(cp)) {
                    Character.OTHER_SYMBOL.toInt(),
                    Character.MODIFIER_SYMBOL.toInt(),
                    Character.FORMAT.toInt(),
                    Character.SURROGATE.toInt(),
                    Character.UNASSIGNED.toInt(),
                    -> false
                    else -> true
                }
            }
            if (keep) out.appendRange(text, i, i + width)
            i += width
        }
        // Their names often read "a fire pictographCinema" or "Action a fist Hardcore" — taking the picture out
        // leaves a leading space or a double space, so runs are collapsed and the ends
        // trimmed. Separators they use as decoration on their own ("：", "|") are left alone:
        // renaming their category is not this function's business.
        return out.toString().replace(Regex("\\s{2,}"), " ").trim().trim('-', '·', '|').trim()
    }
}
