package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — NOTE MOMENTS (owner, 2026-12-10 — queue step 5, sixteenth screen)
 * =============================================================================
 * The times a note mentions, as jump points into the video it is about —
 * Flow's notes do the same: a time written in the note plays the video
 * from there. Pure logic, no Android: the Notes screen lists the moments
 * under the note, and a tap opens the watch page at that position.
 *
 * A moment is "m:ss" or "h:mm:ss" written in the text. Minutes and seconds
 * of 60 and more are never moments, and with the video's length known a
 * time past its end is not one either. The label is the words after the
 * time on the same line, up to the next time — "1:23 the chorus starts"
 * reads as 1:23, "the chorus starts".
 */
data class TubeNoteMoment(
    val positionMs: Long,
    val label: String,
)

object TubeNoteMoments {
    private val timestamp = Regex("""(?<![\d:.])(?:\d{1,2}:)?\d{1,2}:\d{2}(?!\d|:\d)""")
    private val labelTrim = charArrayOf(' ', '\t', '-', '–', '—', ':', '|', '·', '•')

    /**
     * Every time in [text], in writing order. With [durationMs] known, a
     * time past the end of the video is not one of its moments.
     */
    fun find(text: String, durationMs: Long = 0L): List<TubeNoteMoment> =
        timestamp.findAll(text).mapNotNull { match ->
            val fields = match.value.split(':').map { it.toInt() }
            if (fields.drop(1).any { it >= 60 }) return@mapNotNull null
            val seconds = fields.fold(0L) { acc, part -> acc * 60 + part }
            val positionMs = seconds * 1000L
            if (durationMs > 0 && positionMs > durationMs) return@mapNotNull null
            TubeNoteMoment(positionMs, labelAfter(text, match.range))
        }.toList()

    /** One entry per time, earliest first, for the list of where to jump. */
    fun timeline(text: String, durationMs: Long = 0L): List<TubeNoteMoment> =
        find(text, durationMs).distinctBy { it.positionMs }.sortedBy { it.positionMs }

    /**
     * Appends [positionMs] at the end of [text], on a line of its own
     * unless the text already ends on a fresh line, with a space after the
     * time ready for its description. The editor calls this for its
     * "Add current time" button — the cursor is the end of the text, so
     * there is no mid-text insertion to get wrong.
     */
    fun insertAtEnd(text: String, positionMs: Long): String {
        val stamp = format(positionMs) + " "
        return when {
            text.isEmpty() -> stamp
            text.endsWith("\n") -> text + stamp
            else -> text + "\n" + stamp
        }
    }

    /** "1:05", or "1:01:01" past the hour. */
    fun format(positionMs: Long): String {
        val s = (positionMs / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    private fun labelAfter(text: String, range: IntRange): String {
        val lineEnd = text.indexOf('\n', range.last + 1).let { if (it < 0) text.length else it }
        val rest = text.substring(range.last + 1, lineEnd).trim(*labelTrim)
        val next = timestamp.find(rest) ?: return rest
        return rest.substringBefore(next.value).trim(*labelTrim)
    }
}
