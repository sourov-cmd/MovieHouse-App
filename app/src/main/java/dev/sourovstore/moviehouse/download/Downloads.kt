package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import dev.sourovstore.moviehouse.data.Settings
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/**
 * The download engine: one cache, one manager, and the truth about every transfer.
 * =============================================================================
 * The shelf used to be a placeholder with the line "the transfer engine arrives in phase
 * 5", while `/v1/config` already told the app `downloads: true`. That is the kind of thing
 * the owner calls fake, and rightly: a Download button that does nothing is worse than no
 * button. This is the engine.
 *
 * It is Media3's own `DownloadManager`, which matters for one reason above all others: the
 * bytes it writes are the bytes ExoPlayer later reads out of the same cache, and a DASH or
 * HLS download carries the exact `StreamKeys` of the representations that were chosen. So
 * "download 480p Hindi" cannot silently become 1080p English — the request itself names the
 * streams, and the offline player is handed that same request back.
 *
 * Two things this file exists to solve beyond wiring:
 *
 *  1. **Headers.** These CDNs check Referer, Origin and a signed token; MovieBox's DASH
 *     segments answer 403 without `X-MB-Token` (measured 2026-09-09). One `DownloadManager`
 *     has one upstream factory, so the headers are held in a registry keyed by URL prefix
 *     and applied per request by a [ResolvingDataSource]. Segments live under the
 *     manifest's own directory, so a prefix match covers every segment of a download.
 *
 *  2. **Expiry.** That signed token carries `t=<epoch>` and dies about an hour after it is
 *     minted, while a 2 GB film on a home connection takes longer than that. A download
 *     that fails is therefore not treated as a dead film: the sheet is resolved again, the
 *     registry gets the fresh token, and the transfer resumes from the byte it reached,
 *     because the cache keeps what it already has.
 */
@UnstableApi
object Downloads {

    private const val PREFS = "mh_downloads"
    private const val K_HEADERS = "headers"
    private const val K_PROFILE_TAGS = "profile_tags"

    /*
     * A BROWSER USER-AGENT IS WHAT STOPPED EVERY FILM (owner, 2026-09-24)
     * =============================================================================
     * *"আর Movie Download হয় না কিন্তু Series ঠিকই হয়"* — filmed on Irumudi [Hindi]: the row reads
     * `399.2MB | 02:21:35`, the shelf reaches `0% of about 399 MB` and then says *"Stopped by the
     * server. Press Resume to carry on from where it got to."*, while an episode of Neagley
     * downloads at 12 MB/s on the same phone, on the same line, in the same minute.
     *
     * The difference is the CDN a film's file lives on, and it is measured, not reasoned:
     * a film's own copies come from `subject-api/get`'s `resolutionList` and sit on
     * **`bcdn.hakunaymatata.com/resource/h265/…`**, while an episode's copy comes from the TV
     * door and sits on `bcdnt.hakunaymatata.com/bt/…`. One-byte Range request on five different
     * films (Irumudi, Modha Rathiri, Mandaadi, Hanuman Ansh, The End of Oak Street), from this
     * machine AND through the owner's own Bangladeshi residential line (Bright Data ISP, Dhaka,
     * ASN 213541), 2026-09-24:
     *
     *     User-Agent                                            bcdn   bcdnt   sacdn(dash)
     *     "Mozilla/5.0 (Linux; Android 14) … Chrome/126.0 …"     428     206        206
     *     "Mozilla/5.0 (Linux; Android 13; Pixel 7) … Chrome"    428     206        206
     *     "Mozilla/5.0 (Windows NT 10.0…) … Chrome/126"          428     206        206
     *     the origin app's own `com.community.oneroom/…`         206     206        206
     *     ExoPlayerLib/1.11.0 · okhttp/4.12.0 · no UA at all     206     206        206
     *
     * So `bcdn` answers **428** to anything that looks like a browser and 206 to everything else;
     * with a non-browser UA the same file then transfers at 32 MiB/s, whole. 1.2.24 fixed the
     * Referer on this family and measured the User-Agent only on `bcdnt`, where it truly does not
     * matter — which is why films alone stayed broken.
     *
     * Why the registry could not save it: Media3 1.11.0's `DefaultHttpDataSource.makeConnection`
     * writes the DataSpec's headers first and then, at the end, overwrites `User-Agent` with the
     * factory's own (`DefaultHttpDataSource.java`, the loop at line 624 followed by line 633). So
     * whatever a source registers, the factory's UA is what reaches the CDN — and it was this
     * Chrome string. It is now the origin app's own UA, the same one every API call already
     * carries, so nothing new is revealed and no host sees a browser.
     */
    internal const val UA =
        "com.community.oneroom/50020126 (Linux; U; Android 13; en_US; 23078RKD5C; " +
            "Build/TQ2A.230405.003; Cronet/135.0.7012.3)"

