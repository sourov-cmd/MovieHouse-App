package dev.sourovstore.moviehouse.data

import android.util.Log
import dev.sourovstore.moviehouse.core.BuildConfig

/**
 * A stopwatch for the one thing viewers actually feel: how long a tap waits for a picture.
 *
 * WHY THIS EXISTS (owner, 2026-09-26)
 * =============================================================================
 * *“আরে ভাই এখন দেখতেছি আগের(1.2.25) চেয়ে বেশি লোডিং নিচ্ছে ভিডিও চালু হতে কিন্তু Moviebox
 * এরতো এতো সময় লাগেই না”* — and there was no way to answer him with a number, because the
 * app wrote nothing down. Every claim about start-up time was therefore an opinion. It is
 * measured now: each play writes one line per step to logcat under [TAG], so the gap
 * between the tap and the first frame can be read off a real handset instead of guessed at.
 *
 * Debug builds only. A release build compiles these calls down to nothing but the argument
 * evaluation, and nothing is ever sent anywhere.
 */
object Perf {

    const val TAG = "MHPERF"

    @Volatile private var t0 = 0L

    /** A new measurement: the moment the player screen was asked for this title. */
    fun begin(what: String) {
        if (!BuildConfig.DEBUG) return
        t0 = System.currentTimeMillis()
        Log.i(TAG, "0 begin $what")
    }

    /** One step, stamped with the milliseconds since [begin]. */
    fun mark(what: String) {
        if (!BuildConfig.DEBUG) return
        val start = t0
        val ms = if (start == 0L) -1 else System.currentTimeMillis() - start
        Log.i(TAG, "$ms $what")
    }

    /** A list worth reading row by row — the server sheet, the menus. */
    fun list(what: String, rows: List<String>) {
        if (!BuildConfig.DEBUG) return
        mark("$what n=${rows.size}")
        rows.forEachIndexed { i, r -> Log.i(TAG, "    [$i] $r") }
    }
}
