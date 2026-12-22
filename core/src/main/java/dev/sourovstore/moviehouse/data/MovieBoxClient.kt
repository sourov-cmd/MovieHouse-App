package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.core.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * MovieBox, resolved on the handset.
 *
 * This is the one source the gateway cannot fetch for us. Measured 2026-09-03:
 * the MovieBox API answers a Cloudflare Worker 429 RESOURCE_EXHAUSTED on every
 * route, from every colo, with or without a valid JWT, while movie-box.co's own
 * homepage answers 200 from the same invocation — and api.inmoviebox.com says it
 * outright, 403 "Service not available in current region". The bees and relays
 * are Workers too, so they inherit the block. A handset on an ordinary mobile
 * network is not blocked: 44:57 of Lucifer S6E1 played at 1080p from AS23688
 * Link3 the same day.
 *
 * The RECIPE still lives on the gateway (`/v1/mb-recipe`) and is fetched at run
 * time, never compiled in. That is deliberate: MovieBox changes things — the
 * free MP4 path started answering HTTP 426 within three days — and when it does,
 * the fix is a Worker deploy like every other resolver, not an app release that
 * half the installed base would never take. The gateway can also switch this
 * whole path off (`enabled: false`) without an update.
 *
 * Nothing per-title is hardcoded. Language editions come from grouping search
 * rows by subjectId, seasons from the `season` field each row carries, subtitle
 * lists and resolutions from the same response — so a new dub or a new
 * resolution appears by itself.
 */
object MovieBoxClient {

    /** Cookies must persist across the three calls: the JWT arrives in set-cookie. */
    private val jar = object : CookieJar {
        private val store = mutableMapOf<String, List<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { store[url.host] = cookies }
        override fun loadForRequest(url: HttpUrl): List<Cookie> = store[url.host] ?: emptyList()
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Every language edition, not the first few.
     *
     * This was capped at 3 and it silently lost content: MovieBox carries 7
     * editions of "Animal" (Hindi, Telugu, Tamil and more), so a viewer looking
     * for their own language simply never saw it. The cap now exists only to stop
     * a runaway search, not to choose for the viewer, and the gateway can raise or
     * lower it (MB_MAX_VARIANTS) without an app release.
     */
    private const val DEFAULT_MAX_VARIANTS = 12

    private data class Recipe(val json: JSONObject) {
        val version get() = json.optInt("version")
        val enabled get() = json.optBoolean("enabled", true)
        val base get() = json.optString("base")
        val ua get() = json.optString("userAgent")
        val maxVariants get() = json.optInt("maxVariants", DEFAULT_MAX_VARIANTS)
        val authPath get() = json.optJSONObject("auth")?.optString("path").orEmpty()
        val authReferer get() = json.optJSONObject("auth")?.optString("referer").orEmpty()
        val cookieName get() = json.optJSONObject("auth")?.optString("cookieName") ?: "token"
        val searchPath get() = json.optJSONObject("search")?.optString("path").orEmpty()
        val playPath get() = json.optJSONObject("play")?.optString("path").orEmpty()
        /** The copy shipped in the APK carries no signing key (1.2.49); only the gateway's answer does. */
        val keyless get() = json.optJSONObject("mobile")?.optString("signKey").isNullOrBlank()

        /**
         * Their web door's download list. Not in the recipe today, so the measured default is
         * used — and the gateway can change it without an app release if they move it.
         */
        val downloadPath
            get() = json.optJSONObject("download")?.optString("path")?.takeIf { it.isNotBlank() }
                ?: "/subject/download"
        val refererTemplate get() = json.optJSONObject("play")?.optString("refererTemplate").orEmpty()
        val hdHeader get() = json.optJSONObject("hd")?.optString("header") ?: "X-MB-Token"

        /**
         * MovieBox's own app API, which is the only path that still carries video.
         * Absent on an older recipe, in which case nothing changes and the web path
         * below is all there is.
         */
        val mobile: MovieBoxMobile.Cfg?
            get() = json.optJSONObject("mobile")?.let { MovieBoxMobile.Cfg(it) }?.takeIf { it.usable }

        /**
         * MovieBox's TV front door, the same recipe's `tv` block.
         *
         * A second, independent answer for the same title: same sign key, different
         * host, different paths (`/wefeed-tv-bff/subject/play-info/v2`). It has been in
         * the recipe since 1.1.x and nothing in the app used it. Measured 2026-09-17
         * from two networks the phone door would not answer at all, it returned the full
         * `resources[]` family for the titles the owner reported as dead. It is asked
         * only when the phone door came back with nothing, so a working resolve costs
         * exactly what it cost before.
         */
        val tv: MovieBoxMobile.Cfg?
            get() = json.optJSONObject("tv")?.let { MovieBoxMobile.Cfg(it) }?.takeIf { it.usable }
    }

    @Volatile private var cached: Recipe? = null
    @Volatile private var cachedAt = 0L
    @Volatile private var keylessRetryAt = 0L
    private const val RECIPE_TTL = 6 * 60 * 60 * 1000L
    /** How long the copy on disk is trusted across process restarts before the gateway is asked. */
    private const val RECIPE_DISK_TTL = 2 * 60 * 60 * 1000L
    /** How soon a recipe served from disk is asked for again over the network. */
    private const val RECIPE_RETRY = 90 * 1000L

    /**
     * The last recipe this phone ever got, on disk.
     *
     * Two owner reports of 2026-09-16 come down to this file not existing: the app opened
     * on the OLD home for a beat and then flipped to the new one (the first frame rendered
     * before the network answered), and offline it stayed on the old home altogether
     * (`layout()` fell back to the legacy defaults). The recipe describes what home IS, so
     * it is kept the way settings are kept — the network refreshes it, never gates it.
     */
    @Volatile private var recipeFile: java.io.File? = null

    /** The tab list this BUILD was built with, kept for the merge below. */
    private var shippedJson: org.json.JSONObject? = null

    fun init(ctx: android.content.Context) {
        val f = java.io.File(ctx.filesDir, "mb_recipe.json")
        recipeFile = f
        /*
         * FIRST RUN AND FIRST RUN OFFLINE (owner's reports, 2026-09-16)
         * --------------------------------------------------------------------------
         * "প্রথমে আগেরমতো Homepage দেখিয়ে হঠাৎ নতুনটা হয়ে যাচ্ছে" and "Offline এ app এ
         * ঢুকলে ওই আগেরটার মতোই দেখাচ্ছে". Keeping the last recipe on disk fixed the
         * second launch onwards, but a phone that has never had an answer — a fresh
         * install, or a fresh install with no network — still had no shape for home and
         * fell through to the older page. So the shape ships WITH the app: the asset below
         * is a copy of what the gateway serves this build, written to the same file the
         * network writes, and only when that file does not exist yet. The network is still
         * the authority — the very next `recipe()` overwrites this with the live answer —
         * but there is no longer a launch in which home has no shape at all.
         */
        if (!f.exists()) runCatching {
            ctx.assets.open("mb_recipe.json").use { input ->
                val text = input.readBytes().decodeToString()
                // Only a recipe this build can actually read is seeded.
                if (JSONObject(text).optInt("version") <= 4) {
                    f.writeText(text)
                    // Dated as old on purpose: the seed is a shape for the first frame, never
                    // a reason to skip the gateway's live answer (see RECIPE_DISK_TTL).
                    f.setLastModified(1_000L)
                }
            }
        }
        // Kept in memory, so an older answer from the gateway can never take a tab or a row
        // away from the app that shipped with it (see [withShippedMissing]).
        shippedJson = runCatching {
            ctx.assets.open("mb_recipe.json").use { org.json.JSONObject(it.readBytes().decodeToString()) }
        }.getOrNull()
        runCatching { Sources.init(ctx) }
    }

    private fun recipeToken(): String? =
        runCatching { dev.sourovstore.moviehouse.account.Account.token }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun recipeFromDisk(): Recipe? = runCatching {
        val f = recipeFile ?: return null
        if (!f.exists()) return null
        val j = withShippedMissing(JSONObject(f.readText()))
        if (j.optInt("version") > 4) return null
        Sources.remember(j)
        Recipe(j)
    }.getOrNull()

    private fun recipe(): Recipe? {
        val now = System.currentTimeMillis()
        cached?.let {
            // A key-less recipe (first launch, or fetched before sign-in) is asked again as soon as
            // there is an account to send — at most every 10 s — instead of waiting RECIPE_RETRY.
            val retryKeyless = it.keyless && recipeToken() != null && now - keylessRetryAt > 10_000L
            if (now - cachedAt < RECIPE_TTL && !retryKeyless) return it
            if (retryKeyless) keylessRetryAt = now
        }
        // A recipe the gateway gave this phone less than RECIPE_DISK_TTL ago is still the
        // recipe: the process restarted, the shape did not. Before 2026-10-07 every cold start
        // asked the gateway again (389 recipe requests on 2026-10-06 for ~30 viewers), and
        // every one of those counts against the service's shared daily request ceiling.
        if (cached == null) recipeFile?.let { f ->
            val age = now - f.lastModified()
            if (f.exists() && age in 0 until RECIPE_DISK_TTL) recipeFromDisk()?.let {
                cached = it
                cachedAt = now - age - (RECIPE_TTL - RECIPE_DISK_TTL)   // asks again at file age == RECIPE_DISK_TTL
                return it
            }
        }
        val fresh = runCatching {
            val req = Request.Builder()
                .url(BuildConfig.API_BASE + "/v1/mb-recipe")
                .header("User-Agent", AppIdentity.userAgent)
                // 1.2.49: the recipe (and the signing key in it) is for signed-in phones; the
                // gateway's "strict" mode refuses it without this. The key no longer ships in the APK.
                .apply { recipeToken()?.let { header("Authorization", "Bearer $it") } }
                .build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                val body = r.body?.string().orEmpty()
                val j = withShippedMissing(JSONObject(body))
                // A recipe from the future is refused rather than half-understood.
                // 4 is the generation that carries `tabs`, `classify` and `sort`; the
                // gateway only sends it to a build that asks for it by User-Agent.
                if (j.optInt("version") > 4) return@runCatching null
                runCatching { recipeFile?.writeText(body) }
                Sources.remember(j)
                Recipe(j).also { cached = it; cachedAt = now }
            }
        }.getOrNull()
        if (fresh != null) return fresh
        // The network said no. The saved shape keeps home whole, and the short stamp
        // below means the next call asks the network again soon rather than in six hours.
        val disk = recipeFromDisk() ?: return null
        cached = disk
        cachedAt = now - RECIPE_TTL + RECIPE_RETRY
        return disk
    }

    /**
     * A GATEWAY RECIPE MAY ADD TABS, BUT IT MAY NOT TAKE THEM AWAY
     * =============================================================================
     * THE OWNER, 2026-09-21: the ShortTV tab he asked for did not appear on his phone in
     * 1.2.14 — and he was right. Measured with his own User-Agent against his own gateway,
     * `GET /v1/mb-recipe` answers `version 4` with 18 tabs and 185 rails and no shorttv,
     * while the recipe inside the shipped app carries 19 tabs and 191 rails including it and
     * its six Mini TV rows. The network answer is what the app uses, so the built-in tab was
     * overwritten on the very first launch and never appeared.
     *
     * A live recipe is the right authority for what a shelf CONTAINS — that is why it is read
     * at all — but an app that shipped with a tab keeps that tab until the gateway carries
     * it, or a build could never introduce anything new. So the two are merged by id: the
     * gateway's own tabs and rails stand exactly as they are, in their own order, and any tab
     * or rail this build ships and the gateway does not mention is appended. Nothing is ever
     * removed and nothing the gateway defines is overridden.
     */
    fun withShippedMissing(served: org.json.JSONObject): org.json.JSONObject =
        mergeShipped(served, shippedJson ?: return served)

