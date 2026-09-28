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

private fun isHarnessRace(t: Throwable): Boolean {
    var e: Throwable? = t
    while (e != null) {
        if (e is IllegalArgumentException &&
            e.message.orEmpty().contains("performMeasureAndLayout called during measure layout")
        ) {
            return true
        }
        e = e.cause
    }
    return false
}
