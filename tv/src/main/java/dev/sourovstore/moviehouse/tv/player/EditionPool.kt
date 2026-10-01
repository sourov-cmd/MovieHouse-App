package dev.sourovstore.moviehouse.tv.player

import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.editionLanguage

/**
 * The copies of ONE language edition, before any quality rule looks at them.
 *
 * Found on the lab TV, 2026-10-01: with Quality set to 480P, "Resume S1 E2" of The Punisher
 * (Original Audio chip selected) opened the HINDI edition with no subtitles; with Auto it
 * opened Original with English subtitles. The shared bestOfEdition treats "Original" (or no
 * preference) as "any edition", and its rung ranking then re-orders the whole list, so
 * whichever language happened to carry the asked rung won. The language the viewer chose
 * outranks the picture size: the quality cap is applied inside the chosen edition's stream.
 *
 * Original = a copy whose label says Original. When no source carries an edition label at
 * all (a title with one edition), the list is returned as it is.
 */
fun editionPool(list: List<PlaySource>, wanted: String?): List<PlaySource> {
    if (list.none { editionLanguage(it.label) != null || it.label.contains("original", true) }) return list
    val want = editionLanguage(wanted) ?: "Original"
    return list.filter { s ->
        val l = editionLanguage(s.label)
        if (want.equals("Original", true)) l.equals("Original", true) || s.label.contains("original", true)
        else l.equals(want, true)
    }
}
