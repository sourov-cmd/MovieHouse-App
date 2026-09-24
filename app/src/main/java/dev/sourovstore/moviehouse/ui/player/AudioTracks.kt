package dev.sourovstore.moviehouse.ui.player

import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/**
 * Audio the running file genuinely carries.
 *
 * Nothing here is invented. A language is offered only when the stream really has a
 * separate audio track for it, because an option that silently does nothing is worse
 * than no option at all (R-P1). Netflix and MovieBox behave the same way: the list on
 * one film is not the list on the next, and that is the file talking, not the app.
 *
 * `group` is the index of the audio group inside `Tracks.groups` counted over audio
 * groups only, and `track` is the index inside that group. Together they are enough
 * to build a `TrackSelectionOverride`, and they survive a screen rotation, which a
 * `Format` reference would not.
 */
data class AudioOption(
    val group: Int,
    val track: Int,
    val language: String,
    val label: String,
    val channels: Int,
    val selected: Boolean,
)

/**
 * Turning a track's language tag into something a viewer recognises.
 *
 * Files in the wild carry every shape of tag: `bn`, `ben`, `Bengali`, `bn-BD`, `und`,
 * `mul`, or nothing at all. Media3 hands them over untouched, so the names are mapped
 * here. The two-letter and three-letter codes for the languages this audience actually
 * watches are spelled out; anything else falls back to what the platform can name, and
 * only then to the raw tag in capitals — never to an empty pill.
 */
object AudioLabels {

    private val NAMES: Map<String, String> = mapOf(
        "bn" to "Bengali", "ben" to "Bengali",
        "hi" to "Hindi", "hin" to "Hindi",
        "ta" to "Tamil", "tam" to "Tamil",
        "te" to "Telugu", "tel" to "Telugu",
        "ml" to "Malayalam", "mal" to "Malayalam",
        "kn" to "Kannada", "kan" to "Kannada",
        "mr" to "Marathi", "mar" to "Marathi",
        "ur" to "Urdu", "urd" to "Urdu",
        "pa" to "Punjabi", "pan" to "Punjabi",
        "en" to "English", "eng" to "English",
        "es" to "Spanish", "spa" to "Spanish",
        "fr" to "French", "fra" to "French",
        "de" to "German", "deu" to "German",
        "ja" to "Japanese", "jpn" to "Japanese",
        "ko" to "Korean", "kor" to "Korean",
        "zh" to "Chinese", "zho" to "Chinese",
        "ar" to "Arabic", "ara" to "Arabic",
        "tr" to "Turkish", "tur" to "Turkish",
        "ru" to "Russian", "rus" to "Russian",
        "id" to "Indonesian", "ind" to "Indonesian",
        "th" to "Thai", "tha" to "Thai",
        "vi" to "Vietnamese", "vie" to "Vietnamese",
        "fa" to "Persian", "fas" to "Persian",
        "ne" to "Nepali", "nep" to "Nepali",
        "si" to "Sinhala", "sin" to "Sinhala",
        /*
         * THE ORIGIN'S OWN TWO NON-STANDARD CODES (measured 2026-09-24)
         * -------------------------------------------------------------------------
         * Harvested from 160 of their subjects: every edition they publish carries a
         * plain ISO code except two — `esla` and `ptbr`, whose `lanName` is the code
         * itself (“esla dub”, “ptbr dub”), on 20 and 11 of those titles. Nothing in this
         * app could read them, so those editions were dropped from the full screen audio
         * list and shown as raw codes on the small screen, and picking one fell back to
         * the title's own language — the owner's *“মনগড়া আনুমানিকভাবে Audio দেখানো”*
         * (2026-09-24). They are the two the catalogue really uses; nothing is invented.
         */
        "esla" to "Spanish (Latin America)",
        "ptbr" to "Portuguese (Brazil)",
    )

    /** Settings offers names; a track carries a code. This is the bridge between them. */
    private val CODES: Map<String, String> = mapOf(
        "english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi",
        "tamil" to "ta", "telugu" to "te", "malayalam" to "ml", "kannada" to "kn",
        "marathi" to "mr", "urdu" to "ur", "punjabi" to "pa", "spanish" to "es",
        "french" to "fr", "german" to "de", "japanese" to "ja", "korean" to "ko",
        "chinese" to "zh", "arabic" to "ar", "turkish" to "tr", "russian" to "ru",
        "indonesian" to "id", "thai" to "th", "vietnamese" to "vi", "persian" to "fa",
        "nepali" to "ne", "sinhala" to "si",
        "spanish (latin america)" to "esla", "portuguese (brazil)" to "ptbr",
    )

