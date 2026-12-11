package dev.sourovstore.moviehouse

/**
 * THE CRASH SUMMARY (2026-12-11 — MH Tube crash report page)
 * =====================================================================
 * The few lines of a saved stack a viewer can act on, folded out of the
 * raw text [CrashTrap] kept: which exception, its message, the first
 * frame inside our own code (the line a fix starts from), and how deep
 * the "Caused by" chain runs. Pure text in, pure values out — the
 * report page draws it, and the test pins the folding rules.
 *
 * Nothing is invented: a stack with no recognisable first line gives
 * empty fields, and the page shows the full text either way.
 */
data class CrashSummary(
    /** Simple exception name, e.g. "NullPointerException"; "" if unread. */
    val exception: String,
    /** The exception's own message; "" when it carried none. */
    val message: String,
    /** First frame in our code, "Class.method(File.kt:12)"; "" if none. */
    val firstOwnFrame: String,
    /** How many "Caused by:" lines the chain carries. */
    val causedByCount: Int,
)

/** Our own package: frames under it are ours, the rest is the platform. */
private const val OWN_PACKAGE = "dev.sourovstore.moviehouse"

fun parseCrashSummary(stack: String): CrashSummary {
    val lines = stack.lines()
    val first = lines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    // The first line of a printed stack is "fully.qualified.Name: message",
    // or just the name when the exception carried no message. A line that
    // is itself a frame or a cause is not a header — leave it unread.
    val header = first.takeUnless {
        it.startsWith("at ") || it.startsWith("Caused by:")
    }.orEmpty()
    val name = header.substringBefore(':').trim()
    val exception = name.substringAfterLast('.')
        .takeIf { name.contains('.') && it.isNotBlank() && !it.contains(' ') }
        .orEmpty()
    val message = if (exception.isEmpty()) {
        ""
    } else {
        header.substringAfter(':', "").trim()
    }
    val firstOwnFrame = lines
        .map { it.trim() }
        .firstOrNull { it.startsWith("at $OWN_PACKAGE.") }
        ?.removePrefix("at ")
        ?.removePrefix("$OWN_PACKAGE.")
        .orEmpty()
    val causedByCount = lines.count { it.trim().startsWith("Caused by:") }
    return CrashSummary(exception, message, firstOwnFrame, causedByCount)
}
