package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlaySource

/**
 * Keeping a long download alive across a signed URL's death.
 * =============================================================================
 * Measured on the live CDN, 2026-09-09: MovieBox's DASH segments are signed with a token
 * that carries its own mint time, and a token from earlier the same hour answered **403** on
 * the very same segment URL that a freshly minted token answered **200** for. A 2.5 GB film
 * on a home connection takes longer than that token lives, so a download engine that treats
 * 403 as "this film is gone" can never finish a film. That is not a bug to work around — it
 * is the normal condition of these sources.
 *
 * So a failed download is re-resolved instead of being written off: the title is asked for
 * again, the entry that matches this download's own URL is found, its fresh headers are
 * registered, and the transfer carries on from the byte it had reached, because the cache
 * still holds everything already written.
 */
@UnstableApi
object DownloadRefresher {

    /** How many automatic revivals one download gets before it waits for a tap. */
    private const val MAX_AUTO = 4

    private val attempts = HashMap<String, Int>()

    /*
     * The count is REMEMBERED ON DISK, and that is a battery fix rather than tidiness.
     * =========================================================================
     * The owner's report, 2026-09-16: *"App এর Info থেকে Battery ... ২২৪% ... অ্যাপ ব্যাবহার
     * না করেও একটু পরে দেখি ২৩৯% খেয়েছে"* — the app spending power while it was not being
     * used at all.
     *
     * This is where that can come from. The download engine is allowed to run without the
     * app (it has to be: a film is bigger than one sitting), the system restarts its
     * service whenever the network conditions are met again, and a cap held only in memory
     * is reset to zero by every one of those restarts. A download whose file has genuinely
     * gone could therefore be resolved again -- a login, a play-info, a full resolve walk,
     * several segment attempts -- every time the phone changed networks, for ever, with
     * nothing on screen to show it was happening.
     *
     * Written down, the cap survives the restart: four attempts is four attempts, and after
     * them the download waits for a tap. `reset` is what a tap does.
     */
    private const val PREFS = "mh_download_retries"

