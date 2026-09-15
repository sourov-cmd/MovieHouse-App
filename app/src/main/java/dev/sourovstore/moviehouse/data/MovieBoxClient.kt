package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.BuildConfig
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
        val refererTemplate get() = json.optJSONObject("play")?.optString("refererTemplate").orEmpty()
        val hdHeader get() = json.optJSONObject("hd")?.optString("header") ?: "X-MB-Token"

        /**
         * MovieBox's own app API, which is the only path that still carries video.
         * Absent on an older recipe, in which case nothing changes and the web path
         * below is all there is.
         */
        val mobile: MovieBoxMobile.Cfg?
            get() = json.optJSONObject("mobile")?.let { MovieBoxMobile.Cfg(it) }?.takeIf { it.usable }
    }

    @Volatile private var cached: Recipe? = null
    @Volatile private var cachedAt = 0L
    private const val RECIPE_TTL = 6 * 60 * 60 * 1000L

    /**
     * The last recipe this phone has seen, on disk.
     *
     * The recipe used to live in memory alone, and that one fact produced two of the
     * owner's 2026-09-15 reports: every cold start drew the legacy home for a moment
     * (layout is null until the network answers, and null means "draw the old page"),
     * and an offline phone showed the old home outright. The shape of home must not
     * depend on the network having answered *this* run, so the recipe is written here
     * every time it is fetched and read back before the first frame needs it.
     */
    @Volatile private var diskFile: java.io.File? = null

    /** Wired from Application.onCreate, before any UI asks for the layout. */
    fun init(ctx: android.content.Context) {
        diskFile = java.io.File(ctx.filesDir, "mb-recipe.json")
    }

    private fun diskRead(): Pair<JSONObject, Long>? = runCatching {
        val f = diskFile ?: return null
        if (!f.exists()) return null
        val j = JSONObject(f.readText())
        val at = j.optLong("_fetchedAt")
        j.remove("_fetchedAt")
        j to at
    }.getOrNull()

    private fun diskWrite(j: JSONObject, at: Long) {
        runCatching {
            val f = diskFile ?: return
            // A copy so the cached object never carries the private field.
            val copy = JSONObject(j.toString()).put("_fetchedAt", at)
            val tmp = java.io.File(f.parentFile, f.name + ".tmp")
            tmp.writeText(copy.toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private fun recipe(): Recipe? {
        val now = System.currentTimeMillis()
        cached?.let { if (now - cachedAt < RECIPE_TTL) return it }
        // A fresh-enough copy on disk serves a cold start without a network round trip.
        if (cached == null) diskRead()?.let { (j, at) ->
            if (now - at < RECIPE_TTL) {
                val r = Recipe(j); cached = r; cachedAt = at; return r
            }
        }
        val fetched = runCatching {
            val req = Request.Builder()
                .url(BuildConfig.API_BASE + "/v1/mb-recipe")
                .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
                .build()
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                val j = JSONObject(r.body?.string().orEmpty())
                // A recipe from the future is refused rather than half-understood.
                // 5 is the generation that carries origin tabs (`tabs[].origin`); the
                // gateway only sends it to a build that asks for it by User-Agent.
                if (j.optInt("version") > 5) return@runCatching null
                diskWrite(j, now)
                Recipe(j).also { cached = it; cachedAt = now }
            }
        }.getOrNull()
        if (fetched != null) return fetched
        // Offline, or the gateway did not answer: the last-known recipe, whatever its
        // age. A stale shape of home is the same home the viewer saw yesterday; the
        // legacy page coming back because the network blinked is a regression.
        cached?.let { return it }
        return diskRead()?.let { (j, at) -> Recipe(j).also { cached = it; cachedAt = at } }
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
    internal fun detailPathOf(o: JSONObject): String {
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
    ): List<PlaySource> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        if (!r.enabled) return@withContext emptyList()

        // MovieBox's app API first, because the web one below no longer returns any
        // video at all (measured 2026-09-11: hasResource:false on every title, and
        // their own web bundle has no play route left). The web path stays exactly
        // where it was, as the fallback: if MovieBox ever restores it, or if the app
        // API changes shape, the viewer still gets whatever the other one can find.
        val mob = r.mobile
        if (mob != null) {
            val viaApp = runCatching {
                resolveViaAppApi(
                    mob, type, title, year, season, episode, startIndex, knownSubjectId,
                    expectMin, originalTitle,
                )
            }.getOrElse { emptyList() }
            if (viaApp.isNotEmpty()) return@withContext viaApp
        }
        resolveViaWeb(r, type, title, year, season, episode, startIndex, knownSubjectId, knownDetailPath)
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
    ): List<PlaySource> {
        val started = System.currentTimeMillis()
        val out = mutableListOf<PlaySource>()
        val targets = mutableListOf<Pair<String, String>>()      // subjectId to label

        if (!knownSubjectId.isNullOrBlank()) {
            targets.add(knownSubjectId to (langTag(title) ?: "Original"))
        } else if (title.isNotBlank()) {
            val items = MovieBoxMobile.searchItems(cfg, cleanTitle(title))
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
            val dubCall = async {
                runCatching { MovieBoxMobile.dubs(cfg, primary) }.getOrElse { emptyList() }
            }
            val firstCall = async {
                sourcesSeasonMapped(cfg, primary, se, ep, targets.first().second, 1, expectMin)
            }
            val dubs = dubCall.await()
            for (d in dubs) {
                if (targets.none { it.first == d.subjectId }) targets.add(d.subjectId to d.name)
            }
            // The label MovieBox itself gives the edition beats one guessed from a title.
            dubs.firstOrNull { it.subjectId == primary }?.let { targets[0] = primary to it.name }
            val rest = targets.drop(1).take((cfg.maxVariants - 1).coerceAtLeast(0))
            val restCalls = rest.map { (sid, label) ->
                async {
                    runCatching { sourcesSeasonMapped(cfg, sid, se, ep, label, 1, expectMin) }
                        .getOrElse { emptyList() }
                }
            }
            val all = mutableListOf<PlaySource>()
            all.addAll(firstCall.await())
            restCalls.forEach { all.addAll(it.await()) }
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

    /**
     * [MovieBoxMobile.sources], but resilient to MovieBox's own season numbering.
     *
     * Measured 2026-09-16: some series exist on their side under season numbers that
     * match nothing anyone else uses. `season-info` for Heart Beat [Tamil] declares
     * only se=2 (100 eps) and se=3 (28 eps) — there is no season 1 at all — and Asur
     * keeps one stray episode in se=1 with the real run in se=2. Asking with our
     * season number gets an empty answer, which is exactly the "episode 1 plays,
     * episode 2 does not" and "season 2 does not play" the owner reported.
     *
     * So: ask exactly as before first — 12 of 14 sampled series answer correctly and
     * pay nothing extra. Only when a series answer comes back empty is `season-info`
     * consulted, and the request retried with the season MovieBox itself declares:
     * the requested season if declared, else the Nth declared season for our Nth
     * (ordinal mapping), else the only season that has enough episodes. Every retry
     * still goes through the same identity/decoy/duration gates as the first ask, so
     * nothing wrongly-labelled can slip in through this path.
     */
    private suspend fun sourcesSeasonMapped(
        cfg: MovieBoxMobile.Cfg, subjectId: String, se: Int, ep: Int, label: String,
        startIndex: Int, expectMin: Int?,
    ): List<PlaySource> {
        val direct = MovieBoxMobile.sources(cfg, subjectId, se, ep, label, startIndex, expectMin)
        if (direct.isNotEmpty() || se <= 0) return direct
        val declared = runCatching { MovieBoxMobile.seasons(cfg, subjectId) }.getOrElse { emptyMap() }
        if (declared.isEmpty()) return direct
        val ordered = declared.keys.sorted()
        val mapped = when {
            // Declared with room for this episode: the empty answer was real, not a
            // numbering problem. (Asur declares se=1 with maxEp=1, so its se=1 ep=2
            // must NOT stop here — the run continues in se=2.)
            (declared[se] ?: 0) >= ep -> se
            // Our Nth season = their Nth declared season (Heart Beat: our 1 = their 2).
            se in 1..ordered.size && (declared[ordered[se - 1]] ?: 0) >= ep -> ordered[se - 1]
            // Last resort: the earliest declared season that even has this episode.
            else -> ordered.firstOrNull { (declared[it] ?: 0) >= ep } ?: return direct
        }
        if (mapped == se) return direct
        // The episode must exist in the mapped season, or this is not that episode.
        if (ep > (declared[mapped] ?: 0)) return direct
        return MovieBoxMobile.sources(cfg, subjectId, mapped, ep, label, startIndex, expectMin)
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
                    .header("X-App-Version", BuildConfig.VERSION_CODE.toString())
                    .build()
            ).execute().close()
        }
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
                if (!data.optBoolean("hasResource")) continue

                // A country name is not a language, so an untagged edition is "Original".
                val lang = v.lang ?: "Original"
                val subs = v.subtitles.size
                val why = lang + if (subs > 0) " · $subs subtitle languages" else ""

                val dash = data.optJSONArray("dash")
                for (i in 0 until (dash?.length() ?: 0)) {
                    val d = dash!!.getJSONObject(i)
                    val url = d.optString("url"); if (url.isBlank()) continue
                    val h = d.optString("resolutions").split(",").firstOrNull().orEmpty()
                    out.add(PlaySource(
                        id = "moviebox:${v.subjectId}:$se:$ep:dash:$h",
                        provider = "Server ${n++}", label = why, quality = h + "p",
                        type = "dash", url = url,
                        // The whole signCookie unlocks the HD representations.
                        headers = mapOf(r.hdHeader to d.optString("signCookie"),
                                        "Referer" to referer, "User-Agent" to r.ua),
                        codec = d.optString("codecName").ifBlank { "hevc" },
                        height = h.toIntOrNull(), why = why, origin = true,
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
    suspend fun captionsFor(source: PlaySource): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (!source.origin) return@withContext emptyList()
        val key = originKey(source.id) ?: return@withContext emptyList()
        val cfg = recipe()?.takeIf { it.enabled }?.mobile ?: return@withContext emptyList()
        val rid = MovieBoxMobile.resourceId(key.subjectId, key.se, key.ep)
            ?: return@withContext emptyList()
        runCatching { MovieBoxMobile.captions(cfg, key.subjectId, rid, key.se, key.ep) }
            .getOrElse { emptyList() }
    }

    /** Which subject and episode a source of ours came from, read back out of its id. */
    internal data class OriginKey(val subjectId: String, val se: Int, val ep: Int)

    internal fun originKey(id: String): OriginKey? {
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
    suspend fun catalogueSearch(query: String, perPage: Int = 20): List<MbHit> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<MbHit>()
            val r = recipe() ?: return@withContext out
            if (!r.enabled || r.base.isBlank() || query.isBlank()) return@withContext out

            runCatching {
                // The app API answers search as well, and it is the one MovieBox keeps
                // current, so it is asked first and the web path is the fallback.
                val mob = r.mobile
                val appItems = if (mob != null) MovieBoxMobile.searchItems(mob, query, perPage) else null
                if (appItems != null && appItems.length() > 0) {
                    out.addAll(hitsFrom(appItems))
                    return@runCatching
                }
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

    /** One shape of search row, whichever MovieBox tier answered. */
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
            val cover = o.optJSONObject("cover")?.optString("url").orEmpty()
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
                    type = if (st == 2) "tv" else "movie",
                    rating = o.optString("imdbRatingValue").toDoubleOrNull(),
                    overview = o.optString("description").ifBlank { null },
                    genres = o.optString("genre").split(",")
                        .map { g -> g.trim() }.filter { g -> g.isNotEmpty() },
                    country = o.optString("countryName").ifBlank { null },
                    restrictKid = o.optInt("restrictKid", 0) == 1,
                    contentRating = o.optString("contentRating").ifBlank { null },
                    hasResource = o.optBoolean("hasResource", true),
                    subjectType = st,
                    kind = MbIdentity.kindOf(st),
                    seasons = o.optInt("seNum", 0),
                    cam = o.optBoolean("isCam", false),
                    durationSeconds = o.optInt("durationSeconds", 0),
                    corner = o.optString("corner").ifBlank { null },
                )
            )
        }
        return out
    }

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
        /** What that section number means, so a screen never has to read the number. */
        val kind: MbIdentity.Kind = MbIdentity.Kind.FILM,
        /** Seasons they list; 0 when they publish none. */
        val seasons: Int = 0,
        val cam: Boolean = false,
        val durationSeconds: Int = 0,
        /** Their own language mark for the card face — "Hindi", "Bengali" — or null. */
        val corner: String? = null,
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
    )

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
         * The origin's own tab number, when this tab mirrors one of theirs (recipe v5).
         * A tab that carries one opens on the origin's own curated layout for that tab —
         * fetched live by the handset via `tab-operating`, so their day's arrangement is
         * ours the same day — with our recipe rails appended under it. 0 means the tab is
         * entirely our own rails, exactly as v4 drew it.
         */
        val originTab: Int = 0,
        /** True for the 18+ tab: origin blocks fetched as adult, same three locks as ever. */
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
            out.add(Tab(id, title, o.optInt("origin", 0), o.optBoolean("adult", false)))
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
    suspend fun detailOf(subjectId: String): MovieBoxMobile.Detail? = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext null
        val mob = r.mobile ?: return@withContext null
        if (!r.enabled || subjectId.isBlank()) return@withContext null
        runCatching { MovieBoxMobile.detail(mob, subjectId) }.getOrNull()
    }

    /** Every language edition of one subject, original audio first. Empty on any failure. */
    suspend fun dubsOf(subjectId: String): List<MovieBoxMobile.Dub> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled || subjectId.isBlank()) return@withContext emptyList()
        runCatching { MovieBoxMobile.dubs(mob, subjectId) }.getOrElse { emptyList() }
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
        runCatching { MovieBoxMobile.seasons(mob, subjectId) }.getOrElse { emptyMap() }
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
                val p = MovieBoxMobile.catalogue(
                    mob, rail.subjectType, rail.genre, page, perPage, rail.country,
                    rail.classify, rail.sort, rail.year,
                )
                MbPage(hitsFrom(p.items), p.hasMore)
            }.getOrElse { MbPage(emptyList(), false) }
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

    /** One page of the shorts catalogue, or empty when the section is off. */
    suspend fun clipsShelf(page: Int = 1): MbPage = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext MbPage(emptyList(), false)
        val mob = r.mobile ?: return@withContext MbPage(emptyList(), false)
        val st = sectionType(r, "clips", 7)
        if (!r.enabled || st <= 0) return@withContext MbPage(emptyList(), false)
        runCatching {
            MovieBoxAdult.ensure()
            val p = MovieBoxMobile.catalogue(mob, st, "", page, MovieBoxMobile.PER_PAGE_MAX)
            MbPage(hitsFrom(p.items), p.hasMore)
        }.getOrElse { MbPage(emptyList(), false) }
    }

    /** One page of one subject's shorts, with the origin's own episode total. */
    suspend fun clipsOf(subjectId: String, page: Int = 1, perPage: Int = 20): MovieBoxMobile.ShortsPage =
        withContext(Dispatchers.IO) {
            val empty = MovieBoxMobile.ShortsPage(emptyList(), 0, false)
            val r = recipe() ?: return@withContext empty
            val mob = r.mobile ?: return@withContext empty
            if (!r.enabled || sectionType(r, "clips", 7) <= 0) return@withContext empty
            runCatching { MovieBoxMobile.shorts(mob, subjectId, page, perPage) }.getOrElse { empty }
        }

    /**
     * The origin's own curated shorts lists — its ShortTV tab's banner, "New Arrival" and
     * "Most Popular" — as plain rows, so the Clips feed can open on what is being pushed
     * and what is being watched rather than on the catalogue's first page. The tab number
     * comes from the recipe (`clips.shortTvTab`) with their current 13 as the fallback,
     * so a renumbering on their side is a deploy, not an APK.
     */
    suspend fun clipsCurated(): List<MbHit> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled || sectionType(r, "clips", 7) <= 0) return@withContext emptyList()
        val tabId = r.json.optJSONObject("clips")?.optInt("shortTvTab", 13) ?: 13
        runCatching {
            MovieBoxAdult.ensure()
            val out = mutableListOf<MbHit>()
            val seen = mutableSetOf<String>()
            for (block in MovieBoxMobile.tabOperating(mob, tabId)) {
                for (h in hitsFrom(block.subjects)) if (seen.add(h.subjectId)) out.add(h)
            }
            out
        }.getOrElse { emptyList() }
    }

    /** One curated row of an origin tab: their own title, their rows, drawn our way. */
    data class OriginRow(
        val title: String,
        val cards: List<Card>,
        val hero: Boolean = false,
        val numbered: Boolean = false,
    )

    /**
     * The origin's own curated layout for one of its tabs, as rows of our own cards
     * (recipe v5). The banner becomes the hero, ranking groups keep their own names, and
     * every block that carries subject rows becomes a shelf under the origin's own title.
     * Blocks that hold no playable rows (community posts, live fixtures, filters) simply
     * produce nothing. Adult tabs fetch with the adult gate open so their rows arrive; on
     * every other tab the ordinary routing applies and an adult row never comes through
     * ([MovieBoxCards.cards]).
     */
    suspend fun originTab(tabId: Int, adult: Boolean = false): List<OriginRow> =
        withContext(Dispatchers.IO) {
            val r = recipe() ?: return@withContext emptyList()
            val mob = r.mobile ?: return@withContext emptyList()
            if (!r.enabled || tabId <= 0) return@withContext emptyList()
            runCatching {
                MovieBoxAdult.ensure()
                val out = mutableListOf<OriginRow>()
                val all = MovieBoxCards.FEATURES + MovieBoxCards.EXTRAS
                for (block in MovieBoxMobile.tabOperating(mob, tabId)) {
                    val hits = hitsFrom(block.subjects)
                    if (hits.isEmpty()) continue
                    val made = MovieBoxCards.cards(hits, emptySet(), adult, all)
                    if (made.isEmpty()) continue
                    val hero = block.type == "BANNER"
                    out.add(
                        OriginRow(
                            title = MovieBoxCards.cleanLabel(block.title),
                            cards = made,
                            hero = hero,
                            numbered = block.type == "RANKING",
                        )
                    )
                }
                out
            }.getOrElse { emptyList() }
        }

    /**
     * The origin's own curated Music tab, section by section, titles as they name them.
     * =========================================================================
     * Measured 2026-09-16 (`tab-operating?tabId=4`): two MUSIC_CHARTS blocks of ordinary
     * subjectType-6 rows, then six CUSTOM blocks ("Evergreen Bollywood Hits"…) whose rows
     * sit under `customData.items[].subject` and *all* say `hasResource: false` — yet
     * play-info answers every one of them with a real 1080p stream (9 sampled across the
     * six blocks, 9 streams). Their own app plays them too; the flag is simply wrong on
     * that block type. So for CUSTOM music rows, and only for them, the flag is overridden
     * to what the play endpoint actually proved — otherwise every card would wear a
     * "Coming Soon" badge it does not deserve.
     */
    suspend fun musicCurated(): List<Pair<String, List<MbHit>>> = withContext(Dispatchers.IO) {
        val r = recipe() ?: return@withContext emptyList()
        val mob = r.mobile ?: return@withContext emptyList()
        if (!r.enabled || sectionType(r, "music", 6) <= 0) return@withContext emptyList()
        val tabId = r.json.optJSONObject("music")?.optInt("tab", 4) ?: 4
        runCatching {
            MovieBoxAdult.ensure()
            val out = mutableListOf<Pair<String, List<MbHit>>>()
            for (block in MovieBoxMobile.tabOperating(mob, tabId)) {
                var hits = hitsFrom(block.subjects)
                if (block.type == "CUSTOM") hits = hits.map { it.copy(hasResource = true) }
                if (hits.isNotEmpty()) out.add(MovieBoxCards.cleanLabel(block.title) to hits)
            }
            out
        }.getOrElse { emptyList() }
    }

    /** Search within the music section only: the origin's results, music rows kept. */
    suspend fun musicSearch(query: String, perPage: Int = 20): List<MbHit> {
        val r = recipe() ?: return emptyList()
        val st = sectionType(r, "music", 6)
        if (st <= 0) return emptyList()
        return catalogueSearch(query, perPage).filter { it.subjectType == st }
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

}