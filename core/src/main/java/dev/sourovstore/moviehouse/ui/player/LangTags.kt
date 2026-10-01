package dev.sourovstore.moviehouse.ui.player

// Moved verbatim from PlayerScreen.kt (2026-10-01) so the shared core and the TV app use the same tags.

/**
 * A language tag unique to one entry in the sheet.
 *
 * A title routinely lists fifteen English captions. Tagging them all “en” makes them one
 * track as far as track selection is concerned, so picking the third would silently show
 * the first. The index rides along in the tag's subtag so each one is its own track.
 */
fun subtitleTag(index: Int, language: String): String = langBase(language) + "-x-" + index

/**
 * The ISO code for a caption's language.
 *
 * The resolvers give a display name, not a code, so the old `take(2)` turned “Bengali”
 * into “be”, which is Belarusian, and “Hindi” into “hi” only by luck. Track selection
 * still worked because both sides used the same wrong string, but the player was
 * announcing the wrong language to the system and to anyone reading the track list.
 */
fun langBase(language: String): String {
    val n = language.trim().lowercase()
    if (n.isEmpty()) return "un"
    LANG_CODES[n]?.let { return it }
    // Already a code, e.g. “en” or “pt-BR”.
    if (n.length <= 3 || n[2] == '-' || n[2] == '_') return n.take(2)
    return n.take(2)
}

private val LANG_CODES = mapOf(
    "english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi",
    "tamil" to "ta", "telugu" to "te", "urdu" to "ur", "malayalam" to "ml",
    "kannada" to "kn", "marathi" to "mr", "gujarati" to "gu", "punjabi" to "pa",
    "arabic" to "ar", "persian" to "fa", "farsi" to "fa", "turkish" to "tr",
    "spanish" to "es", "portuguese" to "pt", "brazillian portuguese" to "pt",
    "brazilian portuguese" to "pt", "french" to "fr", "german" to "de",
    "italian" to "it", "dutch" to "nl", "polish" to "pl", "romanian" to "ro",
    "russian" to "ru", "ukrainian" to "uk", "greek" to "el", "hebrew" to "he",
    "swedish" to "sv", "norwegian" to "no", "danish" to "da", "finnish" to "fi",
    "czech" to "cs", "slovak" to "sk", "hungarian" to "hu", "bulgarian" to "bg",
    "serbian" to "sr", "croatian" to "hr", "chinese" to "zh", "japanese" to "ja",
    "korean" to "ko", "thai" to "th", "vietnamese" to "vi", "indonesian" to "id",
    "malay" to "ms", "filipino" to "tl", "tagalog" to "tl", "nepali" to "ne",
    "sinhala" to "si", "burmese" to "my", "khmer" to "km", "swahili" to "sw",
)