    /** The merge itself, pure, so it can be checked without a network or a context. */
    fun mergeShipped(
        served: org.json.JSONObject,
        shipped: org.json.JSONObject,
    ): org.json.JSONObject {
        for (key in arrayOf("tabs", "rails")) {
            val have = served.optJSONArray(key) ?: continue
            val ids = HashSet<String>()
            for (i in 0 until have.length()) {
                have.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }?.let { ids.add(it) }
            }
            val add = shipped.optJSONArray(key) ?: continue
            for (i in 0 until add.length()) {
                val o = add.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank() || id in ids) continue
                have.put(o)
                ids.add(id)
            }
        }
        return served
    }

    /**
     * The JWT, kept for the 90 days MovieBox issues it for.
     *
     * This is the bug the second search hit: MovieBox only sends set-cookie when
     * the caller has no token yet. OkHttp's jar sent the token back on the next
     * search, MovieBox correctly returned 200 with NO set-cookie, and the old code
     * — which read the JWT only out of set-cookie — found none and gave up, so the
     * viewer saw a working first search and an empty second one until they killed
     * the app. Verified against the live API on 2026-09-03: 1st mint set-cookie
     * YES, 2nd mint with the cookie present set-cookie NO.
     *
     * So the token is held here and only minted when we genuinely have none.
     */
    @Volatile private var jwtCache: String? = null
    @Volatile private var jwtAt = 0L
    private const val JWT_TTL = 24L * 60 * 60 * 1000    // re-mint daily, well inside 90d

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Keyless by design: nothing secret ships in the app. */
    private fun clientToken(): String {
        val ts = System.currentTimeMillis() / 1000
        return "$ts,${md5(ts.toString().reversed())}"
    }

    private fun norm(s: String?) = (s ?: "").lowercase().replace(Regex("[^a-z0-9]"), "")
    private fun cleanTitle(t: String?) =
        (t ?: "").replace(Regex("\\s*S\\d+(\\s*-\\s*S?\\d+)?\\s*$"), "")
            .replace(Regex("\\s*\\[[^\\]]+\\]"), "").trim()
    private fun langTag(t: String?) =
        Regex("\\[([^\\]]+)\\]").find(t ?: "")?.groupValues?.get(1)?.trim()

    /**
     * The detail path of one search hit, whichever MovieBox tier produced the row.
     *
     * The web tier published `detailPath`. The app tier does not have that field at
     * all: it publishes a full `detailUrl`
     * ("https://movie-box.co/detail/fight-club-hindi-sWQMJ5qh7H9"), verified against
     * the live API on 2026-09-12 — every row carried detailUrl, none carried
     * detailPath. Reading only the old name left the path blank on every MovieBox
     * card, and MbRegistry.put drops a card whose path is blank, so the player and
     * the download sheet could never ask MovieBox again about a row MovieBox itself
     * had supplied. The viewer saw "Could not reach MovieHouse" instead.
     */
    fun detailPathOf(o: JSONObject): String {
        val direct = o.optString("detailPath")
        if (direct.isNotBlank()) return direct
        val url = o.optString("detailUrl")
        if (url.isBlank()) return ""
        val scheme = url.indexOf("://")
        if (scheme < 0) return if (url.startsWith("/")) url else "/$url"
        val slash = url.indexOf('/', scheme + 3)
        return if (slash < 0) "" else url.substring(slash)
    }

    private class Variant(
        val subjectId: String, val detailPath: String, val title: String,
        val lang: String?, val subjectType: Int, val year: String,
        val subtitles: List<String>, val seasons: MutableSet<Int> = mutableSetOf(),
    )

    /**
     * One subjectId is one language edition. Year separates same-name films but
     * must not gate a series: MovieBox reports a show by its newest season's year
     * (Squid Game -> 2025) where TMDB reports the first air year (2021), so gating
     * on it discarded every correct series match.
     */
    private fun variants(
        items: org.json.JSONArray?, want: String, year: String?, kind: String,
        season: Int? = null, runtimeMin: Int? = null, originalTitle: String? = null,
    ): List<Variant> {
        // The caller hands us the card title verbatim, which may still carry the
        // season and language tags ("Mirzapur [Hindi] S1"). Candidates are compared
        // after the edition markers are stripped from BOTH sides, so the query has to
        // be stripped too or the two sides can never be equal.
        val wn = norm(cleanTitle(want))
        val wantSpec = MbIdentity.Want(
            title = want, type = if (kind == "tv") "tv" else "movie",
            year = year, originalTitle = originalTitle, runtimeMin = runtimeMin,
        )
        // Every row of one subject is gathered first, because the seasons a subject
        // really carries are spread across its rows and the decision needs all of them.
        val map = LinkedHashMap<String, Variant>()
        val meta = LinkedHashMap<String, Pair<Int, Int>>()      // subjectId -> subjectType, durationSec
        for (i in 0 until (items?.length() ?: 0)) {
            val it = items!!.getJSONObject(i)
            val st = it.optInt("subjectType")
            val sid = it.optString("subjectId")
            if (sid.isBlank()) continue
            val v = map.getOrPut(sid) {
                Variant(sid, detailPathOf(it), cleanTitle(it.optString("title")),
                    langTag(it.optString("title")), st, it.optString("releaseDate").take(4),
                    it.optString("subtitles").split(",").filter { s -> s.isNotBlank() })
            }
            meta[sid] = st to it.optInt("durationSeconds")
            it.optInt("season").let { s -> if (s > 0) v.seasons.add(s) }
            // A subject whose own title says "S2" carries season 2 even when the row's
            // `season` field is absent, which is how MovieBox labels its season packs.
            MbIdentity.seasonTag(it.optString("title"))?.let { s -> if (s > 0) v.seasons.add(s) }
        }
        // Then each subject is judged whole, by MbIdentity and nothing else. This is the
        // gate that used to be `cn.contains(wn)`, which let a different work answer for
        // the one that was opened.
        val kept = map.values
            .filter { v ->
                val (st, dur) = meta[v.subjectId] ?: (v.subjectType to 0)
                MbIdentity.accepts(
                    wantSpec,
                    MbIdentity.Candidate(
                        subjectId = v.subjectId, title = v.title, subjectType = st,
                        year = v.year, durationSec = dur, seasons = v.seasons,
                    ),
                    season,
                ) is MbIdentity.Verdict.Accept
            }
            // A subject that names the wanted season explicitly is tried before one that
            // merely might have it, and a richer edition before a barer one.
            .sortedWith(
                compareBy(
                    { norm(it.title) != wn },
                    // A subject that reaches at least the wanted season is tried before
                    // one that has never been seen to go that far.
                    { if (season != null && (it.seasons.maxOrNull() ?: 0) >= season) 0 else 1 },
                    { -it.subtitles.size },
                    { -it.seasons.size },
                )
            )

        // A name we cannot pin down is not used at all.
        // -------------------------------------------------------------------------
        // Two different films do share a title. When our own catalogue gave us neither
        // a year nor a running time for this one, and the library answers with subjects
        // from genuinely different years, there is nothing left to tell them apart and
        // any pick is a coin toss — which is exactly how one title's video ends up under
        // another title's poster. The title then keeps the servers it always had and
        // loses nothing it used to be able to play.
        if (kind != "tv" && year == null && runtimeMin == null) {
            val years = kept.mapNotNull { it.year.take(4).toIntOrNull() }.distinct().sorted()
            if (years.size > 1 && (years.last() - years.first()) > 1) return emptyList()
        }
        return kept
    }

    /**
     * Resolves on the handset and returns sources in the gateway's own shape, so
     * they merge into the existing server sheet and the player treats them like
     * anything else. `verified` stays false: nothing has been measured yet.
     */
    suspend fun resolve(
        type: String, title: String, year: String?, season: Int?, episode: Int?,
        startIndex: Int,
        knownSubjectId: String? = null,
        knownDetailPath: String? = null,
        expectMin: Int? = null,
        originalTitle: String? = null,
        /**
         * Only this one subject's copies are wanted — an edition switch inside a
         * player that already holds every other edition's copies from its opening
         * resolve. The editions walk is skipped (see resolveViaAppApi), so the
         * switch costs one subject's ask instead of the whole title's.
         */
        singleSubject: Boolean = false,
    ): List<PlaySource> {
        /*
         * ONE ANSWER PER TITLE, NOT THREE (owner, 2026-09-26)
         * -------------------------------------------------------------------------
         * *“আগের(1.2.25) চেয়ে বেশি লোডিং নিচ্ছে ভিডিও চালু হতে”*.
         *
         * Measured with the app's own log on 2026-09-26, opening one film:
         *
         *     779 ms  mb.app n=15
         *    1462 ms  mb.app n=15
         *    1481 ms  mb.app n=15
         *
         * Three identical resolves of the same title at the same second — the watch
         * page's player, the page itself and the full screen each ask for their own —
         * each one a search plus one detail and one play-info call per language
         * edition. The first answer was ready in 779 ms and the film waited 1,481 ms
         * for the last of the duplicates, on a fast line; on a phone in Bangladesh the
         * three take turns over the same narrow pipe and the gap is far wider.
         *
         * So a resolve already running for a title is joined rather than repeated, and
         * its answer is reused for a minute. A minute is deliberately short: these are
         * signed URLs and they must never be served from a cache after they expire.
         */
        val key = listOf(
            type, knownSubjectId.orEmpty(), title.trim().lowercase(), year.orEmpty(),
            season?.toString().orEmpty(), episode?.toString().orEmpty(), startIndex.toString(),
            if (singleSubject) "one" else "all",
        ).joinToString("|")
        recent[key]?.let { (at, rows) ->
            if (System.currentTimeMillis() - at < RESOLVE_TTL && rows.isNotEmpty()) {
                Perf.mark("mb.resolve.cached n=${rows.size}")
                return rows
            }
        }
        val job = synchronized(inflight) {
            inflight[key] ?: resolveScope.async {
                try {
                    resolveOnce(
                        type, title, year, season, episode, startIndex,
                        knownSubjectId, knownDetailPath, expectMin, originalTitle,
                        singleSubject,
                    ).also { if (it.isNotEmpty()) recent[key] = System.currentTimeMillis() to it }
                } finally {
                    synchronized(inflight) { inflight.remove(key) }
                }
            }.also { inflight[key] = it }
        }
        return runCatching { job.await() }.getOrDefault(emptyList())
    }

    private val inflight = HashMap<String, kotlinx.coroutines.Deferred<List<PlaySource>>>()
    private val recent = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<PlaySource>>>()
    private const val RESOLVE_TTL = 60_000L
    private val resolveScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private suspend fun resolveOnce(
        type: String, title: String, year: String?, season: Int?, episode: Int?,
        startIndex: Int,
        /**
         * Identity MovieBox already gave us for this exact row. Catalogue search
         * returns subjectId and detailPath per hit, so when the viewer opens a card
         * that came from MovieBox we can play precisely that subject instead of
         * guessing it back from its title. Re-searching by title is unreliable in
         * both directions: MovieBox's own search does not always return the very
         * title it just gave us, and when it does the match may be a different
         * edition. Null for TMDB-originated titles, which have no MovieBox identity
         * and must still be found by name.
         */
        knownSubjectId: String? = null,
        knownDetailPath: String? = null,
        /**
         * How long our own catalogue says this film or episode runs, in minutes. Used
         * only to reject: a MovieBox answer whose length grossly contradicts it is not
         * this title's video. Null when we do not know, which changes nothing.
         */
        expectMin: Int? = null,
        /** TMDB's original-language title, which is often the name MovieBox files under. */
        originalTitle: String? = null,
        singleSubject: Boolean = false,
    ): List<PlaySource> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        if (!r.enabled) return@withContext emptyList()

        // MovieBox's app API first, because the web one below no longer returns any
        // video at all (measured 2026-09-11: hasResource:false on every title, and
        // their own web bundle has no play route left). The web path stays exactly
        // where it was, as the fallback: if MovieBox ever restores it, or if the app
        // API changes shape, the viewer still gets whatever the other one can find.
        val mob = r.mobile
        Perf.mark("mb.resolve.begin recipe=v${r.version} mobile=${mob != null} tv=${r.tv != null} referer=\u201c${r.refererTemplate}\u201d")
        // TEMPORARY PRIMARY (owner, 2026-12-12): the web door, asked the way the
        // NetMirror app asks it, measured 59/60 titles with streams the same day.
        // No dependence on NetMirror's servers: the ask goes straight to
        // MovieBox's web door with the identity rule learned from that app.
        // When the phone door is fixed it becomes primary again and this drops
        // back to a backup. A title this door cannot serve falls through to the
        // doors below exactly as before, so nothing that played stops playing.
        // ALL DOORS, ONE LIST (owner, 2026-12-22): the web door can
        // answer streams whose file server then refuses the pull
        // (measured 2026-12-22: streams present, CDN HTTP 429 for
        // over an hour, while the TV door served streams). Returning
        // the web answer alone left the player with no next door to
        // try. So the web and TV asks run beside each other and
        // their answers merge into one list, TV first while it is
        // the door that serves, web behind it; the player's own
        // failover then walks the list when a file is refused.
        // The phone door below still answers when both are empty,
        // and a fixed phone door retakes primary by order alone.
        val directSid = knownSubjectId?.takeIf { it.isNotBlank() } ?: MbRegistry.subjectOf(title)
        val directJob = if (!directSid.isNullOrBlank()) {
            resolveScope.async {
                runCatching {
                    resolveViaWebDirect(r, type, title, season, episode, startIndex, directSid)
                }.getOrElse { emptyList() }
            }
        } else null
        // The TV front door's ask, started beside the phone door's. It used to be a
        // waterfall: asked only when the phone door came back COMPLETELY empty.
        // That is the shape of the owner's missing-quality report (2026-11-06):
        // for a series episode the phone door answers with whole files but no
        // stream (measured on his own phone: streams 0 where the TV door reports
        // 2 to 3), so the waterfall stopped at the files and the adaptive copy
        // the TV door holds - the one that carries the middle rungs, 720P above
        // all - never reached the player. The download sheet learned this in
        // 1.2.24 ("both doors, always"); the player now asks the same way. The
        // TV ask is only awaited when the phone door has no adaptive copy of
        // the opened subject, so a title the phone door serves fully costs
        // nothing extra.
        val tv = r.tv
        val tvSid = knownSubjectId?.takeIf { it.isNotBlank() } ?: MbRegistry.subjectOf(title)
        val tvJob = if (tv != null && !tvSid.isNullOrBlank()) {
            resolveScope.async {
                runCatching {
                    resolveViaTvApi(tv, type, title, season, episode, startIndex, tvSid, expectMin, singleSubject)
                }.getOrElse { emptyList() }
            }
        } else null
        val viaDirect = directJob?.let {
            runCatching { it.await() }.getOrElse { emptyList() }
        }.orEmpty()
        Perf.mark("mb.webdirect n=${viaDirect.size}")
        if (tvJob != null) {
            val viaTvFirst = runCatching { tvJob.await() }.getOrElse { emptyList() }
            Perf.mark("mb.tv n=${viaTvFirst.size} (merged ahead of web)")
            val merged = (viaTvFirst + viaDirect).distinctBy { it.copyKey }
            if (merged.isNotEmpty()) {
                var n = startIndex
                return@withContext merged.map { src -> src.copy(provider = "Server ${n++}") }
            }
        } else if (viaDirect.isNotEmpty()) {
            return@withContext viaDirect
        }
        if (mob != null) {
            val viaApp = runCatching {
                resolveViaAppApi(
                    mob, type, title, year, season, episode, startIndex, knownSubjectId,
                    expectMin, originalTitle, singleSubject, tv,
                )
            }.getOrElse { emptyList() }
            Perf.mark("mb.app n=${viaApp.size}")
            if (viaApp.isNotEmpty()) {
                val primary = tvSid ?: viaApp.firstOrNull()?.let { originKey(it.id)?.subjectId }
                val hasAdaptive = viaApp.any { src ->
                    src.type.lowercase() in setOf("dash", "hls", "m3u8", "mpd") &&
                        (primary == null || originKey(src.id)?.subjectId == primary)
                }
                if (hasAdaptive || tvJob == null) {
                    tvJob?.cancel()
                    return@withContext viaApp
                }
                val viaTv = runCatching { tvJob.await() }.getOrElse { emptyList() }
                Perf.mark("mb.tv n=${viaTv.size} (merged with the app door's answer)")
                if (viaTv.isEmpty()) return@withContext viaApp
                var n = startIndex
                return@withContext (viaApp + viaTv).distinctBy { it.copyKey }
                    .map { src -> src.copy(provider = "Server ${n++}") }
            }
        }
        // The TV front door on its own, because the phone door came back with
        // nothing. Same library, same ids, a different service - and for a long
        // list of titles the owner reported as dead it is the one that has the
        // file (see Recipe.tv).
        if (tvJob != null) {
            val viaTv = runCatching { tvJob.await() }.getOrElse { emptyList() }
            Perf.mark("mb.tv n=${viaTv.size}")
            if (viaTv.isNotEmpty()) return@withContext viaTv
        }
        val viaWeb = resolveViaWeb(r, type, title, year, season, episode, startIndex, knownSubjectId, knownDetailPath)
        Perf.mark("mb.web n=${viaWeb.size}")
        viaWeb
    }

    /**
     * The same subject, asked of MovieBox's TV service.
     *
     * Everything the phone path gates on is still gated on inside
     * [MovieBoxMobile.sources] — episode numbers, declared length, the decoy list —
     * because it is the same function with a different config.
     *
     * Since 2026-12-01 the walk covers the title's EDITIONS as well as the opened
     * subject: the phone door's detail read, which used to name the editions, has
     * refused since 2026-11-29, so a title resolved here alone played in one
     * language with no audio menu. The TV service publishes the same list on
     * `subject/dub-info` (measured live 2026-12-01: Nine to Six answers Original,
     * English and Hindi, each its own subject), so the editions are asked here and
     * each is resolved through this same door. When the phone door is healthy the
     * app door's answer carries an adaptive copy and this job is cancelled before
     * it is awaited, so a fully served title pays nothing for the walk. A
     * single-subject ask (the player's audio sheet re-asking for one edition)
     * skips the walk, exactly as on the app path.
     */
    private suspend fun resolveViaTvApi(
        cfg: MovieBoxMobile.Cfg, type: String, title: String, season: Int?, episode: Int?,
        startIndex: Int, subjectId: String, expectMin: Int?,
        singleSubject: Boolean = false,
    ): List<PlaySource> {
        val started = System.currentTimeMillis()
        val isSeries = type == "tv"
        val se = if (isSeries) (season ?: seasonFromTitle(title) ?: 1) else 0
        val ep = if (isSeries) (episode ?: 1) else 0
        val targets = mutableListOf(subjectId to (langTag(title) ?: "Original"))
        if (!singleSubject) {
            val dubs = runCatching { MovieBoxMobile.tvDubs(cfg, subjectId) }
                .getOrElse { emptyList() }
            if (dubs.size > 1) {
                targets.clear()
                for (d in dubs) targets.add(d.subjectId to d.name)
                if (targets.none { it.first == subjectId }) {
                    targets.add(0, subjectId to (langTag(title) ?: "Original"))
                }
            }
        }
        val found = coroutineScope {
            val calls = targets.map { (sid, label) ->
                async {
                    runCatching { MovieBoxMobile.sources(cfg, sid, se, ep, label, startIndex, expectMin) }
                        .getOrElse { emptyList() }
                }
            }
            val all = mutableListOf<PlaySource>()
            calls.forEach { all.addAll(it.await()) }
            all
        }
        if (found.isEmpty() && isSeries) noteSeasons(cfg, subjectId, se)
        diag(
            if (found.isEmpty()) "play" else "ok", "tv", subjectId, title, season, episode,
            found.size, started, if (found.isEmpty()) "no streams (tv)" else "",
        )
        var n = startIndex
        return found.map { it.copy(provider = "Server ${n++}") }
    }

    /**
     * When an episode of a series has nothing anywhere, find out whether the SEASON
     * exists at all and remember the answer for the screen to show.
     *
     * Bigg Boss [Hindi] is the case this was written for (measured 2026-09-17): the
     * library holds seasons 14 to 20 and nothing earlier, while our catalogue starts at
     * season 1, so "season 1 episode 1" is not a failure to reach anything — it is a
     * season that was never published. Saying which seasons exist is honest and useful;
     * quietly playing season 14 in season 1's place would be the one thing this app must
     * never do.
     */
    private suspend fun noteSeasons(cfg: MovieBoxMobile.Cfg, subjectId: String, wanted: Int) {
        val have = runCatching { MovieBoxMobile.seasons(cfg, subjectId) }.getOrElse { emptyMap() }
        if (have.isEmpty() || have.containsKey(wanted)) return
        MbAvailability.remember(subjectId, have.keys.sorted())
    }

    /**
     * The app-API path: find the subject, then turn its signed answer into sources.
     *
     * Each edition is asked for in turn and the walk stops as soon as there is enough
     * to play, which keeps a title with seven language editions from making seven
     * round trips before the Play button does anything.
     */
    private suspend fun resolveViaAppApi(
        cfg: MovieBoxMobile.Cfg, type: String, title: String, year: String?,
        season: Int?, episode: Int?, startIndex: Int, knownSubjectId: String?,
        expectMin: Int? = null, originalTitle: String? = null,
        singleSubject: Boolean = false,
        tvCfg: MovieBoxMobile.Cfg? = null,
    ): List<PlaySource> {
        val started = System.currentTimeMillis()
        val out = mutableListOf<PlaySource>()
        val targets = mutableListOf<Pair<String, String>>()      // subjectId to label

        if (!knownSubjectId.isNullOrBlank()) {
            targets.add(knownSubjectId to (langTag(title) ?: "Original"))
        } else if (title.isNotBlank()) {
            var items = MovieBoxMobile.searchItems(cfg, cleanTitle(title))
            // The TV service's own search, when the phone door's search refuses:
            // the subject still has to be found before anything can be resolved,
            // and the TV door answers the same rows (measured live 2026-12-01).
            if (items.length() == 0 && tvCfg != null) {
                items = runCatching { MovieBoxMobile.searchItemsTv(tvCfg, cleanTitle(title)) }
                    .getOrElse { items }
            }
            if (items.length() == 0) {
                diag("search", "app", null, title, season, episode, 0, started, "no rows")
                return out
            }
            for (v in variants(items, title, year, type, season, expectMin, originalTitle)
                .take(cfg.maxVariants)) {
                targets.add(v.subjectId to (v.lang ?: "Original"))
            }
        }
        if (targets.isEmpty()) {
            diag("match", "app", null, title, season, episode, 0, started, "no candidate subject")
            return out
        }

        val isSeries = type == "tv"
        // A series row needs a real season and episode: se=0 answers with nothing.
        val se = if (isSeries) (season ?: seasonFromTitle(title) ?: 1) else 0
        val ep = if (isSeries) (episode ?: 1) else 0

        // Every language edition, not just the one that was opened.
        // ---------------------------------------------------------------------------
        // MovieBox keeps each dubbed version as a separate subject (`dubs` on the detail
        // answer), so a title opened from their catalogue would otherwise play in one
        // language with no audio menu at all, while their own app offers several. The
        // editions are asked for at the same time rather than one after another, so a film
        // with seven languages still resolves in about the time one of them takes; the
        // walk is capped by the recipe's own `maxVariants`, and MovieBox's order is kept,
        // original audio first, so nothing about what the viewer gets changes.
        val out2 = coroutineScope {
            val primary = targets.first().first
            // One subject read, awaited BEFORE any play-info goes out: it carries the
            // editions AND the length the decoy gate needs. This used to run beside the
            // first play-info, which meant a dubbed edition that states no length of its
            // own (Toxic [Hindi]: durationSeconds 0 where plain Toxic says 11520 s,
            // measured 2026-09-16) resolved with NO length gate at all — the exact door
            // a wrong-length decoy walks through, and "one title's video playing inside
            // another title is the biggest sin".
            val ed = runCatching { MovieBoxMobile.editions(cfg, primary) }
                .getOrElse { MovieBoxMobile.Editions(emptyList(), null) }
            val dubs = ed.dubs
            /*
             * A SWITCH ASKS FOR ONE SUBJECT, NOT THE WHOLE TITLE AGAIN (2026-11-29)
             * ---------------------------------------------------------------------
             * The owner's video: picking Original Audio in the player re-ran this
             * whole walk — every edition's play-info and files fetched again, the
             * "Finding the best server" wait — although the player already held
             * every other edition's copies from its opening resolve and merges
             * this answer into them. So a caller that names one subject it wants
             * (singleSubject) gets that subject alone. The detail read above still
             * happens: it carries this subject's own edition name (the label the
             * copies are filed under) and the length the decoy gate needs.
             */
            if (!singleSubject) {
                for (d in dubs) {
                    if (targets.none { it.first == d.subjectId }) targets.add(d.subjectId to d.name)
                }
            }
            // The label MovieBox itself gives the edition beats one guessed from a title.
            dubs.firstOrNull { it.subjectId == primary }?.let { targets[0] = primary to it.name }
            // The gate's expected length: our own catalogue's first, else this subject's
            // own, else the original edition's — the plain film the dub was cut from is
            // the one that reliably states it. Series stay ungated here as before: their
            // length belongs to an episode, not the show.
            val expect = when {
                expectMin != null -> expectMin
                isSeries -> null
                ed.runtimeMinutes != null -> ed.runtimeMinutes
                else -> dubs.firstOrNull { it.original && it.subjectId != primary }
                    ?.let { sib ->
                        runCatching { MovieBoxMobile.editions(cfg, sib.subjectId) }
                            .getOrNull()?.runtimeMinutes
                    }
            }
            val calls = targets.take(cfg.maxVariants).map { (sid, label) ->
                async {
                    runCatching { MovieBoxMobile.sources(cfg, sid, se, ep, label, 1, expect) }
                        .getOrElse { emptyList() }
                }
            }
            val all = mutableListOf<PlaySource>()
            calls.forEach { all.addAll(it.await()) }
            all
        }
        var n = startIndex
        for (src in out2) out.add(src.copy(provider = "Server ${n++}"))
        diag(
            if (out.isEmpty()) "play" else "ok", "app", targets.first().first, title,
            season, episode, out.size, started, if (out.isEmpty()) "no streams" else "",
        )
        return out
    }

    private fun seasonFromTitle(title: String): Int? =
        Regex("\\bS(\\d+)\\b", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * What a handset really got back from MovieBox, posted to the gateway.
     *
     * Nobody can see a phone's answer from the outside — from a datacentre MovieBox
     * returns a decoy for every title — so without this line the only evidence we
     * would ever have is a viewer saying "it does not play". Fire and forget, capped
     * to one report per resolve, and it carries no account, no token and no IP.
     */
    private fun diag(
        step: String, path: String, subjectId: String?, title: String,
        se: Int?, ep: Int?, streams: Int, startedAt: Long, detail: String,
    ) {
        runCatching {
            // The transport code and the host that answered are the two facts that
            // separate "MovieBox said no" from "we asked wrongly", and neither was
            // ever reported: the 407 that kept MovieBox dark on every phone for two
            // releases was invisible from here and had to be found by replaying the
            // request from outside the app. The gateway already stores `http`.
            val where = MovieBoxMobile.lastHost
            val body = JSONObject()
                .put("step", step).put("path", path).put("subjectId", subjectId ?: "")
                .put("title", title.take(80)).put("se", se ?: 0).put("ep", ep ?: 0)
                .put("streams", streams).put("ms", System.currentTimeMillis() - startedAt)
                .put("http", MovieBoxMobile.lastHttp)
                .put(
                    "detail",
                    (if (where.isBlank()) detail else "$detail host=$where").trim().take(120),
                )
                .put("model", android.os.Build.MODEL ?: "")
                .toString()
            client.newCall(
                Request.Builder().url(BuildConfig.API_BASE + "/v1/mb-diag")
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .header("X-App-Version", AppIdentity.apiVersionCode.toString())
                    .build()
            ).execute().close()
        }
    }

    /**
     * The shorts feed came back empty on a real handset — say so, from the handset.
     *
     * THE OWNER, 2026-09-18: *“কোনো শর্টস চলেই না বলতে খালি লোডিং নেয়”*. From a datacentre
     * their short section answers normally (measured the same evening: seven subjects for
     * Bangladesh, three of them with real short episodes), so an empty feed on a phone is a
     * fact only the phone can report. Fire and forget, no account, no token, no IP.
     */
    suspend fun noteClips(
        subjects: Int, kept: Int, familyHid: Int, answered: Boolean,
    ) = withContext(Dispatchers.IO) {
        diag(
            step = "clips", path = "app", subjectId = null, title = "",
            se = subjects, ep = kept, streams = familyHid, startedAt = System.currentTimeMillis(),
            detail = (if (answered) "answered" else "no answer") +
                " code=" + MovieBoxMobile.lastJsonCode,
        )
    }

    /**
     * The web door asked directly for one known subject (owner, 2026-12-12).
     *
     * Measured the same day from outside the app: with this referer identity
     * the door answers real MP4 streams (59 of 60 sampled titles, film and
     * series, up to 2160 on some), where the plain ask answers hasResource
     * false. No guest JWT is needed for this ask. Rows that are the same file
     * under two quality names (measured: 480 and 720 sharing one size) are
     * collapsed to the higher name so the quality sheet never shows one file
     * twice. The stream pull carries the referer the CDN rules name for its
     * host; whether the handset pull succeeds is what the MB TEST build proves.
     */
    private suspend fun resolveViaWebDirect(
        r: Recipe, type: String, title: String, season: Int?, episode: Int?,
        startIndex: Int, subjectId: String,
    ): List<PlaySource> = withContext(Dispatchers.IO) {
        val out = mutableListOf<PlaySource>()
        if (r.base.isBlank() || r.playPath.isBlank()) return@withContext out
        runCatching {
            val isSeries = type == "tv"
            val se = if (isSeries) (season ?: 1) else 0
            val ep = if (isSeries) (episode ?: 1) else 0
            val ts = System.currentTimeMillis()
            val tok = "$ts,${md5(ts.toString().reversed())}"
            val qs = "subjectId=$subjectId&se=$se&ep=$ep"
            val data = client.newCall(
                Request.Builder().url(r.base + r.playPath + "?" + qs)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
                    .header("Accept", "application/json")
                    .header("Referer", "https://videodownloader.site/")
                    .header("x-client-token", tok)
                    .header("x-client-status", "0").build()
            ).execute().use { res ->
                JSONObject(res.body?.string().orEmpty()).optJSONObject("data")
            } ?: return@runCatching
            if (!data.optBoolean("hasResource")) return@runCatching
            val lang = langTag(title) ?: "Original"
            val mp4 = data.optJSONArray("streams") ?: return@runCatching
            val rows = mutableListOf<JSONObject>()
            for (i in 0 until mp4.length()) {
                val st = mp4.getJSONObject(i)
                if (st.optString("url").isNotBlank()) rows.add(st)
            }
            // Same file, two names: keep the highest name per size.
            // Default opens at 1080 or below (owner, 2026-12-12): 2K/4K files
            // stutter on ordinary phones, so they sit after the 1080-and-below
            // rungs for the viewer to choose, never as the opening copy.
            val bySize = rows.groupBy { it.optString("size") }
                .values.map { group -> group.maxByOrNull { it.optString("resolutions").toIntOrNull() ?: 0 }!! }
                .sortedWith(compareBy(
                    { if ((it.optString("resolutions").toIntOrNull() ?: 0) > 1080) 1 else 0 },
                    { -(it.optString("resolutions").toIntOrNull() ?: 0) },
                ))
            var n = startIndex
            for (st in bySize) {
                val h = st.optString("resolutions")
                out.add(PlaySource(
                    id = "moviebox:$subjectId:$se:$ep:mp4:$h",
                    provider = "Server ${n++}", label = lang, quality = h + "p",
                    type = "mp4", url = st.optString("url"),
                    headers = mapOf(
                        "Referer" to "https://movieboxonline.net/",
                        "User-Agent" to "Mozilla/5.0 (Linux; Android 13)",
                    ),
                    codec = st.optString("codecName").ifBlank { "h264" },
                    height = h.toIntOrNull(), why = lang, origin = true,
                ))
            }
        }
        out
    }

    private suspend fun resolveViaWeb(
        r: Recipe, type: String, title: String, year: String?, season: Int?, episode: Int?,
        startIndex: Int, knownSubjectId: String?, knownDetailPath: String?,
    ): List<PlaySource> = withContext(Dispatchers.IO) {
        val out = mutableListOf<PlaySource>()
        if (r.base.isBlank()) return@withContext out
        val haveIdentity = !knownSubjectId.isNullOrBlank() && !knownDetailPath.isNullOrBlank()
        if (title.isBlank() && !haveIdentity) return@withContext out

        runCatching {
            val tok = clientToken()

            // 1. anonymous guest JWT, reused while it is still good
            val now = System.currentTimeMillis()
            var jwt = jwtCache?.takeIf { now - jwtAt < JWT_TTL }
            if (jwt == null) {
                jwt = client.newCall(
                    Request.Builder().url(r.base + r.authPath)
                        .header("User-Agent", r.ua).header("Referer", r.authReferer)
                        .header("X-Client-Token", tok).header("Accept", "application/json").build()
                ).execute().use { res ->
                    res.headers.values("set-cookie").firstNotNullOfOrNull { c ->
                        Regex("${r.cookieName}=([A-Za-z0-9_.\\-]+)").find(c)?.groupValues?.get(1)
                    }
                    // No set-cookie means MovieBox considers us already carrying one,
                    // so take it back out of the jar rather than treating it as failure.
                        ?: jar.loadForRequest(
                            HttpUrl.Builder().scheme("https").host("movie-box.co").build()
                        ).firstOrNull { it.name == r.cookieName }?.value
                }
                if (jwt != null) { jwtCache = jwt; jwtAt = now }
            }
            if (jwt == null) return@runCatching

            // 2. search
            val body = JSONObject().put("keyword", title).put("page", 1)
                .put("perPage", 20).put("subjectType", 0).toString()
            val items = client.newCall(
                Request.Builder().url(r.base + r.searchPath)
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .header("User-Agent", r.ua).header("Referer", r.authReferer)
                    .header("Authorization", "Bearer $jwt").header("X-Client-Token", tok)
                    .header("x-request-lang", "en").build()
            ).execute().use { res ->
                JSONObject(res.body?.string().orEmpty()).optJSONObject("data")?.optJSONArray("items")
            }

            // A card that came from MovieBox carries its own subject, so play that
            // one directly and let the title search serve only as the fallback for
            // TMDB titles. `season` is honoured as given: a series row needs a real
            // season and episode, since se=0 answers hasResource:false.
            val exact = if (haveIdentity) listOf(
                Variant(
                    knownSubjectId!!, knownDetailPath!!, cleanTitle(title), langTag(title),
                    if (type == "tv") 2 else 1, year.orEmpty(), emptyList(),
                ).also { v ->
                    // Season comes from the caller, else from the card's own "S2" tag.
                    val s = season ?: Regex("\\bS(\\d+)\\b", RegexOption.IGNORE_CASE)
                        .find(title)?.groupValues?.get(1)?.toIntOrNull()
                    if (s != null && s > 0) v.seasons.add(s)
                }
            ) else emptyList()

            var n = startIndex
            for (v in (exact + variants(items, title, year, type)).take(r.maxVariants)) {
                val isSeries = v.subjectType == 2
                val se = if (isSeries) (season ?: v.seasons.minOrNull() ?: 1) else 0
                val ep = if (isSeries) (episode ?: 1) else 0
                if (isSeries && v.seasons.isNotEmpty() && se !in v.seasons) continue

                // The referer must be the full detail-page URL; the site root alone
                // returns 200 with hasResource:false and no streams.
                val referer = r.refererTemplate
                    .replace("{detailPath}", v.detailPath).replace("{subjectId}", v.subjectId)
                val qs = "subjectId=${v.subjectId}&se=$se&ep=$ep&detailPath=${v.detailPath}" +
                         "&streamSignType=1&supportCodecs%5Bh264%5D=1&supportCodecs%5Bh265%5D=1"

                val data = client.newCall(
                    Request.Builder().url(r.base + r.playPath + "?" + qs)
                        .header("User-Agent", r.ua).header("Accept", "application/json")
                        .header("Authorization", "Bearer $jwt").header("Referer", referer)
                        .header("x-request-lang", "en").header("x-vip-restrict", "1").build()
                ).execute().use { res ->
                    JSONObject(res.body?.string().orEmpty()).optJSONObject("data")
                } ?: continue
                Perf.mark("mb.web.variant ${v.subjectId} se=$se ep=$ep hasResource=${data.optBoolean("hasResource")} referer=$referer")
                if (!data.optBoolean("hasResource")) continue

                // A country name is not a language, so an untagged edition is "Original".
                val lang = v.lang ?: "Original"
                val subs = v.subtitles.size
                val why = lang + if (subs > 0) " · $subs subtitle languages" else ""

                val dash = data.optJSONArray("dash")
                for (i in 0 until (dash?.length() ?: 0)) {
                    val d = dash!!.getJSONObject(i)
                    val url = d.optString("url"); if (url.isBlank()) continue
                    val ladder = d.optString("resolutions").split(",")
                        .mapNotNull { it.trim().toIntOrNull() }.distinct().sortedDescending()
                    val h = d.optString("resolutions").split(",").firstOrNull().orEmpty()
                    out.add(PlaySource(
                        id = "moviebox:${v.subjectId}:$se:$ep:dash:$h",
                        provider = "Server ${n++}", label = why, quality = h + "p",
                        type = "dash", url = url,
                        // The whole signCookie unlocks the HD representations.
                        headers = mapOf(r.hdHeader to d.optString("signCookie"),
                                        "Referer" to referer, "User-Agent" to r.ua),
                        codec = d.optString("codecName").ifBlank { "hevc" },
                        height = h.toIntOrNull(), why = why, origin = true, rungs = ladder,
                    ))
                }
                val mp4 = data.optJSONArray("streams")
                for (i in 0 until (mp4?.length() ?: 0)) {
                    val st = mp4!!.getJSONObject(i)
                    val url = st.optString("url"); if (url.isBlank()) continue   // VIP row
                    val h = st.optString("resolutions")
                    out.add(PlaySource(
                        id = "moviebox:${v.subjectId}:$se:$ep:mp4:$h",
                        provider = "Server ${n++}", label = why, quality = h + "p",
                        type = "mp4", url = url,
                        headers = mapOf("Referer" to referer, "User-Agent" to r.ua),
                        codec = st.optString("codecName").ifBlank { "h264" },
                        height = h.toIntOrNull(), why = why, origin = true,
                    ))
                }
            }
        }
        out
    }

    /**
     * The origin library's own captions for whatever is playing.
     *
     * Asked for only once a source from that library has actually been resolved, because
     * the call needs the resource id that resolve noted on the way past. Returns an empty
     * list on any failure: our own caption service stays exactly as it was underneath, so
     * a title keeps the captions it always had.
     */
    private suspend fun webCaptions(subjectId: String, se: Int, ep: Int): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        if (r.base.isBlank() || r.playPath.isBlank()) return@withContext emptyList()
        val out = mutableListOf<SubtitleTrack>()
        runCatching {
            val ts = System.currentTimeMillis()
            val tok = "$ts,${md5(ts.toString().reversed())}"
            fun ask(url: String): JSONObject? = client.newCall(
                Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
                    .header("Accept", "application/json")
                    .header("Referer", "https://videodownloader.site/")
                    .header("x-client-token", tok)
                    .header("x-client-status", "0").build()
            ).execute().use { res -> JSONObject(res.body?.string().orEmpty()).optJSONObject("data") }
            val play = ask(r.base + r.playPath + "?subjectId=$subjectId&se=$se&ep=$ep") ?: return@runCatching
            val streams = play.optJSONArray("streams") ?: return@runCatching
            if (streams.length() == 0) return@runCatching
            val sid = streams.getJSONObject(0).optString("id")
            if (sid.isBlank()) return@runCatching
            val capPath = r.playPath.replace("/play", "/caption")
            val cap = ask(r.base + capPath + "?format=MP4&id=$sid&subjectId=$subjectId") ?: return@runCatching
            val caps = cap.optJSONArray("captions") ?: cap.optJSONArray("list") ?: return@runCatching
            for (i in 0 until caps.length()) {
                val c = caps.getJSONObject(i)
                val url = c.optString("url")
                if (url.isBlank()) continue
                out.add(SubtitleTrack(
                    language = c.optString("lan").ifBlank { c.optString("language") },
                    label = c.optString("lanName").ifBlank { c.optString("label") },
                    url = url,
                ))
            }
        }
        out.distinctBy { it.language.lowercase() + "|" + it.url }
    }

    suspend fun captionsFor(source: PlaySource): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (!source.origin) return@withContext emptyList()
        val key = originKey(source.id) ?: return@withContext emptyList()
        val cfg = recipe()?.takeIf { it.enabled }?.mobile ?: return@withContext emptyList()
        val rid = MovieBoxMobile.resourceId(key.subjectId, key.se, key.ep)
        if (rid != null) {
            val viaApp = runCatching { MovieBoxMobile.captions(cfg, key.subjectId, rid, key.se, key.ep) }
                .getOrElse { emptyList() }
            if (viaApp.isNotEmpty()) return@withContext viaApp
        }
        // Web-door primary (owner, 2026-12-12) resolves without noting a
        // resource id, so captions vanished: ask the web door itself.
        val viaWeb = runCatching { webCaptions(key.subjectId, key.se, key.ep) }.getOrElse { emptyList() }
        if (viaWeb.isNotEmpty()) return@withContext viaWeb
        if (rid == null) return@withContext emptyList()
        // The TV service's captions for the same resource, when the phone door's
        // call comes back empty — its resource list is the one that has been
        // refusing, and the resource id noted on the way past may well be one
        // this door's own play-info handed out. Measured live 2026-12-01.
        val tv = recipe()?.takeIf { it.enabled }?.tv ?: return@withContext emptyList()
        runCatching { MovieBoxMobile.tvCaptions(tv, rid) }.getOrElse { emptyList() }
    }

    /**
     * The captions of one file the Download sheet is about to save. The sheet already holds
     * that file's `resourceId`, so it is used directly; only a row without one asks the
     * listing for it. Empty on any failure: the video is still saved, just without captions.
     */
    suspend fun captionsForFile(subjectId: String, resourceId: String, se: Int, ep: Int): List<SubtitleTrack> =
        withContext(Dispatchers.IO) {
            if (subjectId.isBlank()) return@withContext emptyList()
            val cfg = recipe()?.takeIf { it.enabled }?.mobile ?: return@withContext emptyList()
            val rid = resourceId.ifBlank { MovieBoxMobile.resourceId(subjectId, se, ep).orEmpty() }
            if (rid.isBlank()) return@withContext emptyList()
            val viaApp = runCatching { MovieBoxMobile.captions(cfg, subjectId, rid, se, ep) }
                .getOrElse { emptyList() }
            if (viaApp.isNotEmpty()) return@withContext viaApp
            // Same TV-door stand-in as [captionsFor]: the download sheet's file
            // may itself have come from the TV door, whose captions live there.
            val tv = recipe()?.takeIf { it.enabled }?.tv ?: return@withContext emptyList()
            runCatching { MovieBoxMobile.tvCaptions(tv, rid) }.getOrElse { emptyList() }
        }

    /**
     * The origin library's captions for one short. Clips never pass through [captionsFor]
     * because no PlaySource is resolved for them — the feed carries its own URLs — so the
     * resource id is asked from the listing directly. Empty on any failure: a clip
     * without captions simply shows none, exactly as before.
     */
    suspend fun clipCaptions(subjectId: String, se: Int, ep: Int): List<SubtitleTrack> =
        withContext(Dispatchers.IO) {
            val cfg = recipe()?.takeIf { it.enabled }?.mobile ?: return@withContext emptyList()
            val rid = runCatching { MovieBoxMobile.findResource(cfg, subjectId, se, ep) }.getOrNull()
                ?: return@withContext emptyList()
            runCatching { MovieBoxMobile.captions(cfg, subjectId, rid, se, ep, attempts = 2) }
                .getOrElse { emptyList() }
        }

    /** Which subject and episode a source of ours came from, read back out of its id. */
    data class OriginKey(val subjectId: String, val se: Int, val ep: Int)

    fun originKey(id: String): OriginKey? {
        // "moviebox-mb:<subjectId>:<se>:<ep>:<shape>[:<resourceId>]" and the older
        // "moviebox:<subjectId>:<se>:<ep>:<shape>:<height>" from the web path.
        val parts = id.split(":")
        if (parts.size < 4) return null
        if (parts[0] != "moviebox" && parts[0] != "moviebox-mb") return null
        val se = parts[2].toIntOrNull() ?: return null
        val ep = parts[3].toIntOrNull() ?: return null
        return OriginKey(parts[1], se, ep)
    }

    // ---------- catalogue search ----------
    /**
     * MovieBox as a CATALOGUE source, not just a stream provider.
     *
     * TMDB does not list everything MovieBox carries, so titles that live only in
     * MovieBox's library were unreachable from our search however the viewer spelled
     * them. The gateway cannot ask on our behalf: MovieBox answers Cloudflare's
     * datacentre IPs with 429 on the JWT mint itself (measured 2026-09-05, twice, from
     * the deployed worker), which is the same edge block that already forced playback
     * resolution onto the handset. So the phone asks directly, exactly as it does for
     * play, and the two answer sets are merged in the UI.
     *
     * Returns [] on any failure — a search must still show its TMDB results when
     * MovieBox is unreachable, offline or rate limited.
     */
    suspend fun catalogueSearch(
        query: String,
        perPage: Int = 20,
        /** One of [MovieBoxMobile.SEARCH_TABS] — their own spelling. "All" is everything. */
        tab: String = "All",
        page: Int = 1,
    ): List<MbHit> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<MbHit>()
            val r = recipe() ?: return@withContext out
            if (!r.enabled || r.base.isBlank() || query.isBlank()) return@withContext out

            runCatching {
                // The app API answers search as well, and it is the one MovieBox keeps
                // current, so it is asked first and the web path is the fallback.
                val mob = r.mobile
                val appItems =
                    if (mob != null) MovieBoxMobile.searchItems(mob, query, perPage, page, tab) else null
                if (appItems != null && appItems.length() > 0) {
                    out.addAll(hitsFrom(appItems))
                    return@runCatching
                }
                // The TV service's own search, before the web path: the phone
                // door's search has refused every host since 2026-11-29, while the
                // TV door answers the same rows (measured live 2026-12-01). It
                // stands in only for an unnarrowed search — its tab narrowing is
                // unmeasured, and a "Music" page filled with everything would look
                // like working search and not be.
                val tv = r.tv
                if (tv != null && tab == "All") {
                    val tvItems = runCatching {
                        MovieBoxMobile.searchItemsTv(tv, query, perPage, page)
                    }.getOrNull()
                    if (tvItems != null && tvItems.length() > 0) {
                        out.addAll(hitsFrom(tvItems))
                        return@runCatching
                    }
                }
                // Their older web path knows nothing of tabs or pages, so it stands in only
                // for the first page of an unnarrowed search — otherwise a "page 3 of Music"
                // would come back as page 1 of everything, which looks like working search
                // and is not.
                if (page > 1 || tab != "All") return@runCatching
                val jwt = guestJwt(r) ?: return@runCatching
                val tok = clientToken()
                val body = JSONObject().put("keyword", query).put("page", 1)
                    .put("perPage", perPage).put("subjectType", 0).toString()
                val items = client.newCall(
                    Request.Builder().url(r.base + r.searchPath)
                        .post(body.toRequestBody("application/json".toMediaType()))
                        .header("User-Agent", r.ua).header("Referer", r.authReferer)
                        .header("Authorization", "Bearer $jwt").header("X-Client-Token", tok)
                        .header("x-request-lang", "en").build()
                ).execute().use { res ->
                    JSONObject(res.body?.string().orEmpty()).optJSONObject("data")?.optJSONArray("items")
                }
                out.addAll(hitsFrom(items))
            }
            out
        }

    /**
     * What to type next: their own suggestion words for a partial query.
     *
     * Empty on any failure and on a query they have no suggestions for — the search page
     * then simply shows its results, exactly as it did before.
     */
    suspend fun searchSuggest(query: String, limit: Int = 10): List<String> =
        withContext(Dispatchers.IO) {
            val r = recipe() ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            if (!r.enabled || query.isBlank()) return@withContext emptyList()
            val viaApp = runCatching { MovieBoxMobile.searchSuggest(mob, query, limit) }
                .getOrElse { emptyList() }
            if (viaApp.isNotEmpty()) return@withContext viaApp
            // The TV service publishes suggestions on its own path too, and the
            // phone door's has refused with the rest of that door since 2026-11-29.
            val tv = r.tv ?: return@withContext emptyList()
            runCatching { MovieBoxMobile.searchSuggest(tv, query, limit) }.getOrElse { emptyList() }
        }

    /** One shape of search row, whichever MovieBox tier answered. */
    /**
     * True when this row's own markers really name the language [code] stands for.
     *
     * Read off the live API (2026-09-21) rather than assumed: a dub row carries the language
     * in `language` ("en"/"English"), in `corner` ("Bengali"), and in its title ("Tapasya vs
     * Temptation [Bengali]") — sometimes only in one of the three, which is why all three are
     * read. A row with none of them is NOT this language, and that is the point.
     */
    private fun inLanguage(hit: MbHit, code: String): Boolean {
        if (MbRegion.language(hit.language) == code) return true
        val name = MbRegion.languageName(code)
        if (name.isBlank()) return true
        if (hit.corner?.trim().equals(name, ignoreCase = true)) return true
        return Regex("\\[\\s*" + Regex.escape(name) + "[^\\]]*\\]", RegexOption.IGNORE_CASE)
            .containsMatchIn(hit.title)
    }

    private fun hitsFrom(items: org.json.JSONArray?): List<MbHit> {
        val out = mutableListOf<MbHit>()
        for (i in 0 until (items?.length() ?: 0)) {
            val o = items!!.optJSONObject(i) ?: continue
            // NOTHING is dropped here any more.
            // -----------------------------------------------------------------------
            // This line used to read `if (st == 6) continue`, which threw their whole
            // music section away — against the owner's rule that nothing of theirs may be
            // lost — while sections 5, 7 and 9 were let through and labelled "movie", so
            // cricket highlights and wrestling clips appeared among the feature films.
            // Every row now becomes a hit carrying what it really is (MbHit.kind), and the
            // screens decide where to put it. See MbIdentity.kindOf for the survey those
            // numbers come from.
            val st = o.optInt("subjectType", 1)
            val coverObj = o.optJSONObject("cover")
            val cover = coverObj?.optString("url").orEmpty()
            if (cover.isBlank()) continue
            val title = o.optString("title")
            if (title.isBlank()) continue
            out.add(
                MbHit(
                    subjectId = o.optString("subjectId"),
                    detailPath = detailPathOf(o),
                    title = title,
                    year = o.optString("releaseDate").take(4).ifBlank { null },
                    poster = cover,
                    type = typeOf(st),
                    rating = o.optString("imdbRatingValue").toDoubleOrNull(),
                    overview = o.optString("description").ifBlank { null },
                    genres = o.optString("genre").split(",")
                        .map { g -> g.trim() }.filter { g -> g.isNotEmpty() },
                    country = o.optString("countryName").ifBlank { null },
                    language = MbRegion.language(o.optString("language")).ifBlank { null },
                    restrictKid = o.optInt("restrictKid", 0) == 1,
                    contentRating = o.optString("contentRating").ifBlank { null },
                    hasResource = o.optBoolean("hasResource", true),
                    subjectType = st,
                    kind = MbIdentity.kindOf(st),
                    seasons = o.optInt("seNum", 0),
                    cam = o.optBoolean("isCam", false),
                    durationSeconds = o.optInt("durationSeconds", 0),
                    corner = o.optString("corner").ifBlank { null },
                    /*
                     * Their own blurred preview of this very cover, 54 characters of
                     * BlurHash (verified 2026-09-16 by decoding it: a recognisable blurred
                     * poster). It costs nothing to carry and it is what lets a card be
                     * coloured before the poster has downloaded — see ui.common.BlurHash.
                     */
                    blur = coverObj?.optString("thumbnail")?.takeIf { it.length > 6 },
                )
            )
        }
        return out
    }

    /*
     * WHY A SHORT DRAMA IS AN EPISODE TITLE, NOT A FILM (owner, 2026-09-16)
     * ---------------------------------------------------------------
     * *"এখানে যে hot short tv ক্যাটাগরিটা আছে সেগুলোর ভিডিও চলে না কেনো"*
     *
     * This line was the bug, and it was ours. Their vertical serials are
     * `subjectType` 7, so everything that was not a series arrived here as
     * a film — and a film is asked for its stream with no season and no
     * episode, which for one of these answers with **nothing at all**.
     * Measured 2026-09-16 over six of them (Raj Tilak, Bhikhari Boss,
     * Golden Boy Ki Love Story, Love In Paris, Fake Doctor, Too much Mr
     * husband): a flat ask returns 0 streams every time, and season 1
     * episode 1 returns 3 (480, 720 and 1080) every time. They are real
     * serials — Raj Tilak alone lists 44 episodes of 100 to 200 seconds —
     * so they are episode titles here, which is what makes the whole
     * category playable and downloadable instead of dead.
     */
    /*
     * WHAT IS ASKED FOR BY EPISODE, AND WHY A 22-HOUR TITLE NEVER PLAYED
     * =========================================================================
     * THE OWNER, 2026-09-18: *“আমাদের কেনো যেনো Education ইত্যাদির প্রায় সব ভিডিওই চললেও যেগুলো
     * অনেক বেশি ডিউরেশন মানে প্রায় ২২/২৩ ঘন্টার মানে বড় বড় ডিউরেশনের সেগুলো কেনো যেনো চলেই না”*.
     *
     * Measured on their own library, 2026-09-18, with their season-info:
     *
     *   Class 12 Maths (Complete CBSE Course), subjectType 5, published duration 1,758,896
     *       -> seasons {1: 461}
     *   Class 10 Maths (Complete CBSE Course), subjectType 5, published duration 983,153
     *       -> seasons {1: 310}
     *
     * They are not long films at all: they are courses of 461 and 310 parts, and the huge
     * “duration” is the sum of every part. This app labelled everything that was not a 2 or
     * a 7 a film, so it asked for ONE file with no season and no episode - the same shape of
     * bug that stopped their short dramas playing until 1.2.6, and the same fix: a 5 is an
     * episode title. Its parts then play, and the page can offer all 461 of them.
     *
     * Nothing else moves: 1 is a film, 4 is an audiobook, 6 is music, 8/9/10 are single
     * clips - none of them has episodes to ask for.
     */
    fun typeOf(subjectType: Int): String =
        if (subjectType == 2 || subjectType == 7 || subjectType == 5) "tv" else "movie"

    /** One catalogue row from MovieBox's own library. */
    data class MbHit(
        val subjectId: String,
        val detailPath: String,
        val title: String,
        val year: String?,
        val poster: String,
        val type: String,
        val rating: Double?,
        val overview: String?,
        /** MovieBox does publish these on a search hit, so the page need not go bare. */
        val genres: List<String> = emptyList(),
        val country: String? = null,
        /**
         * The language they publish for this row, normalised to a code by
         * [MbRegion.language] — their own field spells it both ways. "" / null when they
         * publish nothing, and a blank is never guessed at from the title.
         */
        val language: String? = null,
        /**
         * MovieBox's own audience flags, carried through untouched. `restrictKid` and
         * `contentRating` are what an adult classification is allowed to rest on — a
         * guess from the title text is not.
         */
        val restrictKid: Boolean = false,
        val contentRating: String? = null,
        /** Their section number, exactly as they publish it. */
        val subjectType: Int = 1,
        /**
         * Whether they hold a file for this title yet.
         * ---------------------------------------------------------------------
         * The owner's question, 2026-09-15: their app shows some titles as "Coming Soon" —
         * are those really absent, and what should ours do so a viewer is not left tapping
         * something that cannot play?
         *
         * Measured answer: they really are absent. Their own row says `hasResource: false`
         * and, asked for it anyway, play-info returns no stream. It is also why our shelves
         * do not contain them: all 136 measured shelves came back 100% `hasResource: true`,
         * because their filter endpoint only lists titles with a file. Search does return
         * them, so the flag travels this far and the card says "Coming Soon" instead of
         * looking like everything else and then failing.
         */
        val hasResource: Boolean = true,
        /** Their `cover.thumbnail`: a 5x5 BlurHash of this row's own poster. */
        val blur: String? = null,
        /** What that section number means, so a screen never has to read the number. */
        val kind: MbIdentity.Kind = MbIdentity.Kind.FILM,
        /** Seasons they list; 0 when they publish none. */
        val seasons: Int = 0,
        val cam: Boolean = false,
        /** Their poster ribbon text ("Hindi", "Bengali"), verbatim off the row. */
        val corner: String? = null,
        val durationSeconds: Int = 0,
    )

    /** One page of a catalogue row, with MovieBox's own word on whether more exist. */
    data class MbPage(val hits: List<MbHit>, val hasMore: Boolean)

    /**
     * A row of MovieBox's catalogue as it should appear in our app.
     *
     * The definitions come from the gateway recipe, so a row can be added, renamed or
     * withdrawn without an app release; [DEFAULT_RAILS] is only what an older or
     * unreachable recipe falls back to, never the source of truth.
     */
    data class Rail(
        val id: String,
        val title: String,
        val subjectType: Int,
        val genre: String = "",
        /**
         * Restrict the slice to one country, using the exact name their server knows
         * ("Bangladesh", "Korea", "Nigeria"). Blank means the whole catalogue.
         *
         * This is what a national category is made of, and it is the recipe's to set: see
         * [MovieBoxMobile.listBody] for why the field is `country` and not the `countryName`
         * their own rows carry, and why a name they do not know must never be invented.
         */
        val country: String = "",
        /** Adult rows never appear on home; they live behind the 18+ entry. */
        val adult: Boolean = false,
        val onHome: Boolean = false,
        /**
         * Which of *our* categories this MovieBox slice belongs in: `"movie"` or `"tv"`
         * plus the TMDB genre id of that category. A category page loads its own titles
         * first and then fills in, from this slice, the ones we do not have. Null means
         * the slice matches no category we own.
         */
        val mapType: String = "",
        val mapGenre: Int = 0,
        /**
         * The audio edition this shelf is made of, exactly as their server spells it
         * ("Bengali dub", "Tamil dub"). Blank means every edition.
         *
         * See [MovieBoxMobile.listBody] for the rule that governs this field: a value
         * their server does not know is accepted and silently ignored, so a language shelf
         * built on a guess would quietly show the general catalogue under a language name.
         * Only measured values may reach here, and they come from the recipe.
         */
        val classify: String = "",
        /** Their own ordering: "ForYou" (their default) or "Latest" (newest first). */
        val sort: String = "",
        /** One year, when the shelf is a year shelf. Blank means every year. */
        val year: String = "",
        /**
         * Which tab of our own home this shelf belongs to, by [Tab.id]. Blank means the
         * shelf is not on any tab and is reachable from Categories only.
         */
        val tab: String = "",
        /**
         * True when we have no category of our own for this slice, so it is listed as a
         * category in its own right — named the way MovieBox names it.
         */
        val extra: Boolean = false,
        /**
         * When set, this shelf is one of THEIR OWN tab page's named sections rather than a
         * catalogue filter: the first page is read off their `/tab-operating` answer for
         * this tab id, matched by this rail's exact (trimmed) title. This is what carries
         * their hand-curated shelves — all of FightZone, the named Midnight collections —
         * which no genre query can reproduce.
         */
        val srcTab: Int = 0,
        /**
         * Their category id for the same shelf (out of its deeplink's `category=`), which
         * is what pages beyond the first ten rows via their ranking endpoint. Blank means
         * the shelf holds only what the tab page itself carries — the three Midnight
         * sections whose deeplinks name no category are blank ON PURPOSE; see
         * [MovieBoxMobile.ranking] for why a guessed id must never be sent instead.
         */
        val cat: String = "",
        /**
         * Their own spelling of the shelf name, kept only for matching their tab answer.
         *
         * [title] is what the viewer reads and it has their pictographs taken out (see
         * [UiText.clean]); their `/tab-operating` answer still calls the shelf
         * "a fire pictograph glued to "Trending Now"", so a shelf found by name must be found by THIS string. Blank
         * means the title is already their exact name.
         */
        val shelf: String = "",
        /**
         * The sub-tabs this shelf carries, when it is one of their multi-tab ranking
         * sections (Trending Movies: TOP Movies / Cinema / Bollywood / …). Each one has its
         * own pageable category id, so picking one swaps the row AND what its own page
         * shows. Empty for every ordinary shelf, which is all of the recipe's.
         */
        val groups: List<RailGroup> = emptyList(),
    )

    /** One sub-tab of a shelf: their name for it and the category id that pages it. */
    data class RailGroup(val title: String, val cat: String)

    /**
     * Only what an older or unreachable recipe falls back to. Two rules are baked in and
     * both come from measurement on 2026-09-12: MovieBox's section 4 is audiobooks (genres
     * "Biographies & Memoirs", "Computers & Technology") and section 5 is nursery rhymes
     * and kids clips, and neither publishes a single playable file — no signed cookie, no
     * resource, nothing. They are not listed here and must not be listed in a recipe. Real
     * anime is section 1 and 2 under the genre "Anime" ("Bleach" = "Anime, Action,
     * Adventure"), which is where these rows take it from.
     */
    private val DEFAULT_RAILS = listOf(
        Rail("mb-action", "Action", 1, "Action", mapType = "movie", mapGenre = 28),
        Rail("mb-comedy", "Comedy", 1, "Comedy", mapType = "movie", mapGenre = 35),
        Rail("mb-drama", "Drama", 1, "Drama", mapType = "movie", mapGenre = 18),
        Rail("mb-horror", "Horror", 1, "Horror", mapType = "movie", mapGenre = 27),
        Rail("mb-thriller", "Thriller", 1, "Thriller", mapType = "movie", mapGenre = 53),
        Rail("mb-romance", "Romance", 1, "Romance", mapType = "movie", mapGenre = 10749),
        Rail("mb-anime", "Anime", 1, "Anime", extra = true),
        Rail("mb-anime-tv", "Anime series", 2, "Anime", extra = true),
        Rail("mb-erotic", "Erotic", 1, "Erotic", adult = true),
        Rail("mb-hot", "Hot", 1, "Hot", adult = true),
        Rail("mb-adult", "Adult", 1, "Adult", adult = true),
        Rail("mb-erotic-tv", "Erotic series", 2, "Erotic", adult = true),
    )

    /**
     * Pure so it can be tested without a network: recipe JSON in, rows out.
     *
     * A recipe with no `rails` key at all falls back to [DEFAULT_RAILS] — that is an old
     * gateway, not an instruction. A recipe that sends `rails: []` is an instruction, and it
     * means no MovieBox shelves: that is the switch that takes them off every phone within
     * the recipe's own six hours if one of them ever misbehaves, without an app release.
     */
    fun railsOf(json: JSONObject?): List<Rail> {
        if (json != null && json.has("rails") && json.optJSONArray("rails")?.length() == 0) {
            return emptyList()
        }
        val arr = json?.optJSONArray("rails") ?: return DEFAULT_RAILS
        val out = mutableListOf<Rail>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").ifBlank { null } ?: continue
            val title = o.optString("title").ifBlank { null } ?: continue
            val st = o.optInt("subjectType", 0)
            if (st <= 0) continue
            // Sections 4 and 5 are audiobooks and nursery-rhyme clips with nothing
            // playable behind them (measured 2026-09-12). A recipe that still lists them
            // is an old recipe, and an old recipe must not put dead rows on the screen.
            if (st == 4 || st == 5) continue
            out.add(
                Rail(
                    id = id, title = title, subjectType = st,
                    genre = o.optString("genre"),
                    country = o.optString("country"),
                    adult = o.optBoolean("adult", false),
                    onHome = o.optBoolean("home", false),
                    mapType = o.optString("mapType"),
                    mapGenre = o.optInt("mapGenre", 0),
                    extra = o.optBoolean("extra", false),
                    classify = o.optString("classify"),
                    sort = o.optString("sort"),
                    year = o.optString("year"),
                    tab = o.optString("tab"),
                    srcTab = o.optInt("srcTab", 0),
                    cat = o.optString("cat"),
                )
            )
        }
        return if (out.isEmpty()) DEFAULT_RAILS else out
    }

    /**
     * One tab of our own home page.
     *
     * MovieBox's library is not a flat list of shelves: their app puts it under tabs
     * (Trending, Movie, TV, Anime, Indian, Kids …), each tab holding its own categories,
     * and the owner's rule for 1.2.1 is that our home is arranged the way theirs is. The
     * arrangement therefore has to be data, not code: the tab strip, its order and which
     * shelves hang under which tab all come from the recipe, so it can be corrected with a
     * Worker deploy instead of an app release that half the installed base never takes.
     *
     * A recipe with no `tabs` at all means one plain home page, which is what every build
     * before 1.2.1 has always drawn.
     */
    data class Tab(
        val id: String,
        val title: String,
        /**
         * Their own tab id, when this tab of ours mirrors one of theirs. The app then draws
         * every named shelf that tab really carries, in their order, live — which is the
         * only way "their categories and their sub-categories, all of them" can stay true
         * as they add and rename shelves (Midnight held sixteen shelves on 2026-09-15 and
         * thirteen on 2026-09-16; a hand-written list would already be wrong).
         *
         * 0 means the tab is made of recipe rails alone.
         *
         * NOT every tab of theirs may be asked this way, and the difference is measured,
         * not assumed: their Hindi, Tamil and Telugu tabs are `SubjTab`s, and
         * `tab-operating` answers those with the TRENDING page — the identical eighteen
         * shelves (verified 2026-09-16 for tabs 15, 24 and 25). Wiring those to their tab
         * id would therefore put Trending's rows under a language name, which is exactly
         * the "one category's titles inside another" the owner reported. Those tabs carry
         * `srcTab: 0` and are built from a `classify` filter instead.
         */
        val srcTab: Int = 0,
        /** True for the 18+ tab: it passes Family Mode, the account switch and the age. */
        val adult: Boolean = false,
    )

    /** Pure: recipe JSON in, tab strip out. Empty means "no tabs, one plain home page". */
    fun tabsOf(json: JSONObject?): List<Tab> {
        val arr = json?.optJSONArray("tabs") ?: return emptyList()
        val out = mutableListOf<Tab>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").ifBlank { null } ?: continue
            val title = o.optString("title").ifBlank { null } ?: continue
            out.add(
                Tab(
                    id = id,
                    title = title,
                    srcTab = o.optInt("srcTab", 0),
                    adult = o.optBoolean("adult", id == "adult"),
                )
            )
        }
        return out
    }

    /**
     * Whether the home page still draws our older rows — the TMDB-backed shelves and the
     * legacy sources' own sections — beside the MovieBox ones.
     *
     * The owner's decision on 2026-09-15 was that home runs on MovieBox alone for now, and
     * his condition was that the older arrangement must be able to come back at any moment,
     * exactly as it was. So it is not deleted anywhere: it is one boolean in the recipe.
     * `home.legacyVisible: true` brings every one of those rows back on every phone within
     * the recipe's own six hours, with no app release and nothing to install.
     *
     * The default is `true` on purpose. A phone that cannot read the recipe, or an older
     * gateway that has no `home` block, must keep the home page it has always had rather
     * than lose its rows to a missing field.
     */
    fun legacyVisibleOf(json: JSONObject?): Boolean =
        json?.optJSONObject("home")?.optBoolean("legacyVisible", true) ?: true

    /** Whether a card shows its title under the poster. The owner asked for it in 1.2.1. */
    fun posterTitlesOf(json: JSONObject?): Boolean =
        json?.optJSONObject("home")?.optBoolean("posterTitles", false) ?: false

    /** Everything the home page needs about its own shape, in one read. */
    data class Layout(
        val rails: List<Rail>,
        val tabs: List<Tab>,
        val legacyVisible: Boolean,
        val posterTitles: Boolean,
    )

    /** The shape of home, from the live recipe. Falls back to today's home on any failure. */
    suspend fun layout(): Layout = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext Layout(DEFAULT_RAILS, emptyList(), true, false)
        if (!r.enabled) return@withContext Layout(emptyList(), emptyList(), true, false)
        runCatching { MovieBoxAdult.ensure() }
        Layout(
            rails = railsOf(r.json),
            tabs = tabsOf(r.json),
            legacyVisible = legacyVisibleOf(r.json),
            posterTitles = posterTitlesOf(r.json),
        )
    }

    /** The rows this build should show, from the live recipe. */
    suspend fun rails(): List<Rail> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext DEFAULT_RAILS
        if (!r.enabled) return@withContext emptyList()
        // Loaded before any card exists, so no row can be drawn while the adult index is
        // still on its way and then have to be taken back off the screen.
        runCatching { MovieBoxAdult.ensure() }
        railsOf(r.json)
    }

    /**
     * The origin library's own record of one title, for a title only they carry.
     *
     * Empty on any failure, like everything else that reaches out from here: a detail page
     * that already has a poster and an overview must not lose them because one extra call
     * did not come back.
     */
    /** MovieBox's own "has a file" flag for one subject; null when it could not be asked. */
    suspend fun hasFile(subjectId: String): Boolean? = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext null
        val mob = r.mobile ?: return@withContext null
        if (!r.enabled || subjectId.isBlank()) return@withContext null
        runCatching { MovieBoxMobile.hasFile(mob, subjectId) }.getOrNull()
    }

    suspend fun detailOf(subjectId: String): MovieBoxMobile.Detail? = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext null
        val mob = r.mobile ?: return@withContext null
        if (!r.enabled || subjectId.isBlank()) return@withContext null
        runCatching { MovieBoxMobile.detail(mob, subjectId) }.getOrNull()
    }

    /**
     * Which seasons a MovieBox series has and how many episodes are in each.
     *
     * A MovieBox-only series has no TMDB record, so this is the only place the episode list
     * can come from. MovieBox answers with nothing at all past a season's own `maxEp`
     * (measured 2026-09-11), which is exactly why the list is taken from them rather than
     * assumed: an invented episode is one that cannot play.
     */
    suspend fun seasonsOf(subjectId: String): Map<Int, Int> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyMap()
        val mob = r.mobile ?: return@withContext emptyMap()
        if (!r.enabled) return@withContext emptyMap()
        val map = runCatching { MovieBoxMobile.seasons(mob, subjectId) }.getOrElse { emptyMap() }
        // Noted for the player: when an episode comes back with nothing, the reason is
        // often that the library never had it, and that is what the viewer should read.
        if (map.isNotEmpty()) MbAvailability.rememberEpisodes(subjectId, map)
        map
    }

    /**
     * One page of one catalogue row, straight from MovieBox's app API.
     *
     * Empty on any failure, exactly like [catalogueSearch]: a home screen that already
     * has the gateway's own rows must never lose them because MovieBox was unreachable.
     */
    suspend fun cataloguePage(rail: Rail, page: Int = 1, perPage: Int = MovieBoxMobile.PER_PAGE_MAX): MbPage =
        withContext(Dispatchers.IO) {
            val r = recipe() ?: return@withContext MbPage(emptyList(), false)
            val mob = r.mobile ?: return@withContext MbPage(emptyList(), false)
            if (!r.enabled) return@withContext MbPage(emptyList(), false)
            runCatching {
                MovieBoxAdult.ensure()
                // Their hand-curated shelves first: a category id pages through their
                // ranking endpoint, a bare srcTab shelf holds what their tab page carries
                // and nothing more. Only a plain rail is a catalogue filter.
                if (rail.cat.isNotBlank()) {
                    /*
                     * Their curated shelves page unevenly (15, 13, 7, 0 for a 35-title
                     * category), so `hasMore` here means "that page had rows", and the
                     * shelf ends only on an empty one — see MovieBoxMobile.rankingPageOf.
                     * A page that came back empty because their host stumbled is asked once
                     * more before the shelf is closed: about 2% of calls need a second try
                     * (measured 2026-09-15), and closing a category early is exactly the
                     * complaint this change exists to fix.
                     */
                    val p = MovieBoxMobile.ranking(mob, rail.cat, page, 20)
                    if (p.items.length() > 0) return@runCatching MbPage(hitsFrom(p.items), true)
                    val again = MovieBoxMobile.ranking(mob, rail.cat, page, 20)
                    return@runCatching MbPage(hitsFrom(again.items), again.items.length() > 0)
                }
                if (rail.srcTab > 0) {
                    if (page > 1) return@runCatching MbPage(emptyList(), false)
                    val name = rail.shelf.ifBlank { rail.title }.trim()
                    val shelf = tabShelvesCached(mob, rail.srcTab)
                        .firstOrNull { it.title == name }
                        ?: tabShelvesCached(mob, rail.srcTab)
                            .firstOrNull { UiText.clean(it.title) == UiText.clean(name) }
                    return@runCatching MbPage(hitsFrom(shelf?.subjects), false)
                }
                val p = MovieBoxMobile.catalogue(
                    mob, rail.subjectType, rail.genre, page, perPage, rail.country,
                    rail.classify, rail.sort, rail.year,
                )
                val hits = hitsFrom(p.items)
                /*
                 * A LANGUAGE SHELF SHOWS THAT LANGUAGE AND NOTHING ELSE (owner, 2026-09-21)
                 * ==========================================================================
                 * *“Mini TV in Bengali তে অন্য ভাষার শর্টস ঢুকে যাচ্ছে”* — and measured inside
                 * MovieBox's own API from this sandbox the same morning, this is the real
                 * cause, not a bad recipe string:
                 *
                 *   classify “Tamil dub” → 19 rows of which FIVE are Telugu (corner “Telugu”).
                 *
                 * Their server's language filter is loose: it returns the whole edition
                 * neighbourhood rather than the one edition. So the shelf itself is the only
                 * place the promise can be kept, and this is it — a row stays only when the
                 * row's OWN markers name that language:
                 *
                 *   `language` (their field), `corner` (their poster ribbon) or the title's
                 *   own `[Bengali]` tag, which is how their feed labels a dub.
                 *
                 * Nothing is guessed: a row that carries no marker at all is not kept on a
                 * language shelf, because that is exactly how the wrong language got in.
                 */
                val code = MbRegion.classifyCode(rail.classify)
                if (code.isBlank()) return@runCatching MbPage(hits, p.hasMore)
                /*
                 * AND IT FILLS ITSELF FROM AS MANY PAGES AS THAT TAKES (owner, 2026-09-21)
                 * ==========================================================================
                 * Measured: “Bengali dub” answers 20 rows of which THREE carry corner
                 * “Bengali” — their filter returns the edition neighbourhood, so one page of
                 * it is not a shelf. Keeping only the three and calling the row finished is
                 * how a language row ends up nearly empty and looks broken; the honest way to
                 * a full row is to walk their own pages and keep the rows that really are
                 * this language.
                 *
                 * Four pages, sequential, and it stops the moment the row is full or their
                 * own `hasMore` says there is nothing behind: no probing, no guessing, and a
                 * shelf never grows past what they published.
                 */
                val keep = hits.filter { inLanguage(it, code) }.toMutableList()
                var more = p.hasMore
                var pg = page
                while (keep.size < perPage && more && pg < page + 3) {
                    pg++
                    val next = MovieBoxMobile.catalogue(
                        mob, rail.subjectType, rail.genre, pg, perPage, rail.country,
                        rail.classify, rail.sort, rail.year,
                    )
                    more = next.hasMore
                    val got = hitsFrom(next.items).filter { inLanguage(it, code) }
                    if (got.isEmpty()) break
                    keep += got.filterNot { n -> keep.any { it.subjectId == n.subjectId } }
                }
                MbPage(keep.take(perPage), more)
            }.getOrElse { MbPage(emptyList(), false) }
        }

    /**
     * Every shelf one of their tabs really carries right now, as rails.
     * =========================================================================
     * The owner's report of 2026-09-16: *"Moviebox এর প্রতিটা Tab এর যেরকম Catagory এবংকি
     * Catagory এর Sub Catagory থাকলে সেগুলোও সব থাকবে কিন্তু এখনো সব নেওয়া হয় নাই"* — our
     * tabs held the handful of shelves a recipe had been written for, so everything else
     * they file under that tab was simply absent.
     *
     * A recipe cannot fix that by growing: their shelves change (Midnight had sixteen on
     * 2026-09-15 and thirteen on 2026-09-16, Education carries twenty-nine), so a written
     * list is stale the day after it is written. The tab is therefore read from them at the
     * moment it is opened, every shelf of it, in their order — held for ten minutes so that
     * drawing thirteen shelves is one request, not thirteen.
     *
     * Each shelf becomes a rail that pages: the deeplink's own id goes into [Rail.cat],
     * which pages through their ranking endpoint (measured 2026-09-16: twenty rows a page,
     * no repeats, for both `category=` and `categoryType=` shelves). A shelf whose deeplink
     * is one subject's episode list carries no id and holds exactly what their tab page
     * serves — never a guessed query, because their list API accepts an unknown field
     * silently and would answer with the general catalogue under a curated name.
     *
     * The names are theirs with the pictographs removed ([UiText.clean]); [Rail.shelf]
     * keeps their exact spelling so the shelf can still be found in their answer.
     */
    suspend fun shelfRails(tab: Tab): List<Rail> = withContext(Dispatchers.IO) {
        if (tab.srcTab <= 0) return@withContext emptyList()
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        runCatching {
            MovieBoxAdult.ensure()
            tabShelvesCached(mob, tab.srcTab).mapIndexedNotNull { i, shelf ->
                val title = UiText.clean(shelf.title)
                if (title.isBlank()) return@mapIndexedNotNull null
                Rail(
                    // Stable across reloads (their order is stable within a tab) and unique
                    // per tab, so opening a shelf and coming back finds the same rail.
                    id = "src${tab.srcTab}-$i",
                    title = title,
                    shelf = shelf.title,
                    // The kind of card to draw comes from the rows themselves, not the name.
                    subjectType = shelf.types.firstOrNull() ?: 1,
                    srcTab = tab.srcTab,
                    cat = shelf.cat,
                    tab = tab.id,
                    adult = tab.adult,
                    extra = true,
                    groups = shelf.groups.map { g -> RailGroup(UiText.clean(g.title), g.cat) },
                )
            }
        }.getOrElse { emptyList() }
    }

    /** Their filter chips per channel, held for the session — the lists barely change. */
    private val filterRowCache =
        java.util.concurrent.ConcurrentHashMap<Int, List<MovieBoxMobile.FilterRow>>()

    /**
     * The chip rows a catalogue grid of this type may offer, from their own filter page.
     * Films live on their tab 2, series on their tab 5 (measured 2026-09-16); any other
     * type has no filter page of theirs, so it gets no chips rather than guessed ones.
     */
    suspend fun filterRows(subjectType: Int): List<MovieBoxMobile.FilterRow> =
        withContext(Dispatchers.IO) {
            filterRowCache[subjectType]?.let { return@withContext it }
            val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            val tabId = when (subjectType) { 1 -> 2; 2 -> 5; else -> return@withContext emptyList() }
            val rows = runCatching { MovieBoxMobile.filterItems(mob, tabId, subjectType) }
                .getOrElse { emptyList() }
            if (rows.isNotEmpty()) filterRowCache[subjectType] = rows
            rows
        }

    /**
     * One tab page of theirs feeds many rails, so its answer is held for ten minutes —
     * without this, drawing the Midnight tab would fetch the same page thirteen times.
     */
    private val tabShelves = java.util.concurrent.ConcurrentHashMap<Int, Pair<Long, List<MovieBoxMobile.TabShelf>>>()
    private const val TAB_TTL = 10 * 60 * 1000L

    /**
     * Their billboard for one of our tabs: their wide artwork, their names, their order,
     * their rotation speed. Empty when that tab of theirs carries no banner section, and
     * the page then falls back to the top of its first shelf exactly as before.
     */
    data class MbBanner(
        val hit: MbHit?,
        val image: String,
        val name: String,
        val blur: String?,
        /**
         * The size of THIS picture, as their own answer states it.
         *
         * It is kept because the banner's shape is not the same on every tab (measured
         * 2026-09-21: nine of ShortTV's ten slides are 1080x1080 while every other tab's
         * measured 16:9), and a band that draws a square picture into a 16:9 slot cuts its
         * top and bottom off — the owner's own complaint about the ShortTV tab.
         */
        val width: Int = 0,
        val height: Int = 0,
    )

    private val tabBanners = mutableMapOf<Int, Triple<Long, List<MbBanner>, Int>>()

    suspend fun bannersOf(tab: Tab): Pair<List<MbBanner>, Int> = withContext(Dispatchers.IO) {
        if (tab.srcTab <= 0) return@withContext emptyList<MbBanner>() to 0
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList<MbBanner>() to 0
        val mob = r.mobile ?: return@withContext emptyList<MbBanner>() to 0
        val now = System.currentTimeMillis()
        tabBanners[tab.srcTab]?.let { (at, list, every) ->
            if (now - at < TAB_TTL && list.isNotEmpty()) return@withContext list to every
        }
        runCatching {
            MovieBoxAdult.ensure()
            val (banners, every) = MovieBoxMobile.tabBanners(mob, tab.srcTab)
            val made = banners.mapNotNull { b ->
                val sub = b.subject
                val hit = if (sub == null) null else {
                    val arr = org.json.JSONArray().put(sub)
                    hitsFrom(arr).firstOrNull()
                }
                // A banner with no title behind it can only be an advertisement for
                // something we cannot open, so it is not drawn at all.
                if (hit == null) null
                else MbBanner(
                    hit, b.image, b.name.ifBlank { hit.title }, b.blur, b.width, b.height,
                )
            }
            if (made.isNotEmpty()) tabBanners[tab.srcTab] = Triple(now, made, every)
            made to every
        }.getOrElse { emptyList<MbBanner>() to 0 }
    }

    private suspend fun tabShelvesCached(mob: MovieBoxMobile.Cfg, tabId: Int): List<MovieBoxMobile.TabShelf> {
        val now = System.currentTimeMillis()
        tabShelves[tabId]?.let { (at, list) -> if (now - at < TAB_TTL && list.isNotEmpty()) return list }
        val fresh = MovieBoxMobile.tabShelves(mob, tabId)
        if (fresh.isNotEmpty()) tabShelves[tabId] = now to fresh
        return fresh
    }

    /**
     * Clips and Music: their own sections, and not on the home page.
     * =========================================================================
     * The owner's rule, 2026-09-15: the shorts go in a section of their own called Clips,
     * with Music in a section beside it, and neither of them may appear among the home
     * shelves — *"এগুলো Moviebox এর মতো Homepage এ দেখানো যাবে না"*. The recipe therefore
     * marks both `home: false` and names their section numbers here rather than in the APK,
     * so a change of theirs is a deploy.
     *
     * Both are off unless the recipe says otherwise: an older gateway has no `clips` or
     * `music` block and its phones simply have no such sections.
     */
    private fun sectionType(r: Recipe, block: String, fallback: Int): Int {
        val o = r.json.optJSONObject(block) ?: return 0
        if (!o.optBoolean("enabled", false)) return 0
        return o.optInt("subjectType", fallback)
    }

    /**
     * THE SHORTS FEED: THIS VIEWER'S OWN FIRST, THEN THE NEAREST, THEN THE WORLD
     * =========================================================================
     * The owner, twice — 2026-09-17 and again on 2026-09-18 after the test build:
     * *"আমাদের এখনো কিন্তু শর্ট ভিডিওতে অন্য ভাষার শর্টসগুলো আসতেছে এগুলো দেশ অনুযায়ী কাজ করার
     * কথা না বলেন।"*
     *
     * The country filter was already being sent, and it works; what still put foreign
     * shorts in front of him was the order the *screen* asked in — the library's own
     * featured shelves (not country-filtered, measured 96% foreign) were prepended before
     * the local pages. That is now gone from the front, and this walk is the whole order:
     *
     *   stage 0  the viewer's own country, page after page until it runs out
     *   stage 1  the nearest countries that do hold shorts ([MbRegion.neighbours]),
     *            the viewer's own language first inside each page
     *   stage 2  the global section, exactly as before, so the feed never runs dry
     *
     * A page number from the screen is just "give me the next page": the stage, the country
     * and that country's own page are kept here, because the screen cannot know that
     * Bangladesh holds seven shorts and India a hundred and forty. Titles already handed
     * out this session are filtered, so a change of stage cannot repeat a short.
     */
    private val clipsSeen = LinkedHashSet<String>()

    /** Where the shorts walk has got to. Reset whenever the screen asks for page 1. */
    private class ClipsWalk {
        var stage = 0
        var neighbour = 0
        var page = 1
    }

    @Volatile private var clipsWalk = ClipsWalk()

    suspend fun clipsShelf(page: Int = 1): MbPage = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext MbPage(emptyList(), false)
        val mob = r.mobile ?: return@withContext MbPage(emptyList(), false)
        val st = sectionType(r, "clips", 7)
        if (!r.enabled || st <= 0) return@withContext MbPage(emptyList(), false)
        runCatching {
            MovieBoxAdult.ensure()
            if (page <= 1) { clipsSeen.clear(); clipsWalk = ClipsWalk() }
            clipsNextPage(mob, st)
        }.getOrElse { MbPage(emptyList(), false) }
    }

    /** One page of the walk above; walks past an empty country instead of stopping. */
    private suspend fun clipsNextPage(mob: MovieBoxMobile.Cfg, st: Int): MbPage {
        val w = clipsWalk
        val here = MbRegion.countryName()
        val near = MbRegion.neighbours(here)
        val mine = MbRegion.languageCode()

        suspend fun ask(country: String, p: Int): Pair<List<MbHit>, Boolean> {
            val got = MovieBoxMobile.catalogue(
                mob, st, "", p, MovieBoxMobile.PER_PAGE_MAX, country = country,
            )
            val fresh = hitsFrom(got.items)
                .filter { it.subjectId.isBlank() || clipsSeen.add(it.subjectId) }
            return fresh to got.hasMore
        }

        // At most a handful of hops: an empty country is skipped, not returned as "no more".
        var guard = 0
        while (guard++ < 2 + near.size * 2) {
            when {
                w.stage == 0 -> {
                    if (here.isBlank()) { w.stage = 1; w.page = 1; continue }
                    val (hits, more) = ask(here, w.page)
                    if (hits.isEmpty()) { w.stage = 1; w.page = 1; continue }
                    w.page++
                    if (!more) { w.stage = 1; w.page = 1 }
                    // The nearer and the global pages still follow, so there is always more.
                    return MbPage(hits, true)
                }
                w.stage == 1 -> {
                    if (w.neighbour >= near.size) { w.stage = 2; w.page = 1; continue }
                    val (hits, more) = ask(near[w.neighbour], w.page)
                    if (hits.isEmpty()) { w.neighbour++; w.page = 1; continue }
                    w.page++
                    if (!more) { w.neighbour++; w.page = 1 }
                    return MbPage(MbRegion.speakersFirst(hits, mine) { it.language }, true)
                }
                else -> {
                    val (hits, more) = ask("", w.page)
                    w.page++
                    if (hits.isEmpty() && !more) return MbPage(emptyList(), false)
                    return MbPage(MbRegion.speakersFirst(hits, mine) { it.language }, more)
                }
            }
        }
        return MbPage(emptyList(), false)
    }

    /**
     * THE SHORTS THEIR OWN TABS ARE FEATURING (owner, 2026-09-16)
     * =========================================================================
     * *"এখানে কি শুধু বিদেশি টাইটেলেরগুলোই দেখাবে নাকি এখানে আমাদের যতকিছু আছে সেগুলোর দেখাবে না"*
     *
     * A correction of my own earlier answer. Their short-drama section, asked plainly, comes
     * back in *their* default order, and a sample of a hundred titles from it was 96 English
     * and 4 French — from which I told him there were no Indian shorts to show. That was the
     * sample speaking, not the library: their own tab pages carry shelves of short dramas
     * that are entirely Indian (their Hot Short TV shelf, whose own name carries a flame
     * glyph: ten rows, every one `countryName India`,
     * 43 to 53 episodes each, measured 2026-09-16).
     *
     * So the feed starts with the shelves they are featuring themselves, whatever those are
     * on the day — nothing is hard-coded to a country or to a shelf name, because a name of
     * theirs can change overnight — and then continues into the general section as before.
     * A viewer therefore meets what the library is actually promoting first, which today
     * means desi short serials rather than only foreign ones.
     */
    suspend fun clipsFeatured(): List<MbHit> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        val shortType = sectionType(r, "clips", 7)
        if (shortType <= 0) return@withContext emptyList()
        runCatching {
            MovieBoxAdult.ensure()
            val seen = LinkedHashMap<String, MbHit>()
            // Their own tab pages: the ones our tab strip mirrors, home first.
            val tabIds = tabsOf(r.json).map { it.srcTab }.filter { it > 0 }.distinct().take(4)
            for (tabId in tabIds) {
                for (shelf in tabShelvesCached(mob, tabId)) {
                    // A shelf of short dramas and nothing else: mixed shelves belong to the
                    // pages that draw them, not to this feed.
                    if (shelf.types.isEmpty() || shelf.types.any { it != shortType }) continue
                    val rows = hitsFrom(shelf.subjects)
                    // The whole shelf, not the ten its tab page shows: their category pages
                    // hold far more (Hot Short TV holds 52).
                    val all = if (shelf.cat.isNotBlank()) {
                        val out = mutableListOf<MbHit>()
                        var page = 1
                        while (page <= 4) {
                            val p = MovieBoxMobile.ranking(mob, shelf.cat, page, 20)
                            if (p.items.length() == 0) break
                            out.addAll(hitsFrom(p.items))
                            page++
                        }
                        if (out.isEmpty()) rows else out
                    } else rows
                    for (hit in all) if (hit.subjectId.isNotBlank()) seen.putIfAbsent(hit.subjectId, hit)
                }
            }
            seen.values.toList()
        }.getOrElse { emptyList() }
    }

    /**
     * The language editions of one subject, for the watch page's audio picker.
     *
     * Their own `dubs` list and nothing else — the same list the reference app's Audio
     * dropdown shows. Empty when a title has only one edition, which is most of them,
     * and then the page draws no picker at all rather than a list of one.
     */
    suspend fun editionsOf(subjectId: String): List<MovieBoxMobile.Dub> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        runCatching { MovieBoxMobile.dubs(mob, subjectId) }.getOrElse { emptyList() }
    }

    /**
     * Every downloadable file MovieBox lists for one subject (edition), all its episodes and
     * rungs, from one read — so the download sheet can show a whole season's real per-episode
     * sizes with no per-server probing, the way the reference app does (owner, 2026-09-22).
     */
    suspend fun downloadFilesOf(subjectId: String): List<MovieBoxMobile.DownloadFile> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        runCatching { MovieBoxMobile.downloadFiles(mob, subjectId) }.getOrElse { emptyList() }
    }

    /**
     * THE NUMBERS THE REFERENCE APP PRINTS, FROM THE SAME PLACE IT TAKES THEM (owner, 2026-09-24)
     *
     * One edition's whole download catalogue — every episode × every rung with the origin's own
     * byte count and length ([MovieBoxMobile.resourceCatalogue]). This is what a row shows; the file a row
     * downloads is still resolved by [episodeRungsOf], because a listing entry publishes numbers
     * and no usable URL (measured: every entry carries their trailer's address, and no endpoint on
     * either door or on their web door hands the listed copy's own URL out — 60+ names tried,
     * 2026-09-24).
     */
    suspend fun catalogueOf(subjectId: String): List<MovieBoxMobile.CatalogueRung> =
        withContext(Dispatchers.IO) {
            val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            runCatching { MovieBoxMobile.resourceCatalogue(mob, subjectId) }.getOrElse { emptyList() }
        }

    /**
     * A series' seasons with the rungs and per-rung episode counts MovieBox publishes for them —
     * the answer the download sheet lays a season out from (see [MovieBoxMobile.seasonPlansFrom]).
     */
    suspend fun seasonPlansOf(subjectId: String): List<MovieBoxMobile.SeasonPlan> =
        withContext(Dispatchers.IO) {
            val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            runCatching { MovieBoxMobile.seasonPlans(mob, subjectId) }.getOrElse { emptyList() }
        }

    /**
     * ONE EPISODE'S DOWNLOAD LIST — EVERY RUNG THE CATALOGUE PUBLISHES (owner, 2026-09-23)
     *
     * The sheet's own source now. Two asks (the episode-scoped file list and the resource
     * listing), every rung they name, with the sizes and lengths the catalogue states — see
     * [MovieBoxMobile.episodeDownloadRungs] for why the old path could only ever answer with one
     * rung and no size. Since 1.2.24 BOTH doors are asked every time, side by side, and a rung
     * either door names is offered (see the comment in the body for what that fixed).
     */
    /**
     * The web door's download rungs, asked the measured way (owner, 2026-12-12).
     * Fills only rungs the app doors do not name (mergeDoors priority), so no
     * row that already worked changes its file or its numbers. Sizes and
     * lengths are the door's own stated numbers, never a guess.
     */
    private suspend fun webDownloadRungs(
        r: Recipe, subjectId: String, se: Int, ep: Int,
    ): List<MovieBoxMobile.DownloadFile> = withContext(Dispatchers.IO) {
        val out = mutableListOf<MovieBoxMobile.DownloadFile>()
        if (r.base.isBlank()) return@withContext out
        runCatching {
            val ts = System.currentTimeMillis()
            val tok = "$ts,${md5(ts.toString().reversed())}"
            val qs = "subjectId=$subjectId&se=$se&ep=$ep"
            val data = client.newCall(
                Request.Builder().url(r.base + r.downloadPath + "?" + qs)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
                    .header("Accept", "application/json")
                    .header("Referer", "https://videodownloader.site/")
                    .header("x-client-token", tok)
                    .header("x-client-status", "0").build()
            ).execute().use { res ->
                JSONObject(res.body?.string().orEmpty()).optJSONObject("data")
            } ?: return@runCatching
            if (!data.optBoolean("hasResource")) return@runCatching
            val arr = data.optJSONArray("downloads") ?: return@runCatching
            val rows = mutableListOf<JSONObject>()
            for (i in 0 until arr.length()) {
                val st = arr.getJSONObject(i)
                if (st.optString("url").isNotBlank()) rows.add(st)
            }
            // Same file under two quality names: keep the higher name only.
            val bySize = rows.groupBy { it.optString("size") }
                .values.map { g -> g.maxByOrNull { it.optInt("resolution") }!! }
            for (st in bySize) {
                out.add(MovieBoxMobile.DownloadFile(
                    se = se, ep = ep,
                    height = st.optInt("resolution").takeIf { it > 0 },
                    bytes = st.optString("size").toLongOrNull() ?: 0L,
                    url = st.optString("url"),
                    codec = st.optString("codecName").ifBlank { "h264" },
                    vip = st.optBoolean("vipLocked"),
                    resourceId = st.optString("id"),
                    durationSec = st.optInt("duration"),
                    headers = mapOf(
                        "Referer" to "https://movieboxonline.net/",
                        "User-Agent" to "Mozilla/5.0 (Linux; Android 13)",
                    ),
                    kind = "mp4",
                ))
            }
            // The download list sometimes stops at 720 while the play list
            // carries 1080/2160 of the same episode (measured GOT S1E1,
            // owner 2026-12-12): what plays must be downloadable, same files.
            val playData = client.newCall(
                Request.Builder().url(r.base + r.playPath + "?" + qs)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 13)")
                    .header("Accept", "application/json")
                    .header("Referer", "https://videodownloader.site/")
                    .header("x-client-token", tok)
                    .header("x-client-status", "0").build()
            ).execute().use { res ->
                JSONObject(res.body?.string().orEmpty()).optJSONObject("data")
            }
            val streams = playData?.optJSONArray("streams")
            if (streams != null) {
                val have = out.mapNotNull { it.height }.toSet()
                val srows = mutableListOf<JSONObject>()
                for (i in 0 until streams.length()) {
                    val st = streams.getJSONObject(i)
                    if (st.optString("url").isNotBlank()) srows.add(st)
                }
                val bySize = srows.groupBy { it.optString("size") }
                    .values.map { g -> g.maxByOrNull { it.optString("resolutions").toIntOrNull() ?: 0 }!! }
                for (st in bySize) {
                    val h = st.optString("resolutions").toIntOrNull() ?: continue
                    if (h in have) continue
                    out.add(MovieBoxMobile.DownloadFile(
                        se = se, ep = ep, height = h,
                        bytes = st.optString("size").toLongOrNull() ?: 0L,
                        url = st.optString("url"),
                        codec = st.optString("codecName").ifBlank { "h264" },
                        vip = st.optBoolean("vipLocked"),
                        resourceId = st.optString("id"),
                        durationSec = st.optInt("duration"),
                        headers = mapOf(
                            "Referer" to "https://movieboxonline.net/",
                            "User-Agent" to "Mozilla/5.0 (Linux; Android 13)",
                        ),
                        kind = "mp4",
                    ))
                }
            }
        }
        out
    }

    suspend fun episodeRungsOf(
        subjectId: String, se: Int, ep: Int,
        /** The rungs the season itself publishes, so a missing one can be looked for elsewhere. */
        wantRungs: List<Int> = emptyList(),
        /** Their detail-page path, for the web door's Referer. Empty when we do not know it. */
        detailPath: String = "",
    ): List<MovieBoxMobile.DownloadFile> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        /*
         * BOTH DOORS, ALWAYS, AT THE SAME TIME (owner, 2026-09-23)
         * -----------------------------------------------------------------------------------------
         * The TV door used to be asked only when the phone door came back completely empty. That
         * gate is why his 480P row read "Not available": for a series episode the phone door does
         * answer — just with nothing this sheet could use — and one non-empty rung from it was
         * enough to keep the door that HAS the rest of the rungs shut. Measured on his own phone
         * (diagnostics, 286 rows, 2026-09-22/23): the app door reports `streams 0` for series
         * episodes while the TV door reports 2 to 3 for the very same episode; measured from this
         * sandbox and from a Dhaka residential line the TV door answers `code 0` with the whole
         * `resources[]` family and the DASH manifest.
         *
         * They cost one round trip together instead of two in sequence, and a rung is offered when
         * EITHER door names it. No door is ever allowed to remove a rung another one found.
         */
        val (phone, tv) = coroutineScope {
            val a = async {
                runCatching { MovieBoxMobile.episodeDownloadRungs(mob, subjectId, se, ep) }
                    .getOrElse { emptyList() }
            }
            val b = async {
                r.tv?.let {
                    runCatching { MovieBoxMobile.episodeDownloadRungs(it, subjectId, se, ep) }
                        .getOrElse { emptyList() }
                }.orEmpty()
            }
            a.await() to b.await()
        }
        val app = MovieBoxMobile.mergeDoors(phone, tv)
        // Web door always asked too (owner 2026-12-12): it carries rungs the catalogue tabs miss.
        /*
         * THE WEB DOOR IS NOT ASKED ANY MORE (owner, 2026-09-24)
         * -------------------------------------------------------------------------------------
         * *"আপনি web door নাকি কি যেনো web পথে যাচ্ছেন এতে করে ভুল হবে না তো"* — a fair worry, and
         * the measurement settles it: their web catalogue is SMALLER than their app's (Game of
         * Thrones is in the app and not on the site), and `{web}/subject/download` answered
         * `hasResource:false` with an empty `downloads[]` for every title tried — a film that
         * their app door hands over in full, and an episode, from a US line AND from the owner's
         * own Bangladeshi residential line, 2026-09-24. So the web door can add nothing but a
         * wrong-sized row, and no number in this app comes from it. Their APP door is the one
         * source: same signature key, same client-info, same User-Agent their APK sends.
         */
        val webRaw = runCatching { webDownloadRungs(r, subjectId, se, ep) }.getOrElse { emptyList() }
        // Wrong-file guard (owner, 2026-12-12): a web rung whose stated length
        // grossly disagrees with the length the app doors state for this same
        // episode is not this episode's file and is dropped, never offered.
        val knownDur = app.firstOrNull { it.durationSec > 0 }?.durationSec ?: 0
        val web = if (knownDur > 0) webRaw.filter { f ->
            f.durationSec <= 0 || kotlin.math.abs(f.durationSec - knownDur) <= knownDur / 10 + 60
        } else webRaw
        val all = MovieBoxMobile.mergeDoors(app, web)
        diag(
            if (all.isEmpty()) "dl-none" else "dl", "app", subjectId, "", se, ep, all.size, started,
            "rungs=" + rungLine(all) + " phone=" + phone.size + " tv=" + tv.size + " web=" + web.size,
        )
        all
    }

    /** `480mp4,720dash,1080dash` — what a download answer really holds, for the diagnostics line. */
    private fun rungLine(files: List<MovieBoxMobile.DownloadFile>): String =
        files.sortedBy { it.height ?: 0 }
            .joinToString(",") { (it.height ?: 0).toString() + it.kind + (if (it.bytes > 0) "+size" else "") }
            .ifBlank { "none" }

    /**
     * One episode's downloadable files, resolved the same way the player resolves it, for a series
     * whose subject answer carries no per-episode files (owner's Neagley, 2026-09-22).
     *
     * Since 2026-09-23 this is the DEEPER of the two paths: the sheet fills its rows from
     * [episodeRungsOf] (two asks, the catalogue's own sizes) and comes here only when a rung the
     * viewer actually chose has no file in that answer — the last thing before telling them it
     * cannot be taken. Both answers are folded together so a rung named by either one is offered.
     */
    suspend fun episodeFilesOf(
        subjectId: String, se: Int, ep: Int, expectMin: Int? = null,
    ): List<MovieBoxMobile.DownloadFile> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        val listed = runCatching { MovieBoxMobile.episodeDownloadRungs(mob, subjectId, se, ep) }
            .getOrElse { emptyList() }
        val phone = runCatching { MovieBoxMobile.episodeDownloadFiles(mob, subjectId, se, ep, expectMin) }
            .getOrElse { emptyList() }
        val both = MovieBoxMobile.mergeRungs(listed, phone)
        if (both.isNotEmpty()) return@withContext both
        // The TV front door is a second, independent answer for the same episode and has carried
        // files for titles the phone door would not answer at all (see Recipe.tv).
        val tv = r.tv ?: return@withContext emptyList()
        val tvListed = runCatching { MovieBoxMobile.episodeDownloadRungs(tv, subjectId, se, ep) }
            .getOrElse { emptyList() }
        val tvPhone = runCatching { MovieBoxMobile.episodeDownloadFiles(tv, subjectId, se, ep, expectMin) }
            .getOrElse { emptyList() }
        MovieBoxMobile.mergeRungs(tvListed, tvPhone)
    }

    /** What a file really weighs, measured on the file itself. 0 when the CDN does not say. */
    suspend fun measuredBytes(url: String, headers: Map<String, String>): Long =
        MovieBoxMobile.fileBytes(url, headers)

    /** The playable shorts of one subject, in their order. Empty on any failure. */
    suspend fun clipsOf(subjectId: String, page: Int = 1): List<MovieBoxMobile.Clip> =
        withContext(Dispatchers.IO) {
            val r = recipe() ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            if (!r.enabled || sectionType(r, "clips", 7) <= 0) return@withContext emptyList()
            runCatching { MovieBoxMobile.shorts(mob, subjectId, page) }.getOrElse { emptyList() }
        }

    /**
     * The language editions of one subject, for the Clips audio menu. MovieBox keeps a
     * dubbed short as its own subject (measured 2026-09-16: Where is Home [Kannada] lists
     * `Original Audio` + `Bengali dub` with the Bengali edition's own id), so switching
     * audio in the feed means asking this and loading the sibling's same episode.
     */
    suspend fun dubsOf(subjectId: String): List<MovieBoxMobile.Dub> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled) return@withContext emptyList()
        runCatching { MovieBoxMobile.dubs(mob, subjectId) }.getOrElse { emptyList() }
    }

    /**
     * Their own most-searched titles — what their search page opens on.
     *
     * With the older sources off (see [Sources]) the search page had nothing to show before
     * a key was pressed but a TMDB trending list, which is the mixing the owner asked to
     * stop. This is the origin's own list, so an idle search page belongs to the same
     * library as everything the viewer can actually play.
     */
    suspend fun topSearched(): List<MbHit> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled) return@withContext emptyList()
        runCatching {
            MovieBoxAdult.ensure()
            hitsFrom(MovieBoxMobile.searchRank(mob))
        }.getOrElse { emptyList() }
    }

    /** [topSearched], kept apart by their own lists: `everyoneSearch`, `movie`, `tv`. */
    suspend fun topSearchedByList(): Map<String, List<MbHit>> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyMap()
        val mob = r.mobile ?: return@withContext emptyMap()
        if (!r.enabled) return@withContext emptyMap()
        runCatching {
            MovieBoxAdult.ensure()
            MovieBoxMobile.searchRankByList(mob).mapValues { (_, v) -> hitsFrom(v) }
        }.getOrElse { emptyMap() }
    }

    /** One page of the music section, or empty when it is off. */
    suspend fun musicShelf(page: Int = 1): MbPage = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext MbPage(emptyList(), false)
        val mob = r.mobile ?: return@withContext MbPage(emptyList(), false)
        val st = sectionType(r, "music", 6)
        if (!r.enabled || st <= 0) return@withContext MbPage(emptyList(), false)
        runCatching {
            MovieBoxAdult.ensure()
            val p = MovieBoxMobile.catalogue(mob, st, "", page, MovieBoxMobile.PER_PAGE_MAX)
            MbPage(hitsFrom(p.items), p.hasMore)
        }.getOrElse { MbPage(emptyList(), false) }
    }

    /**
     * Their music channel as a tab, so the music section can be built from their own
     * shelves rather than from one flat list.
     *
     * Their music tab (operateTabId 4, measured 2026-09-16) carries eight named shelves:
     * two chart shelves that page through their ranking endpoint (Most-Watched Music
     * Videos, Most-Watched Mix Videos) and six curated ones of twenty rows each
     * (Trending Music Videos in India, Evergreen Bollywood Hits, Trending Desi Hits,
     * Trending Pop Hits, Trending HipHop Hits, Trending Rock Hits). The id comes from the
     * recipe so a renumbering on their side is a deploy, not a release.
     */
    private fun musicTab(r: Recipe): Tab? {
        val o = r.json.optJSONObject("music") ?: return null
        if (!o.optBoolean("enabled", false)) return null
        val src = o.optInt("srcTab", 0)
        if (src <= 0) return null
        return Tab(id = "music", title = o.optString("title").ifBlank { "Music" }, srcTab = src)
    }

    /** Their music shelves, live — the same machinery a home tab uses. */
    suspend fun musicShelves(): List<Rail> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val tab = musicTab(r) ?: return@withContext emptyList()
        shelfRails(tab)
    }

    /**
     * The genres their own music channel offers, for the chip row.
     *
     * From their filter page for that channel (`filter-items?tabId=4`), so the words are
     * theirs: Afrobeats, Gospel, Amapiano, Hip Hop & Rap, R&B, Electronic, Reggae,
     * Folk & Country, Pop, Punjabi, Bhangra, Bollywood, Ghazal, Sufi, Qawwali
     * (measured 2026-09-16). Empty when they answer nothing — the row then draws nothing
     * rather than a list we made up.
     */
    suspend fun musicGenres(): List<String> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        val st = sectionType(r, "music", 6)
        val tabId = musicTab(r)?.srcTab ?: 0
        if (st <= 0 || tabId <= 0) return@withContext emptyList()
        runCatching {
            MovieBoxMobile.filterItems(mob, tabId, st)
                .firstOrNull { it.type.equals("genre", true) }
                ?.vals.orEmpty()
                .filter { it.isNotBlank() && !it.equals("All", true) }
        }.getOrElse { emptyList() }
    }

    /** One page of one music genre, straight from their music section. */
    suspend fun musicGenre(genre: String, page: Int = 1): MbPage = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext MbPage(emptyList(), false)
        val mob = r.mobile ?: return@withContext MbPage(emptyList(), false)
        val st = sectionType(r, "music", 6)
        if (!r.enabled || st <= 0) return@withContext MbPage(emptyList(), false)
        runCatching {
            MovieBoxAdult.ensure()
            val p = MovieBoxMobile.catalogue(mob, st, genre, page, MovieBoxMobile.PER_PAGE_MAX)
            MbPage(hitsFrom(p.items), p.hasMore)
        }.getOrElse { MbPage(emptyList(), false) }
    }

    /**
     * A search of the music section alone — the owner's rule of 2026-09-16: *"Music এর
     * সার্চ সিস্টেম সম্পূর্ণ আলাদা হবে"*.
     *
     * Separate, but not a second search engine: it is their own search, with everything
     * that is not a music row dropped here. Their endpoint cannot do that filtering —
     * measured 2026-09-16, it ignores `subjectType` entirely and answers `tabId: 4` with
     * nothing — so the pages are walked and the music rows kept. Their search puts three
     * or four music rows in the first three pages of a music query, so a few pages are
     * read rather than one; the walk stops early the moment a page comes back short.
     */
    /**
     * A music search that is really a music search (owner, 2026-09-16).
     *
     * It used to ask an unnarrowed search and then keep only the rows that happened to be
     * songs — five pages of films to find three tracks, and for most queries nothing at
     * all. Their search takes a tab NAME (measured: `tabId: "Music"` answers twenty
     * subjectType-6 rows for "arijit singh", and pages on properly: three pages, sixty
     * songs, no repeats), so that is what this asks for now.
     *
     * The section filter stays as a belt: a row that is not a song does not enter a music
     * screen even if their tab ever answers with one.
     */
    suspend fun musicSearch(query: String, pages: Int = 3): List<MbHit> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        val st = sectionType(r, "music", 6)
        if (!r.enabled || st <= 0 || query.isBlank()) return@withContext emptyList()
        runCatching {
            MovieBoxAdult.ensure()
            val out = mutableListOf<MbHit>()
            val seen = mutableSetOf<String>()
            for (page in 1..pages.coerceAtLeast(1)) {
                val items = MovieBoxMobile.searchItems(
                    mob, query, MovieBoxMobile.PER_PAGE_MAX, page, "Music",
                )
                if (items.length() == 0) break
                var fresh = 0
                for (h in hitsFrom(items)) {
                    if (h.subjectType == st && seen.add(h.subjectId)) { out.add(h); fresh++ }
                }
                // Their `pager.hasMore` is not to be trusted here (measured: it says false
                // while page two still brings twenty new songs), so paging stops when a page
                // brings nothing new instead.
                if (fresh == 0) break
            }
            out
        }.getOrElse { emptyList() }
    }

    /**
     * THE ORIGIN'S SUBJECT FOR A TITLE WE ONLY KNOW BY NAME (2026-11-06)
     * -----------------------------------------------------------------------------
     * The same search-and-match the player runs when it has no subject to ask for
     * ([resolveViaAppApi]'s title path), exposed for the screens that need the
     * identity without playing anything: the title page's editions and "For you"
     * both gave up silently when the opened card carried no subject and the
     * registry had never seen the title - which is exactly how a page opened from
     * the home hero differs from one opened from search, where every card carries
     * its subject. One door for every path in: the match is the player's own first
     * variant, so what the page finds is the copy the player would have played.
     */
    suspend fun subjectByTitle(
        type: String, title: String, year: String?, originalTitle: String? = null,
    ): String? = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext null
        if (!r.enabled || title.isBlank()) return@withContext null
        val mob = r.mobile ?: return@withContext null
        runCatching {
            val items = MovieBoxMobile.searchItems(mob, cleanTitle(title))
            if (items.length() == 0) null
            else variants(items, title, year, type, null, null, originalTitle)
                .firstOrNull()?.subjectId
        }.getOrNull()
    }

    /**
     * More like this, for a title that exists only in the origin library.
     * =========================================================================
     * The owner's report, 2026-09-15: *"এখানে এখনো কিন্তু More Like This এইখানে কাজ করে না
     * যেমনটা হওয়ার কথা যে সেই ভিডিও অনুযায়ী সঠিকগুলো এখানে দেখাবে"* — the row is empty, or
     * holds titles with nothing in common.
     *
     * The reason is that the row was TMDB's `recommendations` and `similar` lists, and a
     * title TMDB has never heard of has neither. So for those titles the row is built from
     * the library the title itself came from, out of the two facts it publishes about it:
     * its own genre and its own country, asked for in their own ordering. That is a real
     * "like this" — same kind of thing, same place it came from — and it needs nothing we do
     * not already have.
     *
     * The title itself is excluded, and so is every other edition of it: a viewer looking
     * at Toxic does not want a row of Toxic [Hindi], Toxic [Tamil], Toxic [Bengali].
     */
    suspend fun moreLikeThis(
        subjectId: String, type: String, genres: List<String>, country: String?,
        title: String = "", limit: Int = 18,
    ): List<MbHit> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled) return@withContext emptyList()
        val st = if (type == "tv") 2 else 1
        val genre = genres.firstOrNull { it.isNotBlank() }.orEmpty()
        runCatching {
            MovieBoxAdult.ensure()
            val out = mutableListOf<MbHit>()
            val seen = mutableSetOf(subjectId)
            val ownKey = MovieBoxCards.norm(MovieBoxCards.plainTitle(title))
            // Their genre AND their country first, because that is the closest thing they
            // publish to "like this"; then the genre alone, so a country with few titles
            // still fills the row rather than showing three cards.
            val asks = listOf(
                Triple(genre, country.orEmpty(), 1),
                Triple(genre, "", 1),
                Triple(genre, "", 2),
            )
            for ((g, c, page) in asks) {
                if (out.size >= limit) break
                val p = MovieBoxMobile.catalogue(mob, st, g, page, MovieBoxMobile.PER_PAGE_MAX, c, "", "ForYou")
                for (h in hitsFrom(p.items)) {
                    if (out.size >= limit) break
                    if (!seen.add(h.subjectId)) continue
                    if (ownKey.isNotEmpty() &&
                        MovieBoxCards.norm(MovieBoxCards.plainTitle(h.title)) == ownKey) continue
                    out.add(h)
                }
            }
            out
        }.getOrElse { emptyList() }
    }

    /** True when the recipe offers that section at all, so the bar can leave it out. */
    suspend fun hasClips(): Boolean = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext false
        r.enabled && r.mobile != null && sectionType(r, "clips", 7) > 0
    }

    suspend fun hasMusic(): Boolean = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext false
        r.enabled && r.mobile != null && sectionType(r, "music", 6) > 0
    }

    /** Guest JWT, minted once a day and shared by resolve() and catalogueSearch(). */
    private fun guestJwt(r: Recipe): String? {
        val now = System.currentTimeMillis()
        jwtCache?.takeIf { now - jwtAt < JWT_TTL }?.let { return it }
        val tok = clientToken()
        val jwt = runCatching {
            client.newCall(
                Request.Builder().url(r.base + r.authPath)
                    .header("User-Agent", r.ua).header("Referer", r.authReferer)
                    .header("X-Client-Token", tok).header("Accept", "application/json").build()
            ).execute().use { res ->
                res.headers.values("set-cookie").firstNotNullOfOrNull { c ->
                    Regex("${r.cookieName}=([A-Za-z0-9_.\\-]+)").find(c)?.groupValues?.get(1)
                } ?: jar.loadForRequest(
                    HttpUrl.Builder().scheme("https").host("movie-box.co").build()
                ).firstOrNull { it.name == r.cookieName }?.value
            }
        }.getOrNull()
        if (jwt != null) { jwtCache = jwt; jwtAt = now }
        return jwt
    }

    /**
     * THE WEB DOOR'S OWN DOWNLOAD LIST — A THIRD CHANCE AT A RUNG (owner, 2026-09-23)
     * -----------------------------------------------------------------------------------------
     * Their web front end has a route the app side does not: `{base}/subject/download?subjectId=
     * &se=&ep=`, which answers with `downloads[]` (plus `captions[]`, `freeNum`, `hasResource`).
     * Verified to exist and to answer `code:0` from this sandbox on 2026-09-23 — but with
     * `hasResource:false` and an EMPTY `downloads[]`, because the origin refuses resources to every
     * egress except a real handset (every mobile content call answers 406 the same way, even from
     * the owner's own Bangladeshi residential line).
     *
     * So this is asked only when the app door has not produced every rung the season publishes, and
     * what it answers is read defensively: a URL from whichever of their usual keys carries it, a
     * rung from the resolution, and a size only when it is a plausible byte count for a film
     * (`minBytes` floor). An entry that does not yield a URL and a rung is ignored. Nothing here can
     * invent a number: a size read in the wrong unit falls under the floor and is dropped, and the
     * row then shows no size rather than a wrong one.
     */
    private suspend fun webDownloadRungs(
        subjectId: String, detailPath: String, se: Int, ep: Int,
    ): List<MovieBoxMobile.DownloadFile> = withContext(Dispatchers.IO) {
        val r = recipe()?.takeIf { it.enabled } ?: return@withContext emptyList()
        if (r.base.isBlank() || r.downloadPath.isBlank()) return@withContext emptyList()
        val minBytes = r.mobile?.minBytes ?: 3_000_000L
        val jwt = guestJwt(r) ?: return@withContext emptyList()
        val referer = if (detailPath.isBlank()) r.authReferer else r.refererTemplate
            .replace("{detailPath}", detailPath).replace("{subjectId}", subjectId)
        val qs = "subjectId=$subjectId&se=$se&ep=$ep"
        val data = runCatching {
            client.newCall(
                Request.Builder().url(r.base + r.downloadPath + "?" + qs)
                    .header("User-Agent", r.ua).header("Accept", "application/json")
                    .header("Authorization", "Bearer $jwt").header("Referer", referer)
                    .header("x-request-lang", "en").header("x-vip-restrict", "1").build()
            ).execute().use { res -> JSONObject(res.body.string()).optJSONObject("data") }
        }.getOrNull() ?: return@withContext emptyList()
        MovieBoxMobile.webDownloadsFrom(
            data = data, se = se, ep = ep, minBytes = minBytes,
            userAgent = r.ua, referer = referer,
            rejectUrlParts = r.mobile?.rejectUrlParts.orEmpty(),
        )
    }
}