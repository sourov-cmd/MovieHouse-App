package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — RELATIVE PUBLISHED TIME AS AN AGE (Flow parity, main-chat
 * round 2026-12-19)
 * =============================================================================
 * Feed rows carry only YouTube's printed relative time ("3 hours ago",
 * "Streamed 2 days ago", "Premieres in 5 hours"). The merged
 * Subscriptions feed orders every followed channel's uploads together,
 * newest first, so that printed text is read as an approximate age in
 * minutes. It is approximate by nature — "2 days ago" hides the hour —
 * and the merge only claims that order, never an exact time. Text that
 * names no age (a live "watching" line, a date) returns null and sorts
 * last. Pure logic, checked by plain unit tests.
 */
object TubeRelativeAge {

    private val PATTERN = Regex(
        "(\\d+)\\s+(second|minute|hour|day|week|month|year)s?\\s+ago",
        RegexOption.IGNORE_CASE,
    )

    /** Approximate age in minutes, or null when the text names none. */
    fun minutesAgo(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val match = PATTERN.find(text) ?: return null
        val amount = match.groupValues[1].toLongOrNull() ?: return null
        val unitMinutes = when (match.groupValues[2].lowercase()) {
            "second" -> 0L
            "minute" -> 1L
            "hour" -> 60L
            "day" -> 60L * 24
            "week" -> 60L * 24 * 7
            "month" -> 60L * 24 * 30
            "year" -> 60L * 24 * 365
            else -> return null
        }
        return amount * unitMinutes
    }
}