    /** A string a CDN can read as a web browser — the one thing this family answers 428 to. */
    internal fun browserLike(ua: String): Boolean =
        ua.contains("Mozilla", true) || ua.contains("AppleWebKit", true) ||
            ua.contains("Chrome/", true) || ua.contains("Safari/", true)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var app: Context? = null
    private var cacheRef: SimpleCache? = null
    private var managerRef: DownloadManager? = null

    /** URL prefix → headers that prefix needs. Persisted: a restart must still be able to fetch. */
    private val headerRegistry = LinkedHashMap<String, Map<String, String>>()

    /*
     * PROFILES (owner, 2026-12-10): which profile each download belongs to,
     * by download id. A download with no tag is the MAIN profile's — every
     * download taken before profiles existed, so nothing moves or hides for
     * an existing user. The shelf shows the active profile's downloads;
     * deleting a profile (or leaving Guest) removes its downloads and files.
     */
    private val profileTags = LinkedHashMap<String, String>()

    /** Bumped whenever anything about any download changes, so Compose re-reads the shelf. */
    var revision by mutableStateOf(0); private set

    val ready: Boolean get() = managerRef != null

    fun init(context: Context) {
        if (managerRef != null) return
        val ctx = context.applicationContext
        app = ctx
        loadRegistry(ctx)
        loadProfileTags(ctx)
        val db = StandaloneDatabaseProvider(ctx)
        val dir = File(ctx.filesDir, "downloads")
        val cache = SimpleCache(dir, NoOpCacheEvictor(), db)
        cacheRef = cache
        val manager = DownloadManager(ctx, db, cache, upstreamFactory(), Executors.newFixedThreadPool(3))
        manager.maxParallelDownloads = 1 // Owner, 2026-12-15: one download at a time, the rest wait in line.
        manager.requirements = requirementsNow()
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(m: DownloadManager, download: Download, e: Exception?) {
                revision += 1
                /*
                 * A FINISHED DOWNLOAD SAYS SO (owner, 2026-09-22)
                 * ----------------------------------------------------------------------
                 * The engine's own notification is the foreground service's progress line, and it
                 * goes away with the service — so the moment a film was actually saved, the phone
                 * said nothing. One line, once per id, and tapping it opens the shelf where the
                 * file is. See [DownloadNotices].
                 */
                if (download.state == Download.STATE_COMPLETED && notified.add(download.request.id)) {
                    val meta = DownloadMeta.fromBytes(download.request.data)
                    DownloadNotices.finished(ctx, download.request.id, meta?.display.orEmpty())
                    // The film is saved; make sure its picture is too, while there is a network.
                    PosterStore.keep(ctx, download.request.id, meta?.poster)
                    // A Tube download also lands in the viewer's picked
                    // folder, when one is picked (TubeDownloadLocation).
                    TubeDownloadLocation.exportFinished(ctx, download)
                    // Its SponsorBlock segments are kept beside it
                    // too, so the saved copy skips offline.
                    TubeDownloads.onDownloadCompleted(ctx, download)
                }
                if (download.state != Download.STATE_FAILED) return
                failed.add(download.request.id)
                // These URLs are signed for minutes and a film takes longer than that, so a
                // failure is first treated as an expired signature: resolve the title again,
                // register the fresh token, carry on from the byte it reached. Only when that
                // finds nothing does the shelf show it as stopped.
                scope.launch {
                    val id = download.request.id
                    /*
                     * A download that has used up its four automatic revivals is not
                     * resolved again, and it is also told to STOP.
                     *
                     * Both halves matter for battery (the owner's report of 2026-09-16:
                     * power spent while the app was not in use). Without the first, every
                     * service restart began the resolve walk again from zero; without the
                     * second, the engine itself keeps a failed download in its queue, so
                     * the system goes on waking the service for work that cannot succeed.
                     * A stop reason takes it out of that queue while leaving the file and
                     * every byte already fetched exactly where they are -- the shelf's
                     * Resume button clears it (see [resumeWithFreshUrl]).
                     */
                    if (DownloadRefresher.givenUp(ctx, id)) {
                        // Directly on the manager, never through a service start: this
                        // runs from a background failure, exactly where Android refuses
                        // service starts (see dispatchDownloadCommand).
                        runCatching { managerRef?.setStopReason(id, STOP_REASON_GAVE_UP) }
                        // It has stopped trying, so the viewer is told once rather than finding a
                        // dead row in the shelf later.
                        if (notified.add("failed:$id")) {
                            val name = DownloadMeta.fromBytes(download.request.data)?.display.orEmpty()
                            DownloadNotices.failed(ctx, id, name)
                        }
                        revision += 1
                        return@launch
                    }
                    val revived = runCatching {
                        DownloadRefresher.refresh(ctx, download, auto = true)
                    }.getOrDefault(false)
                    if (revived) failed.remove(id)
                    revision += 1
                }
            }

            override fun onDownloadRemoved(m: DownloadManager, download: Download) { revision += 1 }
            override fun onIdle(m: DownloadManager) { revision += 1 }
            override fun onRequirementsStateChanged(m: DownloadManager, r: Requirements, notMet: Int) {
                revision += 1
            }
        })
        managerRef = manager
    }

    /** Ids that failed since the app started, so the shelf can offer to retry them honestly. */
    val failed: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    /**
     * Ids already announced, so one download is one notification.
     *
     * Media3 reports a download changed several times as it settles, and a phone buzzing four
     * times for one film is the kind of thing that gets notifications turned off for good.
     */
    private val notified: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    val manager: DownloadManager
        get() = managerRef ?: error("Downloads.init() has not run")

    val cache: SimpleCache
        get() = cacheRef ?: error("Downloads.init() has not run")

    /** Wi-Fi only is the viewer's setting, and it is enforced by the engine, not by a label. */
    fun requirementsNow(): Requirements =
        if (Settings.wifiOnlyDownloads) Requirements(Requirements.NETWORK_UNMETERED)
        else Requirements(Requirements.NETWORK)

    fun applySettings() {
        managerRef?.requirements = requirementsNow()
    }

    // ---------- headers ----------

    /**
     * A REFERER IS WHAT WAS STOPPING EVERY DOWNLOAD (owner, 2026-09-23)
     * =============================================================================
     * *"Stopped by the server. Press Resume to carry on from where it got to."* — filmed on a film
     * that had reached 0 %, and by then nothing on his phone would download at all.
     *
     * Measured the same day against the live CDN, from a datacentre AND through his own
     * Bangladeshi residential line (Bright Data ISP, Dhaka, ASN 213541), on
     * `bcdnt.hakunaymatata.com` with a one-byte Range request:
     *
     *     no Referer                         HTTP 206, Content-Range .../261,957,899
     *     Referer: https://moviebox.ng/      HTTP 429
     *     Referer: https://api6.aoneroom.com HTTP 429
     *     Origin only, no Referer            HTTP 206
     *     any User-Agent (Chrome, ExoPlayer, the app's, none)  HTTP 206
     *
     * So the progressive host answers a **Referer** with 429 and does not care about the
     * User-Agent at all. The DASH host (`sacdn`) answers 200 either way but 403 with no Cookie —
     * measured on the manifest and on its `init-stream0.m4s` — so dropping the Referer for this
     * whole family costs nothing and saves every whole-file download.
     * The Referer was not ours to begin with: the gateway attaches one to the play sources it
     * hands back (`proxyHostHeaders`), and [DownloadRefresher] registers the headers of whatever
     * source it re-resolved — including that Referer, under the FILE'S OWN PREFIX, in a registry
     * that is written to disk. One refresh therefore poisons that CDN directory on that phone for
     * good: every later attempt, and every later download under the same prefix, is answered 429,
     * fails, is refreshed again, and after four tries says "Stopped by the server".
     *
     * The rule is enforced here, at the one place every download's headers pass through, rather
     * than at each call site — and on the way OUT as well as IN, so a phone that already carries a
     * poisoned registry is healed by the upgrade instead of needing a reinstall.
     */
    internal fun refererFree(url: String, headers: Map<String, String>): Map<String, String> {
        if (!refererHostile(url)) return headers
        // Web-door files (owner, 2026-12-13) need their own referer or the
        // server stops the download at 0% (1080P measured, 480P fine):
        // keep that one, strip every other referer as before.
        return headers.filterKeys {
            !(it.equals("Referer", true) || it.equals("Referrer", true) || it.equals("Origin", true)) ||
                headers[it]?.contains("movieboxonline") == true
        }
    }

    /**
     * A download never carries a browser User-Agent: a film's host answers one with 428 (see
     * [UA]). A source that registered one keeps everything else it asked for; only that header
     * is replaced by the origin app's own, which every host in the family answers 206 to.
     */
    internal fun browserFree(headers: Map<String, String>): Map<String, String> {
        val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", true) } ?: return headers
        if (!browserLike(ua.value)) return headers
        return headers.filterKeys { !it.equals("User-Agent", true) } + ("User-Agent" to UA)
    }

    /** The hosts measured to answer 429 to a request that carries a Referer. */
    internal fun refererHostile(url: String): Boolean {
        val host = runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("").lowercase()
        val fromText = url.lowercase()
        val h = host.ifBlank { fromText }
        return h.contains("hakunaymatata") || h.contains("aoneroom")
    }

    /** Remembers what a URL and everything under it needs, and persists it. */
    fun registerHeaders(url: String, headers: Map<String, String>) {
        if (url.isBlank()) return
        val prefix = url.substringBefore('?').substringBeforeLast('/', url).ifBlank { url }
        synchronized(headerRegistry) {
            headerRegistry[prefix] = refererFree(url, headers).filterValues { it.isNotBlank() }
            while (headerRegistry.size > 120) {
                val oldest = headerRegistry.keys.firstOrNull() ?: break
                headerRegistry.remove(oldest)
            }
        }
        app?.let { saveRegistry(it) }
    }

    fun headersFor(uri: String): Map<String, String> {
        synchronized(headerRegistry) {
            var best: Map<String, String>? = null
            var bestLen = -1
            for ((prefix, h) in headerRegistry) {
                if (uri.startsWith(prefix) && prefix.length > bestLen) { best = h; bestLen = prefix.length }
            }
            // Read out clean as well as written clean: a registry already on disk from an older
            // build can carry the Referer that makes this CDN answer 429 (see [refererFree]), or
            // a browser User-Agent that makes a film's host answer 428 (see [UA]).
            return browserFree(refererFree(uri, best ?: emptyMap()))
        }
    }

    private fun loadRegistry(ctx: Context) {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(K_HEADERS, null) ?: return
        runCatching {
            val o = JSONObject(raw)
            for (k in o.keys()) {
                val h = o.optJSONObject(k) ?: continue
                val m = HashMap<String, String>()
                for (hk in h.keys()) m[hk] = h.optString(hk)
                // An upgrade heals what an older build wrote down (see [refererFree]).
                headerRegistry[k] = refererFree(k, m)
            }
        }
        runCatching { saveRegistry(ctx) }
    }

    private fun saveRegistry(ctx: Context) {
        val o = JSONObject()
        synchronized(headerRegistry) {
            for ((k, v) in headerRegistry) o.put(k, JSONObject(v as Map<*, *>))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(K_HEADERS, o.toString()).apply()
    }

    // ---------- data sources ----------

    /**
     * The upstream every download reads through: an ordinary HTTP source whose headers are
     * decided per request from the registry, so one manager serves CDNs with different rules.
     */
    fun upstreamFactory(): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(UA)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(25_000)
        return ResolvingDataSource.Factory(http, ResolvingDataSource.Resolver { spec: DataSpec ->
            val extra = headersFor(spec.uri.toString())
            if (extra.isEmpty()) spec else spec.withAdditionalHeaders(extra)
        })
    }

    /** Reading a download back: the cache first, and the network only for what is missing. */
    fun readFactory(offlineOnly: Boolean): DataSource.Factory {
        val f = CacheDataSource.Factory()
            .setCache(cache)
            .setCacheWriteDataSinkFactory(null)
        return if (offlineOnly) f.setUpstreamDataSourceFactory(null)
        else f.setUpstreamDataSourceFactory(upstreamFactory())
    }

    // ---------- commands ----------

    /*
     * A SERVICE START IS WHAT ANDROID REFUSES FROM THE BACKGROUND (crash backlog,
     * 2026-12-11: download-service ForegroundServiceStartNotAllowedException and
     * BackgroundServiceStartNotAllowedException rows in the post-1.2.71 records)
     * =============================================================================
     * Every command used to go through `DownloadService.send*(..., foreground = false)`,
     * which is a plain `startService`. That is fine from a tap, and a crash from
     * anywhere else: the automatic revival after a failed download, a resume after
     * the service had already stopped itself, any command issued while the viewer
     * is in another app — Android 12+ answers those with
     * BackgroundServiceStartNotAllowedException, and starting the service as a
     * foreground service from there is refused the same way
     * (ForegroundServiceStartNotAllowedException). Both are IllegalStateExceptions
     * thrown synchronously at the call site, so they are catchable exactly here.
     *
     * The engine lives in this process, so a refused start loses nothing: the same
     * command is applied straight to the manager, the download's state is persisted
     * by the manager's own index, and the transfer runs while the process lives.
     * The next time the app is opened, [resumeAll] starts the service from the
     * foreground — where Android allows it — and the foreground protection returns.
     * Commands that only stop work (pause, remove, gave-up) never start the
     * service at all: there is nothing to protect, and starting a foreground
     * service just to pause is how a service misses its startForeground deadline.
     */
    internal fun dispatchDownloadCommand(viaService: () -> Unit, direct: () -> Unit): Boolean =
        try {
            viaService()
            true
        } catch (e: IllegalStateException) {
            // Foreground/BackgroundServiceStartNotAllowedException: apply it here.
            direct()
            false
        }

    fun add(context: Context, request: DownloadRequest) {
        // The download belongs to the profile that asked for it.
        val profileId = dev.sourovstore.moviehouse.data.ProfileStore.active?.id
        if (profileId != null && profileId != dev.sourovstore.moviehouse.data.ProfileStore.MAIN_ID) {
            profileTags[request.id] = profileId
            saveProfileTags()
        }
        dispatchDownloadCommand(
            viaService = {
                DownloadService.sendAddDownload(
                    context, MhDownloadService::class.java, request, /* foreground= */ true,
                )
            },
            direct = {
                init(context)
                manager.addDownload(request)
            },
        )
        revision += 1
    }

    fun pause(context: Context, id: String) {
        // Stopping work never starts the service (see dispatchDownloadCommand).
        runCatching {
            init(context)
            manager.setStopReason(id, STOP_REASON_PAUSED)
        }
        revision += 1
    }

    fun resume(context: Context, id: String) {
        dispatchDownloadCommand(
            viaService = {
                DownloadService.sendSetStopReason(
                    context, MhDownloadService::class.java, id, Download.STOP_REASON_NONE, true,
                )
            },
            direct = {
                init(context)
                manager.setStopReason(id, Download.STOP_REASON_NONE)
            },
        )
        failed.remove(id)
        revision += 1
    }

    /**
     * What the shelf's Resume button does: get a fresh signature first, then start moving.
     * Resuming with a dead token would fail again in seconds and look like a broken app.
     */
    fun resumeWithFreshUrl(context: Context, id: String) {
        val d = byId(id) ?: run { resume(context, id); return }
        DownloadRefresher.reset(id)
        scope.launch {
            val ok = runCatching { DownloadRefresher.refresh(context, d, auto = false) }.getOrDefault(false)
            if (!ok) resume(context, id)
        }
    }

    fun remove(context: Context, id: String) {
        /*
         * DELETING MUST NOT DEPEND ON STARTING A SERVICE (owner, 2026-10-24)
         * =============================================================================
         * *"অনেক কয়টা ভিডিও ডিলিট করতে গেলে অ্যাপ ক্রাস করে"* — deleting one was fine, deleting
         * several quickly was not. The old path sent every delete through
         * `DownloadService.sendRemoveDownload`, which is a service start per tap: delete five
         * rows in ten seconds and the shelf has asked Android to start the service five times,
         * and the service stops itself after each removal — five starts and five stops in a
         * row, a churn Android does not have to tolerate (a refused start on a settling process
         * is an IllegalStateException the old code did not catch, and an ANR while the disk
         * clears a large file is the "kicked out of the app" the shelf has been blamed for).
         *
         * The engine lives in this process, so the manager is nearly always here and the
         * removal goes through it directly — one call, off the UI thread's critical path,
         * each failure caught on its own. There is no service route any more
         * (2026-12-11): if this process has no manager yet, one is created here.
         */
        runCatching {
            // The manager is created here if this process does not have it yet —
            // still no service start, so a delete can never meet a refused start.
            init(context)
            manager.removeDownload(id)
        }
        runCatching { OfflineSubs.remove(context, id) }
        failed.remove(id)
        if (profileTags.remove(id) != null) saveProfileTags()
        revision += 1
    }

    /** The active profile's downloads, newest first — what the shelf shows. */
    fun forActiveProfile(): List<Download> {
        val activeId = dev.sourovstore.moviehouse.data.ProfileStore.active?.id
            ?: dev.sourovstore.moviehouse.data.ProfileStore.MAIN_ID
        return all().filter { d ->
            (profileTags[d.request.id] ?: dev.sourovstore.moviehouse.data.ProfileStore.MAIN_ID) == activeId
        }
    }

    /**
     * Removes every download of one profile, files included (profile
     * deletion, or the Guest profile cleaning up on exit). MAIN's downloads
     * are never touched by another profile's cleanup.
     */
    fun removeProfileDownloads(profileId: String) {
        if (profileId == dev.sourovstore.moviehouse.data.ProfileStore.MAIN_ID) return
        val ctx = app ?: return
        val ids = profileTags.filterValues { it == profileId }.keys.toList()
        ids.forEach { remove(ctx, it) }
    }

    private fun loadProfileTags(ctx: Context) {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(K_PROFILE_TAGS, null) ?: return
        runCatching {
            val o = org.json.JSONObject(raw)
            for (key in o.keys()) profileTags[key] = o.getString(key)
        }
    }

    private fun saveProfileTags() {
        val ctx = app ?: return
        val o = org.json.JSONObject()
        for ((id, profileId) in profileTags) o.put(id, profileId)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(K_PROFILE_TAGS, o.toString()).apply()
    }

    /** Called when the app opens: anything half done starts moving again by itself. */
    fun resumeAll(context: Context) {
        runCatching {
            init(context)
            val actionable = manager.currentDownloads.any {
                it.state == Download.STATE_QUEUED || it.state == Download.STATE_DOWNLOADING ||
                    (it.state == Download.STATE_STOPPED && it.stopReason == Download.STOP_REASON_NONE)
            }
            if (!actionable) return@runCatching
            dispatchDownloadCommand(
                viaService = {
                    DownloadService.sendResumeDownloads(context, MhDownloadService::class.java, true)
                },
                direct = {
                    init(context)
                    manager.resumeDownloads()
                },
            )
        }
    }

    const val STOP_REASON_PAUSED = 1

    /**
     * Set on a download the app has stopped trying to revive by itself.
     *
     * Distinct from [STOP_REASON_PAUSED] so the shelf can tell the difference between
     * "you paused this" and "this needs a tap": both are stopped, only one was the
     * viewer's own doing.
     */
    const val STOP_REASON_GAVE_UP = 2

    // ---------- reading the shelf ----------

    fun all(): List<Download> {
        val m = managerRef ?: return emptyList()
        val out = ArrayList<Download>()
        runCatching {
            m.downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) out.add(cursor.download)
            }
        }
        // Newest first: the shelf reads like a list of what you just took.
        return out.sortedByDescending { it.startTimeMs }
    }

    fun byId(id: String): Download? = runCatching { managerRef?.downloadIndex?.getDownload(id) }.getOrNull()

    fun bytesOnDisk(): Long = runCatching { cache.cacheSpace }.getOrDefault(0L)
}
