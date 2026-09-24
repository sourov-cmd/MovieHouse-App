package dev.sourovstore.moviehouse.ui.player

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.StreamShape

/**
 * One audio language a viewer can actually get, and where it comes from.
 * =============================================================================
 * Netflix shows every language a title carries in one list, and so must this. The
 * difference is where the languages live: a Netflix title is one file with many audio
 * tracks, while here a title is often many files with one track each — measured
 * 2026-09-09, one MovieBox edition carries exactly one audio track (`lang=“hin”`), and the
 * other languages of the same film are separate editions, one per language. There is also
 * the other kind: a single stream that really does carry two languages side by side
 * (`#EXT-X-MEDIA … LANGUAGE=“hi”` and `“en”` in one master playlist, measured the same day).
 *
 * So the menu is built from both, and it never mixes up which is which:
 *  - [inStream] rows are tracks inside the running file — switching is instant.
 *  - the rest are languages measured in another server's manifest — switching moves the
 *    film to that server at the same second.
 *
 * A language is listed when a manifest stated it, or when it is one of the origin's own
 * dubbed editions — the catalogue's record of what the file IS, the same list MovieBox's
 * own Audio menu shows (measured 2026-09-16). Nothing is ever inferred from a title, a
 * file name or a third-party provider's label, because those are wrong often enough to be
 * useless: the source labelled “Epsilon - Portuguese” was measured carrying a track `und`.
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
    /**
     * When this row is a language edition the catalogue lists but no server in this sheet has
     * been measured for yet — the same editions the small screen's Resources picker shows — this
     * is that edition's own subject id. Picking it resolves that subject's same episode and
     * moves the film there, exactly as switching an edition on the small screen does. Empty for
     * every in-stream track and every already-measured server row.
     */
    val editionSubjectId: String = "",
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
    /**
     * The name of the language edition that is playing, when the library or the row's own
     * title names one (`Lenin [Hindi]` → Hindi). See the note below.
     */
    editionName: String? = null,
    /**
     * The catalogue's own language editions of this title (its `dubs`), the exact list the small
     * screen's Resources picker shows. Used to fill in languages no server in this sheet was
     * measured for — the cause of the full screen having no Audio option where the small screen
     * did (owner, 2026-09-22). Empty when the subject's editions are not known.
     */
    editions: List<MovieBoxMobile.Dub> = emptyList(),
): List<AudioMenuRow> {
    val rows = ArrayList<AudioMenuRow>()
    val covered = HashSet<String>()

    /*
     * A ONE-TRACK COPY IS THE EDITION IT IS (owner, 2026-09-18)
     * ---------------------------------------------------------------------------------
     * *“Lenin [Hindi] … ছোটো পর্দার পেজে টাইটেল অনুযায়ী সঠিক দেখালেও ভিডিওর Audio কাজ করছে অন্য
     * ভাষায় … আর Moviebox এ তো Audio English নাই সেই টাইটেলে তাহলে কেনো এমন?”*
     *
     * His sheet showed `English` as the running track over a `[Hindi]` row, and the reference
     * app offers no English at all on that title — because the library's own file carried the
     * tag `eng` (measured on other titles too: the Bengali `Alinagarer Golokdhadha` file is
     * tagged `eng` as well). A copy with exactly ONE audio track cannot be “in” any language
     * other than the edition it is, so the edition's name is what the row says. Two or more
     * tracks are never renamed: there the tags are the only thing telling them apart.
     */
    val single = audios.size == 1
    val edition = editionName?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("Original", true) && !it.equals("Original Audio", true)
    }
    for (a in audios) {
        val fromTrack = AudioLabels.display(a.language)
        val name = if (single && edition != null) edition else fromTrack
        val label = if (single && edition != null) {
            // Keep whatever else genuinely distinguishes the track (5.1, Dolby), drop only
            // the language word the file got wrong.
            val extras = a.label.substringAfter(" · ", "")
            if (extras.isBlank()) name else name + " · " + extras
        } else a.label
        covered.add(name.lowercase())
        rows.add(
            AudioMenuRow(
                label = label,
                langCode = AudioLabels.code(name),
                inStream = true,
                group = a.group,
                track = a.track,
                selected = a.selected,
            )
        )
    }

    // MovieBox's own dubbed editions, by the catalogue's own word.
    // ---------------------------------------------------------------------------------
    // The rule below — never trust a label — was written against third-party sheet
    // labels, which were measured wrong (“Epsilon - Portuguese” carrying `und`). The
    // origin's `dubs` field is a different thing: it is the catalogue's own record of
    // which language edition a subject IS, and it is exactly what MovieBox's own Audio
    // menu shows (measured 2026-09-16 on Vinaya Vidheya Rama [Hindi]: dubs = Hindi dub +
    // Telugu dub — their player lists precisely those two). That label travels here as
    // the origin source's `label` (“<Language> dub” / “Original Audio”), so an origin
    // edition is offered by its own name even before its manifest has been measured.
    // Third-party sources still never get a row from a label alone.
    for (src in sources) {
        if (!src.origin || src.url.isBlank() || src.url == currentUrl) continue
        // A copy the catalogue measured and refused is not an option for the viewer.
        if (src.ok == false) continue
        val name = editionLanguage(src.label) ?: continue
        val key = name.lowercase()
        if (key in covered) continue
        covered.add(key)
        val height = shapes[src.url]?.heights?.firstOrNull() ?: src.height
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

    /*
     * EVERY MEASURED LANGUAGE, BECAUSE THESE ARE THE CATALOGUE'S OWN (owner, 2026-09-21)
     * -----------------------------------------------------------------------------------
     * *“Moviebox এ এবংকি আমাদের ছোটো পর্দায়েও Audio থাকলেও বড়ো পর্দায় এটার Audio অপশন নাই.”*
     *
     * Measured live the same day, and he is right: the gateway's sheet for `Neagley` names ten
     * languages in its own server labels — Alpha - English, Theta - Spanish, Zeta - Malayalam
     * dub, Track10 - Telugu, Track9 - Tamil, Delta - Hindi, Epsilon - Kannada dub, Beta - Arabic
     * dub, Gamma - French dub, Eta - Portuguese — which are exactly the languages MovieBox's
     * own Audio menu offers, and each is a file that carries the one language it is named for.
     *
     * Not one of those 60 sources carries an `origin` flag, so the origin-only rule below
     * added nothing and the button vanished from the full screen player while the small
     * screen (which reads the origin's `dubs` list) still listed the languages. A label that
     * plainly names a language is now enough — and the honest check that the new file really
     * carries it before saying so ([audioSwitchNote]) still runs after the switch.
     */
    for (src in sources) {
        if (src.url.isBlank() || src.url == currentUrl) continue
        // Written the catalogue's own way — "Delta - Hindi", "Epsilon - Kannada dub" — and
        // answered when it was measured. A bare label off the open web ("Portuguese") is
        // still never believed: measured 2026-09-17, one of those carried `und`.
        val written = src.label.trim()
        if (!written.contains(" - ")) continue
        if (src.ok == false) continue
        val name = editionLanguage(written) ?: continue
        val key = name.lowercase()
        if (key in covered) continue
        covered.add(key)
        val height = shapes[src.url]?.heights?.firstOrNull() ?: src.height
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

    // WHY ONLY ORIGIN, FROM 1.2.5 (owner's report, 2026-09-17)
    // ---------------------------------------------------------------------------------
    // *“এখানে যেগুলো Audio [reference app] এও নাই বেকার সেগুলোও দেখাচ্ছে পরে সিলেক্ট করলে সেই
    // অনুযায়ী চলে না”*. The extra rows came from the re-publishers' manifests: a
    // third-party copy states `LANGUAGE=“hi”` in its master playlist, gets a row, and
    // then plays whatever single track it really has — a choice the viewer makes and
    // does not get. The library's own editions are the only ones whose audio we have
    // ever been able to verify, and they are exactly what the reference app offers, so
    // they are the only ones offered here now.
    for (src in sources) {
        if (!src.origin) continue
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

    /*
     * THE CATALOGUE'S EDITIONS, WHEN NO SERVER HERE CARRIED THEM (owner, 2026-09-22)
     * -----------------------------------------------------------------------------------
     * *“কিছু কিছু ভিডিওর ক্ষেত্রে ছোটো পর্দায় Audio পরিবর্তনের সিস্টেম আসলেও বড় পর্দায় অনেক অনেক
     * ভিডিওতে পাওয়া যায় না”* — the small screen reads the subject's own `dubs` (editionsOf) and
     * lists every language edition; the full screen was reading only the servers measured for the
     * running episode, so on the many titles whose sibling editions were not in this sheet it had
     * nothing to show. These come last, after every measured server, so a language we can already
     * reach on a known server is offered by that server (instant), and the catalogue only fills in
     * what no server here carried. Each still names one language and is a real subject, switched to
     * by resolving that subject's same episode — the same move the small screen makes.
     */
    for (dub in editions) {
        if (dub.subjectId.isBlank()) continue
        // A language when the catalogue's own name or code reads as one, and otherwise
        // their word exactly as they wrote it (“English sub”) — an edition they publish is
        // never dropped from this list, and one they do not publish is never added.
        val lang = editionLanguage(dub.name)
        val name = lang ?: dubDisplayName(dub.name, dub.code)
        if (name.isBlank()) continue
        val key = name.lowercase()
        if (key in covered) continue
        covered.add(key)
        rows.add(
            AudioMenuRow(
                label = name,
                langCode = lang?.let { AudioLabels.code(it) } ?: dub.code.takeIf { it.isNotBlank() },
                inStream = false,
                editionSubjectId = dub.subjectId,
            )
        )
        if (rows.size >= MAX_ROWS) return rows
    }
    return rows
}

/**
 * The edition the page asked for, over the one its title happens to bracket.
 *
 * The small screen's Resources chip is the viewer choosing an EDITION, and an edition is a
 * different file with its own audio. Nothing in the player knew that until now: the pick was
 * made from the title's bracket alone, so a viewer who chose the Kannada edition of a
 * `[Hindi]` title was handed the cached Hindi file back and heard Hindi again — the owner's
 * *“ছোটো পর্দা থেকে Audio পাল্টালেও সেই অনুযায়ী Audio পরিবর্তন হয় না কিন্তু বড় পর্দায় আবার
 * ঠিকই হয়”* (2026-09-21). The big screen worked because it switches the file itself.
 */
internal fun wantedEditionName(explicitEdition: String?, titleEdition: String?): String? =
    editionLanguage(explicitEdition) ?: titleEdition

/**
 * True when the audio menu is worth a button.
 *
 * One track and nothing measured elsewhere is not a choice, and a button that opens a list
 * of one is a button that lies about what the file can do.
 */
fun audioMenuWorthShowing(rows: List<AudioMenuRow>): Boolean = rows.size > 1

/**
 * The language an origin edition's own label names, or null when it does not plainly
 * name one. “Telugu dub” → Telugu, “Original Audio” → Original, a bare known language
 * name passes as itself; anything else — server numbers, guesses, blank — is nothing.
 */
internal fun editionLanguage(label: String?): String? {
    // An edition's label carries more than the language: the origin writes
    // "Hindi · 3 subtitle languages" and the measured sheet writes "Delta - Hindi" or
    // "Epsilon - Kannada dub". The language is the segment before the dot and the tail
    // after the dash; taking the whole string rejected every one of them, which is why
    // the full screen player had no Audio option at all on a title whose editions the
    // origin does publish (owner, 2026-09-21: *“Moviebox এ এবংকি আমাদের ছোটো পর্দায়েও Audio
    // থাকলেও বড় পর্দায় এটার Audio অপশন নাই”*).
    val tail = label?.trim().orEmpty().substringBefore(" · ").trim()
        .substringAfterLast(" - ").trim()
    val raw = tail.split(' ', '\u00b7', ',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .filterNot { it.matches(Regex(".*\\d{3,4}p", RegexOption.IGNORE_CASE)) }
        .filterNot { it.equals("dub", true) }
        .joinToString(" ")
    if (raw.isEmpty()) return null
    if (raw.equals("Original", true) || raw.equals("Original Audio", true)) return "Original"
    val base = raw.removeSuffix(" dub").removeSuffix(" Dub").trim()
    if (AudioLabels.nameKnown(base)) return AudioLabels.display(AudioLabels.code(base))
    // The catalogue names two of its editions by their code — “esla dub”, “ptbr dub”
    // (measured 2026-09-24) — so a known code reads as its language instead of as nothing.
    // Anything still unknown stays nothing: a guessed language is worse than none (R-P1).
    if (AudioLabels.codeKnown(base)) return AudioLabels.display(base)
    return null
}

/**
 * What one of the ORIGIN's own editions is called on screen.
 * =============================================================================
 * THE OWNER, 2026-09-24: *“Moviebox এ যেগুলো আছে সেগুলো না থেকে মনগড়া আনুমানিকভাবে Audio দেখানো …
 * Moviebox এ যে টাইটেলে যেভাবে যা যা আছে সেভাবেই আছে তো?”*
 *
 * The rule this implements: their list, their wording, nothing added and nothing dropped.
 *  - “Hindi dub”, “Original Audio”, “English sub” — their own words, untouched.
 *  - “esla dub”, “ptbr dub” — their word with the raw code read out as the language it is
 *    (measured 2026-09-24; those two codes are the only non-standard ones they publish).
 *  - a blank name falls back to the edition's code, never to an empty row.
 */
fun dubDisplayName(name: String?, code: String? = null): String {
    val raw = name?.trim().orEmpty()
    if (raw.isEmpty()) return AudioLabels.display(code)
    val word = raw.substringBefore(" dub").substringBefore(" Dub").trim()
    // Their word already names a language: keep it exactly as they wrote it.
    if (AudioLabels.nameKnown(word)) return raw
    val named = when {
        AudioLabels.codeKnown(word) -> AudioLabels.display(word)
        AudioLabels.codeKnown(code) && !word.contains(' ') -> AudioLabels.display(code)
        else -> null
    } ?: return raw
    return if (raw.endsWith("dub", true)) "$named dub" else named
}

/**
 * Which of the origin's subjects a source came from — the only unambiguous way to know
 * which language edition a file IS.
 * =============================================================================
 * Every source the origin produces carries the subject in its own id
 * (`moviebox-mb:<subjectId>:<se>:<ep>:…`, and `moviebox:<subjectId>:…` from the gateway).
 * Matching on that instead of on the label's text is what makes “the audio it shows is
 * the audio it plays” true for an edition whose NAME the app cannot read — the catalogue's
 * `esla`/`ptbr` — and for two editions whose labels happen to look alike.
 */
fun originSubjectOf(source: PlaySource): String? {
    val id = source.id
    val rest = when {
        id.startsWith("moviebox-mb:") -> id.removePrefix("moviebox-mb:")
        id.startsWith("moviebox:") -> id.removePrefix("moviebox:")
        else -> return null
    }
    return rest.substringBefore(':').takeIf { it.isNotBlank() }
}

/**
 * The pill's text: the language that is really playing, never the one that was asked for.
 *
 * WHEN THE LIBRARY'S OWN TAG IS WRONG (owner's report, 2026-09-17)
 * ---------------------------------------------------------------------------------
 * *“ভিডিওর টাইটেল আমাদের Alinagarer Golokdhadha [Bengali] কিন্তু আমাদের এখানে Audio দেখাচ্ছে
 * English কিন্তু Video চলতেছে অবশ্য বাংলাতেই”*.
 *
 * Measured the same day, and the app was reading the file correctly: that title's DASH
 * manifest (subject 1754889353643393240) declares video at 1080/720/480 and exactly ONE
 * audio AdaptationSet, tagged `lang=“eng”` — for a Bengali film. The tag is the library's
 * mistake, but “Audio · English” over Bengali speech is ours to fix.
 *
 * So when the running file carries a single audio track and the copy we are playing is a
 * language edition that names itself ([editionName], e.g. the `[Bengali]` edition), the
 * edition's name wins: one track in the Bengali edition IS the Bengali audio, whatever
 * the manifest tag says. A file with two or more tracks is never overridden — there the
 * tags are what tell them apart.
 */
fun audioMenuPill(
    rows: List<AudioMenuRow>, audios: List<AudioOption>, editionName: String? = null,
): String {
    val edition = editionName?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("Original", true) && !it.equals("Original Audio", true)
    }
    // `edition` already arrives as a display name (see editionLanguage), so it is used as
    // it is: handing a name back to AudioLabels.display, which expects a code, shouted it
    // back as “BENGALI”.
    if (edition != null && audios.size <= 1) return "Audio · " + edition
    val on = audios.firstOrNull { it.selected }
    if (on != null) return "Audio · " + on.label.substringBefore(" · ")
    if (edition != null) return "Audio · " + edition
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
    // A file whose tracks state no language at all (`und`, blank) cannot contradict the
    // ask. MovieBox's own dubbed editions are usually exactly that — one track, untagged
    // (measured 2026-09-16) — and telling a viewer who just picked Telugu that the Telugu
    // edition “does not carry Telugu” would be the lie, not the label.
    if (audios.none { !AudioLabels.display(it.language).equals("Original", true) }) return null
    if (audios.any { AudioLabels.matches(it.language, wanted) }) return null
    val playing = audios.firstOrNull { it.selected }?.label?.substringBefore(" · ")
    return if (playing.isNullOrBlank()) {
        "This server does not carry " + AudioLabels.display(wanted) + " audio."
    } else {
        "This server plays " + playing + ", not " + AudioLabels.display(wanted) + "."
    }
}
