package dev.sourovstore.moviehouse.data

import java.util.Locale

/**
 * Where the viewer is, in the exact spelling the library's catalogue filter accepts.
 * =============================================================================
 * THE OWNER'S QUESTION, 2026-09-17: *"আমাদের Clips এ যে শর্টসগুলো চলে সেগুলো অন্য ভাষায়
 * চলতেছে কিন্তু [MovieBox] এ আবার বাংলায় চলতেছে কেনো এমন পার্থক্য → আমার মনে হয় ইউজারের দেশ
 * অনুযায়ী মনে হয় ভাষা কাজ করে তাই না?"*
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
 * The country name must be the English one the filter honours ("Bangladesh", not "BD" and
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
     * The device's country as the catalogue names it, or "" when the phone does not say.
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
