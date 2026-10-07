package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.security.MessageDigest

/**
 * THE HOME PAGE STILL THERE WITH NO INTERNET — THE WAY MOVIEBOX DOES IT (owner, 2026-09-29)
 * =============================================================================
 * *“ইন্টারনেট চলে গেলে এবংকি ফিরে আসলে কি হয় … Moviebox এর মতো করবেন বর্তমানেরটা মনে হয় ঠিক
 * নাই তাই না সরাসরি Download অপশনে নিয়ে যায় অফলাইনে অ্যাপে ঢুকলে”* — with a recording of
 * their app, read frame by frame (30 fps, 728 frames): offline, their home opens on the
 * page the viewer last saw — billboard, shelves, posters — with a "Connect to the
 * internet" card in the feed, and only a tab that was never opened shows a full-page
 * "Connect to the internet". Nothing jumps to Downloads.
 *
 * This app kept every shelf in memory only, so an offline start had nothing to draw. This
 * keeps the last good answer of each BROWSING call (their tab page, their list, their
 * ranking — never a stream, a token or a resource) on disk, and answers from it while
 * the phone is offline. Posters come from the image cache that already exists.
 */
object OfflineShelves {
    private const val KEEP_FILES = 400
    @Volatile private var dir: File? = null

    /** True once any shelf on screen came from disk rather than the network. */
    @Volatile var servedFromDisk = false
        private set

    /**
     * Raised when the connection comes back after the page was drawn from disk, so the
     * page reloads itself from the network — the shelves are yesterday's until then.
     */
    var generation by mutableIntStateOf(0)
        private set

    fun init(ctx: Context) {
        if (dir != null) return
        dir = File(ctx.filesDir, "offline_shelves").apply { mkdirs() }
    }

    /** Only calls that describe what is ON the page. Streams, tokens and files never. */
    fun eligible(path: String): Boolean =
        path.contains("tab-operating") || path.contains("subject-api/list") ||
            path.contains("ranking") || path.contains("rankingList")

    fun key(method: String, path: String, body: String?): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(method.toByteArray()); md.update(0)
        md.update(path.toByteArray()); md.update(0)
        md.update((body ?: "").toByteArray())
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun put(key: String, json: String) {
        val d = dir ?: return
        runCatching {
            val tmp = File(d, "$key.tmp")
            tmp.writeText(json)
            tmp.renameTo(File(d, "$key.json"))
            prune(d)
        }
    }

    /** How old the saved copy is, in ms, or null when there is none. */
    fun ageMs(key: String): Long? {
        val f = File(dir ?: return null, "$key.json")
        if (!f.exists()) return null
        return (System.currentTimeMillis() - f.lastModified()).takeIf { it >= 0 }
    }

    fun get(key: String, quiet: Boolean = false): String? {
        val d = dir ?: return null
        val f = File(d, "$key.json")
        if (!f.exists()) return null
        val got = runCatching { f.readText() }.getOrNull() ?: return null
        if (!quiet) servedFromDisk = true
        return got
    }

    /** The connection is back: if the page was drawn from disk, it redraws from the network. */
    fun networkReturned() {
        servedFromDisk = false
        generation += 1
    }

    private var writes = 0
    private fun prune(d: File) {
        if (++writes % 25 != 0) return
        val files = d.listFiles { f -> f.name.endsWith(".json") } ?: return
        if (files.size <= KEEP_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - KEEP_FILES).forEach { it.delete() }
    }
}
