package dev.sourovstore.moviehouse.ui.live

import android.net.Uri

/**
 * A SHARED LIVE MATCH (owner, 2026-11-19)
 * =====================================================================
 * The link is https://moviehouse.bond/live/<id>, where <id> is the event's
 * own links file with its slash flattened (pro/123.txt -> pro-123).
 *
 * NO GUEST SYSTEM — the owner's decision, against Muse's recommendation:
 * without the app AND without Log In NOTHING is viewable. So the three
 * doors behave three ways:
 *  - No app: the link opens the download / landing page only (the bond
 *    worker answers the /live/ path in a browser with a redirect to the
 *    site's front page, which is the download page).
 *  - App installed, signed out: MainActivity parks the link in
 *    [LiveNav.pending], which the shell consumes ONLY once the signed-in
 *    Shell is on top — sign-in comes first, then the match.
 *  - App installed, signed in: straight to the match's own page.
 */
object LiveShareLink {
    private const val HOST = "moviehouse.bond"
    private const val PREFIX = "/live/"

    /** The shareable link for an event's links file. */
    fun urlFor(links: String): String {
        val id = links.removeSuffix(".txt").replace("/", "-")
        return "https://$HOST$PREFIX$id"
    }

    /** The event's links value inside a tapped share link, or null. */
    fun parse(data: Uri?): String? {
        if (data == null) return null
        val isWeb = data.scheme == "https" && data.host == HOST &&
            (data.path?.startsWith(PREFIX) == true)
        val isApp = data.scheme == "moviehouse" && data.host == "live"
        if (!isWeb && !isApp) return null
        val raw = if (isWeb) {
            data.path?.removePrefix(PREFIX)
        } else {
            data.path?.removePrefix("/")
        } ?: return null
        val id = raw.substringBefore("/").trim()
        if (id.isBlank() || !id.contains("-")) return null
        val dir = id.substringBefore("-")
        val file = id.substringAfter("-")
        if (dir.isBlank() || file.isBlank()) return null
        return "$dir/$file.txt"
    }
}
