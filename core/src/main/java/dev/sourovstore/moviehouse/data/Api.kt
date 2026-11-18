package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.core.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object Api {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /**
     * 40 s, not 25. `?full=1` is the complete measured sheet and it measured at 43 s on
     * 2026-08-22, so OkHttp threw before it ever arrived and the phone was left with
     * whatever the quick tap had found. The gateway now answers the deep pass in 13 to 20
     * seconds, and this leaves room for a slow network on top of that.
     */
    /**
     * A DISK CACHE FOR THE GATEWAY'S ANSWERS (2026-10-07)
     * =============================================================================
     * The gateway has always said how long each answer stays good — `/v1/genres` a day,
     * `/v1/title/...` an hour, `/v1/browse` 15 minutes, `/v1/home` and `/v1/searches`
     * 5–10 minutes — and the app threw that away: every screen asked again. Measured on
     * 2026-10-06 (zone analytics, api.sourovstore.dev): the phones and TVs made ~1,500
     * requests that day, of which the genre list alone was 213, the home 275, browse 622.
     * The free plan counts every one of them against one daily ceiling shared by the whole
     * service, so a request the gateway itself said was unnecessary is a request taken from
     * another viewer. With this cache OkHttp answers from disk inside the window the gateway
     * set, and asks again after it, exactly as a browser would. Nothing is shown later than
     * the gateway allows; `private` answers (home) stay on this device only.
     */
    @Volatile private var cache: okhttp3.Cache? = null
    @Volatile private var liveFeedFile: java.io.File? = null
    @Volatile private var liveTvFile: java.io.File? = null

    /** Called from Settings.init, i.e. before the first request on phone and TV alike. */
    fun init(ctx: android.content.Context) {
        liveFeedFile = runCatching { java.io.File(ctx.cacheDir, "live_feed_last.json") }.getOrNull()
        liveTvFile = runCatching { java.io.File(ctx.cacheDir, "live_tv_last.json") }.getOrNull()
        if (cache != null) return
        cache = runCatching { okhttp3.Cache(java.io.File(ctx.cacheDir, "api_http"), 16L * 1024 * 1024) }.getOrNull()
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply { cache?.let { cache(it) } }
            .build()
    }

    /**
     * The consent the phone and TV carry on every gateway ask.
     *
     * Family Mode is enforced server side as well as in the UI, so it cannot be bypassed.
     * The 18+ consent is now the same: [adultOnHome]'s three locks open, and the app says so
     * explicitly with `adult=1`; the library index refuses adult titles to every caller that
     * does not (owner's rule, 2026-10-24 — Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে
     * শুরু করে যেকোনো যায়গায় দেখাবে না). Public so the rule is testable where it lives.
     */
    fun fam(first: Boolean = false): String =
        when {
            Settings.familyMode -> (if (first) "?" else "&") + "family=1"
            Settings.adultOnHome() -> (if (first) "?" else "&") + "adult=1"
            else -> ""
        }

    /**
     * One retry on a 5xx, because a 5xx from this gateway is not a verdict about the title.
     *
     * Measured against the live gateway on 2026-08-22: of 13 cold television episodes, 4
     * answered HTTP 503 "error code: 1102", and a `wrangler tail` on the worker recorded
     * those same invocations as `exceededCpu` with the exception "Worker exceeded CPU time
     * limit". The episode was fine; the resolve was cut off. Without a retry that reaches
     * the viewer as "Could not reach MovieHouse" and the episode simply does not play,
     * which is exactly what was reported for every episode after the first: episode 1 is
     * answered from the cache and costs nothing, every later episode is resolved cold.
     */
    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        var last: Exception? = null
        for (attempt in 0..1) {
            if (attempt > 0) kotlinx.coroutines.delay(700)
            val req = Request.Builder()
                .url(BuildConfig.API_BASE + path)
                .header("User-Agent", AppIdentity.userAgent)
                .header("X-App-Version", AppIdentity.apiVersionCode.toString())
                .apply { AppIdentity.extraHeaders().forEach { (k, v) -> header(k, v) } }
                .apply {
                    // The gateway used to trust the User-Agent alone, which anybody can
                    // type. From versionCode 13 the phone proves it is a real account by
                    // sending the session token it already holds, and the gateway asks the
                    // account worker whether that token is real. Signed out there is no
                    // token and no header — /v1/home and /v1/config stay open, which is
                    // all the Welcome screen needs.
                    sessionToken()?.let { header("Authorization", "Bearer $it") }
                }
                // প্রতি-রিকোয়েস্ট সাইন (round 1) — সাইন-ইন করা থাকলে X-MH-Sig/Dev/BH যোগ হয়।
                .apply { ReqSigner.headers("GET", path, null).forEach { (k, v) -> header(k, v) } }
                .build()
            try {
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        return@withContext res.body?.string() ?: throw IllegalStateException("empty body")
                    }
                    // 4xx is an answer. 5xx is the gateway being cut off mid-answer.
                    if (res.code < 500) throw IllegalStateException("HTTP " + res.code)
                    last = IllegalStateException("HTTP " + res.code)
                }
            } catch (e: java.io.IOException) {
                last = e
            }
        }
        throw last ?: IllegalStateException("request failed")
    }

    /**
     * The account's own token, or null when nobody is signed in.
     * Wrapped, because a background download service can reach this before
     * MainActivity has had a chance to open the account's storage — and a
     * missing token must never be an exception, only "signed out".
     */
    private fun sessionToken(): String? =
        runCatching { dev.sourovstore.moviehouse.account.Account.token }.getOrNull()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    suspend fun home(): HomeFeed = json.decodeFromString(get("/v1/home" + fam(true)))

    suspend fun row(id: String, page: Int = 1): Row =
        json.decodeFromString(get("/v1/row/$id?page=$page" + fam()))

    suspend fun browse(type: String, genre: Int?, lang: String?, sort: String, page: Int): BrowseResponse =
        json.decodeFromString(
            get("/v1/browse?type=$type&sort=$sort&page=$page" +
                (genre?.let { "&genre=$it" } ?: "") + (lang?.let { "&lang=$it" } ?: "") + fam())
        )

    suspend fun genres(): GenreList = json.decodeFromString(get("/v1/genres"))

    suspend fun search(q: String): SearchResponse =
        json.decodeFromString(get("/v1/search?q=" + enc(q) + fam()))

    suspend fun searches(): TopSearches = json.decodeFromString(get("/v1/searches"))

    /**
     * MovieHouse Library (see [Lib]): the catalog's second-source titles, as Cards with ids of
     * 2,000,000,000 and up. Drawn in their own section, never mixed into the MovieBox rows.
     */
    suspend fun libSearch(q: String): SearchResponse =
        json.decodeFromString(get("/v1/lib/search?q=" + enc(q) + fam()))

    /** The newest Library titles, optionally of one language ("Bangla"). */
    suspend fun libNew(lang: String? = null, limit: Int = 24): Row =
        json.decodeFromString(get("/v1/lib/new?limit=$limit" + (if (lang.isNullOrBlank()) "" else "&lang=" + enc(lang)) + fam()))

    /**
     * The platforms the Library's titles came out on (Chorki, Hoichoi, Netflix, ...), most titles
     * first, each with its logo: the round-logo row on the Home (owner, 2026-10-08).
     */
    suspend fun libPlatforms(): List<LibPlatform> =
        json.decodeFromString<LibPlatforms>(get("/v1/lib/ott")).items

    /**
     * The Library's categories (owner, 2026-10-31: "Bengali Dubbed" and more, one category per kind, never the same
     * one twice): Bangla Dubbed, Bangla Movies, Korean, Anime ... with their counts, in the gateway's order. Only titles
     * MovieBox does not already play, never 18+. Drawn as the chip row under Platforms; [libBrowse] `lc` opens one.
     */
    suspend fun libCats(): List<LibPlatform> =
        json.decodeFromString<LibPlatforms>(get("/v1/lib/cats")).items

    /** One platform's (or category's) Library titles, a page at a time, newest first. `lc` is a [libCats] slug. */
    suspend fun libBrowse(ott: String? = null, cat: String? = null, page: Int = 1, limit: Int = 30, lc: String? = null): Row =
        json.decodeFromString(
            get("/v1/lib/browse?page=$page&limit=$limit" +
                (if (ott.isNullOrBlank()) "" else "&ott=" + enc(ott)) +
                (if (cat.isNullOrBlank()) "" else "&cat=" + enc(cat)) +
                (if (lc.isNullOrBlank()) "" else "&lc=" + enc(lc)) + fam())
        )

    /**
     * Midnight's "Library 18+" (owner, 2026-10-14): the Library's adult titles (cinefreak and movielinkbd 18+ posts),
     * newest first, 30 a page. Drawn only on the Midnight tab, which family mode never shows; the gateway answers an
     * empty page to family=1 as a second lock.
     */
    suspend fun libAdult(page: Int = 1, limit: Int = 30): Row =
        json.decodeFromString(get("/v1/lib/adult?page=$page&limit=$limit" + fam()))

    /**
     * The one Library title that is the same work as a MovieBox title — same name, same kind,
     * year within one, same language — or null. Null is the honest answer whenever there is doubt.
     */
    suspend fun libMatch(title: String, type: String, year: String?, lang: String?): Card? =
        json.decodeFromString<LibMatch>(
            get("/v1/lib/match?title=" + enc(title) + "&type=" + type +
                (if (year.isNullOrBlank()) "" else "&year=" + enc(year)) +
                (if (lang.isNullOrBlank()) "" else "&lang=" + enc(lang)))
        ).card

    /**
     * "For you" under a Library title (owner, 2026-10-10: *"আগেরগুলো যেমন For You দেখাতো ভিডিও চালু করলে
     * তার নিচে সেরকম করে দেখাবে না?"*): other Library titles of the same kind and language, most shared
     * genres first. A Library title has no TMDB or MovieBox "like this", so this is its only list.
     */
    suspend fun libMore(id: Int): List<Card> =
        json.decodeFromString<Row>(get("/v1/lib/more?id=$id" + fam())).items

    /** Whether the ranged copy of a Library Drive file (its host file id) exists yet; see ui.player.DriveCopy. */
    suspend fun libCopy(fid: String): LibCopy =
        json.decodeFromString(get("/v1/lib/copy/" + enc(fid)))

    suspend fun config(): AppConfig = json.decodeFromString(get("/v1/config"))

    /**
     * Live Sports (owner, 2026-11-18; see [LiveFeed]): every event, category and highlight
     * the sports feed carries, in one answer. Auth-free at the gateway like /v1/home — it is
     * only a list — so the Home rail can draw before anything else has loaded.
     */
    suspend fun liveEvents(): LiveFeed {
        val raw = runCatching { get("/v1/live/events") }.getOrElse { err ->
            // Offline (owner, 2026-11-18): the last good answer stays on the phone, so Home
            // and the hub still show the matches with their times and countdowns computed
            // live from the stored epochs. Only a phone that never loaded the feed has
            // nothing to show.
            val f = liveFeedFile
            if (f != null && f.exists()) {
                runCatching { return json.decodeFromString<LiveFeed>(f.readText()) }
            }
            throw err
        }
        val feed = json.decodeFromString<LiveFeed>(raw)
        liveFeedFile?.let { f -> runCatching { f.writeText(raw) } }
        return feed
    }

    /**
     * One event's own servers, from its own links file ([LiveEvent.links]) — the gateway
     * fetches and decrypts that file at tap time, so the channels are the event's own and
     * as fresh as the feed itself. Behind the account gate at the gateway, like /v1/play.
     */
    suspend fun livePlay(links: String): LivePlay =
        json.decodeFromString(get("/v1/live/play?links=" + enc(links)))

    /**
     * Live TV (owner, 2026-11-19; see [LiveTvFeed]): both channel sources in one answer.
     * Auth-free at the gateway like /v1/live/events — it is only a list. The last good
     * answer stays on the phone for offline, the same way the sports feed's does.
     */
    suspend fun liveTv(): LiveTvFeed {
        val raw = runCatching { get("/v1/live/tv") }.getOrElse { err ->
            val f = liveTvFile
            if (f != null && f.exists()) {
                runCatching { return json.decodeFromString<LiveTvFeed>(f.readText()) }
            }
            throw err
        }
        val feed = json.decodeFromString<LiveTvFeed>(raw)
        liveTvFile?.let { f -> runCatching { f.writeText(raw) } }
        return feed
    }

    suspend fun title(type: String, id: Int): TitleDetail =
        json.decodeFromString(get("/v1/title/$type/$id"))

    suspend fun season(id: Int, season: Int): SeasonDetail =
        json.decodeFromString(get("/v1/season/$id/$season"))

    suspend fun subtitles(type: String, id: Int, season: Int?, episode: Int?): SubtitleList =
        json.decodeFromString(
            get("/v1/subtitles/$type/$id" + (if (type == "tv") "?season=${season ?: 1}&episode=${episode ?: 1}" else ""))
        )

    /**
     * full=1 asks for every server; the quick call is what the Play button waits on.
     * The device's own decoder support goes with the request, so the gateway never ranks
     * a codec this phone cannot open above one it can.
     */
    suspend fun play(type: String, id: Int, season: Int?, episode: Int?, full: Boolean = false): PlayResponse {
        val answer: PlayResponse = json.decodeFromString(
            get("/v1/play/$type/$id" +
                (if (type == "tv") "?season=${season ?: 1}&episode=${episode ?: 1}" else "?x=1") +
                (if (full) "&full=1" else "") + Device.capabilityQuery() + fam())
        )
        /*
         * THE ONE PLACE A COPY'S RUNG IS FILLED IN (owner, 2026-09-28)
         * -------------------------------------------------------------------------
         * The gateway publishes `quality: "1080p"` for progressive copies and leaves
         * `height` null — 311 of 311 MP4 sources in the 2026-09-28 survey. Every ranking,
         * menu row and failover decision downstream reads `height`, so it is completed
         * here, once, before anything has seen the answer. See [withKnownRungs].
         */
        return answer.copy(sources = answer.sources.withKnownRungs())
    }

    /**
     * What really happened on this phone. The gateway measures from Cloudflare's
     * datacentre, which is not the same client as a handset on a mobile network, so this
     * is the only way the ranking can learn which hosts real viewers can reach. Fire and
     * forget: nothing waits on it and a failure is never surfaced.
     */
    suspend fun report(url: String, ok: Boolean, firstFrameMs: Int?, reason: String?) {
        withContext(Dispatchers.IO) {
            runCatching {
                val body = buildString {
                    append("{\"url\":").append(quote(url))
                    append(",\"ok\":").append(ok)
                    if (firstFrameMs != null) append(",\"firstFrameMs\":").append(firstFrameMs)
                    if (reason != null) append(",\"reason\":").append(quote(reason))
                    append("}")
                }
                val req = Request.Builder()
                    .url(BuildConfig.API_BASE + "/v1/report")
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().close()
            }
        }
    }

    /**
     * How many people reacted to these clips, and with what.
     *
     * Asked for a whole feed page at once (their endpoint takes up to forty ids) because a
     * request per clip on a vertical feed is a request per swipe. An empty map on any
     * failure: a clip with no reaction line is a clip, a crash is not.
     */
    suspend fun clipReactions(ids: List<String>): Map<String, Map<String, Int>> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyMap()
            runCatching {
                val body = get("/v1/clips/reactions?ids=" + ids.take(40).joinToString(",") { enc(it) })
                val items = org.json.JSONObject(body).optJSONObject("items") ?: return@runCatching emptyMap()
                val out = mutableMapOf<String, Map<String, Int>>()
                for (id in items.keys()) {
                    val o = items.optJSONObject(id) ?: continue
                    val one = mutableMapOf<String, Int>()
                    for (k in o.keys()) one[k] = o.optInt(k)
                    out[id] = one
                }
                out.toMap()
            }.getOrElse { emptyMap() }
        }

    /**
     * This viewer's reaction to one clip: `on` adds it, `off` takes it back.
     * Returns every count that clip now has, so the number under the finger is the
     * gateway's own and not a guess made on the phone.
     */
    suspend fun clipReact(miniId: String, kind: String, on: Boolean): Map<String, Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = "{\"miniId\":" + quote(miniId) + ",\"kind\":" + quote(kind) +
                    ",\"delta\":" + (if (on) "1" else "-1") + "}"
                val req = Request.Builder()
                    .url(BuildConfig.API_BASE + "/v1/clips/react")
                    .header("User-Agent", AppIdentity.userAgent)
                    .apply { sessionToken()?.let { header("Authorization", "Bearer $it") } }
                    .apply { ReqSigner.headers("POST", "/v1/clips/react", body).forEach { (k, v) -> header(k, v) } }
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    val counts = org.json.JSONObject(text).optJSONObject("counts")
                        ?: return@runCatching emptyMap()
                    val out = mutableMapOf<String, Int>()
                    for (k in counts.keys()) out[k] = counts.optInt(k)
                    out.toMap()
                }
            }.getOrElse { emptyMap() }
        }

    /**
     * COMING SOON: WHAT OUR OWN VIEWERS HAVE ASKED FOR (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"ইউজাররাও বুঝতে পারবে কোনটাতে কত রিকোয়েস্ট পরলো"*
     *
     * The origin publishes a reservation number of its own but no way to add to it (four
     * candidate endpoints, all 404 on 2026-09-16), so these are our viewers' own asks,
     * counted in the gateway: one phone, one ask, whatever it taps. Empty on any failure —
     * a page that cannot reach the count simply shows the button without a number.
     */
    suspend fun titleRequests(ids: List<String>): Map<String, Int> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyMap()
        runCatching {
            val body = get("/v1/requests?ids=" + ids.take(40).joinToString(",") { enc(it) })
            val items = org.json.JSONObject(body).optJSONObject("items") ?: return@runCatching emptyMap()
            val out = mutableMapOf<String, Int>()
            for (k in items.keys()) out[k] = items.optInt(k)
            out.toMap()
        }.getOrElse { emptyMap() }
    }

    /**
     * This viewer asks for one title. Returns the count the request book now holds, or 0
     * when it could not be reached — never a number this phone worked out for itself.
     *
     * [who] is the phone's own device key, which is already a hash of ANDROID_ID and is
     * hashed again with the title inside the gateway, so the row cannot be traced back.
     */
    suspend fun requestTitle(
        subjectId: String,
        title: String,
        poster: String?,
        releaseDate: String?,
        who: String,
    ): Int = withContext(Dispatchers.IO) {
        runCatching {
            val body = "{\"subjectId\":" + quote(subjectId) + ",\"title\":" + quote(title) +
                ",\"poster\":" + quote(poster.orEmpty()) + ",\"releaseDate\":" + quote(releaseDate.orEmpty()) +
                ",\"who\":" + quote(who) + "}"
            val req = Request.Builder()
                .url(BuildConfig.API_BASE + "/v1/request")
                .header("User-Agent", AppIdentity.userAgent)
                .apply { sessionToken()?.let { header("Authorization", "Bearer $it") } }
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                org.json.JSONObject(res.body?.string().orEmpty()).optInt("count", 0)
            }
        }.getOrElse { 0 }
    }

    /** The whole request book, most-wanted first: what the owner's panel reads. */
    suspend fun topRequests(limit: Int = 100): List<TitleRequest> = withContext(Dispatchers.IO) {
        runCatching {
            val body = get("/v1/requests/top?limit=" + limit.coerceIn(1, 200))
            val items = org.json.JSONObject(body).optJSONArray("items") ?: return@runCatching emptyList()
            val out = mutableListOf<TitleRequest>()
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val sid = o.optString("subjectId")
                if (sid.isBlank()) continue
                out.add(
                    TitleRequest(
                        subjectId = sid,
                        title = o.optString("title"),
                        poster = o.optString("poster").ifBlank { null },
                        releaseDate = o.optString("releaseDate").ifBlank { null },
                        count = o.optInt("count"),
                        last = o.optLong("last").takeIf { it > 0 },
                    )
                )
            }
            out.toList()
        }.getOrElse { emptyList() }
    }

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

/** The gateway's answer to /v1/lib/match: the Library's copy of a MovieBox title, or nothing. */
@kotlinx.serialization.Serializable
data class LibMatch(val card: Card? = null)

/** One streaming platform the Library knows, as the gateway's /v1/lib/ott lists it. */
@kotlinx.serialization.Serializable
data class LibPlatform(val slug: String, val name: String, val count: Int = 0, val logo: String? = null)

@kotlinx.serialization.Serializable
data class LibPlatforms(val items: List<LibPlatform> = emptyList())

/** The gateway's answer to "is this Drive file's seekable copy ready?" — see ui.player.DriveCopy. */
@kotlinx.serialization.Serializable
data class LibCopy(
    val ready: Boolean = false,
    val url: String = "",
    val type: String = "",
    val mime: String? = null,
    val bytes: Long = 0,
    val headers: Map<String, String> = emptyMap(),
)

/** One line of the request book: a title our viewers asked for, and how many asked. */
data class TitleRequest(
    val subjectId: String,
    val title: String,
    val poster: String?,
    val releaseDate: String?,
    val count: Int,
    /** When the last person asked, in seconds since the epoch; null when unknown. */
    val last: Long?,
)
