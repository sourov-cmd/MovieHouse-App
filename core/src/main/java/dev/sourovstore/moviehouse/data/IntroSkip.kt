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
 */
object IntroSkip {
    const val EPISODE_WINDOW_MS = 5 * 60_000L
    const val FILM_WINDOW_MS = 3 * 60_000L
    const val EPISODE_JUMP_MS = 85_000L
    const val FILM_JUMP_MS = 60_000L
    const val MIN_LEARN_MS = 15_000L
    const val MAX_LEARN_MS = 180_000L
    const val LEARN_FOR_MS = 20_000L

    fun offer(type: String, positionMs: Long, durationMs: Long, done: Boolean): Boolean {
        if (done || positionMs < 3_000) return false
        val window = if (type == "tv") EPISODE_WINDOW_MS else FILM_WINDOW_MS
        // Nothing to skip in something shorter than ten minutes (a trailer, a clip).
        if (durationMs in 1 until 10 * 60_000L) return false
        return positionMs < window
    }

    /** Where a press lands: this show's learned length when there is one, else the typical one. */
    fun target(type: String, positionMs: Long, learnedMs: Long, durationMs: Long): Long {
        val jump = if (learnedMs in MIN_LEARN_MS..MAX_LEARN_MS) learnedMs
        else if (type == "tv") EPISODE_JUMP_MS else FILM_JUMP_MS
        val to = positionMs + jump
        return if (durationMs > 0) to.coerceAtMost(durationMs - 5_000L).coerceAtLeast(positionMs) else to
    }

    /**
     * One look, once a second after a press: [prevMs] a second ago, [nowMs] now. A move bigger
     * than normal playback is the viewer correcting the jump; the new length is returned (from
     * where they pressed to where they settled), or null when nothing was corrected.
     */
    fun correction(tapMs: Long, prevMs: Long, nowMs: Long, speed: Float = 1f): Long? {
        val expected = prevMs + (1000 * speed).toLong()
        if (kotlin.math.abs(nowMs - expected) <= 3_000L) return null
        val len = nowMs - tapMs
        return if (len in MIN_LEARN_MS..MAX_LEARN_MS) len else null
    }

    /** Which show a length belongs to: the MovieBox id when there is one, else type + id. */
    fun showKey(type: String, id: Int, mbId: String?): String =
        if (!mbId.isNullOrBlank()) "mb:$mbId" else "$type:$id"
}
