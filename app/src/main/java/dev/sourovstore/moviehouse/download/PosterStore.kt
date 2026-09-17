package dev.sourovstore.moviehouse.download

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * The artwork of a download, kept on this phone next to the video.
 * =============================================================================
 * THE OWNER'S REPORT, 2026-09-17: *"আমি একটা শর্টস ডাউনলোড করেছি কিন্তু দেখি অফলাইনে সেটার
 * পোস্টারই দেখায় না ... অনেক ভিডিও ডাউনলোড করবে তখন যদি Poster না দেখায় তখন তারা গুলিয়ে
 * ফেলবে"*.
 *
 * He is right, and the cause was that a download never had its artwork at all. What was
 * stored was a URL ([DownloadMeta.poster]); the shelf handed that URL to Coil, and Coil's
 * disk cache is a shared 40 MB LRU shared with every poster the app has ever drawn
 * (MovieHouseApp), so a picture taken weeks ago has long been evicted — and offline there
 * is nothing to re-fetch it from. A download is meant to be self-contained, so its poster
 * is now a file of its own: written once when the download starts, read straight off the
 * disk by the shelf, deleted with the download.
 *
 * Named after the download's own id, so nothing has to be threaded through
 * [DownloadMeta] — any screen holding a download can find its picture. Small by design:
 * the source is the catalogue's thumbnail, a few tens of kilobytes.
 */
object PosterStore {

    private val io = CoroutineScope(Dispatchers.IO)
    private val client by lazy { OkHttpClient() }

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, "downloads/posters").apply { runCatching { mkdirs() } }

    /** A download id can hold anything, including separators; the file name cannot. */
    private fun safe(id: String): String = id.map { c ->
        if (c.isLetterOrDigit() || c == '-' || c == '_') c else '_'
    }.joinToString("").take(120)

    fun file(ctx: Context, id: String): File = File(dir(ctx), safe(id) + ".jpg")

    /** The stored picture, or null when this download has none (older downloads). */
    fun stored(ctx: Context, id: String): File? = file(ctx, id).takeIf { it.exists() && it.length() > 0 }

    /**
     * Fetch and keep the artwork for one download. Fire and forget on purpose: a poster
     * that cannot be fetched must never hold up or fail the video, and the shelf simply
     * falls back to the URL while there is still a network.
     */
    fun keep(ctx: Context, id: String, url: String?) {
        if (id.isBlank() || url.isNullOrBlank() || !url.startsWith("http")) return
        val target = file(ctx, id)
        if (target.exists() && target.length() > 0) return
        io.launch {
            runCatching {
                client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    val body = r.body ?: return@use
                    if (!r.isSuccessful) return@use
                    val bytes = body.bytes()
                    // A tiny body is an error page, not a poster.
                    if (bytes.size < 512) return@use
                    val tmp = File(target.parentFile, target.name + ".part")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(target)
                }
            }
        }
    }

    /** Taken with the download it belongs to, so nothing is left behind on the phone. */
    fun forget(ctx: Context, id: String) {
        runCatching { file(ctx, id).delete() }
    }
}
