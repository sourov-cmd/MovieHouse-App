package dev.sourovstore.moviehouse.download

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    /** Decoded pictures, kept so scrolling the shelf does not decode the same file again. */
    private val decoded = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()

    /*
     * THE REAL REASON THE POSTER VANISHED OFFLINE (owner, 3rd report, 2026-09-29)
     * -----------------------------------------------------------------------------------------
     * *"আমাদের কেউ কোনো ভিডিও ডাউনলোড করে Offline এ ঢুকলে পোস্টার কেনো যেনো দেখা যায় না"*.
     * The pictures used to live in `files/downloads/posters` — INSIDE the folder Media3's
     * `SimpleCache` owns (Downloads.init). On every start SimpleCache walks its folder, treats a
     * sub-folder without a dot as one of its own shard folders, and DELETES every file in it that
     * is not one of its cache spans (`SimpleCache.loadDirectory` → `file.delete()`). So each
     * poster was written, then wiped the next time the app was opened; with a network the shelf
     * quietly fetched it again (which is why it looked fine online), offline there was nothing.
     * Proven on the lab emulator: a file put there was gone after one relaunch.
     * The pictures now live in their own folder, which nothing else touches.
     */
    private fun dir(ctx: Context): File =
        File(ctx.filesDir, "download_posters").apply { runCatching { mkdirs() } }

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
        if (!needsFetch(stored(ctx, id) != null, url)) return
        val app = ctx.applicationContext
        io.launch {
            // The picture is on screen when a download starts, so the image loader already has
            // it on disk: copy that first — no network, no race with the app being closed.
            if (fromImageCache(app, id, url!!) != null) return@launch
            // Otherwise fetch, and do not give up on the first dropped connection.
            for (wait in longArrayOf(0L, 3_000L, 10_000L, 30_000L)) {
                if (wait > 0) kotlinx.coroutines.delay(wait)
                if (fetch(app, id, url) != null) return@launch
            }
        }
    }

    /**
     * Copies the poster out of the image loader's disk cache, trying every size the app draws a
     * poster at (the cache is keyed by the exact URL that was loaded). Null when none is there.
     */
    fun fromImageCache(ctx: Context, id: String, url: String): File? = runCatching {
        val cache = coil3.SingletonImageLoader.get(ctx).diskCache ?: return null
        val img = dev.sourovstore.moviehouse.data.MbImg
        val keys = listOfNotNull(
            img.poster(url), img.posterBig(url), img.thumb(url), img.wide(url), url,
        ).distinct()
        val target = file(ctx, id)
        for (k in keys) {
            val snap = cache.openSnapshot(k) ?: continue
            snap.use {
                val src = it.data.toFile()
                if (src.length() >= 512) {
                    val tmp = File(target.parentFile, target.name + ".part")
                    src.copyTo(tmp, overwrite = true)
                    if (tmp.renameTo(target)) return target
                }
            }
        }
        null
    }.getOrNull()

    /**
     * WHY THE POSTER WAS STILL MISSING OFFLINE (owner, 2026-09-23)
     * -----------------------------------------------------------------------------------------
     * *"আর ভাই এখানে অফলাইনে ডাউনলোড করা ভিডিওর ব্যানার দেখাচ্ছে না কেনো এটাও ফিক্সড করিয়েন"* — the
     * second time he has reported it, so the first fix was not enough. Two holes were left:
     *
     * ১. Writing the file was FIRE AND FORGET at the moment the download started. If the fetch
     *    lost its race with the app being closed, or the artwork's URL answered slowly, or the
     *    download had been started by a build that had no [PosterStore] at all, the file simply
     *    never existed — and offline there is no second chance. It is now also fetched from the
     *    shelf, the moment a row is drawn without one ([needsFetch]), which heals every old
     *    download the next time the owner opens Downloads with a network.
     * ২. The picture was handed to the image loader as a `File`. It is drawn from a bitmap decoded
     *    here instead ([decode]), so nothing about a loader's cache, its fetchers or its network
     *    observer can come between a file on this phone and the row that draws it.
     */
    fun needsFetch(stored: Boolean, url: String?): Boolean =
        !stored && !url.isNullOrBlank() && url.startsWith("http")

    /** Fetches the artwork and returns the file it was written to, or null. Never throws. */
    suspend fun fetch(ctx: Context, id: String, url: String?): File? = withContext(Dispatchers.IO) {
        if (id.isBlank() || url.isNullOrBlank() || !url.startsWith("http")) return@withContext null
        val target = file(ctx, id)
        if (target.exists() && target.length() > 0) return@withContext target
        // The catalogue's own resized variant: a few tens of kilobytes at the width a row draws,
        // instead of the full-size cover (see MbImg).
        val want = dev.sourovstore.moviehouse.data.MbImg.sized(url, 324) ?: url
        // Both the resized variant and the original are tried, in that order: a host that refuses
        // the `x-oss-process` variant (or answers it with an error page) must not be the reason a
        // download has no picture offline, which is the thing the owner reported twice.
        for (candidate in listOf(want, url).distinct()) {
            val got = runCatching {
                client.newCall(
                    Request.Builder().url(candidate)
                        .header("User-Agent", "MovieHouse-Android")
                        .header("Accept", "image/*")
                        .build()
                ).execute().use { r ->
                    if (!r.isSuccessful) return@use null
                    val bytes = r.body.bytes()
                    // A tiny body is an error page, not a poster.
                    if (bytes.size < 512) return@use null
                    val tmp = File(target.parentFile, target.name + ".part")
                    tmp.writeBytes(bytes)
                    if (tmp.renameTo(target)) target else null
                }
            }.getOrNull()
            if (got != null) return@withContext got
        }
        null
    }

    /**
     * How far a kept picture is shrunk on decode: the largest power of two that
     * brings its longest side to [MAX_DECODE_SIDE] or under. Pure, so it is tested.
     */
    internal fun sampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample > MAX_DECODE_SIDE) sample *= 2
        return sample
    }

    /**
     * The kept picture as a bitmap, decoded once and remembered. Null when it cannot be read.
     *
     * NEVER at master size (crash rows, 1.2.71, one Infinix X670 eight times):
     * "Canvas: trying to draw too large(105823200bytes) bitmap" — a 6299x4200
     * master kept whole (the fetch falls back to the original URL, and a
     * non-catalogue host is never resized by MbImg), decoded whole here, then
     * drawn into a 62x88 dp shelf row, where the canvas refuses it and the app
     * dies. The rows that draw this picture are at most about 112 dp wide, so
     * decoding past [MAX_DECODE_SIDE] buys nothing and risks exactly that.
     */
    fun decode(file: File): android.graphics.Bitmap? {
        val key = file.absolutePath + ":" + file.lastModified()
        decoded[key]?.let { return it }
        val bmp = runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            android.graphics.BitmapFactory.decodeFile(
                file.absolutePath,
                android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                },
            )
        }.getOrNull() ?: return null
        decoded[key] = bmp
        return bmp
    }

    /** Longest side a kept picture is ever decoded to; see [decode]. */
    internal const val MAX_DECODE_SIDE = 1080

    /** Taken with the download it belongs to, so nothing is left behind on the phone. */
    fun forget(ctx: Context, id: String) {
        runCatching { file(ctx, id).delete() }
        decoded.keys.filter { it.startsWith(file(ctx, id).absolutePath + ":") }
            .forEach { decoded.remove(it) }
    }
}
