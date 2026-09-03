package dev.sourovstore.moviehouse.ui.mbtest

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * MovieBox direct-origin probe.
 *
 * Proves, from the handset's own residential IP, the recipe verified on 2026-09-03:
 *   1. X-Client-Token is keyless: "<unix_sec>,<md5(reverse(unix_sec))>"
 *   2. Guest JWT arrives in set-cookie on /country-code (90 days, atp=3)
 *   3. /subject/search needs the Bearer JWT
 *   4. /subject/play needs BOTH:
 *        - referer = the FULL detail-page URL (not just https://movie-box.co/)
 *        - se>=1 & ep>=1 for series (se=0 returns hasResource:false)
 *        - supportCodecs[h265]=1 to receive the DASH entry
 *   5. HD DASH is unlocked by sending the whole signCookie as header X-MB-Token
 */
object MovieBoxProbe {

    private const val BASE = "https://movie-box.co/wefeed-h5api-bff"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/126.0 Safari/537.36"

    data class Line(val text: String, val kind: Kind)
    enum class Kind { OK, BAD, WARN, INFO }

    data class Result(
        val log: List<Line>,
        val dashUrl: String? = null,
        val signCookie: String? = null,
        val mp4Url: String? = null,
        val success: Boolean = false
    )

    /**
     * The JWT, held across probes.
     *
     * MovieBox sends set-cookie ONLY when the caller has no token yet. The jar
     * returns it on the next probe, MovieBox answers 200 with no set-cookie, and
     * reading the JWT out of set-cookie alone then found nothing — which is why a
     * second search in the same session reported "কোনো stream আসেনি" until the app
     * was killed. Verified against the live API: 1st mint set-cookie YES, 2nd mint
     * with the cookie present set-cookie NO.
     */
    @Volatile private var sessionJwt: String? = null

    private val jar = object : CookieJar {
        private val store = mutableMapOf<String, List<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            store[url.host] = cookies
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            store[url.host] ?: emptyList()
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun xToken(): String {
        val ts = System.currentTimeMillis() / 1000
        return "$ts,${md5(ts.toString().reversed())}"
    }

    /**
     * MovieBox encodes the season inside the title, not in a field:
     *   "Squid Game S3"       -> season 3
     *   "Money Heist S1-S5"   -> season 1 (first of the range)
     *   "Breaking Bad S5"     -> season 5
     * Sending se=1 for a "S3" entry returns hasResource:false, which is what
     * made every series except Lucifer look broken.
     */
    private fun seasonOf(title: String): Int {
        Regex("\\bS(\\d+)\\s*-\\s*S?(\\d+)\\b").find(title)?.let {
            return it.groupValues[1].toInt()
        }
        Regex("\\bS(\\d+)\\b").find(title)?.let { return it.groupValues[1].toInt() }
        return 1
    }


    /**
     * Does the MOBILE catalogue open from a Bangladeshi phone?
     *
     * The web BFF that MovieHouse reads is a SMALLER catalogue than the MovieBox
     * app's. Measured here: the web BFF answers "bandar" with "Dunston Checks In"
     * and "game of thrones" with "Vikings" — it simply does not carry them, and it
     * exposes no short videos (subjectType only ever 1 or 2).
     *
     * The app's own door is /wefeed-mobile-bff/subject-api/search, confirmed by it
     * answering 403 where every wrong path answers 404. From the sandbox (US) and
     * from the user's Los Angeles server it is 403 "Service not available in
     * current region" on all six hosts, while the WEB door from that same server
     * is 200 — so the block is aimed at the mobile door, not at the machine.
     *
     * That leaves exactly two possibilities, and they have opposite price tags:
     *   200 here -> the block is GEOGRAPHIC. A Hong Kong or Singapore server fixes
     *               it and no residential proxy is needed.
     *   403 here -> the block is not about geography; the app is signing its
     *               requests (libnms.so / ByteDance Argus), and moving the server
     *               buys nothing.
     *
     * A phone on a Bangladeshi residential IP is the only thing that can tell those
     * apart, which is why this runs on the handset instead of on a server.
     */
    fun probeMobileBff(): Result {
        val log = mutableListOf<Line>()
        fun ok(s: String) = log.add(Line(s, Kind.OK))
        fun bad(s: String) = log.add(Line(s, Kind.BAD))
        fun info(s: String) = log.add(Line(s, Kind.INFO))
        fun warn(s: String) = log.add(Line(s, Kind.WARN))

        info("মোবাইল BFF টেস্ট · আপনার ফোন থেকে সরাসরি")
        info("সার্ভার (US) থেকে সব হোস্টে 403 এসেছে")

        val hosts = listOf(
            "api4sg.aoneroom.com", "api4.aoneroom.com", "api3.aoneroom.com",
            "api6.aoneroom.com", "api7.aoneroom.com", "api.inmoviebox.com"
        )
        val tok = xToken()
        var got200 = false

        for (h in hosts) {
            try {
                val payload = JSONObject()
                    .put("keyword", "bandar").put("page", 1)
                    .put("perPage", 10).put("subjectType", 0).toString()
                val req = Request.Builder()
                    .url("https://$h/wefeed-mobile-bff/subject-api/search")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .header("User-Agent", "com.community.oneroom/70600 (Linux; Android 13)")
                    .header("X-Client-Token", tok)
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { r ->
                    val body = r.body?.string().orEmpty()
                    when {
                        r.code == 200 -> {
                            got200 = true
                            val items = JSONObject(body).optJSONObject("data")?.optJSONArray("items")
                            ok("$h → 200 ✅ ফলাফল=${items?.length() ?: 0}")
                            for (i in 0 until minOf(6, items?.length() ?: 0)) {
                                val it = items!!.getJSONObject(i)
                                ok("   · ${it.optString("title")} (type=${it.optInt("subjectType")})")
                            }
                        }
                        r.code == 403 -> bad("$h → 403 · ${body.take(60)}")
                        else -> warn("$h → ${r.code} · ${body.take(60)}")
                    }
                }
            } catch (e: Exception) {
                warn("$h → ${e.message?.take(60)}")
            }
        }

        log.add(Line("────────── রায় ──────────", Kind.INFO))
        if (got200) {
            ok("ব্লকটা শুধু দেশ-ভিত্তিক।")
            ok("Hong Kong / Singapore সার্ভার নিলেই কাজ হবে।")
            ok("residential proxy লাগবে না।")
        } else {
            bad("ফোন থেকেও 403 — মানে দেশ নয়, অ্যাপের গোপন সিগনেচার লাগে।")
            bad("সার্ভার পাল্টে লাভ নেই — Hong Kong নিলেও একই 403 আসবে।")
            info("এতে আপনার টাকা বাঁচল। পরের ধাপ: libnms.so ভাঙা।")
        }
        return Result(log)
    }

    /** Runs the full chain. Blocking — call from a background dispatcher. */
    fun run(query: String): Result {
        val log = mutableListOf<Line>()
        fun ok(s: String) = log.add(Line(s, Kind.OK))
        fun bad(s: String) = log.add(Line(s, Kind.BAD))
        fun warn(s: String) = log.add(Line(s, Kind.WARN))
        fun info(s: String) = log.add(Line(s, Kind.INFO))

        val tok = xToken()
        info("STEP 1 · X-Client-Token তৈরি (keyless)")
        ok("token: ${tok.take(18)}…")

        // ---- STEP 2: guest JWT -------------------------------------------
        info("STEP 2 · Guest JWT mint")
        var jwt: String? = null
        try {
            val req = Request.Builder()
                .url("$BASE/country-code?host=movie-box.co")
                .header("User-Agent", UA)
                .header("Referer", "https://movie-box.co/")
                .header("X-Client-Token", tok)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { r ->
                val body = r.body?.string().orEmpty()
                ok("HTTP ${r.code} · ${body.take(70)}")
                val setCookies = r.headers.values("set-cookie")
                jwt = setCookies.firstNotNullOfOrNull { c ->
                    Regex("token=([A-Za-z0-9_.\\-]+)").find(c)?.groupValues?.get(1)
                }
                // No set-cookie means MovieBox thinks we already hold one, so take it
                // from the session or the jar instead of calling this a failure.
                if (jwt == null) {
                    jwt = sessionJwt ?: jar.loadForRequest(
                        HttpUrl.Builder().scheme("https").host("movie-box.co").build()
                    ).firstOrNull { it.name == "token" }?.value
                    if (jwt != null) ok("JWT পুনর্ব্যবহার · আগের সেশন থেকে")
                }
                if (jwt != null) {
                    sessionJwt = jwt
                    ok("JWT পাওয়া গেছে · length=${jwt!!.length}")
                    runCatching {
                        val payload = jwt!!.split(".")[1]
                        val pad = payload.padEnd((payload.length + 3) / 4 * 4, '=')
                        val json = JSONObject(
                            String(android.util.Base64.decode(pad, android.util.Base64.URL_SAFE))
                        )
                        val days = (json.optLong("exp") - json.optLong("iat")) / 86400.0
                        ok("JWT মেয়াদ: %.1f দিন · atp=${json.opt("atp")}".format(days))
                    }
                } else bad("set-cookie-তে JWT নেই")
            }
        } catch (e: Exception) {
            bad("STEP 2 ব্যর্থ: ${e.message?.take(90)}")
            return Result(log)
        }
        val token = jwt ?: return Result(log)

        // ---- STEP 3: search ----------------------------------------------
        info("STEP 3 · Search \"$query\" (Bearer JWT সহ)")
        var subjectId = ""; var detailPath = ""; var subjectType = 1; var title = query
        val candidates = mutableListOf<JSONObject>()
        try {
            val payload = JSONObject()
                .put("keyword", query).put("page", 1)
                .put("perPage", 5).put("subjectType", 0).toString()
            val req = Request.Builder()
                .url("$BASE/subject/search")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .header("User-Agent", UA)
                .header("Referer", "https://movie-box.co/")
                .header("Authorization", "Bearer $token")
                .header("X-Client-Token", tok)
                .header("x-request-lang", "en")
                .build()
            client.newCall(req).execute().use { r ->
                val body = r.body?.string().orEmpty()
                val items = JSONObject(body).optJSONObject("data")?.optJSONArray("items")
                ok("HTTP ${r.code} · ফলাফল=${items?.length() ?: 0}")
                if (items == null || items.length() == 0) {
                    bad("সার্চ খালি: ${body.take(120)}"); return Result(log)
                }
                for (i in 0 until minOf(4, items.length())) {
                    val c = items.getJSONObject(i)
                    candidates.add(c)
                    ok("· ${c.optString("title")} (${c.optString("releaseDate").take(4)}) type=${c.optInt("subjectType")}")
                }
                val first = items.getJSONObject(0)
                subjectId = first.optString("subjectId")
                detailPath = first.optString("detailPath")
                subjectType = first.optInt("subjectType", 1)
                title = first.optString("title", query)
            }
        } catch (e: Exception) {
            bad("STEP 3 ব্যর্থ: ${e.message?.take(90)}"); return Result(log)
        }

        // ---- STEP 4: play (walk candidates, season parsed from the title) ----
        var dashUrl: String? = null; var sign: String? = null; var mp4: String? = null

        for ((idx, cand) in candidates.withIndex()) {
            val cTitle = cand.optString("title", query)
            val cId = cand.optString("subjectId")
            val cPath = cand.optString("detailPath")
            val cType = cand.optInt("subjectType", 1)
            val isSeries = cType == 2
            val se = if (isSeries) seasonOf(cTitle) else 0
            val ep = if (isSeries) 1 else 0

            info("STEP 4${if (idx > 0) ".${idx + 1}" else ""} · Play — $cTitle")
            warn(if (isSeries) "সিরিজ → se=$se&ep=$ep (টাইটেল থেকে সিজন)" else "মুভি → se=0&ep=0")

            try {
                val qs = "subjectId=$cId&se=$se&ep=$ep&detailPath=$cPath" +
                         "&streamSignType=1&supportCodecs%5Bh264%5D=1&supportCodecs%5Bh265%5D=1"
                val referer = "https://movie-box.co/movies/$cPath?id=$cId" +
                              "&type=/movie/detail&detailSe=&detailEp=&lang=en"
                val req = Request.Builder()
                    .url("$BASE/subject/play?$qs")
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .header("Accept-Language", "en-US")
                    .header("Authorization", "Bearer $token")
                    .header("Referer", referer)
                    .header("x-client-info", "{\"timezone\":\"Asia/Dhaka\"}")
                    .header("x-no-high-risk-restrict", "0")
                    .header("x-request-lang", "en")
                    .header("x-vip-restrict", "1")
                    .build()
                client.newCall(req).execute().use { r ->
                    val body = r.body?.string().orEmpty()
                    val data = JSONObject(body).optJSONObject("data")
                    if (data == null) { warn("HTTP ${r.code} · ${body.take(120)}"); return@use }
                    val streams = data.optJSONArray("streams")
                    val dash = data.optJSONArray("dash")
                    val has = data.optBoolean("hasResource")
                    if (has) ok("HTTP ${r.code} · hasResource=true")
                    else { warn("HTTP ${r.code} · hasResource=false — পরের ফলাফল দেখছি"); return@use }
                    info("MP4=${streams?.length() ?: 0} · DASH=${dash?.length() ?: 0}")

                    for (i in 0 until (streams?.length() ?: 0)) {
                        val st = streams!!.getJSONObject(i)
                        val url = st.optString("url")
                        val mb = st.optLong("size") / 1048576
                        val lock = if (st.optBoolean("vipLocked")) "VIP" else "ফ্রি"
                        log.add(Line(
                            "${if (url.isNotBlank()) "🎥" else "🔒"} MP4 ${st.optString("resolutions")}p " +
                            "${st.optString("codecName")} · $lock · ${mb}MB",
                            if (url.isNotBlank()) Kind.OK else Kind.WARN))
                        if (url.isNotBlank() && mp4 == null) mp4 = url
                    }
                    for (i in 0 until (dash?.length() ?: 0)) {
                        val d = dash!!.getJSONObject(i)
                        val mb = d.optString("size").toLongOrNull()?.div(1048576) ?: 0
                        val hasSign = d.optString("signCookie").isNotBlank()
                        ok("📦 DASH ${d.optString("resolutions")} · ${d.optString("codecName")} · " +
                           "${mb}MB · sign=${if (hasSign) "আছে" else "নেই"}")
                        if (dashUrl == null) {
                            dashUrl = d.optString("url"); sign = d.optString("signCookie")
                        }
                    }
                    title = cTitle
                }
            } catch (e: Exception) {
                warn("play ব্যর্থ: ${e.message?.take(80)}")
            }

            if (dashUrl != null || mp4 != null) { ok("✅ STREAM পাওয়া গেছে — $title"); break }
            if (idx < candidates.size - 1) Thread.sleep(2500)
        }

        if (dashUrl == null && mp4 == null) bad("সব ফলাফলেই stream খালি")

        return Result(log, dashUrl, sign, mp4, dashUrl != null || mp4 != null)
    }
}
