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
     * EVERY COPY THAT CARRIES THIS LANGUAGE, BEST FIRST (owner, 2026-09-27)
     * -------------------------------------------------------------------------
     * *“ইউজার মেনুয়ালি সিলেক্ট করলেতো ধরাবাঁধা একটা সার্ভারে গিয়ে পরতেছে … এতে Better টাকেও
     * হাড়াতে পারে”* — and he is right: [sourceUrl] alone froze one server into the row at
     * the moment the sheet was built, which was usually before the other copies had been
     * probed at all. The row is a LANGUAGE; the copy is chosen when the viewer taps it,
     * out of this list, by [bestCopy] — which by then knows which copies answered, which
     * were proven down to video bytes, and which rung the viewer is watching.
     *
     * Empty for an in-stream track (there is nothing to move to) and for a catalogue
     * edition no server here has yet ([editionSubjectId] handles that one).
     */
    val candidates: List<String> = emptyList(),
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
    /**
     * The language the film is speaking RIGHT NOW, however it got there.
     *
     * THE OWNER, 2026-09-27: *“Audio কোনটাতে সিলেক্ট আছে তা বুঝা যাচ্ছে না যদিও Audio Option
     * এ দেখাচ্ছে Hindi তেই আছে আর চলতেছেও হিন্দিতেই ঠিকই আছে আর চালু হয়েছিলো Server 1 দিয়ে আর
     * Audio তে সার্ভার 1 ছিলোই না.”*
     *
     * Exactly so: the sheet marked a row only when it was an in-stream TRACK, and on a copy
     * whose tracks had not been read the sheet had none — so Hindi was playing and the Hindi
     * row was drawn as if it were somewhere else. What is playing is a LANGUAGE, and it is
     * marked here by name, whichever copy is carrying it. Null falls back to [editionName].
     */
    playingLanguage: String? = null,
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

    /*
     * ONE ROW PER LANGUAGE, NEVER ONE ROW PER SERVER (owner, 2026-09-27)
     * ---------------------------------------------------------------------------------
     * *“Moviebox অডিওতেও কোনো সার্ভার নাম না দেখিয়ে এবংকি কোনো সার্ভার না দেখিয়ে কিভাবে কাজ
     * করে সঠিকভাবে কাজ করে এতো দ্রুত?”*
     *
     * Because in their catalogue a language IS a copy and there is nothing to choose
     * between. Measured 2026-09-27 (`/work/temp/mb_audio_survey.py`, 80 subjects and every
     * edition of each): **290 signed manifests parsed and every one of them carries exactly
     * ONE audio AdaptationSet** — 71 of the titles, 219 of their `dubs` editions, not one
     * manifest anywhere in the sample with two. Their other languages are separate subjects
     * (72 of the 80 titles list some, up to nine), and the manifest's own language tag is
     * less reliable than the edition's name: it agreed on 129 of the editions, said `und` on
     * 57 and flatly contradicted the name on 6.
     *
     * Ours is the same catalogue plus its whole-file rungs plus the re-publishers, so one
     * language here really does have several copies. That is our problem to solve, not the
     * viewer's: the rows below are languages, the copies behind each one are gathered in
     * [AudioMenuRow.candidates], and which copy is used is decided when the row is tapped.
     *
     * The three passes are the three kinds of evidence, in order of how much they are worth:
     *   A. the origin's own edition name — the catalogue speaking about its own file;
     *   B. a label written the catalogue's way ("Delta - Hindi"), which the gateway measured;
     *   C. a language a manifest itself stated, for origin copies that have been probed.
     * A bare third-party label ("Portuguese") is still never believed: one was measured
     * carrying `und` (2026-09-17).
     */
    val names = LinkedHashMap<String, String>()
    val byLang = LinkedHashMap<String, MutableList<PlaySource>>()
    /** Copies the catalogue has already named. Their manifest tag may not overrule it. */
    val namedByCatalogue = HashSet<String>()
    fun offer(rawName: String?, src: PlaySource) {
        val name = rawName?.trim().orEmpty()
        if (name.isEmpty()) return
        val key = name.lowercase()
        if (key in covered) return
        if (key !in names) names[key] = name
        val list = byLang.getOrPut(key) { ArrayList() }
        if (list.none { it.url == src.url }) list.add(src)
    }

    val usable = sources.filter { it.url.isNotBlank() && it.ok != false }
    // A. the origin's own editions, by the catalogue's own word.
    for (src in usable) {
        if (!src.origin) continue
        val name = editionLanguage(src.label) ?: continue
        namedByCatalogue.add(src.url)
        offer(name, src)
    }
    // B. the catalogue's per-language servers, "Delta - Hindi" / "Epsilon - Kannada dub".
    for (src in usable) {
        if (!src.label.trim().contains(" - ")) continue
        val name = editionLanguage(src.label) ?: continue
        namedByCatalogue.add(src.url)
        offer(name, src)
    }
    // C. what a probed origin manifest said about itself.
    for (src in usable) {
        if (!src.origin) continue
        val shape = shapes[src.url] ?: continue
        /*
         * A ONE-TRACK COPY MAY NOT CONTRADICT ITS OWN EDITION NAME
         * -----------------------------------------------------------------------------
         * Seen on the lab handset 2026-09-27: `Modha Rathiri [Hindi]`'s `Original Audio`
         * edition declares `eng` in its manifest, so the sheet grew a seventh row —
         * `English` — pointing at the very same file as `Original`. Two names, one copy.
         *
         * Measured over 219 of the catalogue's language editions the same day: the
         * manifest tag agreed with the edition's name 129 times, said `und` 57 times and
         * flatly contradicted it 6 times. The name is the better evidence, so a copy the
         * catalogue has already named keeps that name — unless its manifest really does
         * carry SEVERAL audio tracks, in which case the tags are the only thing telling
         * them apart and every one of them is offered.
         */
        if (src.url in namedByCatalogue && shape.statedLanguages.size <= 1) continue
        for (lang in shape.statedLanguages) offer(AudioLabels.display(lang), src)
    }

    /*
     * WHICH ROW IS MARKED, WHEN THE COPY HAS NO TRACK LIST YET
     * ---------------------------------------------------------------------------------
     * An in-stream track that Media3 has already selected marks its own row. When there is
     * no such row — a copy whose tracks have not been read, which is the state his
     * screenshot caught — the language of the copy that is PLAYING is the one on air, and
     * it is marked by name. Nothing else may be marked at the same time.
     */
    val onAirName = (playingLanguage?.let { editionLanguage(it) ?: it.trim().ifEmpty { null } }
        ?: edition)
        ?.takeIf { rows.none { r -> r.inStream && r.selected } }
    val onAir = onAirName?.lowercase()

    for ((key, list) in byLang) {
        if (key in covered) continue
        covered.add(key)
        val name = names[key] ?: continue
        val ranked = rankCopies(list)
        val onAirHere = onAir != null && key == onAir
        // The copy this row would move to: the best one that is not already playing.
        // When the language on air is this row, there is nothing to move to at all.
        val moveTo = ranked.firstOrNull { it.url != currentUrl }
        val head = ranked.firstOrNull()
        val height = head?.let { shapes[it.url]?.heights?.firstOrNull() ?: it.height }
        rows.add(
            AudioMenuRow(
                label = name,
                langCode = AudioLabels.code(name),
                inStream = false,
                sourceUrl = if (onAirHere && ranked.any { it.url == currentUrl }) ""
                else moveTo?.url.orEmpty(),
                provider = (head?.provider?.ifBlank { "another server" } ?: "another server") +
                    (if (height != null) " · ${height}p" else ""),
                selected = onAirHere,
                candidates = ranked.map { it.url },
            )
        )
        if (rows.size >= MAX_ROWS) return rows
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
        val name = editionLanguage(dub.name)
            ?: dub.name.trim().takeIf { it.isNotEmpty() }
            ?: continue
        val key = name.lowercase()
        if (key in covered) continue
        covered.add(key)
        rows.add(
            AudioMenuRow(
                label = name,
                langCode = AudioLabels.code(name),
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
    if (!AudioLabels.nameKnown(base)) return null
    return AudioLabels.display(AudioLabels.code(base))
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
