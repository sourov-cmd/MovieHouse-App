package dev.sourovstore.moviehouse.data

/**
 * FAILOVER MAY CHANGE THE SERVER. IT MAY NEVER CHANGE THE LANGUAGE.
 * =============================================================================
 * THE OWNER, 2026-09-26: *“সঠিকভাবে Audio অনুযায়ী ভিডিও চালু না হওয়া, যেই অডিও দেখায় সেই
 * অনুযায়ী অডিও না চলে অন্য ভাষায় চলা”*.
 *
 * Measured on his own title the same day, with the app's own log:
 *
 *     1685 ms  prepare  Server 1 · dash 1080p · “Hindi dub”
 *    10404 ms  watchdog Server 1 → Server 2 (mp4, Hindi)
 *    13053 ms  ERROR 4003 → Server 3 (mp4 480p, Hindi)
 *    19547 ms  → Server 4  “Original Audio”     ← left the Hindi edition
 *    19757 ms  → Server 7  “English dub”
 *    37742 ms  READY    Server 8 · mp4 1080p · “English dub”
 *
 * The page still said `Hindi dub` and the film played in English. The server sheet holds
 * every language edition of one film side by side — a dub is a separate subject with its
 * own files — so “the next server in the list” is very often a different language, and
 * walking the whole list is walking through languages.
 *
 * The reference app never does this: choosing an edition there is choosing a film, and if
 * that film will not play it says so rather than playing a different one. So failover is
 * locked inside the edition the viewer is on, and when every copy of it has been tried the
 * player stops and says which language could not be played — the other languages stay one
 * tap away in the Audio menu, chosen by the viewer and nobody else.
 */
object EditionLock {

    /**
     * The copies of [current]'s own language edition, in the order they were given.
     *
     * The lock only applies where an edition is a real, identified thing: an origin copy
     * carries the subject it came from. A source from anywhere else keeps the old
     * behaviour exactly, because its label is not evidence of anything.
     */
    fun siblingsOf(all: List<PlaySource>, current: PlaySource?): List<PlaySource> {
        if (current == null) return all
        if (!current.origin) return all
        val key = current.editionKey
        if (key.isBlank()) return all
        val same = all.filter { it.editionKey == key }
        return if (same.isEmpty()) all else same
    }

    /** True when the sheet really does hold more than one language edition. */
    fun multiEdition(all: List<PlaySource>): Boolean =
        all.filter { it.origin }.map { it.editionKey }.filter { it.isNotBlank() }.distinct().size > 1

    /**
     * What to tell a viewer whose own language would not play. Never “try again later”,
     * always which language it was, because the fix is one tap away in the Audio menu.
     */
    fun exhaustedMessage(current: PlaySource?): String {
        val name = current?.label?.trim().orEmpty()
            .substringBefore(" · ")
            .ifBlank { "this language" }
        return "No server would play $name for this title right now.\n" +
            "Pick another language from Audio, or try again in a moment."
    }
}
