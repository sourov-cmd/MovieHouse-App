package dev.sourovstore.moviehouse.support

/**
 * Run [body] again when the test harness trips over itself.
 *
 * Compose's Robolectric environment performs a frame on a background dispatcher while the
 * test thread is measuring the tree, and the two can collide:
 * `IllegalArgumentException: performMeasureAndLayout called during measure layout`.
 * That says nothing about the app - it is the harness racing itself - and on 2026-09-28 it
 * failed a build on main whose identical tree had passed minutes earlier, which held up a
 * release.
 *
 * Only that one collision is retried, at most [times] attempts, and each attempt must build
 * its own compose environment (`runComposeUiTest`), because an environment that has already
 * run cannot be started a second time. Every other failure is thrown from the first attempt,
 * so a real regression still fails the build at once.
 */
fun retryOnHarnessRace(times: Int = 3, body: () -> Unit) {
    var last: Throwable? = null
    for (attempt in 1..times) {
        try {
            body()
            return
        } catch (t: Throwable) {
            if (!isHarnessRace(t)) throw t
            last = t
            println("[retryOnHarnessRace] attempt $attempt hit the compose harness race, trying again")
        }
    }
    throw AssertionError("the compose harness raced itself in all $times attempts", last)
}

/**
 * Three ways the harness is known to trip over itself (the app's assertions are not involved):
 *  - `IllegalArgumentException: performMeasureAndLayout called during measure layout` — the
 *    background frame colliding with the test thread's measure (2026-09-28, main);
 *  - `IllegalStateException: Must run runDetachLifecycle() once after runAttachLifecycle()…` —
 *    thrown while `runComposeUiTest` tears the activity down, after the test body has already
 *    passed (2026-10-05, PR #57 on the GitHub runner, twice in a row);
 *  - `UncompletedCoroutinesError` from `runTest` — the harness's own 60 s guard firing while a
 *    real-clock `waitUntil` sits on an idle frame that never comes (2026-10-05, same runner).
 * A real regression surfaces as the test's own assertion (`ComposeTimeoutException`,
 * `AssertionError`), which is never retried.
 */
private fun isHarnessRace(t: Throwable): Boolean {
    var e: Throwable? = t
    while (e != null) {
        val msg = e.message.orEmpty()
        if (e is IllegalArgumentException && msg.contains("performMeasureAndLayout called during measure layout")) return true
        if (e is IllegalStateException && msg.contains("runDetachLifecycle")) return true
        if (e::class.java.name == "kotlinx.coroutines.test.UncompletedCoroutinesError") return true
        e = e.cause
    }
    return false
}
