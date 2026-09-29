package dev.sourovstore.moviehouse.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.MovieBoxCards

/**
 * SHARE, THE WAY MOVIEBOX SHARES (owner, 2026-09-29)
 * =============================================================================
 * *“আমাদের এখানে মনে হয় শেয়ার অপশনটা কাজ করে না এটাকে কি ঠিক করে দিতে পারবেন Moviebox এর
 * মতো … আমরাও এই শেয়ার অপশন দিয়ে ডাউনলোড করতেই দিবো না”*.
 *
 * What it did: it sent the bare words "Title (2026)" — nothing anybody could tap. Theirs
 * sends a line and a LINK to the title. Ours now does the same: a link to the title's own
 * page on share.sourovstore.dev. On a phone with MovieHouse the link opens the title right
 * here in the app (a verified App Link, plus a `moviehouse://` fallback the page offers);
 * without it, the page shows the poster and a button to get the app. The link carries only
 * what identifies the title — never a stream, never a file — so a share can never be used
 * to download the film, which is the owner's rule.
 */
object ShareLink {
    const val HOST = "share.sourovstore.dev"
    const val SCHEME = "moviehouse"

    /** A title a link asked to open, consumed once by the shell (see MainActivity). */
    var pending by mutableStateOf<Card?>(null)

    fun linkFor(
        type: String, id: Int, title: String, year: String?, poster: String?,
        mbId: String?, mbPath: String?,
    ): String {
        val key = if (!mbId.isNullOrBlank()) "m$mbId" else id.toString()
        val b = Uri.Builder().scheme("https").authority(HOST)
            .appendPath("t").appendPath(if (type == "tv") "tv" else "movie").appendPath(key)
            .appendQueryParameter("n", title.take(120))
        if (!year.isNullOrBlank()) b.appendQueryParameter("y", year.take(4))
        if (!poster.isNullOrBlank() && poster.startsWith("https://")) b.appendQueryParameter("p", poster)
        if (!mbPath.isNullOrBlank()) b.appendQueryParameter("d", mbPath)
        return b.build().toString()
    }

    fun send(context: Context, type: String, id: Int, title: String, year: String?, poster: String?,
             mbId: String?, mbPath: String?) {
        val link = linkFor(type, id, title, year, poster, mbId, mbPath)
        val name = title + (year?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
        val text = "🎬 $name\nWatch it on MovieHouse:\n$link"
        val send = Intent(Intent.ACTION_SEND).apply {
            setType("text/plain")
            putExtra(Intent.EXTRA_SUBJECT, name)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share $name")
        // From any context, including one that is not an activity.
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
    }

    /**
     * The title a tapped link names, or null when the link is not one of ours.
     * `https://share.sourovstore.dev/t/movie/550?n=…` and `moviehouse://t/tv/m123…?n=…`.
     */
    fun parse(uri: Uri?): Card? {
        if (uri == null) return null
        val ok = (uri.scheme == "https" && uri.host == HOST) || uri.scheme == SCHEME
        if (!ok) return null
        // moviehouse://t/movie/550 puts "t" in the host; https puts it in the path.
        val segs = if (uri.scheme == SCHEME) listOfNotNull(uri.host) + uri.pathSegments else uri.pathSegments
        if (segs.size < 3 || segs[0] != "t") return null
        val type = if (segs[1] == "tv") "tv" else if (segs[1] == "movie") "movie" else return null
        val key = segs[2]
        val title = uri.getQueryParameter("n").orEmpty().take(160)
        val year = uri.getQueryParameter("y")?.take(4)
        val poster = uri.getQueryParameter("p")?.takeIf { it.startsWith("https://") }
        return if (key.startsWith("m")) {
            val sid = key.drop(1).takeIf { s -> s.isNotBlank() && s.all { it.isLetterOrDigit() || it == '-' || it == '_' } }
                ?: return null
            val path = uri.getQueryParameter("d").orEmpty()
            val local = MovieBoxCards.idFor(sid)
            MbRegistry.put(local, sid, path, title, year)
            Card(
                id = local, type = type, title = title, year = year, poster = poster,
                posterHi = poster, backdrop = poster, source = "moviebox", mbId = sid, mbPath = path,
            )
        } else {
            val id = key.toIntOrNull()?.takeIf { it > 0 } ?: return null
            Card(id = id, type = type, title = title, year = year, poster = poster)
        }
    }
}
