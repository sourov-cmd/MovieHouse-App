package dev.sourovstore.moviehouse.data

import java.util.Locale

/**
 * Where the viewer is, in the exact spelling the library's catalogue filter accepts.
 * =============================================================================
 * THE OWNER'S QUESTION, 2026-09-17: *“আমাদের Clips এ যে শর্টসগুলো চলে সেগুলো অন্য ভাষায়
 * চলতেছে কিন্তু [MovieBox] এ আবার বাংলায় চলতেছে কেনো এমন পার্থক্য → আমার মনে হয় ইউজারের দেশ
 * অনুযায়ী মনে হয় ভাষা কাজ করে তাই না?”*
 *
 * He guessed right, and the difference was on our side. Measured against the library on
 * 2026-09-17, one call, one field changed:
 *
 *     subjectType 7, no country          -> 20 shorts, none of them Bengali
 *     subjectType 7, country=Bangladesh  ->  7 Bengali shorts (Garage-er Gangster, 999 …),
 *                                            ZERO overlap with the list above
 *
 * Changing the client's `system_language` or `region` instead changes nothing at all — the
 * feed is chosen by this one filter. Our requests never carried it, so every viewer got
 * the same foreign feed.
 *
 * The country name must be the English one the filter honours (“Bangladesh”, not “BD” and
 * not a localised name), which is what [countryName] produces from the phone's own locale.
 * A handful of names the catalogue spells its own way are mapped explicitly; everything
 * else comes from the platform, and an unknown country simply means the feed is the
 * global one, exactly as before.
 */
object MbRegion {

    /** The catalogue's spelling for the places it spells differently from the platform. */
    private val ALIASES = mapOf(
        "KR" to "Korea",
        "KP" to "Korea",
        "TW" to "China",
        "HK" to "China",
        "MO" to "China",
        "AE" to "Egypt",          // their Arabic shelf is filed under Egypt
    )

    /**
     * WHO ELSE'S SHORTS A VIEWER HERE CAN FOLLOW (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *“আমাদের এখনো কিন্তু শর্ট ভিডিওতে অন্য ভাষার শর্টসগুলো আসতেছে এগুলো দেশ অনুযায়ী কাজ করার
     * কথা না বলেন।”*
     *
     * The country filter alone cannot carry the feed, and that is a fact about their
     * library rather than an opinion. Measured 2026-09-18, subjectType 7, one country per
     * call, every page read to the end:
     *
     *     Bangladesh    7 rows   (2 `bn`, 4 “English”, 1 blank)
     *     India       140 rows   (103 `hi`, 13 `ta`, 8 `ml`, 7 `kn`, 6 `te`, 3 `en`)
     *     Pakistan     33 rows
     *     Nepal         0 rows        Sri Lanka   0 rows
     *     no country  180 rows   (United States, China, France — `en` and `fr` only)
     *
     * Seven shorts is a minute of swiping, so after the viewer's own country the feed
     * continues with the nearest libraries that do hold shorts — their own language first
     * inside those — and only then with the global section. Nothing is hidden: the same
     * shorts as before are still reachable, further down.
     */
    private val NEIGHBOURS = mapOf(
        "Bangladesh" to listOf("India", "Pakistan"),
        "India" to listOf("Bangladesh", "Pakistan"),
        "Pakistan" to listOf("India"),
        "Nepal" to listOf("India"),
        "Sri Lanka" to listOf("India"),
    )

    /** The nearby catalogues to read after this viewer's own, in order. */
    fun neighbours(country: String): List<String> = NEIGHBOURS[country].orEmpty()

    /**
     * Their `language` field spells itself two ways — a code (`bn`, `hi`) on some rows and
     * an English name (“English”) on others, both measured on the same day — so it is
     * normalised to a lower-case code before anything compares it.
     */
    private val LANG_NAMES = mapOf(
        "english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi",
        "urdu" to "ur", "tamil" to "ta", "telugu" to "te", "malayalam" to "ml",
        "kannada" to "kn", "marathi" to "mr", "punjabi" to "pa", "arabic" to "ar",
        "korean" to "ko", "japanese" to "ja", "chinese" to "zh", "french" to "fr",
        "spanish" to "es", "indonesian" to "id", "thai" to "th", "nepali" to "ne",
        "sinhala" to "si", "filipino" to "fil", "russian" to "ru", "turkish" to "tr",
    )

