package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — DEEP FLOW (Flow's privacy mode, our own code)
 * =============================================================================
 * Flow's Deep Flow pauses learning and search history for a chosen stretch
 * (never, or 1-24 hours; four hours standing). While it runs, searches stay
 * out of recent searches whatever the history switch says, the recap ledger
 * learns nothing, and watch history is kept only when the viewer asked for
 * that separately. These are the pure rules; TubeSettingsStore keeps the
 * picks and every writer asks here, so all of them follow the same rules.
 */
object TubeDeepFlow {
    /** The expire pick that never runs out (Flow's standing value). */
    const val NEVER_EXPIRES_HOURS = 0

    /** Flow's duration choices, never first. */
    val DURATIONS: List<Int> = listOf(NEVER_EXPIRES_HOURS, 1, 2, 4, 6, 8, 12, 24)

    /** The duration pick's label, as Flow's settings row reads it. */
    fun durationLabel(hours: Int): String = when (hours) {
        NEVER_EXPIRES_HOURS -> "Never"
        1 -> "1 hour"
        else -> "$hours hours"
    }

    /** Deep Flow is on and its timer has not run out. */
    fun isActive(on: Boolean, activatedAt: Long, expireHours: Int, now: Long): Boolean {
        if (!on) return false
        if (expireHours == NEVER_EXPIRES_HOURS || activatedAt == 0L) return true
        return now < activatedAt + expireHours * 3_600_000L
    }

    /**
     * The switch row's supporting line while Deep Flow runs, or null while
     * it is off (the row then reads "Pause learning and search history").
     */
    fun statusLine(on: Boolean, activatedAt: Long, expireHours: Int, now: Long): String? {
        if (!isActive(on, activatedAt, expireHours, now)) return null
        if (expireHours == NEVER_EXPIRES_HOURS) {
            return "Deep Flow stays active until you turn it off"
        }
        if (activatedAt == 0L) return null
        val minutes = (activatedAt + expireHours * 3_600_000L - now) / 60_000L
        if (minutes <= 0L) return null
        val label = if (minutes < 60L) {
            "${minutes}m"
        } else {
            "${minutes / 60L}h ${minutes % 60L}m"
        }
        return "Expires in $label"
    }

    /** Searches stay out of history during Deep Flow, whatever else says. */
    fun allowsSearchHistory(saveHistory: Boolean, deepFlowActive: Boolean): Boolean =
        saveHistory && !deepFlowActive

    /** Watch history stands during Deep Flow only when asked for separately. */
    fun allowsWatchHistory(
        saveHistory: Boolean,
        deepFlowActive: Boolean,
        saveDuringDeepFlow: Boolean,
    ): Boolean = saveHistory && (!deepFlowActive || saveDuringDeepFlow)

    /** Listens scrobble during Deep Flow only when asked for separately. */
    fun allowsScrobble(deepFlowActive: Boolean, scrobbleDuringDeepFlow: Boolean): Boolean =
        !deepFlowActive || scrobbleDuringDeepFlow

    /** The recap ledger learns nothing while Deep Flow runs. */
    fun allowsLearning(saveHistory: Boolean, deepFlowActive: Boolean): Boolean =
        saveHistory && !deepFlowActive
}