    /** `bn-BD` → Bengali, `und`/`mul`/blank → Original, `xx` → XX. Never blank. */
    fun display(tag: String?): String {
        val raw = tag?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("und", true) || raw.equals("mul", true)) return "Original"
        val base = raw.substringBefore('-').substringBefore('_').lowercase(Locale.ROOT)
        NAMES[base]?.let { return it }
        val platform = Locale.forLanguageTag(base).getDisplayLanguage(Locale.ENGLISH)
        if (platform.isNotBlank() && !platform.equals(base, true)) return platform
        return base.uppercase(Locale.ROOT)
    }

    /** True when this is a language name the app knows by name — not a code, not a guess. */
    fun nameKnown(name: String?): Boolean =
        !name.isNullOrBlank() && name.trim().lowercase(Locale.ROOT) in CODES

    /**
     * True when this is a language CODE the app knows — `hi`, `ben`, and the catalogue's
     * own `esla`/`ptbr`. The catalogue names some editions by their code rather than by a
     * language (“esla dub”), so a code has to be as readable to the app as a name is.
     */
    fun codeKnown(code: String?): Boolean {
        val base = code?.trim()?.substringBefore('-')?.substringBefore('_')
            ?.lowercase(Locale.ROOT).orEmpty()
        return base.isNotEmpty() && base in NAMES
    }

    /** "Bangla" → bn. Returns null for Original, so nothing gets forced. */
    fun code(name: String?): String? {
        val raw = name?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (raw.isEmpty() || raw == "original") return null
        return CODES[raw] ?: raw
    }

    /** Does this track's tag mean the language the viewer asked for? */
    fun matches(trackTag: String?, wantedCode: String?): Boolean {
        if (wantedCode.isNullOrBlank()) return false
        val have = trackTag?.trim()?.substringBefore('-')?.substringBefore('_')
            ?.lowercase(Locale.ROOT).orEmpty()
        if (have.isEmpty()) return false
        if (have == wantedCode) return true
        // A file may say `ben` where the viewer's choice says `bn`: same language, so
        // compare the names both sides resolve to instead of the raw tags.
        return display(have) == display(wantedCode)
    }
}

/**
 * The audio list a viewer sees, read off the stream's own tracks.
 *
 * Only tracks this handset can actually decode are offered (`isTrackSupported`), so the
 * list never contains a line that would fail on tap. The label is the language, then
 * whatever else genuinely distinguishes two tracks of the same language — the file's own
 * track name, 5.1/7.1/Mono, and Dolby — because a film with "Hindi" twice is a film with
 * an unusable menu.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun readAudioTracks(tracks: Tracks): List<AudioOption> {
    val out = ArrayList<AudioOption>()
    var groupIndex = -1
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        groupIndex += 1
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val f = group.getTrackFormat(i)
            val language = f.language.orEmpty()
            val name = AudioLabels.display(language)
            val extras = ArrayList<String>(3)
            val own = f.label?.trim().orEmpty()
            if (own.isNotEmpty() && !own.equals(name, true)) extras.add(own.take(24))
            when {
                f.channelCount >= 8 -> extras.add("7.1")
                f.channelCount >= 6 -> extras.add("5.1")
                f.channelCount == 1 -> extras.add("Mono")
            }
            val codec = f.codecs?.lowercase(Locale.ROOT).orEmpty()
            if (codec.contains("ec-3") || codec.contains("ac-3") || codec.contains("eac3")) {
                extras.add("Dolby")
            }
            val label = if (extras.isEmpty()) name else name + " · " + extras.joinToString(" · ")
            out.add(
                AudioOption(
                    group = groupIndex,
                    track = i,
                    language = language,
                    label = label,
                    channels = f.channelCount,
                    selected = group.isTrackSelected(i),
                )
            )
        }
    }
    return out
}

/** The audio groups themselves, in the same order `readAudioTracks` counted them. */
@androidx.annotation.OptIn(UnstableApi::class)
fun audioGroups(tracks: Tracks): List<Tracks.Group> =
    tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }

/** What the pill says. One track is not a choice, so it stays "Audio". */
fun audioPillLabel(list: List<AudioOption>): String {
    val on = list.firstOrNull { it.selected } ?: return "Audio"
    return "Audio · " + on.label.substringBefore(" · ")
}

/**
 * The track that best answers a wanted language.
 *
 * Exact language first. Then, when the viewer asked for something this file does not
 * carry, nothing is chosen at all: the player keeps what the file selected itself
 * rather than silently swapping in a language nobody asked for.
 */
fun pickAudio(list: List<AudioOption>, wantedCode: String?): AudioOption? {
    if (wantedCode.isNullOrBlank()) return null
    val same = list.filter { AudioLabels.matches(it.language, wantedCode) }
    if (same.isEmpty()) return null
    // Between two tracks of the same language, the richer one wins: 5.1 over stereo.
    return same.maxByOrNull { it.channels }
}

/** The speeds YouTube offers, which is what viewers already know. */
val SPEED_STEPS: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** "Normal" for 1x, otherwise the shortest honest number: 0.5x, 1.25x, 2x. */
fun speedRowLabel(v: Float): String {
    if (v == 1f) return "Normal"
    val s = if (v * 100f % 100f == 0f) v.toInt().toString()
        else v.toString().trimEnd('0').trimEnd('.')
    return s + "x"
}

/** The pill in the control row. Silent at normal speed, loud when it is not. */
fun speedPillLabel(v: Float): String = if (v == 1f) "Speed" else speedRowLabel(v)