    /** One of their `language` values as a code, or “” when they published nothing. */
    fun language(raw: String?): String {
        val t = raw?.trim()?.lowercase().orEmpty()
        if (t.isEmpty()) return ""
        LANG_NAMES[t]?.let { return it }
        return if (t.length in 2..3 && t.all { it in 'a'..'z' }) t else ""
    }

    /** The viewer's own language as a code, from the phone's locale. “” when unknown. */
    fun languageCode(locale: Locale = Locale.getDefault()): String =
        language(locale.language)

    /**
     * The catalogue's own spelling of a language code, which is also how it tags an edition
     * in a title: `bn` → “Bengali”, so a `[Bengali]` dub can be recognised by name. “” when
     * the code is not one they publish.
     *
     * THE OWNER, 2026-09-18: *“এখন আমাদের শর্টস মানে clip গুলো Moviebox এর মতো ইউজারের country
     * অনুযায়ী না কি অনুযায়ী যেনো সেই ভাষায় শোনায় কিন্তু আমাদেরতো অন্য ভাষায় শোনাচ্ছে সবসময়।”*
     *
     * His own screenshot of their feed answers how they do it: `Where is Home [Bengali]`,
     * EP01/EP70 — a Chinese short drama, played in its BENGALI edition. Their shorts are not
     * Bengali by country (Bangladesh holds seven short subjects in total, measured
     * 2026-09-18); they are Bengali because the app opens the Bengali DUB of a foreign short.
     * That is what this name is for.
     */
    /**
     * A shelf's `classify` value as a language code: “Bengali dub” → `bn`. “” when blank.
     *
     * THE OWNER'S OWN STANDING ORDER, 2026-09-21: *“STOP GUESSING”* — so this was read out of
     * MovieBox's own API from the sandbox the same morning, not inferred:
     *
     *   subjectType 7 + classify “Bengali dub” → 20 rows, 3 with corner “Bengali”
     *   subjectType 7 + classify “Hindi dub”   → 20 rows, 18 with corner “Hindi”
     *   subjectType 7 + classify “Tamil dub”   → 19 rows, 14 with corner “Tamil”
     *   subjectType 7 + classify “Bangla”      →  0 rows   (not a value they know)
     *
     * Two things follow, and both matter:
     *  - the server's own spelling is the English “<Language> dub”, exactly as this class
     *    always said; a value it does not know is answered with the general catalogue;
     *  - the server's filter is LOOSE — it answered “Tamil dub” with five Telugu rows — so
     *    a shelf that promises one language has to say so itself. That is [inLanguage].
     */
    fun classifyCode(classify: String?): String = language(classify?.trim()?.substringBefore(' '))

    fun languageName(code: String): String {
        val c = code.trim().lowercase()
        if (c.isEmpty()) return ""
        return LANG_NAMES.entries.firstOrNull { it.value == c }
            ?.key?.replaceFirstChar { ch -> ch.uppercase() }.orEmpty()
    }

    /**
     * The same rows, with the ones in the viewer's language in front and everything else
     * behind in the order the library gave it. A stable partition: nothing is dropped and
     * no row changes place inside its group.
     */
    fun <T> speakersFirst(rows: List<T>, mine: String, lang: (T) -> String?): List<T> {
        if (mine.isBlank() || rows.size < 2) return rows
        val (ours, rest) = rows.partition { language(lang(it)) == mine }
        return ours + rest
    }

    /**
     * The device's country as the catalogue names it, or “” when the phone does not say.
     *
     * Read from the locale rather than from an IP lookup on purpose: it needs no network,
     * no permission and no third party, it is what the viewer set themselves, and it is
     * stable offline.
     */
    fun countryName(locale: Locale = Locale.getDefault()): String {
        val code = locale.country.trim().uppercase()
        if (code.length != 2) return ""
        ALIASES[code]?.let { return it }
        val name = Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH)
        // getDisplayCountry hands the code back when it knows nothing about it.
        return if (name.isBlank() || name.equals(code, true)) "" else name
    }
}
