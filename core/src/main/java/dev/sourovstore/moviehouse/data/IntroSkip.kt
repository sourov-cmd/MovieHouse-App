package dev.sourovstore.moviehouse.data

/**
 * "SKIP INTRO" (users via owner, 2026-10-31)
 * =============================================================================
 * *"movie বা সিরিজ কিংবা যেকোনো ভিডিও এর ক্ষেত্রে Skip Intro অপশন টা অ্যাড করেন"*. Netflix knows
 * where each episode's opening song ends because people mark it by hand; none of our sources
 * send such a mark (checked 2026-10-31: MovieBox play-info/resource carry no intro or chapter
 * field, and Media3 does not read MKV/MP4 chapters). So the button is honest about what it is:
 *
 *  - It shows during the opening minutes only (episodes: first 5 min, films: first 3 min),
 *    bottom-right like Netflix, and goes away when pressed, dismissed or the window passes.
 *  - Pressed, it jumps a typical opening (85 s for an episode, 60 s for a film).
 *  - It LEARNS per show: if, within 20 s after the jump, the viewer moves the picture again
 *    (back because it skipped too far, or forward because the song was still on), where they
 *    settled becomes this show's opening length from then on. Episode 2 onwards then skips
 *    exactly as far as they wanted.
 *
 * THE LEARNED NUMBER IS THE INTRO'S END, NOT A JUMP LENGTH (2026-11-29)
 * ----------------------------------------------------------------------------
 * What a correction actually measures is the position the viewer settled on — the
 * end of the opening, an absolute point in the episode. Storing it as a distance
 * from wherever the button happened to be pressed made the landing depend on the
 * press: press at 0:10 and the same show landed 20 s earlier than a press at 0:30.
 * The stored value is now that absolute end, a press lands ON it from anywhere
 * before it, and on a taught show the button lives only until that end. Values
 * learned before this change were distances from an early press, so they read as
 * an end a little short of the truth; one corrected press per such show teaches
 * the real end, and from then on it is exact.
 */
object IntroSkip {
    const val EPISODE_WINDOW_MS = 5 * 60_000L
    const val FILM_WINDOW_MS = 3 * 60_000L
    const val EPISODE_JUMP_MS = 85_000L
    const val FILM_JUMP_MS = 60_000L
    const val MIN_LEARN_MS = 15_000L
    const val MAX_LEARN_MS = 180_000L
    /** The latest point an intro can end and still be learned (the offer window). */
    const val MAX_END_MS = 5 * 60_000L
    const val LEARN_FOR_MS = 20_000L

    fun offer(type: String, positionMs: Long, durationMs: Long, done: Boolean, learnedMs: Long = 0L): Boolean {
        if (done || positionMs < 3_000) return false
        // Nothing to skip in something shorter than ten minutes (a trailer, a clip).
        if (durationMs in 1 until 10 * 60_000L) return false
        // Only where an intro end is actually KNOWN (owner, 2026-12-03: the button
        // was turning up where there is no intro at all, and landing mid-story).
        // The old rule offered it on every title's opening minutes and jumped a
        // typical length — a guess, and the guess is what he felt. A marked skip
        // is right because it only exists where a segment is known; ours is
        // known once the viewer has skipped the opening by hand (the players arm
        // the learner on a manual seek inside the opening) or corrected a press.
        // Untaught, there is no button; taught, it lives only until the known end.
        if (learnedMs !in MIN_LEARN_MS..MAX_END_MS) return false
        return positionMs < learnedMs
    }

    /** Where a press lands: a taught show's intro end itself, else the typical jump from here. */
    fun target(type: String, positionMs: Long, learnedMs: Long, durationMs: Long): Long {
        if (learnedMs in MIN_LEARN_MS..MAX_END_MS && learnedMs > positionMs + 3_000L) {
            return if (durationMs > 0) learnedMs.coerceAtMost(durationMs - 5_000L) else learnedMs
        }
        val jump = if (type == "tv") EPISODE_JUMP_MS else FILM_JUMP_MS
        val to = positionMs + jump
        return if (durationMs > 0) to.coerceAtMost(durationMs - 5_000L).coerceAtLeast(positionMs) else to
    }

    /**
     * One look, once a second after a press: [prevMs] a second ago, [nowMs] now. A move bigger
     * than normal playback is the viewer correcting the jump; where they settled — the intro's
     * end, an absolute position — is returned, or null when nothing was corrected. A settle is
     * believed when the viewer really travelled from the press to reach it (15 s to 3 min) and
     * it lands inside the offer window.
     */
    fun correction(tapMs: Long, prevMs: Long, nowMs: Long, speed: Float = 1f): Long? {
        val expected = prevMs + (1000 * speed).toLong()
        if (kotlin.math.abs(nowMs - expected) <= 3_000L) return null
        return if (nowMs - tapMs in MIN_LEARN_MS..MAX_LEARN_MS && nowMs in MIN_LEARN_MS..MAX_END_MS) nowMs else null
    }

    /** Which show a length belongs to: the MovieBox id when there is one, else type + id. */
    fun showKey(type: String, id: Int, mbId: String?): String =
        if (!mbId.isNullOrBlank()) "mb:$mbId" else "$type:$id"

    /**
     * The learner as a state machine, fed one position sample per second after a
     * press (owner design round, 2026-12-02). The single-shot [correction] it
     * replaces had two faults the owner felt as "Skip Intro does not work
     * properly": the watcher started 600 ms after the press with its first
     * sample already past the landing, so the commonest correction — an
     * immediate one — was measured against the wrong position and missed; and
     * it learned from the FIRST sample that deviated, which during a drag-seek
     * is wherever the drag happens to be that second, not where the viewer
     * settled. This one starts from the landing position itself, treats every
     * deviation as a new candidate, and learns only after the position has run
     * at playback speed for two whole samples — the viewer has let go of the
     * bar and is watching again. The bounds are [correction]'s own: a settle
     * 15 s to 3 min past the press, landing inside the offer window.
     */
    class IntroLearner(private val tapMs: Long, landedMs: Long) {
        private var prevMs = landedMs
        private var candidateMs = -1L
        private var calmSamples = 0

        /**
         * One second's sample: where the picture is now, and the speed it is
         * running at. Returns the intro end to keep — once, when the viewer has
         * settled after a correction — or null while there is nothing to learn.
         */
        fun sample(nowMs: Long, speed: Float = 1f): Long? {
            val expected = prevMs + (1000 * speed).toLong()
            prevMs = nowMs
            if (kotlin.math.abs(nowMs - expected) > 3_000L) {
                candidateMs = nowMs
                calmSamples = 0
                return null
            }
            if (candidateMs < 0) return null
            calmSamples += 1
            if (calmSamples < 2) return null
            val settled = candidateMs
            candidateMs = -1L
            calmSamples = 0
            return if (settled - tapMs in MIN_LEARN_MS..MAX_LEARN_MS &&
                settled in MIN_LEARN_MS..MAX_END_MS
            ) settled else null
        }
    }
}