    @Volatile private var loaded = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context) {
        if (loaded) return
        synchronized(attempts) {
            if (loaded) return
            runCatching {
                prefs(context).all.forEach { (k, v) ->
                    (v as? Int)?.let { attempts[k] = it }
                }
            }
            loaded = true
        }
    }

    fun attemptsFor(id: String): Int = synchronized(attempts) { attempts[id] ?: 0 }

    fun reset(id: String) {
        synchronized(attempts) { attempts.remove(id) }
        appRef?.let { ctx -> runCatching { prefs(ctx).edit().remove(id).apply() } }
    }

    /** Set once the engine exists, so the count can be written without a screen. */
    @Volatile private var appRef: Context? = null

    /** True when this download has used up its automatic revivals. */
    fun givenUp(context: Context, id: String): Boolean {
        load(context)
        return attemptsFor(id) >= MAX_AUTO
    }

    /** The directory a signed URL and all its segments live under. */
    fun prefixOf(url: String): String =
        url.substringBefore('?').substringBeforeLast('/', url)

    /**
     * True when a fresh signature was found and the download was told to carry on. False when
     * nothing matching this download could be resolved — and then the shelf says so plainly
     * rather than spinning.
     */
    suspend fun refresh(context: Context, download: Download, auto: Boolean): Boolean {
        val meta = DownloadMeta.fromBytes(download.request.data) ?: return false
        val id = download.request.id
        appRef = context.applicationContext
        load(context)
        if (auto) {
            val used = synchronized(attempts) { (attempts[id] ?: 0) + 1 }
            if (used > MAX_AUTO) return false
            synchronized(attempts) { attempts[id] = used }
            runCatching { prefs(context).edit().putInt(id, used).apply() }
        }
        // MH Tube (night queue 1): the googlevideo URL is signed and dies
        // within hours, so a failed Tube download is revived the same way —
        // ask the player door again, take the same quality muxed stream
        // (never another quality, never a silent picture-only one), re-add
        // the same id with the fresh URL under the same cache key, and the
        // bytes already on disk carry on.
        if (meta.type == "tube") {
            val videoId = meta.tubeVideoId.ifBlank {
                dev.sourovstore.moviehouse.data.TubeDownloadRules.videoIdOf(id).orEmpty()
            }
            if (videoId.isBlank()) return false
            val answer = runCatching {
                dev.sourovstore.moviehouse.data.TubeClient.player(videoId)
            }.getOrNull() ?: return false
            val itag = dev.sourovstore.moviehouse.data.TubeDownloadRules.itagOf(id) ?: 0
            val freshStream = dev.sourovstore.moviehouse.data.TubeDownloadRules.refreshPick(
                answer.streams, itag, meta.chosenHeight,
            ) ?: return false
            val freshUrl = freshStream.url ?: return false
            runCatching {
                Downloads.add(
                    context,
                    androidx.media3.exoplayer.offline.DownloadRequest.Builder(
                        id, android.net.Uri.parse(freshUrl),
                    )
                        .setMimeType(download.request.mimeType)
                        .setData(download.request.data)
                        .setCustomCacheKey(download.request.customCacheKey ?: id)
                        .build(),
                )
            }
            Downloads.resume(context, id)
            return true
        }

        val prefix = prefixOf(download.request.uri.toString())

        val fresh = ArrayList<PlaySource>()
        if (meta.tmdbId > 0) {
            runCatching { Api.play(meta.type, meta.tmdbId, meta.season, meta.episode, full = true) }
                .onSuccess { fresh.addAll(it.sources) }
        }
        if (fresh.none { matches(it, meta, prefix) }) {
            runCatching {
                // With MovieBox's own subject id, this asks for exactly the row the file came
                // from. Searching by name instead used to be the only option and is wrong in
                // both directions for their catalogue: their search does not always return
                // the very title it served, and when it does it can be a different edition.
                MovieBoxClient.resolve(
                    meta.type, meta.title, null, meta.season, meta.episode, startIndex = 1,
                    knownSubjectId = meta.mbId.ifBlank { null },
                )
            }.onSuccess { fresh.addAll(it) }
        }

        val oldUrl = download.request.uri.toString()
        val wholeFile = download.request.streamKeys.isEmpty() &&
            DownloadStarter.progressiveFile("", download.request.mimeType, oldUrl)
        val match = pick(
            fresh, meta, prefix,
            identity = if (wholeFile) identityOf(oldUrl) else null,
            wantHeight = if (wholeFile) meta.chosenHeight else 0,
        ) ?: return false
        Downloads.registerHeaders(match.url, match.headers)
        match.mirrors.forEach { Downloads.registerHeaders(it, match.headers) }
        // The old URL is what the cache is keyed on, so its prefix keeps the fresh headers too.
        Downloads.registerHeaders(prefix + "/", match.headers)
        /*
         * A WHOLE FILE IS SIGNED IN ITS URL, NOT IN A HEADER (2026-09-22)
         * =========================================================================
         * The DASH case above is fixed by re-registering headers, because CloudFront checks a
         * COOKIE there. MovieBox's progressive files are different: the signature is in the query
         * itself (`?sign=..&t=<expiry>`), so a fresh header changes nothing and the engine would go
         * on asking for a URL that has already died — the download would never finish.
         *
         * So the request is re-added with the fresh URL under the SAME id and the SAME
         * `customCacheKey`. Media3 merges a request of the same id and keeps the new uri
         * (`DownloadRequest.copyWithMergedRequest`), while the bytes on disk are keyed on the cache
         * key rather than on the URL — so the transfer carries on from the byte it reached instead
         * of starting the film again. [pick] is what guarantees the fresh URL is the SAME FILE at
         * the SAME rung: resuming one rung's download into another rung's bytes is exactly the
         * "উল্টা-পাল্টা" the owner ruled out.
         */
        if (wholeFile && match.url != oldUrl) {
            runCatching {
                Downloads.add(
                    context,
                    androidx.media3.exoplayer.offline.DownloadRequest.Builder(
                        id, android.net.Uri.parse(match.url),
                    )
                        .setMimeType(download.request.mimeType)
                        .setData(download.request.data)
                        .setCustomCacheKey(download.request.customCacheKey ?: id)
                        .build(),
                )
            }
        }
        Downloads.resume(context, id)
        return true
    }

    /** A file's own identity: its path, without the signature that expires. */
    internal fun identityOf(url: String): String = url.substringBefore('?')

    /** Same sheet entry, or failing that the same directory on the same CDN. */
    internal fun matches(src: PlaySource, meta: DownloadMeta, prefix: String): Boolean =
        (meta.sourceId.isNotBlank() && src.id == meta.sourceId) ||
            (prefix.isNotBlank() && src.url.startsWith(prefix))

    /**
     * The entry to carry on with.
     *
     * `identity` and `wantHeight` are set for a whole-file download, and they make the choice
     * strict: the same file re-signed, or failing that the same rung of the same episode — never
     * another rung, because the viewer asked for this one and the bytes on disk are this one's.
     * They are null/0 for DASH, where the old prefix behaviour is what works.
     */
    internal fun pick(
        sources: List<PlaySource>,
        meta: DownloadMeta,
        prefix: String,
        identity: String? = null,
        wantHeight: Int = 0,
    ): PlaySource? {
        val sameId = sources.firstOrNull { it.id == meta.sourceId && it.url.isNotBlank() }
        if (sameId != null) return sameId
        if (identity != null) {
            // The very same file, signed again — always the right answer.
            sources.firstOrNull { identityOf(it.url) == identity }?.let { return it }
            // Otherwise the same rung, and only the same rung.
            if (wantHeight > 0) {
                return sources.firstOrNull { it.height == wantHeight && it.url.isNotBlank() }
            }
            return null
        }
        return sources.firstOrNull { prefix.isNotBlank() && it.url.startsWith(prefix) }
            // Last resort: the same provider on the same title. The bytes already on disk are
            // keyed to the old URL, so this only helps a download that had barely started —
            // which is exactly when it is worth doing.
            ?: sources.firstOrNull { it.provider == meta.provider && it.url.isNotBlank() }
    }
}
