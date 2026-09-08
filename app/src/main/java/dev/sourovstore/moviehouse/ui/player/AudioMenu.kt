package dev.sourovstore.moviehouse.ui.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.StreamShape

/**
 * One audio language a viewer can actually get, and where it comes from.
 * =============================================================================
 * Netflix shows every language a title carries in one list, and so must this. The
 * difference is where the languages live: a Netflix title is one file with many audio
 * tracks, while here a title is often many files with one track each — measured
 * 2026-09-09, one MovieBox edition carries exactly one audio track (`lang="hin"`), and the
 * other languages of the same film are separate editions, one per language. There is also
 * the other kind: a single stream that really does carry two languages side by side
 * (`#EXT-X-MEDIA … LANGUAGE="hi"` and `"en"` in one master playlist, measured the same day).
 *
 * So the menu is built from both, and it never mixes up which is which:
 *  - [inStream] rows are tracks inside the running file — switching is instant.
 *  - the rest are languages measured in another server's manifest — switching moves the
 *    film to that server at the same second.
 *
 * A language is listed only when a manifest stated it. Nothing is inferred from a title, a
 * file name or a provider's label, because those are wrong often enough to be useless: the
 * source labelled "Epsilon - Portuguese" was measured carrying an audio track tagged `und`.
 */
data class AudioMenuRow(
    val label: String,
    val langCode: String?,
    val inStream: Boolean,
    val group: Int = -1,
    val track: Int = -1,
    val sourceUrl: String = "",
    val provider: String = "",
    val selected: Boolean = false,
)

private const val MAX_ROWS = 16

/**
 * The audio list for this title: the running file's own tracks first, then every other
 * language measured elsewhere in the sheet, one row per language.
 *
 * A language already available inside the running file is never repeated as a server row —
 * switching server to get something you already have would only cost the viewer a reload.
 */
fun buildAudioMenu(
    audios: List<AudioOption>,
    sources: List<PlaySource>,
    shapes: Map<String, StreamShape>,
    currentUrl: String?,
): List<AudioMenuRow> {
    val rows = ArrayList<AudioMenuRow>()
    val covered = HashSet<String>()

    for (a in audios) {
        val name = AudioLabels.display(a.language)
        covered.add(name.lowercase())
        rows.add(
            AudioMenuRow(
                label = a.label,
                langCode = AudioLabels.code(name),
                inStream = true,
                group = a.group,
                track = a.track,
                selected = a.selected,
            )
        )
    }

    for (src in sources) {
        if (src.url.isBlank() || src.url == currentUrl) continue
        val shape = shapes[src.url] ?: continue
        for (lang in shape.statedLanguages) {
            val name = AudioLabels.display(lang)
            val key = name.lowercase()
            if (key in covered) continue
            covered.add(key)
            val height = shape.heights.firstOrNull()
            rows.add(
                AudioMenuRow(
                    label = name,
                    langCode = AudioLabels.code(name),
                    inStream = false,
                    sourceUrl = src.url,
                    provider = src.provider.ifBlank { "another server" } +
                        (if (height != null) " · ${height}p" else ""),
                )
            )
            if (rows.size >= MAX_ROWS) return rows
        }
    }
    return rows
}

/**
 * True when the audio menu is worth a button.
 *
 * One track and nothing measured elsewhere is not a choice, and a button that opens a list
 * of one is a button that lies about what the file can do.
 */
fun audioMenuWorthShowing(rows: List<AudioMenuRow>): Boolean = rows.size > 1

/** The pill's text: the language that is really playing, never the one that was asked for. */
fun audioMenuPill(rows: List<AudioMenuRow>, audios: List<AudioOption>): String {
    val on = audios.firstOrNull { it.selected }
    if (on != null) return "Audio · " + on.label.substringBefore(" · ")
    return "Audio"
}

/**
 * What to say after a server switch that was made to get a language.
 *
 * The switch is only honest if the new file really carries it, so this compares the ask
 * with the tracks the new file turned out to have and returns the truth either way. Null
 * means the ask was met and there is nothing to explain.
 */
fun audioSwitchNote(wanted: String?, audios: List<AudioOption>): String? {
    if (wanted.isNullOrBlank()) return null
    if (audios.isEmpty()) return null
    if (audios.any { AudioLabels.matches(it.language, wanted) }) return null
    val playing = audios.firstOrNull { it.selected }?.label?.substringBefore(" · ")
    return if (playing.isNullOrBlank()) {
        "This server does not carry " + AudioLabels.display(wanted) + " audio."
    } else {
        "This server plays " + playing + ", not " + AudioLabels.display(wanted) + "."
    }
}
