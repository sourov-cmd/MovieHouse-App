package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * MovieBox, through the API their own Android app uses.
 *
 * The web path this app shipped with does not carry video any more. Measured on
 * 2026-09-11 against both movie-box.co and h5-api.aoneroom.com: `/subject/play`
 * answers `hasResource:false` with empty `streams` and `dash` for every title tried,
 * and MovieBox's own web bundle no longer contains a play route at all — only
 * search, filter and share-unlock. Nothing is throttling us; the free web player is
 * gone. That is exactly what the viewer sees as "Could not reach MovieHouse".
 *
 * Their mobile API still serves resources, and it wants three things:
 *
 *  1. an anonymous visitor token (`user-api/visitor-login`, empty JSON body),
 *  2. an HMAC-MD5 signature over a canonical description of the request. A wrong or
 *     missing signature is refused with 407 "Signature invalid" — verified both
 *     ways, so this is a contract rather than a guess,
 *  3. the client headers their app sends (client token, client info, status).
 *
 * And then it lies about the URL. Every title answers with the same 952 KB notice
 * clip in `streams[].url` when the caller is not a phone on an ordinary network. But
 * the CloudFront cookie next to it is real, and its policy names the folder the true
 * DASH manifest sits in:
 *
 *     https://sacdn.hakunaymatata.com/dash/{subjectId}_{se}_{ep}_{height}_{codec}_{n}/index.mpd
 *
 * That manifest carries every resolution MovieBox has for the title (1080/720/480 on
 * Fight Club, with audio) and CloudFront serves it to anyone holding the cookie. So
 * the honest stream is one hop from the answer, and this class takes that hop.
 *
 * Everything variable — hosts, paths, the signing key, the decoy list — arrives in
 * the recipe from the gateway (`/v1/mb-recipe`, `mobile` block). Nothing is compiled
 * into the APK, so when MovieBox rotates any of it the fix is a worker deploy rather
 * than a release the installed base has to take.
 */
object MovieBoxMobile {

    // ------------------------------------------------------------------ config

    class Cfg(val json: JSONObject) {
        val enabled: Boolean get() = json.optBoolean("enabled", true)
        val hosts: List<String> get() = json.optJSONArray("hosts").toStringList()
        val rotateOn: Set<Int>
            get() = json.optJSONArray("rotateOn").let { a ->
                val s = mutableSetOf<Int>()
                for (i in 0 until (a?.length() ?: 0)) s.add(a!!.optInt(i))
                if (s.isEmpty()) setOf(403, 406, 407, 429, 440, 500, 502, 503, 504) else s
            }
        val signKey: String get() = json.optString("signKey")
        val sigVersion: Int get() = json.optInt("sigVersion", 2)
        val userAgent: String get() = json.optString("userAgent")
        val clientInfo: JSONObject get() = json.optJSONObject("clientInfo") ?: JSONObject()
        val minBytes: Long get() = json.optLong("minBytes", 3_000_000L)
        val maxVariants: Int get() = json.optInt("maxVariants", 12)
        val rejectUrlParts: List<String> get() = json.optJSONArray("rejectUrlParts").toStringList()
        fun path(name: String, fallback: String = ""): String =
            json.optJSONObject("paths")?.optString(name).orEmpty().ifBlank { fallback }

        val usable: Boolean get() = enabled && hosts.isNotEmpty() && signKey.isNotBlank()
    }

    private fun JSONArray?.toStringList(): List<String> {
        val out = mutableListOf<String>()
        for (i in 0 until (this?.length() ?: 0)) this!!.optString(i).takeIf { it.isNotBlank() }?.let(out::add)
        return out
    }

    // -------------------------------------------------- pure, testable pieces

    /** Base64 without android.util or java.util.Base64: minSdk is 24 and tests run on the JVM. */
    /** The head of every source id this file builds; see [rungFamily]. */
    const val SOURCE_ID_PREFIX = "moviebox-mb:"

    object B64 {
        private const val A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        fun encode(bytes: ByteArray): String {
            val sb = StringBuilder((bytes.size + 2) / 3 * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xff
                val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xff else 0
                val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xff else 0
                sb.append(A[b0 shr 2])
                sb.append(A[((b0 and 0x03) shl 4) or (b1 shr 4)])
                sb.append(if (i + 1 < bytes.size) A[((b1 and 0x0f) shl 2) or (b2 shr 6)] else '=')
                sb.append(if (i + 2 < bytes.size) A[b2 and 0x3f] else '=')
                i += 3
            }
            return sb.toString()
        }

        /** Tolerates missing padding and URL-safe alphabets, both of which appear upstream. */
        fun decode(s: String): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var buf = 0
            var bits = 0
            for (ch in s) {
                val c = when (ch) {
                    '-' -> '+'
                    '_' -> '/'
                    else -> ch
                }
                if (c == '=' || c == '\n' || c == '\r' || c == ' ') continue
                val v = A.indexOf(c)
                if (v < 0) continue
                buf = (buf shl 6) or v
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    out.write((buf shr bits) and 0xff)
                }
            }
            return out.toByteArray()
        }
    }

    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    fun md5Hex(s: String): String = md5Hex(s.toByteArray())

    /** MovieBox signs the query with its parameters sorted by name, so we must too. */
    fun sortedTarget(pathWithQuery: String): String {
        val q = pathWithQuery.indexOf('?')
        if (q < 0) return pathWithQuery
        val path = pathWithQuery.substring(0, q)
        val pairs = pathWithQuery.substring(q + 1).split("&").filter { it.isNotEmpty() }
            .map {
                val e = it.indexOf('=')
                if (e < 0) it to "" else it.substring(0, e) to it.substring(e + 1)
            }
            .sortedBy { it.first }
        return path + "?" + pairs.joinToString("&") { "${it.first}=${it.second}" }
    }

    /**
     * The exact string MovieBox signs. GET carries no body, and both the length and
     * the body digest are then empty strings rather than "0" and the md5 of nothing —
     * getting that wrong is a 407 with no hint as to why.
     */
    fun canonical(method: String, tsMs: Long, body: String?, pathWithQuery: String): String {
        val bodyLen = body?.toByteArray()?.size?.toString().orEmpty()
        val bodyMd5 = body?.let { md5Hex(it.toByteArray().let { b -> if (b.size > 102400) b.copyOf(102400) else b }) }.orEmpty()
        // The same two strings the request must really carry as Accept and
        // Content-Type; drift between the signature and the headers is a 407.
        return listOf(
            method.uppercase(), CONTENT_TYPE, CONTENT_TYPE,
            bodyLen, tsMs.toString(), bodyMd5, sortedTarget(pathWithQuery),
        ).joinToString("\n")
    }

    fun signature(signKey: String, canonical: String, sigVersion: Int, tsMs: Long): String {
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(B64.decode(signKey), "HmacMD5"))
        return "$tsMs|$sigVersion|" + B64.encode(mac.doFinal(canonical.toByteArray()))
    }

    /** Their second header: the timestamp and the md5 of its own digits reversed. */
    fun clientToken(tsMs: Long): String = "$tsMs,${md5Hex(tsMs.toString().reversed())}"

    /**
     * CloudFront signed cookies are not plain base64 and not URL-safe base64 either:
     * AWS swaps '+' for '-', '=' for '_' and '/' for '~'. Decoding them with any other
     * alphabet quietly corrupts the policy, and only the few policies that happen to
     * contain no '~' and no '_' survive — which is exactly why some titles played and
     * most did not. Verified against the live API on 2026-09-11.
     */
    fun cloudFrontDecode(raw: String): ByteArray = B64.decode(
        buildString(raw.length) {
            for (c in raw) append(
                when (c) {
                    '-' -> '+'
                    '_' -> '='
                    '~' -> '/'
                    else -> c
                }
            )
        }
    )

    /**
     * MovieBox's OTHER signature, and the one they use today.
     * =========================================================================
     * THE OWNER, 2026-09-25: *“Moviebox এর কোয়ালিটি পরিবর্তন করা যায় কিন্তু আমাদের কোয়ালিটি
     * পরিবর্তন করা যায় না”*.
     *
     * Measured live on 2026-09-25 against `play-info/v2`: not one subject answers with a
     * `CloudFront-Policy` any more. Every one of them answers with
     *
     *     Edge-Cache-Cookie=urlprefix=<base64url of the folder>:sign=<md5>:t=<expiry>
     *
     * for example `urlprefix=aHR0cHM6Ly9zYmNkbjUuaGFrdW5heW1hdGF0YS5jb20vZGFzaC84MzU0ODMx…`
     * → `https://sbcdn5.hakunaymatata.com/dash/8354831442492420328_0_0_1080_h265_248/`,
     * whose `index.mpd` answers 200 with three video representations (1080/720/480) and a
     * separate audio set, and whose segments answer 200 with this cookie and 403 without.
     *
     * [policyFolder] read the CloudFront name alone, so the whole adaptive family was
     * dropped (`continue`) for every title — sampled over 20 titles the same day: 18 have a
     * real DASH folder today and 1.2.25 could read **none** of them. That is why the Quality
     * sheet had nothing to offer, and why a film opened on a multi-gigabyte progressive file
     * instead (whose 7 MB index has to be fetched before the first frame — the same fault is
     * behind *“আমাদের ভিডিও চালু হতে … বেশি সময় নেয়”*).
     *
     * The base64 here is the URL-safe alphabet with the padding left off, which is NOT the
     * alphabet CloudFront uses for its policies; both are tried and the one that yields an
     * http(s) URL wins, so a server that goes back to the old signature keeps working.
     */
    fun edgeCachePrefix(raw: String): String? {
        val value = raw.split(':').firstOrNull { it.startsWith("urlprefix=") }
            ?.substringAfter("urlprefix=")?.trim()
            ?: return null
        if (value.isEmpty()) return null
        // B64.decode already reads the URL-safe alphabet and tolerates missing padding.
        val fromUrlSafe = runCatching { String(B64.decode(value)) }.getOrNull()
        if (fromUrlSafe != null && fromUrlSafe.startsWith("http")) return fromUrlSafe
        val fromCloudFront = runCatching { String(cloudFrontDecode(value)) }.getOrNull()
        if (fromCloudFront != null && fromCloudFront.startsWith("http")) return fromCloudFront
        return null
    }

    /**
     * The folder the real stream lives in, read out of whichever signature this answer
     * carries: MovieBox's current `Edge-Cache-Cookie`, or the older CloudFront policy.
     * Returns null for anything that is not a signed folder we understand.
     */
    fun policyFolder(signCookie: String): String? = runCatching {
        val parts = signCookie.split(";")
            .mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1)
            }
        parts.firstOrNull { it.first.equals("Edge-Cache-Cookie", true) }?.second?.let { raw ->
            val folder = edgeCachePrefix(raw)
            if (folder != null) return@runCatching folder.trimEnd('*')
        }
        val raw = parts.firstOrNull { it.first == "CloudFront-Policy" }?.second ?: return null
        val text = String(cloudFrontDecode(raw))
        val res = runCatching {
            JSONObject(text).getJSONArray("Statement").getJSONObject(0).getString("Resource")
        }.getOrNull()
            ?: Regex("\"Resource\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            ?: return null
        if (!res.startsWith("http")) null else res.removeSuffix("*")
    }.getOrNull()

    /** True for the notice clip MovieBox hands to callers it does not trust. */
    fun isDecoy(url: String, cfg: Cfg): Boolean =
        cfg.rejectUrlParts.any { it.isNotBlank() && url.contains(it) }.also { if (it) lastDecoyAt = System.currentTimeMillis() }

    /**
     * When MovieBox last handed this phone its "Update now" advert instead of a video (1.2.49).
     * Measured 2026-10-12: 5 of 50 sampled episodes got ONLY that clip (Blue Box [Hindi] every
     * episode, Overgeared ep 3 …). The clip is refused, so nothing plays — and the player used to
     * say "Could not reach MovieHouse", which sent people checking their internet. Now it can say what
     * really happened.
     */
    @Volatile var lastDecoyAt = 0L
        private set

    /** The advert was seen in the last [withinMs] — i.e. during the resolve that just failed. */
    fun decoySeenRecently(withinMs: Long = 90_000L, now: Long = System.currentTimeMillis()): Boolean =
        lastDecoyAt > 0 && now - lastDecoyAt in 0..withinMs

    /** "1080,720,480" -> 1080. The first entry is always the best one on offer. */
    fun bestHeight(resolutions: String?): Int? =
        resolutions?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.maxOrNull()

    /** Two links to the same copy differ only in their signature, so compare the path. */
    fun fileIdentity(url: String): String = url.substringBefore('?')

    /**
     * Which episode a source belongs to, from the id this file writes.
     *
     * Every source built here is identified `<origin>:<subjectId>:<se>:<ep>:<family>:<rest>`,
     * so the first four fields are the episode and everything after them is which copy of it.
     * Two sources sharing this prefix are two rungs of the same thing — which is what the
     * Quality menu offers when the copy playing is one whole file per rung rather than one
     * adaptive stream (see ui/player/QualityMenu.kt). Null for anything not built here, so a
     * third-party source never joins a rung family.
     */
    fun rungFamily(id: String): String? {
        if (!id.startsWith(SOURCE_ID_PREFIX)) return null
        val parts = id.split(":")
        if (parts.size < 4) return null
        return parts.take(4).joinToString(":")
    }

    /**
     * The third family: `play-info`'s own `resources[]`, which nothing in this app read
     * until 1.2.5.
     *
     * Measured against origin on 2026-09-17 while working through every title the owner
     * reported as "MovieBox plays it, we do not". `play-info/v2` answers with TWO arrays,
     * and for a large share of titles the first one is empty and the second one holds the
     * whole film or episode:
     *
     *     Fatherhood se1 ep1     streams: 0   resources: 1   1080p h264  1117 s
     *                            -> https://bcdnt.hakunaymatata.com/resource/<md5>.mp4
     *                            Range probe: HTTP 206, video/mp4, 337,455,929 bytes
     *     Tohfa se1 ep2          streams: 0   resources: 1   1080p       1608 s
     *     Love In Paris se1 ep1  streams: 0   resources: 3   1080/720/480  93 s
     *
     * Of the 84 distinct (title, season, episode) failures on real 1.2.4 devices, 30 are
     * exactly this: a playable file sitting in an array the resolver never opened. The
     * entries are `linkType: "OutsideUrl"` plain progressive MP4 — no cookie, no manifest
     * — so they need no signing beyond the `sign`/`t` already in the query.
     *
     * Everything the other two families are gated on is gated on here too: MovieBox's own
     * episode numbers must match the request, the declared duration must not contradict
     * our catalogue's ([MbIdentity.durationOk]), the measured decoy list is applied, and a
     * file already found by another family is not offered twice. One caveat learned from
     * the same measurement: several entries repeat ONE url under different `resolution`
     * labels (Aadhi Gharwali ep4 offers the identical file as both "1080p" and "360p"), so
     * the labels are not trusted for anything except ordering, and the player reports the
     * height it actually decodes.
     */
    fun playFiles(
        play: JSONObject?, cfg: Cfg, subjectId: String, se: Int, ep: Int, label: String,
        expectMin: Int? = null, skipUrls: Set<String> = emptySet(),
    ): List<PlaySource> {
        val arr = play?.optJSONArray("resources") ?: return emptyList()
        val out = mutableListOf<PlaySource>()
        val seen = skipUrls.toMutableSet()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val url = r.optString("url").ifBlank { r.optString("resourceLink") }
            if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) continue
            // Series entries carry their own numbers; a film's are 0. An entry for
            // another episode is another episode's video, never this one's.
            val rse = r.optInt("se")
            val rep = r.optInt("ep")
            if (se > 0 || ep > 0) { if ((rse != 0 || rep != 0) && (rse != se || rep != ep)) continue }
            val dur = r.optInt("duration")
            if (!MbIdentity.durationOk(expectMin, dur)) continue
            val height = r.optString("resolution").filter { it.isDigit() }.toIntOrNull()
            if (!seen.add(fileIdentity(url))) {
                // The same copy under a second label. Keep the better of the two labels
                // rather than whichever came first: Aadhi Gharwali ep4 lists one file as
                // "360p" and then as "1080p", in that order, and offering it as 360p would
                // understate what the viewer is being given.
                val at = out.indexOfFirst { fileIdentity(it.url) == fileIdentity(url) }
                if (at >= 0 && (height ?: 0) > (out[at].height ?: 0)) {
                    out[at] = out[at].copy(height = height, quality = height?.let { "${it}p" } ?: "Auto")
                }
                continue
            }
            out.add(
                PlaySource(
                    id = "moviebox-mb:$subjectId:$se:$ep:play:" + fileIdentity(url).takeLast(24),
                    provider = "",                                    // numbered by the caller
                    label = label,
                    quality = height?.let { "${it}p" } ?: "Auto",
                    type = "mp4",
                    url = url,
                    headers = mapOf("User-Agent" to cfg.userAgent),
                    mime = "video/mp4",
                    codec = r.optString("codec").ifBlank { "h264" },
                    height = height,
                    why = label,
                    // No byte count is published here. The download sheet asks the file
                    // itself with a Range request rather than showing a guess.
                    bytes = 0L,
                    seconds = dur,
                    edgeBlind = true,
                    origin = true,
                    uhd = (height ?: 0) >= 2000,
                )
            )
        }
        // Best label first, so the viewer's default is MovieBox's best copy.
        return out.sortedByDescending { it.height ?: 0 }
    }

    /**
     * The signed files MovieBox keeps for a subject, read out of `subject-api/get`.
     *
     * This is MovieBox's *second* way of handing a title over, and it is the reason some
     * titles played while others did not. `play-info` answers with a signed CloudFront
     * cookie naming a DASH folder — but for a good number of subjects that cookie is
     * simply empty, and a resolver that knows only the cookie has nothing left to try.
     * Measured live on 2026-09-12: `Mandaadi[CAM]` (2237794012843369344) and its Tamil
     * dub (957873460620018352) both answer with an empty signCookie, which is exactly
     * the title the viewer reported as "Could not reach MovieHouse" while it played in
     * MovieBox's own app.
     *
     * Their real copies are here instead, one entry per resolution, on
     * `bcdn.hakunaymatata.com/resource/<md5>.mp4?sign=..&t=<expiry>`. Probed the same
     * day with a Range request: HTTP 206, `video/mp4`, and the byte count the entry
     * declares (Mandaadi 480p = 578,304,546 B, 1080p = 2,948,446,606 B). Note that
     * `subject-api/resource` never shows these — it keeps returning the shared decoy —
     * so `get` is the only endpoint that exposes them.
     *
     * Sampled across 39 movies: 39 had files here, 37 had a cookie, 2 had files only
     * (dead before this) and none had neither. Both families are therefore collected
     * on every resolve, and nothing is filtered out by guesswork: only the gateway's
     * measured decoy list and MovieBox's own episode numbers decide what is dropped.
     */
    fun filesFrom(
        data: JSONObject?, cfg: Cfg, subjectId: String, se: Int, ep: Int, label: String,
    ): List<PlaySource> {
        val detectors = data?.optJSONArray("resourceDetectors") ?: return emptyList()
        // vip flag travels next to the source: a membership-gated copy is still offered,
        // just after the free ones, because MovieBox does hand some of them over.
        val found = mutableListOf<Pair<PlaySource, Boolean>>()
        val seen = mutableSetOf<String>()

        fun add(url: String, size: Long, height: Int?, codec: String, resourceId: String, vip: Boolean) {
            if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) return
            if (size in 1 until cfg.minBytes) return                 // never a film or an episode
            if (!seen.add(fileIdentity(url))) return
            found.add(
                PlaySource(
                    id = "moviebox-mb:$subjectId:$se:$ep:file:$resourceId",
                    provider = "",                                    // numbered by the caller
                    label = label,
                    quality = height?.let { "${it}p" } ?: "Auto",
                    type = "mp4",
                    url = url,
                    headers = mapOf("User-Agent" to cfg.userAgent),
                    mime = "video/mp4",
                    codec = codec,
                    height = height,
                    why = label,
                    // Declared by MovieBox and confirmed by a Range probe, so the download
                    // sheet can show a real size instead of one estimated from a bitrate.
                    bytes = size,
                    edgeBlind = true,
                    origin = true,
                    uhd = (height ?: 0) >= 2000,
                ) to vip
            )
        }

        for (i in 0 until detectors.length()) {
            val det = detectors.optJSONObject(i) ?: continue
            val list = det.optJSONArray("resolutionList")
            for (k in 0 until (list?.length() ?: 0)) {
                val r = list!!.optJSONObject(k) ?: continue
                // Series entries carry their own se/ep; a movie's are 0. Anything for
                // another episode belongs to another request, not to this one.
                //
                // An entry that declares no episode at all used to be accepted for every
                // episode, on the reasoning that it could not be wrong if it said nothing.
                // It can: one unlabelled file then answers for all ten episodes of a
                // season, which is the "episode 2 plays episode 1" the owner reported.
                // For an episode request the numbers must now be present and equal.
                val rse = r.optInt("se")
                val rep = r.optInt("ep")
                if (se > 0 || ep > 0) { if (rse != se || rep != ep) continue }
                else if (rse != 0 || rep != 0) continue
                add(
                    url = r.optString("resourceLink"),
                    size = r.optString("size").toLongOrNull() ?: 0L,
                    height = r.optInt("resolution").takeIf { it > 0 },
                    codec = r.optString("codecName").ifBlank { det.optString("codecName") }.ifBlank { "h264" },
                    resourceId = r.optString("resourceId"),
                    vip = r.optInt("requireMemberType") > 0,
                )
            }
            // The detector's own download link is the same family and sometimes the only
            // entry a subject has, so it is taken too — deduped against the list above.
            if (se <= 0 && ep <= 0) add(
                url = det.optString("downloadUrl"),
                size = det.optString("firstSize").toLongOrNull() ?: 0L,
                height = null,
                codec = det.optString("codecName").ifBlank { "h264" },
                resourceId = det.optString("resourceId"),
                vip = false,
            )
        }
        // Best picture first: MovieBox's own top quality is what the viewer asked to have.
        return found
            .sortedWith(compareBy({ it.second }, { -(it.first.height ?: 0) }))
            .map { it.first }
    }

    /**
     * One downloadable copy the catalogue lists for a subject: which episode it is, which rung,
     * how big, and where. A series subject's `subject-api/get` carries every episode's files in
     * one answer (each `resolutionList` entry names its own `se`/`ep`), which is why the reference
     * app can show a whole season of per-episode sizes the instant the sheet opens.
     */
    class DownloadFile(
        val se: Int,
        val ep: Int,
        val height: Int?,
        val bytes: Long,
        val url: String,
        val codec: String,
        val vip: Boolean,
        val resourceId: String,
        // The file's own length in seconds, when the catalogue states it (mm:ss on the row is
        // MovieBox's own number, never a guess). 0 when this entry does not carry one.
        val durationSec: Int = 0,
        // CloudFront serves these signed files only to the app's own User-Agent, so the header
        // has to travel with the file or the download is refused — same as the play sources carry.
        val headers: Map<String, String> = emptyMap(),
        /**
         * `"mp4"` for a whole progressive file, `"dash"` for one representation of a manifest.
         *
         * A rung that exists only inside the adaptive stream (Neagley publishes 1080/720/480 in
         * one DASH manifest and a single progressive copy) is a real, downloadable rung — Media3
         * pins the exact representation with its StreamKeys — so it belongs on the sheet instead
         * of being reported as "Not available". Default `"mp4"`, so every existing caller and
         * every test keeps its meaning.
         */
        val kind: String = "mp4",
    )

    /**
     * EVERY EPISODE'S DOWNLOADABLE FILES FROM ONE SUBJECT READ (owner, 2026-09-22)
     * -----------------------------------------------------------------------------------
     * *"আমাদের Download এর ওইখানে Moviebox এর মতো সঠিকগুলো নাই ... Download অপশনে চাপলে প্রচুর
     * লোডিং নেয় আর Moviebox এ কই লোডিং নেয়"*. The reference app takes no per-server loading
     * because it does not probe servers: it reads this one list — `resourceDetectors[]
     * .resolutionList[]`, each entry a real file with its own `se`/`ep`, `resolution` and byte
     * `size` (measured 2026-09-15, confirmed by a Range probe) — and lays out the season from it.
     *
     * This is the raw of [filesFrom] with the episode numbers KEPT instead of filtered to one, so
     * the download sheet can group by rung into 480P/1080P tabs and show each episode's real size.
     * The same decoy list and minimum-size floor apply; nothing is invented.
     */
    fun downloadFilesAll(data: JSONObject?, cfg: Cfg, subjectId: String): List<DownloadFile> {
        val detectors = data?.optJSONArray("resourceDetectors") ?: return emptyList()
        val out = mutableListOf<DownloadFile>()
        val seen = mutableSetOf<String>()
        for (i in 0 until detectors.length()) {
            val det = detectors.optJSONObject(i) ?: continue
            val list = det.optJSONArray("resolutionList")
            for (k in 0 until (list?.length() ?: 0)) {
                val r = list!!.optJSONObject(k) ?: continue
                val url = r.optString("resourceLink")
                if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) continue
                val size = r.optString("size").toLongOrNull() ?: 0L
                // A byte count that is present but far too small to be a film or an episode is a
                // trailer or a decoy, never the copy a viewer meant to save. Zero (unstated) is
                // kept: some real entries publish no size, and the sheet then shows the duration.
                if (size in 1 until cfg.minBytes) continue
                if (!seen.add(fileIdentity(url))) continue
                out.add(
                    DownloadFile(
                        se = r.optInt("se"),
                        ep = r.optInt("ep"),
                        height = r.optInt("resolution").takeIf { it > 0 },
                        bytes = size,
                        url = url,
                        codec = r.optString("codecName").ifBlank { det.optString("codecName") }.ifBlank { "h264" },
                        vip = r.optInt("requireMemberType") > 0,
                        resourceId = r.optString("resourceId"),
                        durationSec = r.optInt("duration"),
                        headers = mapOf("User-Agent" to cfg.userAgent),
                    )
                )
            }
        }
        return out
    }

    /** [downloadFilesAll] for one subject, fetched from the same detail read the editions use. */
    suspend fun downloadFiles(cfg: Cfg, subjectId: String): List<DownloadFile> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val p = cfg.path("detail", "/wefeed-mobile-bff/subject-api/get") + "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")
        downloadFilesAll(data, cfg, subjectId)
    }

    // ---------------------------------------------------------------- network

    /*
     * SIX REQUESTS AT ONCE NEED MORE ROOM THAN ONE DID (owner, 2026-09-20)
     * =============================================================================
     * *"১.২.৪ এ শর্টস চলত, নতুন বিল্ডে চলে না"* — so the question was what changed on this
     * path between those two builds, and the answer is that 1.2.4 asked for ONE of these at a
     * time while this one asks for six. Six sockets opened together on a thin mobile link do
     * not each get the speed one socket got: they share it, so every one of them takes
     * longer, and a budget that fitted a single request starts expiring all six at once. A
     * batch that times out is not a slow batch — it is an EMPTY feed, which is exactly what
     * his phone reported (30 subjects asked, 0 kept, origin answering 200 throughout).
     *
     * Measured here on 2026-09-20: one short's play address answers in about 0.3 s and six
     * together in about 1.6-1.9 s. That is a datacentre link; on a phone in Dhaka the same
     * six take far longer, and 8 s to connect plus 15 s to read is not a budget with any
     * slack in it. Raised so a slow six cannot masquerade as an empty section.
     */
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * One visitor token and one warm host PER CONFIG, not per app.
     *
     * There are two MovieBox front doors, and they mint their own tokens: the phone API
     * (`api*.aoneroom.com/wefeed-mobile-bff`) and the TV API
     * (`tv.aoneroom.com/wefeed-tv-bff`, the `tv` block of the same recipe). A single
     * shared token meant the second door's call went out with the first door's
     * Authorization and was refused, then re-minted, then refused again. Keyed by the
     * config's first host, which is what distinguishes them.
     */
    private val tokens = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()
    private val goodHosts = java.util.concurrent.ConcurrentHashMap<String, String>()
    private const val TOKEN_TTL = 6 * 60 * 60 * 1000L

    private fun cfgKey(cfg: Cfg): String = cfg.hosts.firstOrNull().orEmpty()

    private fun tokenOf(cfg: Cfg): String? {
        val t = tokens[cfgKey(cfg)] ?: return null
        return if (System.currentTimeMillis() - t.second < TOKEN_TTL) t.first else null
    }

    /*
     * THE DEVICE ID WAS THE SAME ON EVERY PHONE, AND MOVIEBOX BLOCKED IT
     * =========================================================================
     * THE OWNER, 2026-09-27: *“এখন কেনো কিছু কিছু ভিডিওতে Mp4 এবং কিছু কিছু ভিডিওতে কেনো
     * DASH নাই এটা কি আমাদের নিজেদের ভুল নাকি সত্যিই নাই?”* — ours, and this line was it.
     *
     * `md5(APPLICATION_ID + Build.MODEL)` is not a device id. It is a MODEL id: every
     * Redmi 23078RKD5C running MovieHouse sent MovieBox the same one, and so did every
     * probe this project ever ran from a server. MovieBox counts requests per device, and
     * once that single identity crossed their limit they stopped serving it — not with a
     * ban page, but with the quietest possible answer:
     *
     *   MEASURED 2026-09-27, api6.aoneroom.com, one process, four seconds apart:
     *     device_id = md5("dev.sourovstore.moviehouse23078RKD5C")   (what we shipped)
     *        visitor-login              200 ok, token minted
     *        subject-api/search/v2      406 {"message":"find no content"}
     *        subject-api/play-info/v2   406 {"message":"find no content"}
     *        subject-api/get            406 {"message":"find no content"}
     *     device_id = a fresh random 32-hex string, everything else byte-identical:
     *        visitor-login              200 ok
     *        subject-api/search/v2      200 ok, 5 results
     *        subject-api/play-info/v2   200 ok, streams + signed DASH folder
     *
     * Repeated on all six reachable hosts, with and without a Bangladeshi proxy, under
     * eight `region` values and under their newest app version: the identity is the only
     * variable that changes the answer. While it was blocked the app got NO MovieBox source
     * at all — no MP4, no DASH, no signed folder — and fell through to whatever the
     * gateway's third-party resolvers happened to have, which is exactly the "sometimes MP4,
     * sometimes DASH, sometimes one server" he is describing.
     *
     * The id is now per device: a hash of `Account.deviceKey`, which is itself a salted
     * SHA-256 of ANDROID_ID, hashed again under a different prefix so the identity MovieBox
     * sees cannot be joined to the one our own account server sees. Stable across restarts
     * and reinstalls, different on every handset, and it still says nothing about the viewer.
     * The recipe is deliberately NOT allowed to supply this value: one id in the recipe would
     * put every phone back behind a single identity, which is the bug.
     */
    @Volatile private var fallbackId: String = ""

    /** The identity MovieBox sees, from this phone's own stable key. Pure, so it is tested. */
    fun mbDeviceId(stableKey: String, fallback: String): String =
        md5Hex("mb:" + stableKey.ifBlank { fallback })

    private fun deviceId(): String {
        val key = runCatching { dev.sourovstore.moviehouse.account.Account.deviceKey }
            .getOrNull().orEmpty()
        if (key.isBlank() && fallbackId.isBlank()) {
            fallbackId = java.util.UUID.randomUUID().toString()
        }
        return mbDeviceId(key, fallbackId)
    }

    private fun clientInfoHeader(cfg: Cfg): String {
        val j = JSONObject(cfg.clientInfo.toString())
        // Always ours, never the recipe's: see above.
        j.put("device_id", deviceId())
        // The app asks in English, always. Their answers localise their own labels
        // (genre names first of all) to this language, the app's UI is English-only,
        // and a recipe served for one night's experiment once talked real phones
        // into Bengali labels (2026-11-07). No recipe may do that again.
        j.put("system_language", "en")
        return j.toString()
    }

    /** Signed, and therefore not negotiable: bare, no charset. See [headersFor]. */
    const val CONTENT_TYPE = "application/json"

    class Answer(val code: Int, val body: String?)

    /**
     * What the last call really got back, so a handset's failure can be read off the
     * diagnostic line instead of guessed at. Before this existed the only evidence of
     * the 407 below was "streams=0 in 0.6 s", which fits half a dozen causes.
     */
    @Volatile var lastHttp: Int = 0
        private set

    /*
     * HTTP 200 IS NOT THE SAME THING AS ACCEPTANCE (measured 2026-09-20)
     * =============================================================================
     * Their API refuses a request with a perfectly happy status code and a non-zero `code`
     * in the body. That is why a handset can report `http 200` and still keep nothing, and
     * why "answered" on its own is not evidence. The code is kept for the same reason
     * [lastHttp] is: so the next report from a phone says WHY it got nothing.
     */
    @Volatile var lastJsonCode: Int = -1
        private set

    /** Short label of the host that answered last ("api6"), for the same reason. */
    @Volatile var lastHost: String = ""
        private set

    private fun hostLabel(host: String): String =
        host.removePrefix("https://").removePrefix("http://").substringBefore('.')

    /**
     * Every header MovieBox inspects, as data, so the contract can be asserted by a
     * test instead of only by the live API.
     *
     * Content-Type is the one that mattered: the signature covers a content type of
     * exactly "application/json" for EVERY method, and MovieBox recomputes it from
     * the headers that actually arrive. OkHttp attaches Content-Type only when there
     * is a request body, so every GET went out without it and was refused — which is
     * why MovieBox was dark on real phones for two releases while a datacentre probe,
     * which happened to send the header, kept working. Measured against the live API
     * on 2026-09-12, the same play-info GET three ways:
     *
     *     Content-Type: application/json                -> 200, streams:1
     *     no Content-Type header                        -> 407 Signature invalid
     *     Content-Type: application/json; charset=utf-8 -> 407 Signature invalid
     *
     * So it is set here for every method, and never with a charset. POST is signed the
     * same way and is just as strict, measured live on the same day against
     * subject-api/search with a valid visitor token:
     *
     *     Content-Type: application/json                -> 200, 5 rows
     *     Content-Type: application/json; charset=utf-8 -> 407 Signature invalid
     *     no Content-Type header                        -> 407 Signature invalid
     *
     * That charset was not written by hand anywhere: OkHttp's String.toRequestBody
     * appends "; charset=utf-8" whenever the media type has no charset, so every POST
     * -- including visitor-login, which every other call needs a token from -- was
     * refused too. The body is therefore handed over as bytes, which OkHttp leaves
     * alone. See [call] and MovieBoxWireHeaderTest, which reads both off a real socket.
     */
    fun headersFor(cfg: Cfg, ts: Long, sig: String, token: String?): Map<String, String> {
        val h = linkedMapOf(
            "User-Agent" to cfg.userAgent,
            "Accept" to CONTENT_TYPE,
            "Content-Type" to CONTENT_TYPE,
            "x-client-token" to clientToken(ts),
            "x-tr-signature" to sig,
            "x-client-info" to clientInfoHeader(cfg),
            "x-client-status" to "0",
        )
        if (!token.isNullOrBlank()) h["Authorization"] = "Bearer $token"
        return h
    }

    /**
     * Visible to tests on purpose: a unit test points it at a local server and reads the
     * headers off the wire, so "the Content-Type really arrives on a GET" is a checked
     * fact rather than a belief about OkHttp. See MovieBoxWireHeaderTest.
     */
    fun call(cfg: Cfg, host: String, pathWithQuery: String, method: String, body: String?, signPath: String? = null): Answer {
        val ts = System.currentTimeMillis()
        // [signPath] lets the signature name a different string from the one on the wire:
        // their server canonicalises over the DECODED query, so a keyword with a space is
        // signed raw while the URL itself is sent percent-encoded. See [searchSuggest].
        val sig = signature(cfg.signKey, canonical(method, ts, body, signPath ?: pathWithQuery), cfg.sigVersion, ts)
        val b = Request.Builder().url(host + pathWithQuery)
        for ((name, value) in headersFor(cfg, ts, sig, tokenOf(cfg))) b.header(name, value)
        // Bytes, not String: String.toRequestBody would append "; charset=utf-8".
        if (method == "POST") {
            b.post((body ?: "{}").toByteArray().toRequestBody(CONTENT_TYPE.toMediaType()))
        }
        val answer = runCatching {
            client.newCall(b.build()).execute().use { r -> Answer(r.code, r.body?.string()) }
        }.getOrElse { Answer(-1, null) }
        lastHttp = answer.code
        lastHost = hostLabel(host)
        return answer
    }

    /** Tries the host that worked last, then the rest of the pool. */
    private fun rotateOnce(cfg: Cfg, pathWithQuery: String, method: String, body: String?, signPath: String? = null): Pair<String, JSONObject>? {
        val order = (listOfNotNull(goodHosts[cfgKey(cfg)]) + cfg.hosts).distinct()
        for (host in order) {
            val a = call(cfg, host, pathWithQuery, method, body, signPath)
            if (a.code == 200 && a.body != null) {
                val j = runCatching { JSONObject(a.body) }.getOrNull() ?: continue
                if (j.optInt("code", 0) == 0) {
                    goodHosts[cfgKey(cfg)] = host
                    lastJsonCode = 0
                    return host to j
                }
                lastJsonCode = j.optInt("code", 0)
            }
            if (a.code !in cfg.rotateOn && a.code != -1) return null   // a real answer, just not a good one
        }
        return null
    }

    /*
     * A REFUSED TOKEN MINTS ITS OWN REPLACEMENT (owner, 2026-09-20)
     * =============================================================================
     * *"শর্টস এখনো চলে না"* — and measured on the live origin the same day, the one refusal
     * on this path that never recovers is 401. Their handset answers a stale token with
     * `401` and `401` is NOT in [Recipe.rotateOn] (measured: 403, 406, 407, 429, 500, 502,
     * 503, 504), so [rotateOnce] treats it as "a real answer, just not a good one" and walks
     * away; [ensureToken] had already returned true from the cached token, so the shorts ask
     * comes back empty and nothing anywhere says why. Measured on the origin: a short's
     * mini-list answers `200 code 0` normally and `401 code 401` with a dead token.
     *
     * So 401 gets the one treatment that fixes it: drop the cached token, mint a fresh one,
     * and ask again — once, never in a loop.
     */
    private fun rotate(
        cfg: Cfg, pathWithQuery: String, method: String, body: String?, heal: Boolean = true,
        signPath: String? = null,
    ): Pair<String, JSONObject>? {
        // The page's own shelves are kept on disk and served from there with no connection
        // — see OfflineShelves. Everything else behaves exactly as before.
        if (!OfflineShelves.eligible(pathWithQuery)) return rotateLive(cfg, pathWithQuery, method, body, heal, signPath)
        val k = OfflineShelves.key(method, pathWithQuery, body)
        fun fromDisk(): Pair<String, JSONObject>? =
            OfflineShelves.get(k)?.let { t -> runCatching { JSONObject(t) }.getOrNull() }?.let { "disk" to it }
        if (!Connectivity.online) return fromDisk()
        val got = rotateLive(cfg, pathWithQuery, method, body, heal, signPath)
        if (got != null) { OfflineShelves.put(k, got.second.toString()); return got }
        return if (lastHttp == -1) fromDisk() else null
    }

    private fun rotateLive(
        cfg: Cfg, pathWithQuery: String, method: String, body: String?, heal: Boolean = true,
        signPath: String? = null,
    ): Pair<String, JSONObject>? {
        val got = rotateOnce(cfg, pathWithQuery, method, body, signPath)
        if (got != null) return got
        if (heal && lastHttp == 401) {
            tokens.remove(cfgKey(cfg))
            if (mintToken(cfg)) return rotateOnce(cfg, pathWithQuery, method, body, signPath)
        }
        return null
    }

    /** A brand-new visitor token for this config, or false when their login refuses too. */
    private fun mintToken(cfg: Cfg): Boolean {
        val r = rotate(
            cfg, cfg.path("login", "/wefeed-mobile-bff/user-api/visitor-login"), "POST", "{}",
            heal = false,
        ) ?: return false
        val t = r.second.optJSONObject("data")?.optString("token").orEmpty()
        if (t.isBlank()) return false
        tokens[cfgKey(cfg)] = t to System.currentTimeMillis()
        return true
    }

    /*
     * ONE TOKEN FOR SIX CALLERS (owner, 2026-09-20)
     * =============================================================================
     * The clips feed asks for six subjects at once, and every one of those six used to walk
     * in here, find no token, and mint its own — six simultaneous logins for one handset.
     * Whether their side tolerates that is not something to bet a release on, and none of
     * the work needs it: the first caller mints, the other five wait and use it.
     */
    @Synchronized
    private fun ensureToken(cfg: Cfg): Boolean {
        if (tokenOf(cfg) != null) return true
        // No connection: nothing can be minted, but the shelves kept on disk can still be
        // read (OfflineShelves), so the caller is let through to ask for them.
        if (!Connectivity.online) return true
        tokens.remove(cfgKey(cfg))
        return mintToken(cfg)
    }

    // ---------------------------------------------------------------- queries

    /**
     * Search rows in the same shape the h5 path produced, so the existing matching and
     * card-building code needs no second implementation. `data.results[]` groups the
     * hits by topic, and every group's `subjects[]` is what we want.
     */
    /**
     * THEIR SEARCH TABS ARE WORDS, NOT NUMBERS (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"বিশেষ করে Music এরটাতো সার্চ অনুযায়ী কাজই করে না"* — a music search found almost
     * nothing, and a search could not be narrowed to films or series at all.
     *
     * The reason, measured on 2026-09-16: `tabId` on this endpoint takes THEIR OWN TAB
     * NAMES as strings, and a number is silently answered with nothing. `tabId: 4`
     * (their music channel's numeric id, which is what we were sending) returns 0 rows;
     * `tabId: "Music"` returns twenty songs — every one of them subjectType 6. Verified
     * for "arijit singh": All 21 mixed rows, Movie 20 films, TV 20 series, ShortTV 2
     * shorts, Music 20 songs, Sports 20, Education 2. `subjectType` really is ignored,
     * as the older note here said, so this is the field that does the work.
     *
     * The names are their own spelling and belong in [SEARCH_TABS].
     */
    val SEARCH_TABS = listOf("All", "Movie", "TV", "ShortTV", "Music", "Sports", "Education")

    suspend fun searchItems(
        cfg: Cfg, keyword: String, perPage: Int = 20, page: Int = 1, tab: String = "All",
    ): JSONArray =
        withContext(Dispatchers.IO) {
            val out = JSONArray()
            if (!cfg.usable || keyword.isBlank() || !ensureToken(cfg)) return@withContext out
            val body = JSONObject()
                .put("keyword", keyword).put("page", page.coerceAtLeast(1)).put("perPage", perPage.coerceIn(1, PER_PAGE_MAX))
                .put("subjectType", "All")
                .put("tabId", tab.ifBlank { "All" })
                .toString()
            val r = rotate(cfg, cfg.path("search", "/wefeed-mobile-bff/subject-api/search/v2"), "POST", body)
                ?: return@withContext out
            val groups = r.second.optJSONObject("data")?.optJSONArray("results")
            for (i in 0 until (groups?.length() ?: 0)) {
                val subs = groups!!.optJSONObject(i)?.optJSONArray("subjects") ?: continue
                for (k in 0 until subs.length()) subs.optJSONObject(k)?.let { out.put(it) }
            }
            out
        }

    /**
     * Search on the TV service: `GET search/result`, the TV app's own search.
     *
     * The phone door's search has refused every host since 2026-11-29 (measured per
     * host, 14 asks, 0 answers), while this one answers: measured live 2026-12-01,
     * "nine to six" returns 18 rows including both editions with hasResource true,
     * and each row carries the same fields [searchItems] rows carry (subjectId,
     * title, subjectType, cover, releaseDate), so the rows feed the same consumers.
     *
     * Two shape differences from the phone door: it is a GET, and the answer's rows
     * sit flat under `data.items` rather than grouped under `results[].subjects`.
     * The signing rule is the one [searchSuggest] documents: sign the RAW keyword,
     * send it percent-encoded — signing the encoded form is refused 407.
     */
    suspend fun searchItemsTv(
        cfg: Cfg, keyword: String, perPage: Int = 20, page: Int = 1,
    ): JSONArray =
        withContext(Dispatchers.IO) {
            val out = JSONArray()
            if (!cfg.usable || keyword.isBlank() || !ensureToken(cfg)) return@withContext out
            val base = cfg.path("searchResult", "/wefeed-tv-bff/search/result")
            val pg = page.coerceAtLeast(1)
            val pp = perPage.coerceIn(1, PER_PAGE_MAX)
            val encoded = java.net.URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
            val wire = "$base?keyword=$encoded&page=$pg&perPage=$pp"
            val signed = "$base?keyword=$keyword&page=$pg&perPage=$pp"
            val r = rotate(cfg, wire, "GET", null, signPath = signed) ?: return@withContext out
            val items = r.second.optJSONObject("data")?.optJSONArray("items") ?: return@withContext out
            for (i in 0 until items.length()) items.optJSONObject(i)?.let { out.put(it) }
            out
        }

    /**
     * WHAT TO TYPE NEXT — their own suggestion list (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"এখান টাইপের সাথে সাথে যেগুলো মিলে সেই অনুযায়ী সাজেস্ট করে না প্রায় পুরোটা টাইটেলই লেখা লাগে"*
     * — and he is right: nothing in this app had ever asked them for suggestions.
     *
     * They publish them: `subject-api/search-suggest?keyword=` answers `data.items[].word`,
     * twenty of them from four letters ("toxi" → "toxic movie hindi", "toxic [hindi]",
     * "toxic full movie" …), measured 2026-09-16.
     *
     * One trap, and it is why this is worth a note: the signature must be computed over the
     * **raw** keyword, while the request itself carries it percent-encoded. Signing the
     * encoded form is refused with 407 "Signature invalid" the moment a keyword contains a
     * space — which is most of them. Verified both ways on the live API. OkHttp encodes the
     * query for us, so the canonical string is built from the raw text on purpose.
     */
    suspend fun searchSuggest(cfg: Cfg, keyword: String, limit: Int = 10): List<String> =
        withContext(Dispatchers.IO) {
            val kw = keyword.trim()
            if (!cfg.usable || kw.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
            val base = cfg.path("searchSuggest", "/wefeed-mobile-bff/subject-api/search-suggest")
            /*
             * THE SPACE THAT ATE THE SUGGESTIONS (owner, 2026-10-24)
             * =============================================================================
             * *"Music এ কোনো গান সার্চ করতে গেলে টাইপ করার সাথে সাথেই সেই অনুযায়ী সাজেস্ট করে না"*.
             * A song's name is two or three words, and the keyword went into the URL raw. Measured
             * live on 2026-10-25 with the app's own signing: "keyword=tup" answers 200 with words,
             * while "keyword=arijit singh" is refused **407 Signature invalid on every host** —
             * the space reaches the wire raw, their server reads the request target only up to
             * the space, and the signature no longer matches. In the app the 407 was silent:
             * the ask is wrapped in a runCatching, so a one-word query showed suggestions and a
             * song's real name showed nothing, with no error anywhere (filmed on the emulator,
             * app 1.2.43: "arijit" → five suggestions; "arijit singh" → none).
             *
             * What is SIGNED stays the raw keyword, and only what is SENT is encoded — measured
             * both ways on the live API: signing over "keyword=arijit%20singh" is 407 even when
             * the wire carries exactly that, while signing over the raw space and sending %20 is
             * 200. So the signature target keeps the raw text and the URL gets %20.
             */
            val encoded = java.net.URLEncoder.encode(kw, "UTF-8").replace("+", "%20")
            val r = rotate(cfg, "$base?keyword=$encoded", "GET", null, signPath = "$base?keyword=$kw")
                ?: return@withContext emptyList()
            val items = r.second.optJSONObject("data")?.optJSONArray("items")
                ?: return@withContext emptyList()
            val out = LinkedHashSet<String>()
            for (i in 0 until items.length()) {
                val w = items.optJSONObject(i)?.optString("word")?.trim().orEmpty()
                if (w.isNotEmpty()) out.add(w)
                if (out.size >= limit) break
            }
            out.toList()
        }

    /**
     * MovieBox's own catalogue, one page of one section — what their home tabs are made of.
     *
     * `subject-api/list` is the only browse endpoint they still answer (`tab-list`,
     * `home-page`, `ranking-list`, `channel-list` and `filter/v2` are all 404, measured
     * 2026-09-12), and it takes the section as a number: 1 movie, 2 tv, 4 anime, 5 kids,
     * 7 short drama, 6 music, 8 games, 9 sports, 10 food. An empty or unknown `genre`
     * simply returns the whole section; a genre they do publish (Action, Erotic, Hot...)
     * filters it.
     *
     * `pager.totalCount` is a fiction — every section reports 1000000 — so paging must
     * follow `pager.hasMore` and nothing else. That is what [Page.hasMore] carries.
     *
     * Two hard limits, both measured live rather than assumed:
     *  - `perPage` above 20 is refused with HTTP 400 `LIMIT_EXCEED "up to 20"`, so it is
     *    clamped here. Asking for 24 returned an empty screen with no error anywhere.
     *  - a blank `genre` or `channelId` is not the same as leaving the field out: with
     *    `"genre":""` the answer carries no items at all. Blank fields are therefore
     *    omitted, never sent empty.
     */
    class Page(val items: JSONArray, val hasMore: Boolean)

    const val PER_PAGE_MAX = 20

    suspend fun catalogue(
        cfg: Cfg, subjectType: Int, genre: String = "", page: Int = 1, perPage: Int = PER_PAGE_MAX,
        country: String = "", classify: String = "", sort: String = "", year: String = "",
    ): Page = withContext(Dispatchers.IO) {
        val empty = Page(JSONArray(), false)
        if (!cfg.usable || !ensureToken(cfg)) return@withContext empty
        val r = rotate(cfg, cfg.path("list", "/wefeed-mobile-bff/subject-api/list"), "POST",
            listBody(subjectType, genre, page, perPage, country, classify, sort, year))
            ?: return@withContext empty
        val data = r.second.optJSONObject("data") ?: return@withContext empty
        val items = data.optJSONArray("items") ?: JSONArray()
        val more = data.optJSONObject("pager")?.optBoolean("hasMore") ?: false
        Page(items, more)
    }

    /**
     * Pure and therefore testable: the exact body MovieBox accepts. See [catalogue].
     *
     * `country` is the field that makes a national category possible, and finding it took
     * measuring rather than reading. The obvious spelling is the one the *answers* use —
     * every row carries `countryName` — and sending `countryName` is accepted, returns 200,
     * and is **silently ignored**: the rows that come back are the unfiltered catalogue.
     * So are `country`-adjacent guesses like `lang`, `language` and `tag`. The field the
     * server actually honours is plain `country`, and it is exact: on 2026-09-14, two pages
     * each for thirteen countries came back 100% from the country asked for, with
     * `hasMore` paging properly behind it (Bangladesh alone: 196 films and 162 series read
     * before the cap, none of them from anywhere else).
     *
     * The practical consequence is that a request which looks like it is filtering, and is
     * not, returns a full page of plausible-looking rows. A national shelf built on the
     * wrong spelling would have quietly shown the general catalogue under a national name.
     * That is why [MovieBoxClient.Rail.country] values are not invented: a country the
     * server does not know returns zero rows (Vietnam, Taiwan and "Hongkong, China" all do),
     * which is the same rule already applied to genres.
     */
    fun listBody(
        subjectType: Int, genre: String, page: Int, perPage: Int, country: String = "",
        classify: String = "", sort: String = "", year: String = "",
    ): String {
        val j = JSONObject()
            .put("page", page.coerceAtLeast(1))
            .put("perPage", perPage.coerceIn(1, PER_PAGE_MAX))
            .put("subjectType", subjectType)
        if (genre.isNotBlank()) j.put("genre", genre)
        // Blank is not the same as absent here, exactly as with `genre`: see the class note.
        if (country.isNotBlank()) j.put("country", country)
        /*
         * `classify` is the audio edition, and it is the field a language category is made
         * of. MovieBox does not put several audio tracks in one file (see [Dub]): a Bengali
         * or a Tamil edition is its own subject, and `classify: "Bengali dub"` is how their
         * own app asks for those subjects — measured 2026-09-15 out of the `filterType` in
         * their own category chips, then verified row by row (60 of 60 rows Bengali audio
         * for films, 59 of 60 for series).
         *
         * The danger here is the same one `country` has, and worse: a value their server
         * does not know is **accepted, answers 200 and is silently ignored**, so a shelf
         * headed "Marathi" would fill with the general Hindi-heavy catalogue. Measured on
         * 2026-09-15, exactly eight values are real for us — Hindi, Bengali, Tamil, Telugu,
         * Punjabi, Malayalam, Kannada and English `dub` — and Marathi, Bhojpuri, Gujarati,
         * Odia, Assamese, Nepali, Urdu, Korean, Japanese, Chinese, Thai and Turkish are all
         * silently ignored. Nothing here is invented, and a value that was not measured
         * must never be put in the recipe.
         *
         * `sort` is their own ordering ("ForYou" is their default, "Latest" is newest
         * first) and `year` narrows a shelf to one year; both come from the same
         * `filterType` object, so both are the recipe's to set.
         */
        if (classify.isNotBlank()) j.put("classify", classify)
        if (sort.isNotBlank()) j.put("sort", sort)
        if (year.isNotBlank()) j.put("year", year)
        return j.toString()
    }

    /**
     * One short, ready to play.
     *
     * Their short vertical dramas are not resolved the way a film is: the shorts endpoint
     * hands back a signed file URL directly, with its own cover and duration (measured
     * 2026-09-15 — 1080p, 23 MB, 131 s on the first one read, and a HEAD on that URL
     * answered 200 video/mp4 with a matching content-length). So a clip needs one call and
     * no race, which is what makes a feed of them scroll like the short-video apps do.
     */
    class Clip(
        val miniId: String,
        val subjectId: String,
        val se: Int,
        val ep: Int,
        val url: String,
        val cover: String?,
        val seconds: Int,
        /**
         * Every file this clip is published in, best first. Measured 2026-09-16 (the
         * owner's own examples): Delivery King EP1 carries 1080/720/480/360, Where is
         * Home 1080/720/480 — `video.addressList`, which this parser used to drop,
         * leaving the feed stuck on the single default file with no quality choice.
         */
        val variants: List<ClipVariant> = emptyList(),
        /** Their own share page for this exact episode, when the feed names one. */
        val link: String? = null,
        /** The default file's picture, so the surface can hold its true shape. */
        val width: Int = 0,
        val height: Int = 0,
    )

    /** One file of one clip: the address and what its picture measures. */
    class ClipVariant(
        val url: String,
        val width: Int,
        val height: Int,
        /** Their own name for the rung: "1080", "720", "480", "360". */
        val resolution: String,
        val bytes: Long,
    )

    /**
     * The shorts of one subject, in their own order.
     *
     * `subjectId` is required — asking without one is refused with PARAMS_ERROR, which is
     * how this endpoint says "a feed is made of a subject's episodes, not of everything".
     * The feed screen therefore walks the shorts catalogue (subjectType 7) and asks this
     * for each subject in turn.
     */
    /**
     * One named shelf of one of their own tab pages, with the rows it carries.
     *
     * `cat` is how that shelf pages beyond what the tab page itself serves. Their tab
     * answer gives each shelf a deeplink, and there are two kinds (measured 2026-09-16 on
     * all seventeen of their tabs):
     *
     *  • `type=/rank/all&category=<id>` — a curated chart;
     *  • `type=/home/category&categoryType=<id>` — a curated category.
     *
     * Both page through the same unsigned endpoint, twenty rows a page with no repeats
     * (verified to page 3 on four shelves of both kinds, 2026-09-16). An earlier session
     * recorded that `categoryType` shelves "have no endpoint behind them" and hard-coded
     * three of them to their first ten rows; that is now measured to be wrong, so those
     * shelves page like the rest.
     *
     * A deeplink of the third kind — `type=/movie/detail&id=…` — is not a category at all:
     * that shelf is one subject's own episode list (their Cricket and Football tabs are
     * built of those), so it carries no `cat` and holds exactly what the tab page serves.
     *
     * `types` is every `subjectType` really present in the shelf, so a shelf can be drawn
     * with the right kind of card without guessing from its name.
     */
    class TabShelf(
        val title: String,
        val subjects: JSONArray,
        val cat: String = "",
        val types: List<Int> = emptyList(),
        /**
         * The sub-tabs of a shelf that has them — their own "Trending Movies" with
         * TOP Movies / Cinema / Bollywood / South Indian / Hollywood / New Bengali /
         * New Punjabi / New Release along the top. See [tabShelvesOf].
         */
        val groups: List<TabGroup> = emptyList(),
    )

    /** One sub-tab of a shelf: their name for it, its own pageable id, its first rows. */
    class TabGroup(val title: String, val cat: String, val subjects: JSONArray)

    /** Pure: the paging id out of one of their deeplinks, or "" when it is not a category. */
    fun shelfCatOf(deeplink: String?): String {
        val dl = deeplink ?: return ""
        for (key in arrayOf("category=", "categoryType=")) {
            val at = dl.indexOf(key)
            if (at < 0) continue
            val rest = dl.substring(at + key.length)
            val id = rest.takeWhile { it.isDigit() }
            if (id.length >= 6) return id
        }
        return ""
    }

    /**
     * Pure and therefore testable: their tab page in, its named shelves out.
     *
     * Their `/tab-operating` answer is a list of sections in two shapes that carry rows —
     * `SUBJECTS_MOVIE` holds them in `subjects`, `CUSTOM` (their hand-curated collections,
     * which is all of FightZone's) nests one full `subject` inside each `customData.items`
     * entry. Banners, community posts and rank widgets carry no shelf and are passed over.
     * Titles arrive with stray spaces on some sections ("Fight Stars: Cena Action Night ")
     * and are trimmed, because a recipe rail finds its shelf by this exact name.
     */
    /** The first deeplink-shaped field on one of their section or item objects. */
    private fun firstLink(o: JSONObject): String {
        for (k in arrayOf("deepLink", "deeplink", "jumpUrl", "moreUrl", "url")) {
            val v = o.optString(k)
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }

    private fun shelfCat(section: JSONObject, subjects: JSONArray?): String {
        val own = shelfCatOf(firstLink(section))
        if (own.isNotBlank()) return own
        // Some sections carry the link on their rows instead of on themselves.
        for (i in 0 until (subjects?.length() ?: 0)) {
            val hit = shelfCatOf(subjects?.optJSONObject(i)?.let { firstLink(it) })
            if (hit.isNotBlank()) return hit
        }
        return ""
    }

    private fun typesOf(subjects: JSONArray?): List<Int> {
        val seen = LinkedHashSet<Int>()
        for (i in 0 until (subjects?.length() ?: 0)) {
            val t = subjects?.optJSONObject(i)?.optInt("subjectType", 0) ?: 0
            if (t > 0) seen.add(t)
        }
        return seen.toList()
    }

    fun tabShelvesOf(json: JSONObject?): List<TabShelf> {
        val items = json?.optJSONObject("data")?.optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<TabShelf>()
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isBlank()) continue
            val direct = o.optJSONArray("subjects")
            if (direct != null && direct.length() > 0) {
                out.add(TabShelf(title, direct, shelfCat(o, direct), typesOf(direct)))
                continue
            }
            /*
             * THEIR SHELVES WITH SUB-TABS (owner, 2026-09-16)
             * -----------------------------------------------------------------
             * Five of their live sections are `RANKING_LIST_MULTI_TAB` — Trending Movies,
             * Trending TV Series on Home, the same two on the Movies and Series tabs, and
             * WWE Must Watch Matches on Fight Zone — and our app drew **none** of them,
             * because they carry no `subjects` and no `customData`. Their rows live one
             * level down, in `rankingListData.items[]`, and each of those items is a
             * sub-tab: its own name, its own `categoryId` (which is exactly the id their
             * ranking endpoint pages, verified 2026-09-16) and its own sixteen rows.
             *
             * So the section becomes one shelf with its sub-tabs kept, which is how they
             * draw it too: chips above the row, the first one open.
             */
            val ranked = o.optJSONObject("rankingListData")?.optJSONArray("items")
            if (ranked != null && ranked.length() > 0) {
                val groups = mutableListOf<TabGroup>()
                for (k in 0 until ranked.length()) {
                    val g = ranked.optJSONObject(k) ?: continue
                    val rows = g.optJSONArray("subjects") ?: continue
                    if (rows.length() == 0) continue
                    val name = g.optString("title").trim()
                    if (name.isBlank()) continue
                    groups.add(TabGroup(name, g.optString("categoryId").trim(), rows))
                }
                if (groups.isNotEmpty()) {
                    val head = groups.first()
                    out.add(
                        TabShelf(title, head.subjects, head.cat, typesOf(head.subjects), groups)
                    )
                    continue
                }
            }
            val curated = o.optJSONObject("customData")?.optJSONArray("items") ?: continue
            val subjects = JSONArray()
            var link = ""
            for (k in 0 until curated.length()) {
                val entry = curated.optJSONObject(k) ?: continue
                entry.optJSONObject("subject")?.let { subjects.put(it) }
                if (link.isBlank()) link = firstLink(entry)
            }
            if (subjects.length() > 0) {
                val cat = shelfCatOf(firstLink(o).ifBlank { link })
                out.add(TabShelf(title, subjects, cat, typesOf(subjects)))
            }
        }
        return out
    }

    /** The named shelves of one of their tab pages. Empty on any failure. */
    suspend fun tabShelves(cfg: Cfg, tabId: Int): List<TabShelf> = withContext(Dispatchers.IO) {
        if (!cfg.usable || !ensureToken(cfg)) return@withContext emptyList()
        val path = cfg.path("tabOperating", "/wefeed-mobile-bff/tab-operating") + "?tabId=" + tabId
        val r = rotate(cfg, path, "GET", null) ?: return@withContext emptyList()
        tabShelvesOf(r.second)
    }

    /**
     * THEIR OWN BILLBOARD FOR A TAB (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"এখানে কি কিছু করা সম্ভব যেনো পোস্টার পার্ফেক্টভাবে বসে একানে কারন এখন পোস্টার ভালেমতো বুঝাই
     * যাই না মানে কেটে যায়"* — the top of the page was a portrait poster stretched into a wide
     * frame, so it was cropped and dimmed.
     *
     * Their own tab pages carry a `BANNER` section made exactly for that slot: wide artwork
     * (1280×720 up to 3840×2160), one per title, with its own rotation interval and its own
     * subject attached — and our app was not reading it. Seven such sections exist across
     * the tabs (measured 2026-09-16: Home 12 banners, Movies 8, Series 12).
     *
     * Nothing here is composed: the picture, the name and the rotation speed are theirs.
     */
    class TabBanner(
        val image: String,
        /** Their own clean display name for it ("Neagley", not "Neagley [Hindi]"). */
        val name: String,
        /** The blurred preview of this very picture, drawn while it downloads. */
        val blur: String?,
        /** The full catalogue row behind it, so a tap opens the real title. */
        val subject: JSONObject?,
        val width: Int,
        val height: Int,
    )

    /** Pure: their tab answer in, its billboard out, in their order. */
    fun tabBannersOf(json: JSONObject?): Pair<List<TabBanner>, Int> {
        val items = json?.optJSONObject("data")?.optJSONArray("items")
            ?: return emptyList<TabBanner>() to 0
        val out = mutableListOf<TabBanner>()
        var interval = 0
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val b = o.optJSONObject("banner") ?: continue
            val arr = b.optJSONArray("banners") ?: continue
            // Their own rotation speed, in seconds, as a string ("4").
            if (interval <= 0) interval = b.optString("interval").toIntOrNull() ?: 0
            for (k in 0 until arr.length()) {
                val it0 = arr.optJSONObject(k) ?: continue
                val img = it0.optJSONObject("image") ?: continue
                val url = img.optString("url")
                if (url.isBlank()) continue
                val sub = it0.optJSONObject("subject")
                val name = it0.optString("content").ifBlank { sub?.optString("title").orEmpty() }
                out.add(
                    TabBanner(
                        image = url,
                        name = name,
                        blur = img.optString("thumbnail").takeIf { t -> t.length > 6 },
                        subject = sub,
                        width = img.optInt("width", 0),
                        height = img.optInt("height", 0),
                    )
                )
            }
        }
        return out to interval
    }

    /** Their billboard for one tab, with their own rotation interval in seconds. */
    suspend fun tabBanners(cfg: Cfg, tabId: Int): Pair<List<TabBanner>, Int> =
        withContext(Dispatchers.IO) {
            if (!cfg.usable || !ensureToken(cfg)) return@withContext emptyList<TabBanner>() to 0
            val path = cfg.path("tabOperating", "/wefeed-mobile-bff/tab-operating") + "?tabId=" + tabId
            val r = rotate(cfg, path, "GET", null)
                ?: return@withContext emptyList<TabBanner>() to 0
            tabBannersOf(r.second)
        }

    /**
     * Pure: their search page's own opening lists, by kind.
     *
     * `subject-api/search-rank` answers `{movie:[…], tv:[…], everyoneSearch:[…]}` and every
     * row is a full card — cover, `corner`, imdb rating, `cornerBadge` — so the search page
     * can be theirs before a key is pressed (measured 2026-09-16: ten films, ten series,
     * `everyoneSearch` empty that day). `everyoneSearch` is read too rather than assumed
     * dead: on a day it carries rows they belong at the top, since that is their own
     * "what everyone is searching" list.
     */
    fun searchRankOf(json: JSONObject?): JSONArray {
        val d = json?.optJSONObject("data") ?: return JSONArray()
        val out = JSONArray()
        for (key in arrayOf("everyoneSearch", "movie", "tv")) {
            val arr = d.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.put(it) }
        }
        return out
    }

    /**
     * Pure: the same answer, kept apart by list — their search page shows "Everyone is
     * searching" on its own and the film and series rankings under their own tabs
     * (fragment_hot_search.xml in their own app: `everyone_search_rv`, then a ranking
     * pager). Keys are theirs: `everyoneSearch`, `movie`, `tv`.
     */
    fun searchRankParts(json: JSONObject?): Map<String, JSONArray> {
        val d = json?.optJSONObject("data") ?: return emptyMap()
        val out = LinkedHashMap<String, JSONArray>()
        for (key in arrayOf("everyoneSearch", "movie", "tv")) {
            out[key] = d.optJSONArray(key) ?: JSONArray()
        }
        return out
    }

    /** [searchRank], by list. Empty on any failure. */
    suspend fun searchRankByList(cfg: Cfg): Map<String, JSONArray> = withContext(Dispatchers.IO) {
        if (!cfg.usable || !ensureToken(cfg)) return@withContext emptyMap()
        val path = cfg.path("searchRank", "/wefeed-mobile-bff/subject-api/search-rank")
        val r = rotate(cfg, path, "GET", null) ?: return@withContext emptyMap()
        searchRankParts(r.second)
    }

    /** Their own top-searched titles. Empty on any failure — the screen simply has none. */
    suspend fun searchRank(cfg: Cfg): JSONArray = withContext(Dispatchers.IO) {
        if (!cfg.usable || !ensureToken(cfg)) return@withContext JSONArray()
        val path = cfg.path("searchRank", "/wefeed-mobile-bff/subject-api/search-rank")
        val r = rotate(cfg, path, "GET", null) ?: return@withContext JSONArray()
        searchRankOf(r.second)
    }

    /**
     * Pure: their ranking-list answer in, a page out.
     *
     * WHY `hasMore` IS NOT "A FULL PAGE'S WORTH" ANY MORE
     * -------------------------------------------------------------------------
     * The owner's report, 2026-09-16: *"south indian ইত্যাদি এরকমগুলো ... সেগুলোর আন্ডারে মাত্র
     * ওই কয়েকটাই আছে নাকি"* — opening one of their curated shelves showed only the handful
     * the home page already showed.
     *
     * This line was the whole bug. Their ranking endpoint does not fill its pages: asked
     * for twenty at a time, South Indian answers **15, then 13, then 7, then 0** — 35 real
     * titles (Bollywood 33 in 7/11/15/0, Hot Short TV 52 in 18/20/14/0, all measured
     * 2026-09-16). Reading "fewer than asked for" as "the end of the list" closed the shelf
     * after its first page, so 20 of its 35 titles were unreachable. Most of the shelves on
     * a tab are this kind (143 of the live sections), which is why he saw it everywhere.
     *
     * So a page ends the list only by coming back **empty**. That is their own signal, and
     * it is the only one they give here: this answer carries no `pager` at all.
     */
    fun rankingPageOf(json: JSONObject?, perPage: Int): Page {
        val list = json?.optJSONObject("data")?.optJSONArray("subjectList") ?: JSONArray()
        return Page(list, list.length() > 0)
    }

    /**
     * One page of one of their curated categories — what stands behind a tab shelf's
     * "More". Their tab page names each category in a deeplink (`category=<id>`), and this
     * endpoint pages it out; it lives on their web host, unsigned and tokenless (measured
     * 2026-09-16), so it is addressed by the full URL the recipe carries. The three shelves
     * whose deeplinks carry only `categoryType` have no such endpoint — a rail for one of
     * those must carry no category at all rather than a guessed one, because their list API
     * silently ignores fields it does not know and would answer with the general catalogue.
     */
    suspend fun ranking(cfg: Cfg, category: String, page: Int, perPage: Int = 20): Page =
        withContext(Dispatchers.IO) {
            val base = cfg.path("ranking", "")
            if (base.isBlank() || category.isBlank()) return@withContext Page(JSONArray(), false)
            val url = base + "?id=" + category + "&page=" + page.coerceAtLeast(1) +
                "&perPage=" + perPage.coerceIn(1, PER_PAGE_MAX)
            val k = OfflineShelves.key("GET", "ranking:" + url, null)
            val answer = if (!Connectivity.online) Answer(-1, null) else runCatching {
                client.newCall(Request.Builder().url(url).build()).execute()
                    .use { r -> Answer(r.code, r.body?.string()) }
            }.getOrElse { Answer(-1, null) }
            if (answer.code == -1) {
                // Offline (or the line dropped): the last answer for this shelf, if there is one.
                val t = OfflineShelves.get(k) ?: return@withContext Page(JSONArray(), false)
                val j = runCatching { JSONObject(t) }.getOrNull() ?: return@withContext Page(JSONArray(), false)
                return@withContext rankingPageOf(j, perPage)
            }
            if (answer.code != 200) return@withContext Page(JSONArray(), false)
            val j = runCatching { JSONObject(answer.body.orEmpty()) }.getOrNull()
            if (j?.optInt("code", -1) != 0) return@withContext Page(JSONArray(), false)
            OfflineShelves.put(k, answer.body.orEmpty())
            rankingPageOf(j, perPage)
        }

    suspend fun shorts(
        cfg: Cfg, subjectId: String, page: Int = 1, perPage: Int = 10,
    ): List<Clip> = withContext(Dispatchers.IO) {
        if (!cfg.usable || !ensureToken(cfg)) return@withContext emptyList()
        val path = cfg.path("shortsMini", "/wefeed-mobile-bff/shorts/mini-list/v2") +
            "?page=" + page.coerceAtLeast(1) + "&perPage=" + perPage.coerceIn(1, PER_PAGE_MAX) +
            "&subjectId=" + subjectId
        val r = rotate(cfg, path, "GET", null) ?: return@withContext emptyList()
        val items = r.second.optJSONObject("data")?.optJSONArray("items") ?: return@withContext emptyList()
        val out = mutableListOf<Clip>()
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val video = o.optJSONObject("video") ?: continue
            val address = video.optJSONObject("videoAddress")
            val url = address?.optString("url").orEmpty()
            if (url.isBlank()) continue
            out.add(
                Clip(
                    miniId = o.optString("miniId"),
                    subjectId = o.optString("subjectId").ifBlank { subjectId },
                    se = o.optInt("se", 1),
                    ep = o.optInt("ep", 1),
                    url = url,
                    cover = video.optJSONObject("cover")?.optString("url")?.takeIf { it.isNotBlank() },
                    seconds = address.optInt("duration", 0),
                    variants = clipVariants(video.optJSONArray("addressList")),
                    link = o.optString("link").takeIf { it.isNotBlank() },
                    width = address.optInt("width", 0),
                    height = address.optInt("height", 0),
                )
            )
        }
        out
    }

    /** Pure: the addressList rows as variants, best picture first. Testable off-network. */
    fun clipVariants(arr: JSONArray?): List<ClipVariant> {
        val out = mutableListOf<ClipVariant>()
        for (i in 0 until (arr?.length() ?: 0)) {
            val a = arr!!.optJSONObject(i) ?: continue
            val u = a.optString("url")
            if (u.isBlank()) continue
            out.add(
                ClipVariant(
                    url = u,
                    width = a.optInt("width", 0),
                    height = a.optInt("height", 0),
                    resolution = a.optString("resolution"),
                    bytes = a.optString("size").toLongOrNull() ?: a.optLong("size", 0L),
                )
            )
        }
        return out.sortedByDescending { it.resolution.toIntOrNull() ?: it.height }
    }

    /**
     * One language edition MovieBox publishes for a title.
     *
     * MovieBox does not put several audio tracks in one file: each dubbed version is its own
     * subject with its own id, listed under `dubs` on the detail answer (measured 2026-09-12
     * on Mandaadi: `[{subjectId, lanName:"Original Audio", lanCode:"ta", original:true},
     * {subjectId, lanName:"Tamil dub", lanCode:"ta"}]`). So an audio menu for a MovieBox
     * title means resolving those other subjects, which is what [dubs] is for.
     */
    class Dub(val subjectId: String, val name: String, val code: String, val original: Boolean)

    /** Pure: the detail answer's `dubs` array as editions. Testable without a network. */
    fun dubsFrom(data: JSONObject?): List<Dub> {
        val arr = data?.optJSONArray("dubs") ?: return emptyList()
        val out = mutableListOf<Dub>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sid = o.optString("subjectId")
            if (sid.isBlank() || !seen.add(sid)) continue
            out.add(
                Dub(
                    subjectId = sid,
                    name = readableDub(
                        o.optString("lanName").ifBlank { o.optString("lanCode") }.ifBlank { "Original" },
                        o.optString("lanCode"),
                    ),
                    code = o.optString("lanCode"),
                    original = o.optBoolean("original", false),
                )
            )
        }
        // The original audio first, then the dubs in MovieBox's own order.
        return out.sortedByDescending { it.original }
    }

    /**
     * A NAME A VIEWER CAN READ, WHERE THE LIBRARY SENT A CODE
     * -------------------------------------------------------------------------
     * Measured on the lab handset 2026-09-27, Unabomber's own audio sheet: the library
     * answers `lanName` “Original Audio”, “Hindi dub”, “Tamil dub”, “Telugu dub”,
     * “Filipino dub” — and then “esla dub” and “ptbr dub”, which are not names at all
     * but their own locale codes (es-LA and pt-BR) with “dub” stuck on the end. Those two
     * showed in our sheet exactly as they arrived, because the rule here is to print what
     * the library says.
     *
     * The rule is kept: this replaces a value ONLY when what arrived is the bare code
     * itself, which is never a language name in any language. Everything the library
     * really names stays untouched, letter for letter.
     */
    fun readableDub(name: String, code: String): String {
        val c = code.trim().lowercase()
        val stem = name.trim().removeSuffix(" dub").removeSuffix(" dubbed").trim().lowercase()
        if (c.isBlank() || stem != c) return name
        val readable = when (c) {
            "esla" -> "Spanish (Latin America)"
            "ptbr" -> "Portuguese (Brazil)"
            "eses" -> "Spanish (Spain)"
            "ptpt" -> "Portuguese (Portugal)"
            "zhcn" -> "Chinese (Simplified)"
            "zhtw" -> "Chinese (Traditional)"
            else -> return name
        }
        return if (name.trim().lowercase().endsWith("dub")) "$readable dub" else readable
    }

    /**
     * Everything the origin library knows about one title, for the pages we build ourselves.
     * =========================================================================
     * A title only they carry has no TMDB record, so until now its detail page was built
     * from the one search row that found it: a poster, a title, a year and an overview, and
     * nothing else. Their detail answer carries a great deal more — runtime, IMDb rating,
     * the full cast and crew with photographs, languages, the certificate, the subtitle
     * languages, the alternative title and how many people have watched it — and every
     * one of those fields is read here.
     *
     * **The trailer is deliberately not among them, and this is a safety rule, not an
     * omission.** Their detail answer does carry a `trailer.VideoAddress.url`, and it looks
     * entirely usable. It is not a trailer. On 2026-09-14 the detail answer was read for
     * forty subjects spanning fourteen unrelated titles — Avengers, Dune, Animal, The
     * Conjuring, Game of Thrones, Squid Game, Barbie and more — and all forty returned the
     * **same 21-second file**, `b164fbfb4347792950bdfbfb563d39d9.mp4`. It is their own app
     * promotion, served under every title in the library. Wiring it in would have put one
     * identical clip behind a Trailer button on every page, which is precisely the failure
     * the owner ruled out: one title's video must never appear inside another title. Our
     * own trailer stays the only trailer, and a title they alone carry simply has none.
     */
    class Detail(
        val subjectId: String,
        val title: String,
        val overview: String,
        val releaseDate: String,
        val runtimeMinutes: Int?,
        val genres: List<String>,
        val country: String,
        val languages: List<String>,
        val imdbRating: Double?,
        val certificate: String,
        val cast: List<Person>,
        val crew: List<Person>,
        val subtitleLanguages: List<String>,
        val alsoKnownAs: String,
        val viewers: Int,
        val seasonCount: Int,
        val still: String,
    )

    /** One name on a title: an actor with the part they played, or a director or writer. */
    class Person(val name: String, val role: String, val photo: String)

    /**
     * Pure, so the shape of their answer can be tested without a network.
     *
     * Every field is optional on their side and several are routinely blank or zero
     * (`durationSeconds` is 0 for series, `stills` is null for most), so nothing here
     * throws and nothing here invents: a field they do not send comes back empty and the
     * page simply does not draw that line.
     */
    fun detailFrom(subjectId: String, data: JSONObject?): Detail? {
        if (data == null) return null
        val title = data.optString("title")
        if (title.isBlank()) return null
        val staff = data.optJSONArray("staffList")
        val cast = mutableListOf<Person>()
        val crew = mutableListOf<Person>()
        for (i in 0 until (staff?.length() ?: 0)) {
            val o = staff?.optJSONObject(i) ?: continue
            val name = o.optString("name").ifBlank { continue }
            val person = Person(name, o.optString("character"), o.optString("avatarUrl"))
            // staffType 1 is the cast; everything else (2 = director, and the writers and
            // producers behind it) is crew, keyed on the role they are credited with.
            if (o.optInt("staffType") == 1) cast.add(person) else crew.add(person)
        }
        val secs = data.optInt("durationSeconds", 0)
        return Detail(
            subjectId = subjectId,
            title = title,
            overview = data.optString("description"),
            releaseDate = data.optString("releaseDate"),
            // Series report 0 here because the number belongs to an episode, not the show.
            runtimeMinutes = if (secs > 0) (secs + 30) / 60 else null,
            genres = data.optString("genre").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            country = data.optString("countryName"),
            languages = data.optString("language").split(",").map { it.trim() }.filter { it.isNotEmpty() },
            imdbRating = data.optString("imdbRatingValue").toDoubleOrNull(),
            certificate = data.optString("contentRating"),
            cast = cast,
            crew = crew,
            subtitleLanguages = data.optString("subtitles").split(",")
                .map { it.trim() }.filter { it.isNotEmpty() },
            alsoKnownAs = data.optString("aka"),
            viewers = data.optInt("viewers", 0),
            seasonCount = data.optInt("seNum", 0),
            still = data.optJSONObject("stills")?.optString("url").orEmpty(),
        )
    }

    /** The detail answer for one subject. Null on any failure — a thin page, never a wrong one. */
    suspend fun detail(cfg: Cfg, subjectId: String): Detail? = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext null
        val p = cfg.path("detail", "/wefeed-mobile-bff/subject-api/get") + "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")
        runCatching { detailFrom(subjectId, data) }.getOrNull()
    }

    /**
     * Whether MovieBox holds a file for this subject now — their own `hasResource` on the
     * detail answer, the same flag their cards carry. Null when they could not be asked, so
     * a network failure is never read as "still no file" or as "arrived".
     */
    suspend fun hasFile(cfg: Cfg, subjectId: String): Boolean? = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext null
        val p = cfg.path("detail", "/wefeed-mobile-bff/subject-api/get") + "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data") ?: return@withContext null
        if (!data.has("hasResource")) null else data.optBoolean("hasResource", false)
    }

    /** Every language edition of one subject, straight from MovieBox. */
    suspend fun dubs(cfg: Cfg, subjectId: String): List<Dub> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val p = cfg.path("detail", "/wefeed-mobile-bff/subject-api/get") + "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")
        dubsFrom(data)
    }

    /** One subject read, two facts: its editions and its own stated length in minutes. */
    class Editions(val dubs: List<Dub>, val runtimeMinutes: Int?)

    /**
     * Like [dubs], but the same answer's `durationSeconds` is kept instead of dropped —
     * the resolve gate needs it, and asking twice for one subject would be a wasted call.
     * Null runtime when they state none (0), which is every series and some dubbed
     * editions: Toxic [Hindi] says 0 where plain Toxic says 11520 s (measured 2026-09-16).
     */
    suspend fun editions(cfg: Cfg, subjectId: String): Editions = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext Editions(emptyList(), null)
        val p = cfg.path("detail", "/wefeed-mobile-bff/subject-api/get") + "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")
        val secs = data?.optInt("durationSeconds", 0) ?: 0
        Editions(dubsFrom(data), if (secs > 0) (secs + 30) / 60 else null)
    }

    /**
     * Every language edition of one subject, asked of the TV service.
     *
     * The phone door's detail read carries the editions (`dubs`), and when that door
     * refuses — as it has since 2026-11-29, their own app failing the same way — the
     * editions vanished with it and only the opened subject could play. The TV app
     * publishes the same list on its own path, `subject/dub-info`: measured live
     * 2026-12-01, Nine to Six answers three editions (Original, English, Hindi) and
     * each carries its own subjectId, exactly the shape [dubsFrom] reads, except the
     * rows sit under `items` rather than `dubs`. Each edition is then resolved
     * through this same TV config, so a dub found here plays from here.
     */
    suspend fun tvDubs(cfg: Cfg, subjectId: String): List<Dub> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val p = cfg.path("dubInfo", "/wefeed-tv-bff/subject/dub-info") + "?subjectId=$subjectId"
        val arr = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")?.optJSONArray("items")
            ?: return@withContext emptyList()
        val out = mutableListOf<Dub>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sid = o.optString("subjectId")
            if (sid.isBlank() || !seen.add(sid)) continue
            out.add(
                Dub(
                    subjectId = sid,
                    name = readableDub(
                        o.optString("lanName").ifBlank { o.optString("lanCode") }.ifBlank { "Original" },
                        o.optString("lanCode"),
                    ),
                    code = o.optString("lanCode"),
                    original = o.optBoolean("original", false),
                )
            )
        }
        // The original audio first, then the dubs in MovieBox's own order.
        out.sortedByDescending { it.original }
    }

    /**
     * Which resource each episode is served from, noted as it is resolved.
     *
     * Captions are keyed on the resource and not only on the subject, so without this the
     * caption call answers an empty list. Small, in memory, and re-filled on every resolve.
     */
    private val resourceIds = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun resourceKey(subjectId: String, se: Int, ep: Int) = "$subjectId/$se/$ep"

    fun rememberResource(subjectId: String, se: Int, ep: Int, rid: String) {
        resourceIds[resourceKey(subjectId, se, ep)] = rid
    }

    fun resourceId(subjectId: String, se: Int, ep: Int): String? =
        resourceIds[resourceKey(subjectId, se, ep)]

    /**
     * The resource this episode is served from, asked from the origin listing directly.
     *
     * Clips play straight from the shorts feed's own URLs, so [sources] — which is where
     * the resource id is normally noted on the way past — never runs for them. Measured
     * 2026-09-16 on Delivery King EP1: the resource listing names the id, and
     * `get-ext-captions` with it answers a real caption for the short. Remembered on
     * success so the caption ask that follows is free.
     */
    suspend fun findResource(cfg: Cfg, subjectId: String, se: Int, ep: Int): String? =
        withContext(Dispatchers.IO) {
            resourceId(subjectId, se, ep)?.let { return@withContext it }
            if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext null
            var p = cfg.path("resource", "/wefeed-mobile-bff/subject-api/resource") + "?subjectId=$subjectId"
            if (se > 0 || ep > 0) p += "&se=$se&ep=$ep"
            p += "&page=1&perPage=20"
            val list = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")?.optJSONArray("list")
            for (i in 0 until (list?.length() ?: 0)) {
                val f = list!!.optJSONObject(i) ?: continue
                val rid = f.optString("resourceId")
                if (rid.isBlank()) continue
                // The listing is asked for one episode but answers with whatever it
                // holds; an entry naming a different episode is not this episode's.
                val rse = f.optInt("se"); val rep = f.optInt("ep")
                if ((se > 0 || ep > 0) && (rse != 0 || rep != 0) && (rse != se || rep != ep)) continue
                rememberResource(subjectId, se, ep, rid)
                return@withContext rid
            }
            null
        }

    /**
     * The captions the origin library really publishes for one episode or film.
     *
     * `data/PlayCache.kt` carried the opposite claim for two releases — *"their four
     * caption endpoints all answer 404, extCaptions came back empty on all fifteen titles
     * probed"* — and the app therefore never asked. Re-measured on 2026-09-14 against the
     * live mobile API: `subject-api/get-ext-captions`, given the subject AND the
     * `resourceId` that play-info hands out for that exact episode, answers HTTP 200 with
     * real signed `.srt` files. Game of Thrones season 1 episode 1 returns English and
     * বাংলা among others; Animal returns ten. The old note was written against the dead
     * web flow, which is why it looked empty.
     *
     * The `resourceId` is not optional: without it the answer is an empty list even for a
     * subject that has captions, which is most likely what produced the original mistake.
     */
    suspend fun captions(
        cfg: Cfg, subjectId: String, resourceId: String, se: Int, ep: Int,
        attempts: Int = CAPTION_ATTEMPTS,
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || resourceId.isBlank()) return@withContext emptyList()
        val key = "$subjectId/$se/$ep"
        captionCache[key]?.let { return@withContext it }
        if (!ensureToken(cfg)) return@withContext emptyList()
        var p = cfg.path("captions", "/wefeed-mobile-bff/subject-api/get-ext-captions") +
            "?subjectId=$subjectId&resourceId=$resourceId"
        if (se > 0 || ep > 0) p += "&se=$se&ep=$ep"
        /*
         * Asked more than once, on purpose.
         * ---------------------------------------------------------------------
         * The owner's report, 2026-09-15: *"অনেক ভিডিওর কিন্তু Subtitle পাওয়া যাচ্ছে না
         * যেখানে নাকি Moviebox নিজেও Subtitle দেয়"*. Measured the same day, against the
         * live endpoint: this call is not deterministic. John Wick: Chapter 4 [Hindi],
         * same subject and same resourceId, minutes apart on the same host, answered
         * with ten real tracks (93–154 KB each) on some calls and with nothing but the
         * placeholder on others — and the placeholder is the same 34-byte file for every
         * title in their library (…/aa348f2541d13ffe1a8ea6f9e14f3ed5.srt: one cue, no
         * text). So a single call was a coin toss, and losing it looked to a viewer like
         * "this title has no subtitles" while their own app had them.
         *
         * Hence: ask again while the answer is empty (each attempt is a fresh pick of
         * their hosts), never show the placeholder, and keep the good answer for the
         * session so a title that once had subtitles cannot lose them mid-film.
         */
        var found: List<SubtitleTrack> = emptyList()
        for (attempt in 0 until attempts.coerceAtLeast(1)) {
            val arr = rotate(cfg, p, "GET", null)?.second
                ?.optJSONObject("data")?.optJSONArray("extCaptions")
            found = tracksOf(arr)
            if (found.isNotEmpty()) break
        }
        if (found.isNotEmpty()) captionCache[key] = found
        found
    }

    /**
     * The captions of one file, asked of the TV service.
     *
     * The phone door's caption call is keyed on subject AND resource; the TV
     * service's `subject/ext-captions` wants the resource alone and answers
     * `data.captions` rows of {language, languageCode, url} — measured live
     * 2026-12-01: the resource play-info named for Nine to Six S1E1 returns a real
     * signed English `.srt`. Asked only when the phone door's own call came back
     * empty, so a title the phone door serves keeps its phone-door captions —
     * which are the wider set where both exist. Like [captions], the ask is
     * repeated while the answer is empty: the TV host drops a share of connections
     * outright (measured the same day), and one dropped ask must not read as
     * "this title has no subtitles".
     */
    suspend fun tvCaptions(
        cfg: Cfg, resourceId: String, attempts: Int = CAPTION_ATTEMPTS,
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (!cfg.usable || resourceId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val p = cfg.path("extCaptions", "/wefeed-tv-bff/subject/ext-captions") +
            "?resourceId=$resourceId"
        var found: List<SubtitleTrack> = emptyList()
        for (attempt in 0 until attempts.coerceAtLeast(1)) {
            val arr = rotate(cfg, p, "GET", null)?.second
                ?.optJSONObject("data")?.optJSONArray("captions")
            found = tvTracksOf(arr)
            if (found.isNotEmpty()) break
        }
        found
    }

    /** The TV service's caption rows as tracks, placeholder and duplicates removed. */
    fun tvTracksOf(arr: JSONArray?): List<SubtitleTrack> {
        val out = mutableListOf<SubtitleTrack>()
        val seen = mutableSetOf<String>()
        for (i in 0 until (arr?.length() ?: 0)) {
            val c = arr!!.optJSONObject(i) ?: continue
            val url = c.optString("url")
            if (url.isBlank() || !url.startsWith("http")) continue
            if (placeholderCaption(url, 0L)) continue
            if (!seen.add(url.substringBefore('?'))) continue
            val code = c.optString("languageCode").ifBlank { "und" }
            val name = c.optString("language").ifBlank { code.uppercase() }
            out.add(SubtitleTrack(language = code, label = name, url = url, src = url))
        }
        return out
    }

    /** How many times a caption answer is asked for before it is believed to be empty. */
    private const val CAPTION_ATTEMPTS = 4

    /**
     * A caption file this small carries no words. Their global placeholder is 34 bytes;
     * a real track measured on 2026-09-15 was 93,598 bytes at the smallest, and the
     * shortest plausible real subtitle (a handful of lines) is still over 500.
     */
    private const val CAPTION_MIN_BYTES = 500

    /** Their one placeholder file, by name. Same URL on unrelated titles (measured). */
    private const val CAPTION_PLACEHOLDER = "aa348f2541d13ffe1a8ea6f9e14f3ed5"

    private val captionCache = java.util.concurrent.ConcurrentHashMap<String, List<SubtitleTrack>>()

    /** True when this row is their empty placeholder rather than a subtitle. */
    fun placeholderCaption(url: String, size: Long): Boolean =
        url.contains(CAPTION_PLACEHOLDER) || (size in 1 until CAPTION_MIN_BYTES)

    /** Their caption rows as tracks, with the placeholder and the duplicates removed. */
    fun tracksOf(arr: JSONArray?): List<SubtitleTrack> {
        val out = mutableListOf<SubtitleTrack>()
        val seen = mutableSetOf<String>()
        for (i in 0 until (arr?.length() ?: 0)) {
            val c = arr!!.optJSONObject(i) ?: continue
            val url = c.optString("url")
            if (url.isBlank() || !url.startsWith("http")) continue
            if (placeholderCaption(url, c.optString("size").toLongOrNull() ?: 0L)) continue
            if (!seen.add(url.substringBefore('?'))) continue
            val code = c.optString("lan").ifBlank { "und" }
            // Their own name for the language is used as given — "বাংলা" is what a Bengali
            // viewer is looking for, and translating it into "Bengali" would help nobody.
            // "IN" is not a language name and only ever appears on the placeholder, which
            // is already gone by here.
            val name = c.optString("lanName").ifBlank { code.uppercase() }
            out.add(
                SubtitleTrack(
                    language = code,
                    label = name,
                    // Straight from the phone. These URLs are signed and time limited, and
                    // the gateway cannot fetch this library at all, so routing them through
                    // it would only break them.
                    url = url,
                    src = url,
                )
            )
        }
        return out
    }

    /** One chip row of their own filter page: which field, its shown title, its values. */
    data class FilterRow(val type: String, val title: String, val vals: List<String>)

    /**
     * Pure so it can be tested off-network: their `filter-items` answer, as chip rows for
     * one channel. Only rows whose field [listBody] really sends are kept — a chip whose
     * value the list endpoint would silently ignore (the known danger with this API) must
     * never be offered.
     */
    fun filterRowsOf(root: JSONObject?, subjectType: Int): List<FilterRow> {
        val known = setOf("genre", "country", "year", "classify", "sort")
        val types = root?.optJSONObject("data")?.optJSONArray("typeList") ?: return emptyList()
        for (i in 0 until types.length()) {
            val t = types.optJSONObject(i) ?: continue
            if (t.optInt("subjectType", -1) != subjectType) continue
            val items = t.optJSONArray("items") ?: return emptyList()
            val out = mutableListOf<FilterRow>()
            for (k in 0 until items.length()) {
                val row = items.optJSONObject(k) ?: continue
                val type = row.optString("filterType")
                if (type !in known) continue
                val va = row.optJSONArray("filterVals")
                val vals = mutableListOf<String>()
                for (v in 0 until (va?.length() ?: 0)) {
                    va!!.optString(v).takeIf { it.isNotBlank() }?.let(vals::add)
                }
                if (vals.size > 1) out.add(FilterRow(type, row.optString("title").ifBlank { type }, vals))
            }
            return out
        }
        return emptyList()
    }

    /**
     * Their filter page's own chips for one tab, live. Measured 2026-09-16:
     * `filter-items?tabId=2` answers the Movie channel (genre/country/year/classify/sort,
     * with the exact values), `tabId=5` the Series channel; the values change what `list`
     * returns (Action vs Romance verified row-distinct the same day).
     */
    suspend fun filterItems(cfg: Cfg, tabId: Int, subjectType: Int): List<FilterRow> =
        withContext(Dispatchers.IO) {
            if (!cfg.usable || !ensureToken(cfg)) return@withContext emptyList()
            val p = cfg.path("filterItems", "/wefeed-mobile-bff/subject-api/filter-items") + "?tabId=$tabId"
            val r = rotate(cfg, p, "GET", null) ?: return@withContext emptyList()
            filterRowsOf(r.second, subjectType)
        }

    /**
     * One season's downloadable shape as MovieBox itself publishes it: the season number, how
     * many episodes it has, and at which picture sizes — `[{resolution:360, epNum:8}, {480, 8},
     * {1080, 8}]`.
     */
    class SeasonPlan(val se: Int, val maxEp: Int, val rungs: Map<Int, Int>)

    /**
     * A SERIES' DOWNLOAD LIST COMES FROM `season-info`, WHICH IS ALWAYS THERE (owner, 2026-09-22)
     * -----------------------------------------------------------------------------------------
     * *"যদি ধরেন কোনো সিরিজের অনেক Episode আছে সেক্ষেত্রে ..."* — and his second video showed the
     * sheet answering *"No downloadable files are listed for this title right now."* for Neagley in
     * Hindi, Kannada and Malayalam alike, with the Download button dead.
     *
     * The sheet asked one endpoint only: `subject-api/get` → `resourceDetectors[].resolutionList[]`
     * ([downloadFilesAll]). A comment in this file claimed a series' answer carries every episode's
     * files there. **That claim was never measured, and the owner's video is the counter-example.**
     *
     * What IS measured — through his own Bangladeshi line on 2026-09-22, from this sandbox — is
     * that `subject-api/season-info` answers for a series every time and names the rungs with a
     * per-rung episode count:
     *
     *     Neagley  82258967610676552 → se 1: maxEp 8, resolutions [360 ×8, 480 ×8, 1080 ×8]
     *     Squid Game 3089349649006742360 → se 1: 9 ×(360/480/1080), se 2: 7, se 3: 6
     *
     * So the tabs and the episode rows are built from this, which is MovieBox's own answer and
     * needs no probing — that is also why the sheet opens with no loading, the thing he measured
     * against the reference app. The per-episode FILE (url, byte size) is then resolved for the
     * episodes he actually selects, through the same path that plays them ([sources]); nothing here
     * invents a size or an episode that MovieBox did not publish.
     */
    fun seasonPlansFrom(data: JSONObject?): List<SeasonPlan> {
        val arr = data?.optJSONArray("seasons") ?: return emptyList()
        val out = mutableListOf<SeasonPlan>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            val se = s.optInt("se")
            if (se <= 0) continue
            val maxEp = s.optInt("maxEp")
            val rungs = LinkedHashMap<Int, Int>()
            val res = s.optJSONArray("resolutions")
            for (k in 0 until (res?.length() ?: 0)) {
                val r = res!!.optJSONObject(k) ?: continue
                val h = r.optInt("resolution")
                // An episode count MovieBox does not state is not guessed from maxEp: a rung with
                // no count is still a real rung, and the season's own maxEp bounds it.
                val n = r.optInt("epNum").takeIf { it > 0 } ?: maxEp
                if (h > 0 && n > 0) rungs[h] = minOf(n, maxEp.takeIf { it > 0 } ?: n)
            }
            out.add(SeasonPlan(se = se, maxEp = maxEp, rungs = rungs))
        }
        return out.sortedBy { it.se }
    }

    /** [seasonPlansFrom] for one subject, over the network. Empty on any failure. */
    suspend fun seasonPlans(cfg: Cfg, subjectId: String): List<SeasonPlan> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val p = cfg.path("seasonInfo", "/wefeed-mobile-bff/subject-api/season-info") + "?subjectId=$subjectId"
        val r = rotate(cfg, p, "GET", null) ?: return@withContext emptyList()
        seasonPlansFrom(r.second.optJSONObject("data"))
    }

    /**
     * The headers a size probe (and a download) may carry to a given host.
     *
     * `bcdnt`/`sacdn.hakunaymatata.com` answer **429** to any request with a `Referer`, on every
     * network measured (datacentre and a Dhaka residential line, 2026-09-23), and ignore the
     * User-Agent entirely. A `Cookie` is required for DASH, so it stays. Pure, so the rule is a
     * test rather than a belief.
     */
    fun sizeSafeHeaders(url: String, headers: Map<String, String>): Map<String, String> {
        val host = url.substringAfter("://", url).substringBefore('/').lowercase()
        if (!host.contains("hakunaymatata") && !host.contains("aoneroom")) return headers
        return headers.filterKeys {
            !it.equals("Referer", true) && !it.equals("Referrer", true) && !it.equals("Origin", true)
        }
    }

    /**
     * How big a file really is, asked of the file itself.
     *
     * Some of MovieBox's own entries publish no `size` (every `play-info` `resources[]` entry, and
     * a few `resolutionList` ones). The owner's rule is that a number on the screen is measured or
     * absent — never estimated — so the row shows no size until this answers, and this answers with
     * what the CDN states: `Content-Range: bytes 0-0/<total>` on a one-byte range request, or
     * `Content-Length` on a HEAD. Zero means "not known", and the row then shows only its length.
     */
    suspend fun fileBytes(url: String, headers: Map<String, String>): Long = withContext(Dispatchers.IO) {
        if (url.isBlank() || !url.startsWith("http")) return@withContext 0L
        runCatching {
            val b = Request.Builder().url(url).header("Range", "bytes=0-0")
            // A Referer makes this CDN answer 429 and the row would then show no size at all —
            // measured on 2026-09-23 from two networks, including his own Bangladeshi line. The
            // same rule the download engine enforces (Downloads.refererFree) applies here.
            for ((k, v) in sizeSafeHeaders(url, headers)) if (!k.equals("host", true)) b.header(k, v)
            client.newCall(b.get().build()).execute().use { res ->
                if (res.code != 200 && res.code != 206) return@use 0L
                val cr = res.header("Content-Range")
                val total = cr?.substringAfter('/', "")?.trim()?.toLongOrNull()
                total ?: res.header("Content-Length")?.toLongOrNull()?.takeIf { it > 1 } ?: 0L
            }
        }.getOrDefault(0L)
    }

    /**
     * The downloadable copies of ONE episode, from the same families that play it.
     *
     * [sources] already collects every file MovieBox will hand over for a subject/season/episode —
     * the signed progressive files of `subject-api/get`, `play-info`'s own `resources[]`, and the
     * `resource` listing — so a download list built from it can hold nothing that cannot play, and
     * misses nothing that can. DASH/HLS entries are left out: this is the list of files a download
     * can take as they are.
     */
    /**
     * ONE EPISODE, EVERY RUNG, IN ONE ROUND OF ASKS (owner, 2026-09-23)
     * -----------------------------------------------------------------------------------------
     * *"Neagley তে [reference app] এর 480p তেও ডাউনলোডের অপশন আছে কিন্তু আমাদের এইখানে 480p তে
     * ডাউনলোডের সিস্টেম কাজ করছে না ... আর এখানে কেনো যেনো কত Size এর ডাউনলোড হবে মানে MB/GB তা
     * দেখায় না"* — measured the same day through his own Bangladeshi line: `season-info` for the
     * Hindi edition of Neagley (`6710468887840180800`) publishes **480 ×8 and 1080 ×8**. So the
     * origin does carry 480p for all eight episodes and our sheet was wrong to say it did not.
     *
     * Why it was wrong: the only per-episode path the sheet had was [sources], whose file family
     * (`subject-api/get`) was asked **without `se`/`ep`** — a subject-level read, whose
     * `resolutionList` holds a movie's files. For a series it matched nothing, so an episode's
     * only surviving answer was `play-info`, which publishes ONE playable copy and no byte size.
     * That is exactly what his video shows: 1080P rows with a duration and no size, 480P rows
     * saying "Not available".
     *
     * This asks the two families that carry a *download list* — the episode-scoped
     * `subject-api/get?subjectId=&se=&ep=` and the `subject-api/resource` listing — at the same
     * time, and returns every rung they name with the size and the length the catalogue itself
     * states. One answer therefore fills every tab of that episode, which is why switching
     * 480P ⇄ 1080P (or coming back to an audio track) no longer blanks a row: nothing is asked
     * again. [MovieBoxClient.episodeFilesOf] stays as the deeper, heavier path for the moment a
     * download actually starts.
     */
    suspend fun episodeDownloadRungs(
        cfg: Cfg, subjectId: String, se: Int, ep: Int, expectMin: Int? = null,
    ): List<DownloadFile> = withContext(Dispatchers.IO) {
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
        val detail = cfg.path("detail", cfg.path("subject", "/wefeed-mobile-bff/subject-api/get"))
        val scopedPath = buildString {
            append(detail).append("?subjectId=").append(subjectId)
            if (se > 0 || ep > 0) append("&se=").append(se).append("&ep=").append(ep)
        }
        var playPath = cfg.path("playInfo", "/wefeed-mobile-bff/subject-api/play-info/v2") +
            "?subjectId=$subjectId"
        if (se > 0 || ep > 0) playPath += "&se=$se&ep=$ep"
        // THREE FAMILIES, ONE ROUND, AND NOT ONE OF THEM ALLOWED TO SPEAK FOR THE OTHERS.
        // 1.2.23 asked two (the scoped file list and the listing) and, when they answered nothing,
        // the sheet declared the rung unavailable. `play-info` — the family that actually answers
        // for a series episode on his phone (2 to 3 streams where the scoped read has none,
        // 286 diagnostics rows on 2026-09-22/23) — was never in that answer at all.
        val (scoped, listed, play) = coroutineScope {
            val a = async { rotate(cfg, scopedPath, "GET", null)?.second?.optJSONObject("data") }
            val b = async { runCatching { listedFiles(cfg, subjectId, se, ep) }.getOrElse { emptyList() } }
            val c = async { rotate(cfg, playPath, "GET", null)?.second?.optJSONObject("data") }
            Triple(a.await(), b.await(), c.await())
        }
        val subject = if (se > 0 || ep > 0) subjectDetail(cfg, subjectId) else null
        mergeRungs(
            episodeFilesFrom(scoped, subject, cfg, se, ep),
            listed,
            playRungFiles(play, cfg, subjectId, se, ep, expectMin),
        )
    }

    /**
     * The subject-level `subject-api/get` answer, remembered for a minute.
     *
     * A season's sheet asks about every episode; each of those asks needs the subject-level answer
     * to tell an episode's own file apart from a file the subject publishes for everything (see
     * [episodeFilesFrom]). Fetching it once per minute instead of once per episode keeps a
     * forty-episode season at forty asks rather than eighty.
     */
    private val subjectDetails = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, JSONObject?>>()

    private fun subjectDetail(cfg: Cfg, subjectId: String): JSONObject? {
        val key = cfgKey(cfg) + "|" + subjectId
        val now = System.currentTimeMillis()
        subjectDetails[key]?.let { (at, data) -> if (now - at < 60_000) return data }
        val p = cfg.path("detail", cfg.path("subject", "/wefeed-mobile-bff/subject-api/get")) +
            "?subjectId=$subjectId"
        val data = rotate(cfg, p, "GET", null)?.second?.optJSONObject("data")
        subjectDetails[key] = now to data
        return data
    }

    /**
     * The path of the `subject-api/resource` listing for one episode.
     *
     * **`perPage` is capped at 20 by the origin.** Measured 2026-09-23: 20 answers `code 0`, while
     * 21, 25, 30 and 50 all answer **HTTP 400 `{"code":400,"reason":"PARAMS_ERROR","message":
     * "exceed limit"}`**. 1.2.23 asked for 50 "so a long listing would not stop early", and since
     * 400 is not in the recipe's `rotateOn` list the answer was simply an empty list every single
     * time — which is why every rung this family carries disappeared from the sheet in that build.
     * Pure, so the page size is asserted by a test and cannot drift again.
     */
    fun resourcePath(base: String, subjectId: String, se: Int, ep: Int): String {
        var rp = "$base?subjectId=$subjectId"
        if (se > 0 || ep > 0) rp += "&se=$se&ep=$ep"
        return rp + "&page=1&perPage=20"
    }

    /** The `subject-api/resource` listing for one episode: their own per-rung files, with sizes. */
    private fun listedFiles(cfg: Cfg, subjectId: String, se: Int, ep: Int): List<DownloadFile> {
        val base = cfg.path("resource")
        if (base.isBlank()) return emptyList()
        val rp = resourcePath(base, subjectId, se, ep)
        val list = rotate(cfg, rp, "GET", null)?.second?.optJSONObject("data")?.optJSONArray("list")
            ?: return emptyList()
        val out = mutableListOf<DownloadFile>()
        val seen = mutableSetOf<String>()
        for (i in 0 until list.length()) {
            val f = list.optJSONObject(i) ?: continue
            val rse = f.optInt("se")
            val rep = f.optInt("ep")
            // Asked for one episode, answered with whatever it holds: an entry that names another
            // episode is not this one's. An entry that names none was scoped by the request.
            if ((se > 0 || ep > 0) && (rse != 0 || rep != 0) && (rse != se || rep != ep)) continue
            if (se <= 0 && ep <= 0 && (rse != 0 || rep != 0)) continue
            val url = f.optString("resourceLink")
            if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) continue
            val size = f.optString("size").toLongOrNull() ?: 0L
            if (size in 1 until cfg.minBytes) continue
            if (!seen.add(fileIdentity(url))) continue
            out.add(
                DownloadFile(
                    se = se, ep = ep,
                    height = f.optInt("resolution").takeIf { it > 0 },
                    bytes = size,
                    url = url,
                    codec = f.optString("codecName").ifBlank { "h264" },
                    vip = f.optInt("requireMemberType") > 0,
                    resourceId = f.optString("resourceId"),
                    durationSec = f.optInt("duration"),
                    headers = mapOf("User-Agent" to cfg.userAgent),
                )
            )
        }
        return out
    }

    // =============================================================================================
    // THE CATALOGUE'S OWN NUMBERS, PER RUNG — WHY OUR MB NEVER MATCHED THEIRS (owner, 2026-09-24)
    // =============================================================================================
    // *"Neagley এর Hindi Dub এর 480p এর ক্ষেত্রে [reference app] এর Hindi Dub এর 480p এর ডাউনলোড
    // সাইজের সাথে কেনো যেনো মিল পেলাম না ... আর এখানে 720p এবং 1080p এর ক্ষেত্রে সাইজ কেনো দেখাচ্ছে না?"*
    //
    // Measured against the origin on 2026-09-24, Neagley Hindi (`6710468887840180800`):
    //
    //   `subject-api/resource?subjectId=…&page=1&perPage=20`            → the 480 list
    //   `subject-api/resource?subjectId=…&page=1&perPage=20&resolution=1080` → the 1080 list
    //
    //   rung  E01          E02          E03          E04          E05          E06          E07          E08
    //   480   156,550,284  126,981,948  143,142,695  138,946,916  111,327,093  121,180,637  120,010,011  140,574,450
    //         = 149.3MB      121.1MB      136.5MB      132.5MB      106.2MB      115.6MB      114.5MB      134.1MB
    //   1080  395,236,886  329,206,650  357,803,115  …            = 376.9MB      314.0MB      341.2MB …
    //
    // The 480 line is, to the tenth of a megabyte, the eight numbers the reference app prints on
    // its own 480P rows in his recording — and the reason ours printed 249.8MB instead is right
    // here in [listedFiles]: **every entry of that listing carries the decoy URL** (their 21-second
    // trailer, `…/b164fbfb….mp4`, which is also `trailer.VideoAddress.url` on the same answer), so
    // the whole list — sizes included — was thrown away and the row fell back to measuring the one
    // file we could see, the TV door's h264 copy (261,957,899 B = 249.8MB, ffprobe: 960×480 h264 +
    // aac, 3442 s — a real 480p Hindi copy, just their other, bigger one). That the two happened to
    // be MovieBox's Kannada numbers is a coincidence of the same source: their Kannada 480 list is
    // that very h264 encode (261,957,795 B).
    //
    // Across 16 titles measured the same way: **every film matched already** (8/8 titles, 26 of 26
    // rungs, because a film's own `resourceDetectors[].resolutionList` carries real URLs whose
    // sizes equal the listing), and **every series was wrong at every rung** (8/8 titles: the low
    // rung ~1.6× too big, every higher rung with no size at all, because it is a DASH rung and a
    // manifest publishes one byte count for all its representations together).
    //
    // So the numbers on a row come from the catalogue itself, per rung, and they are never
    // invented: an entry publishes its own `size`, `duration` and `resolution`, and a rung the
    // origin does not carry a list for is left alone (asking for `resolution=720` on a title with
    // no 720 answers with the 480 list, which is why [catalogueRungsFrom] keeps only entries whose
    // own `resolution` is the one that was asked for).

    /** One rung of one episode as the catalogue publishes it: numbers only, never a file. */
    class CatalogueRung(
        val se: Int,
        val ep: Int,
        val height: Int,
        val bytes: Long,
        val durationSec: Int,
        val codec: String,
        val vip: Boolean,
    )

    /** `subject-api/resource`, one page, optionally for one rung. `perPage` is capped at 20. */
    fun cataloguePath(base: String, subjectId: String, height: Int?, page: Int): String =
        "$base?subjectId=$subjectId&page=${page.coerceAtLeast(1)}&perPage=20" +
            (if (height != null && height > 0) "&resolution=$height" else "")

    /** Every rung the listing names — their `collectionResolutions`, and the entries' own. */
    fun catalogueHeightsFrom(data: JSONObject?): List<Int> {
        if (data == null) return emptyList()
        val out = linkedSetOf<Int>()
        val coll = data.optJSONArray("collectionResolutions")
        for (i in 0 until (coll?.length() ?: 0)) {
            coll!!.optJSONObject(i)?.optInt("resolution")?.takeIf { it > 0 }?.let { out.add(it) }
        }
        val list = data.optJSONArray("list")
        for (i in 0 until (list?.length() ?: 0)) {
            list!!.optJSONObject(i)?.optInt("resolution")?.takeIf { it > 0 }?.let { out.add(it) }
        }
        return out.sorted()
    }

    /**
     * The rows of one listing answer. Pure, so the numbers on a row are a test and not a belief.
     *
     * [onlyHeight] guards the one trap this endpoint has: a rung it does not carry is answered
     * with another rung's list rather than with nothing, so an entry that does not state the rung
     * that was asked for is not that rung's.
     */
    fun catalogueRungsFrom(
        data: JSONObject?,
        onlyHeight: Int? = null,
        reject: List<String> = emptyList(),
        minBytes: Long = 3_000_000L,
    ): List<CatalogueRung> {
        val list = data?.optJSONArray("list") ?: return emptyList()
        val out = mutableListOf<CatalogueRung>()
        for (i in 0 until list.length()) {
            val e = list.optJSONObject(i) ?: continue
            val h = e.optInt("resolution")
            if (h <= 0) continue
            if (onlyHeight != null && h != onlyHeight) continue
            val bytes = e.optString("size").toLongOrNull() ?: 0L
            if (bytes <= 0) continue
            /*
             * THE 0.8 MB ROWS (owner, 2026-10-31: *"সবসময় শুধু 0.8MB দেখায়"*)
             * =====================================================================================
             * Since 2026-10-10 every entry of this listing points at MovieBox's 23-second advert
             * (`macdn.aoneroom.com/other/2026/10/10/80da5272….mp4`) and states THAT file's size,
             * 824,720 bytes, for every rung of every title (measured live on 2026-10-31). The sheet
             * believed the number, so every row read 0.8MB and nothing was measured. An entry whose
             * link is on the gateway's decoy list, or whose size is below what any film or episode
             * can be, is not a size at all: it is dropped here, and the sheet measures the real file
             * instead (the same files that play).
             */
            if (bytes < minBytes) continue
            val link = e.optString("resourceLink").ifBlank { e.optString("url") }
            if (link.isNotBlank() && reject.any { it.isNotBlank() && link.contains(it) }) continue
            out.add(
                CatalogueRung(
                    se = e.optInt("se"),
                    ep = e.optInt("ep"),
                    height = h,
                    bytes = bytes,
                    durationSec = e.optInt("duration"),
                    codec = e.optString("codecName"),
                    vip = e.optInt("requireMemberType") > 0,
                )
            )
        }
        return out
    }

    private fun cataloguePages(
        cfg: Cfg, base: String, subjectId: String, height: Int?, first: JSONObject, maxPages: Int,
    ): List<CatalogueRung> {
        val out = mutableListOf<CatalogueRung>()
        var data = first
        var page = 1
        while (data.optJSONObject("pager")?.optBoolean("hasMore") == true && page < maxPages) {
            page += 1
            val next = rotate(cfg, cataloguePath(base, subjectId, height, page), "GET", null)
                ?.second?.optJSONObject("data") ?: break
            out.addAll(catalogueRungsFrom(next, height, cfg.rejectUrlParts, cfg.minBytes))
            data = next
        }
        return out
    }

    /**
     * Every rung of every episode of one edition, with the catalogue's own byte count and length.
     *
     * One read for the rung the listing opens on (which is a whole film's rungs in one answer),
     * then one read per rung it names and has not already answered with — so a season costs two
     * or three asks in total, not one per episode, and switching the 480P/1080P tab costs nothing
     * because both are already here.
     */
    suspend fun resourceCatalogue(cfg: Cfg, subjectId: String, maxPages: Int = 10): List<CatalogueRung> =
        withContext(Dispatchers.IO) {
            if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext emptyList()
            val base = cfg.path("resource")
            if (base.isBlank()) return@withContext emptyList()
            val first = rotate(cfg, cataloguePath(base, subjectId, null, 1), "GET", null)
                ?.second?.optJSONObject("data") ?: return@withContext emptyList()
            val opening = mutableListOf<CatalogueRung>()
            opening.addAll(catalogueRungsFrom(first, null, cfg.rejectUrlParts, cfg.minBytes))
            opening.addAll(cataloguePages(cfg, base, subjectId, null, first, maxPages))
            val answered = opening.mapTo(mutableSetOf()) { it.height }
            // The rungs are asked for AT THE SAME TIME, not one after the other: a long series
            // carries four rungs over several pages each, and a sheet that opened one round trip
            // at a time would be visibly slow on a phone line (owner's flicker report, 2026-09-23).
            val rest = coroutineScope {
                catalogueHeightsFrom(first).filter { it !in answered }.map { h ->
                    async {
                        val data = rotate(cfg, cataloguePath(base, subjectId, h, 1), "GET", null)
                            ?.second?.optJSONObject("data")
                        if (data == null) emptyList()
                        else catalogueRungsFrom(data, h, cfg.rejectUrlParts, cfg.minBytes) +
                            cataloguePages(cfg, base, subjectId, h, data, maxPages)
                    }
                }.awaitAll()
            }
            opening + rest.flatten()
        }

    /**
     * One episode's files out of an episode-scoped `subject-api/get` answer.
     *
     * Two kinds of entry can be in there, and they are not judged the same way:
     *
     *  - an entry that NAMES this season and episode is this episode's, full stop;
     *  - an entry that names none was scoped by the request — unless the subject-level answer
     *    carries the very same file, in which case it belongs to the subject and not to this
     *    episode. That second half is what keeps "episode 2 plays episode 1" fixed: if their
     *    endpoint ignores `se`/`ep` altogether, both answers are identical and every unlabelled
     *    entry is dropped instead of being pinned onto every episode of the season.
     *
     * Pure on purpose (JSON in, files out) so both halves are a test rather than a belief.
     */
    fun episodeFilesFrom(
        scoped: JSONObject?, subject: JSONObject?, cfg: Cfg, se: Int, ep: Int,
    ): List<DownloadFile> {
        val detectors = scoped?.optJSONArray("resourceDetectors") ?: return emptyList()
        val subjectWide = mutableSetOf<String>()
        val subjectDetectors = subject?.optJSONArray("resourceDetectors")
        for (i in 0 until (subjectDetectors?.length() ?: 0)) {
            val det = subjectDetectors!!.optJSONObject(i) ?: continue
            val list = det.optJSONArray("resolutionList")
            for (k in 0 until (list?.length() ?: 0)) {
                val r = list!!.optJSONObject(k) ?: continue
                if (r.optInt("se") != 0 || r.optInt("ep") != 0) continue
                r.optString("resourceLink").takeIf { it.isNotBlank() }
                    ?.let { subjectWide.add(fileIdentity(it)) }
            }
        }
        val out = mutableListOf<DownloadFile>()
        val seen = mutableSetOf<String>()
        val asksEpisode = se > 0 || ep > 0
        for (i in 0 until detectors.length()) {
            val det = detectors.optJSONObject(i) ?: continue
            val list = det.optJSONArray("resolutionList")
            for (k in 0 until (list?.length() ?: 0)) {
                val r = list!!.optJSONObject(k) ?: continue
                val rse = r.optInt("se")
                val rep = r.optInt("ep")
                val labelled = rse != 0 || rep != 0
                if (asksEpisode) {
                    if (labelled && (rse != se || rep != ep)) continue
                } else if (labelled) continue
                val url = r.optString("resourceLink")
                if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) continue
                if (asksEpisode && !labelled && fileIdentity(url) in subjectWide) continue
                val size = r.optString("size").toLongOrNull() ?: 0L
                if (size in 1 until cfg.minBytes) continue
                if (!seen.add(fileIdentity(url))) continue
                out.add(
                    DownloadFile(
                        se = se, ep = ep,
                        height = r.optInt("resolution").takeIf { it > 0 },
                        bytes = size,
                        url = url,
                        codec = r.optString("codecName").ifBlank { det.optString("codecName") }
                            .ifBlank { "h264" },
                        vip = r.optInt("requireMemberType") > 0,
                        resourceId = r.optString("resourceId"),
                        durationSec = r.optInt("duration"),
                        headers = mapOf("User-Agent" to cfg.userAgent),
                    )
                )
            }
        }
        return out
    }

    /**
     * THEIR WEB DOOR'S DOWNLOAD LIST, READ DEFENSIVELY (owner, 2026-09-23)
     * -----------------------------------------------------------------------------------------
     * `{webBase}/subject/download?subjectId=&se=&ep=` exists and answers `code:0` with
     * `downloads[]`, `captions[]`, `freeNum`, `hasResource` — measured from this sandbox on
     * 2026-09-23. What it could NOT show is one filled entry: the origin refuses resources to every
     * egress except a handset, so the array came back empty (`hasResource:false`), exactly as the
     * app door answers 406 from here.
     *
     * A shape that cannot be measured is not guessed at: every key they are known to carry a URL, a
     * rung, a byte count and a length under elsewhere in their API is read, and an entry that does
     * not yield BOTH a URL and a rung is dropped. A size is taken only when it is a plausible byte
     * count for a film — at or above `minBytes` — so a figure published in another unit falls under
     * the floor and the row shows no size instead of a wrong one (his rule: nothing approximate).
     */
    fun webDownloadsFrom(
        data: JSONObject?,
        se: Int,
        ep: Int,
        minBytes: Long,
        userAgent: String,
        referer: String,
        rejectUrlParts: List<String> = emptyList(),
    ): List<DownloadFile> {
        val arr = data?.optJSONArray("downloads") ?: return emptyList()
        val out = mutableListOf<DownloadFile>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val d = arr.optJSONObject(i) ?: continue
            val url = listOf("url", "resourceLink", "downloadUrl", "link")
                .firstNotNullOfOrNull { k -> d.optString(k).takeIf { it.startsWith("http") } } ?: continue
            if (rejectUrlParts.any { it.isNotBlank() && url.contains(it) }) continue
            val height = listOf("resolution", "resolutions", "quality")
                .firstNotNullOfOrNull { k ->
                    d.optString(k).filter { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }
                } ?: continue
            if (!seen.add(fileIdentity(url) + ":" + height)) continue
            val bytes = listOf("size", "fileSize", "bytes", "totalSize")
                .firstNotNullOfOrNull { k -> d.optString(k).toLongOrNull()?.takeIf { it >= minBytes } } ?: 0L
            val seconds = listOf("duration", "durationSec", "seconds")
                .firstNotNullOfOrNull { k -> d.optString(k).toIntOrNull()?.takeIf { it > 0 } } ?: 0
            out.add(
                DownloadFile(
                    se = se, ep = ep, height = height, bytes = bytes, url = url,
                    codec = d.optString("codecName").ifBlank { "h264" },
                    vip = d.optInt("requireMemberType") > 0,
                    resourceId = d.optString("resourceId"),
                    durationSec = seconds,
                    headers = mapOf("User-Agent" to userAgent, "Referer" to referer),
                )
            )
        }
        return out
    }

    /**
     * ONE EPISODE'S RUNGS OUT OF A `play-info` ANSWER — THE 480P THAT WENT MISSING
     * =============================================================================================
     * *"Moviebox এর 480p তেও ডাউনলোডের অপশন আছে কিন্তু আমাদের এইখানে 480p তে ডাউনলোডের সিস্টেম কাজ
     * করছে না"* (owner, 2026-09-23) — and his 1.2.22 recording shows the other half of the same
     * fault: the 1080P row had a length and no size, the 480P row said "Not available at 480P".
     *
     * Measured against the origin the same day (TV door, Neagley Hindi `6710468887840180800`
     * S1E1): `resources[]` holds TWO entries, labelled `480p` and `1080p`, carrying **the same
     * URL** (`bt/de1a61bd….mp4`, 261,957,899 B = 249.8MB, 3442 s = 57:22). The only path the
     * sheet had, [playFiles], is
     * built for the PLAYER: it dedupes by file and keeps the highest label, so those two entries
     * became one 1080p source and the 480P rung vanished.
     *
     * This is the download reading of the same answer, and it follows three measured rules:
     *
     *  ১. every labelled rung is kept, so a tab the catalogue publishes cannot disappear;
     *  ২. a file that carries several labels belongs to its LOWEST one — the origin's own 1080P
     *     copy of this episode is a different, bigger file (their listing: 395,236,886 B), so
     *     handing their 480p copy over as 1080p would be the "উল্টা-পাল্টা" the owner forbids.
     *     (CORRECTED 2026-09-24: the 723.2MB once written here was read off his recording of the
     *     reference app's MALAYALAM 1080P row, not the Hindi one.);
     *  ৩. the higher rungs are then filled from the DASH manifest's own representations
     *     (`resolutions: "1080,720,480"`), which are real and downloadable one representation at a
     *     time, with the signed Cookie the manifest and its segments both need.
     *
     * No size is invented anywhere: a progressive entry's size is measured on the file itself
     * ([fileBytes]), and a DASH rung shows its length alone, because the manifest publishes one
     * byte count for all representations together and splitting it would be a guess.
     */
    fun playRungFiles(
        play: JSONObject?, cfg: Cfg, subjectId: String, se: Int, ep: Int, expectMin: Int? = null,
    ): List<DownloadFile> {
        if (play == null) return emptyList()
        val out = mutableListOf<DownloadFile>()
        val takenByFile = HashMap<String, Int>()          // file identity -> the rung it belongs to
        val arr = play.optJSONArray("resources")
        val entries = mutableListOf<Triple<Int, Int, JSONObject>>()   // height, duration, entry
        for (i in 0 until (arr?.length() ?: 0)) {
            val r = arr!!.optJSONObject(i) ?: continue
            val url = r.optString("url").ifBlank { r.optString("resourceLink") }
            if (url.isBlank() || !url.startsWith("http") || isDecoy(url, cfg)) continue
            val rse = r.optInt("se")
            val rep = r.optInt("ep")
            if (se > 0 || ep > 0) { if ((rse != 0 || rep != 0) && (rse != se || rep != ep)) continue }
            val dur = r.optInt("duration")
            if (!MbIdentity.durationOk(expectMin, dur)) continue
            val height = r.optString("resolution").filter { it.isDigit() }.toIntOrNull() ?: continue
            entries.add(Triple(height, dur, r))
        }
        // Lowest label first, so a file shared between two labels is claimed by the lower one.
        for ((height, dur, r) in entries.sortedBy { it.first }) {
            val url = r.optString("url").ifBlank { r.optString("resourceLink") }
            val ident = fileIdentity(url)
            val claimed = takenByFile[ident]
            if (claimed != null && claimed != height) continue
            takenByFile[ident] = height
            if (out.any { it.height == height }) continue
            out.add(
                DownloadFile(
                    se = se, ep = ep, height = height, bytes = 0L, url = url,
                    codec = r.optString("codec").ifBlank { "h264" },
                    vip = false,
                    resourceId = r.optString("resourceId"),
                    durationSec = dur,
                    headers = mapOf("User-Agent" to cfg.userAgent),
                    kind = "mp4",
                )
            )
        }
        // The adaptive stream's own representations: every rung it names that nothing else covers.
        val streams = play.optJSONArray("streams")
        for (i in 0 until (streams?.length() ?: 0)) {
            val st = streams!!.optJSONObject(i) ?: continue
            val cookie = st.optString("signCookie")
            val folder = policyFolder(cookie) ?: continue
            if (!MbIdentity.streamBelongs(folder, subjectId, se, ep)) continue
            if (!MbIdentity.folderPlayable(folder)) continue
            val dur = st.optInt("duration")
            if (!MbIdentity.durationOk(expectMin, dur)) continue
            val manifest = folder + "index.mpd"
            for (part in st.optString("resolutions").split(',')) {
                val h = part.filter { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 } ?: continue
                if (out.any { it.height == h }) continue
                out.add(
                    DownloadFile(
                        se = se, ep = ep, height = h, bytes = 0L, url = manifest,
                        codec = st.optString("codecName").ifBlank { "hevc" },
                        vip = false,
                        resourceId = st.optString("resourceId"),
                        durationSec = dur,
                        headers = mapOf("Cookie" to cookie, "User-Agent" to cfg.userAgent),
                        kind = "dash",
                    )
                )
            }
        }
        return out.sortedBy { it.height ?: 0 }
    }

    /**
     * Several answers about the same episode, folded into one list with one file per rung.
     *
     * A rung keeps the copy that STATES a size over one that states none (the row can then show
     * the catalogue's own MB instead of measuring the file), and the largest of two stated sizes —
     * the full copy, never a partial one. A length stated anywhere is carried onto the rung, so a
     * family that publishes a size and one that publishes a duration together make a complete row.
     */
    fun mergeRungs(vararg lists: List<DownloadFile>): List<DownloadFile> {
        val best = LinkedHashMap<Int, DownloadFile>()
        for (list in lists) {
            for (f in list) {
                val h = f.height ?: continue
                if (f.url.isBlank()) continue
                val had = best[h]
                val duration = maxOf(f.durationSec, had?.durationSec ?: 0)
                val take = when {
                    had == null -> f
                    had.bytes <= 0 && f.bytes > 0 -> f
                    f.bytes > had.bytes -> f
                    // Neither states a size: a whole file beats one representation of a manifest,
                    // because it needs no cookie, no track pinning and answers with its own length.
                    f.bytes == had.bytes && had.kind == "dash" && f.kind != "dash" -> f
                    else -> had
                }
                best[h] = if (take.durationSec >= duration) take else DownloadFile(
                    se = take.se, ep = take.ep, height = take.height, bytes = take.bytes,
                    url = take.url, codec = take.codec, vip = take.vip,
                    resourceId = take.resourceId, durationSec = duration, headers = take.headers,
                    kind = take.kind,
                )
            }
        }
        return best.values.sortedBy { it.height ?: 0 }
    }

    /**
     * TWO DOORS, ONE IN CHARGE — THE PHONE DOOR (owner's parity rule, applied 2026-11-06)
     * ---------------------------------------------------------------------------------------------
     * [episodeDownloadRungs] is asked of both of MovieBox's app doors, because a rung either
     * door names must be offered (the TV door carries whole files for episodes the phone
     * door answers with streams only). But the two doors publish DIFFERENT encodes of the
     * same episode: the phone door's is the copy MovieBox's own app lists and downloads
     * (Dead-End Job S1E1 [Hindi] 480P: 126.0MB), the TV door's is a heavier h264 encode of
     * the same pictures (202.1MB). Folding the two with [mergeRungs]' largest-wins rule
     * therefore put the TV door's file — and its number — on every shared rung, which is
     * exactly the owner's complaint: our rows read ~1.6x MovieBox's own numbers and the
     * download took the heavier file.
     *
     * So across doors the rule is priority, not size: a rung the phone door answers is the
     * phone door's entry, untouched; the other door only fills rungs the phone door does
     * not have at all. Within one door [mergeRungs] still applies — its largest-wins rule
     * guards against partial copies among that door's own families.
     */
    fun mergeDoors(
        phone: List<DownloadFile>, other: List<DownloadFile>,
    ): List<DownloadFile> {
        val byHeight = LinkedHashMap<Int, DownloadFile>()
        for (f in phone) {
            val h = f.height ?: continue
            if (f.url.isBlank()) continue
            if (h !in byHeight) byHeight[h] = f
        }
        for (f in other) {
            val h = f.height ?: continue
            if (f.url.isBlank()) continue
            if (h !in byHeight) byHeight[h] = f
        }
        return byHeight.values.sortedBy { it.height ?: 0 }
    }

    suspend fun episodeDownloadFiles(
        cfg: Cfg, subjectId: String, se: Int, ep: Int, expectMin: Int? = null,
    ): List<DownloadFile> = withContext(Dispatchers.IO) {
        val found = runCatching { sources(cfg, subjectId, se, ep, "", 0, expectMin) }.getOrElse { emptyList() }
        found.filter { it.type == "mp4" && it.url.isNotBlank() }
            .map { s ->
                DownloadFile(
                    se = se,
                    ep = ep,
                    height = s.height,
                    bytes = s.bytes,
                    url = s.url,
                    codec = s.codec.orEmpty().ifBlank { "h264" },
                    vip = false,
                    resourceId = s.id,
                    durationSec = s.seconds,
                    headers = s.headers.ifEmpty { mapOf("User-Agent" to cfg.userAgent) },
                )
            }
    }

    /** Which seasons exist and how many episodes each has, straight from MovieBox. */
    suspend fun seasons(cfg: Cfg, subjectId: String): Map<Int, Int> = withContext(Dispatchers.IO) {
        val out = mutableMapOf<Int, Int>()
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext out
        val p = cfg.path("seasonInfo", "/wefeed-mobile-bff/subject-api/season-info") + "?subjectId=$subjectId"
        val r = rotate(cfg, p, "GET", null) ?: return@withContext out
        val arr = r.second.optJSONObject("data")?.optJSONArray("seasons")
        for (i in 0 until (arr?.length() ?: 0)) {
            val s = arr!!.optJSONObject(i) ?: continue
            val se = s.optInt("se")
            if (se > 0) out[se] = s.optInt("maxEp")
        }
        out
    }

    /**
     * Everything playable MovieBox has for one subject and one episode — from BOTH of
     * the shapes they publish, asked for at the same time.
     *
     * The DASH manifest recovered from the signed cookie comes first: it is adaptive,
     * so the viewer gets 1080p where the line allows it and 480p where it does not,
     * from one URL. Then the signed progressive files from `subject-api/get` (see
     * [filesFrom]) — for a title whose cookie is empty they are the only thing that
     * exists, and for every title they are the copy a download can take, with a real
     * byte count instead of an estimate. The `resource` listing is asked last for the
     * rare subject that answers there and nowhere else. Anything matching the
     * gateway's measured decoy list is dropped; nothing else is.
     *
     * Both endpoints are called concurrently, so covering the second family costs no
     * extra waiting on the Play button.
     */
    suspend fun sources(
        cfg: Cfg, subjectId: String, se: Int, ep: Int, label: String, startIndex: Int,
        /**
         * How long this episode or film is supposed to run, in minutes, as our own
         * catalogue has it. Null when we do not know. A stream whose own declared
         * duration grossly contradicts it is dropped rather than played — see
         * [MbIdentity.durationOk] and the owner's rule about one title's video never
         * appearing under another's.
         */
        expectMin: Int? = null,
    ): List<PlaySource> = withContext(Dispatchers.IO) {
        val out = mutableListOf<PlaySource>()
        if (!cfg.usable || subjectId.isBlank() || !ensureToken(cfg)) return@withContext out
        var n = startIndex

        var p = cfg.path("playInfo", "/wefeed-mobile-bff/subject-api/play-info/v2") + "?subjectId=$subjectId"
        if (se > 0 || ep > 0) p += "&se=$se&ep=$ep"
        // The TV door names the same endpoint `subject`, not `detail`.
        val detailPath = cfg.path("detail", cfg.path("subject", "/wefeed-mobile-bff/subject-api/get")) +
            "?subjectId=$subjectId"
        val pair = coroutineScope {
            val playCall = async { rotate(cfg, p, "GET", null)?.second?.optJSONObject("data") }
            val fileCall = async { rotate(cfg, detailPath, "GET", null)?.second?.optJSONObject("data") }
            playCall.await() to fileCall.await()
        }
        val play = pair.first
        val detail = pair.second
        val display = play?.optString("displayResolutions").orEmpty()
        val streams = play?.optJSONArray("streams")
        for (i in 0 until (streams?.length() ?: 0)) {
            val st = streams!!.optJSONObject(i) ?: continue
            val cookie = st.optString("signCookie")
            // The caption endpoint needs the resource this episode is served from, not
            // just the subject, so it is noted here while we have it.
            st.optString("resourceId").takeIf { it.isNotBlank() }
                ?.let { rememberResource(subjectId, se, ep, it) }
            val folder = policyFolder(cookie) ?: continue
            // MovieBox names the folder after the subject and the episode it holds, so the
            // answer says for itself what it is. If it is not what was asked for, it is
            // somebody else's video and it is dropped here rather than played.
            if (!MbIdentity.streamBelongs(folder, subjectId, se, ep)) continue
            // An /hls/ folder is signed but empty — a title they list and cannot play.
            // Offering it puts a dead entry into the race ahead of a working server.
            if (!MbIdentity.folderPlayable(folder)) continue
            val dur = st.optInt("duration")
            if (!MbIdentity.durationOk(expectMin, dur)) continue
            val ladder = (st.optString("resolutions").ifBlank { display })
                .split(",").mapNotNull { it.trim().toIntOrNull() }.distinct().sortedDescending()
            val height = ladder.maxOrNull()
            out.add(
                PlaySource(
                    id = "moviebox-mb:$subjectId:$se:$ep:dash",
                    provider = "Server ${n++}",
                    label = label,
                    quality = height?.let { "${it}p" } ?: "Auto",
                    type = "dash",
                    url = folder + "index.mpd",
                    // CloudFront checks the cookie on the manifest AND on every segment,
                    // so it has to travel with the source, not with one request.
                    headers = mapOf("Cookie" to cookie, "User-Agent" to cfg.userAgent),
                    codec = st.optString("codecName").ifBlank { "hevc" },
                    height = height,
                    why = label,
                    bytes = st.optString("size").toLongOrNull() ?: 0L,
                    edgeBlind = true,
                    origin = true,
                    rungs = ladder,
                )
            )
        }

        for (f in filesFrom(detail, cfg, subjectId, se, ep, label)) {
            out.add(f.copy(provider = "Server ${n++}"))
        }

        // play-info's own progressive files. For 30 of the 84 titles that failed on real
        // devices this is the only family that has anything — see [playFiles].
        for (f in playFiles(
            play, cfg, subjectId, se, ep, label, expectMin,
            skipUrls = out.map { fileIdentity(it.url) }.toSet(),
        )) {
            out.add(f.copy(provider = "Server ${n++}"))
        }

        // The listing endpoint only exists on the phone door.
        val resourcePath = cfg.path("resource")
        if (resourcePath.isBlank()) return@withContext out
        var rp = resourcePath + "?subjectId=$subjectId"
        if (se > 0 || ep > 0) rp += "&se=$se&ep=$ep"
        rp += "&page=1&perPage=20"
        val list = rotate(cfg, rp, "GET", null)?.second?.optJSONObject("data")?.optJSONArray("list")
        for (i in 0 until (list?.length() ?: 0)) {
            val f = list!!.optJSONObject(i) ?: continue
            val url = f.optString("resourceLink")
            // The listing is asked for one episode but answers with whatever it holds, so
            // an entry that names a different episode is not this episode's video.
            if (se > 0 || ep > 0) {
                val rse = f.optInt("se"); val rep = f.optInt("ep")
                if ((rse != 0 || rep != 0) && (rse != se || rep != ep)) continue
            }
            // Captions are keyed on the resource, and since ~2026-09 play-info streams no
            // longer carry a resourceId at all — this listing is the only place left that
            // names the resource this episode is served from. Without this line
            // captionsFor() answers empty for every title (measured 2026-09-16: with it,
            // get-ext-captions returns 10 tracks incl. বাংলা on Money Heist, per episode).
            f.optString("resourceId").takeIf { it.isNotBlank() && resourceId(subjectId, se, ep) == null }
                ?.let { rememberResource(subjectId, se, ep, it) }
            if (url.isBlank() || isDecoy(url, cfg)) continue
            if (out.any { fileIdentity(it.url) == fileIdentity(url) }) continue
            val size = f.optString("size").toLongOrNull() ?: 0L
            if (size in 1 until cfg.minBytes) continue          // never a film or an episode
            val height = f.optInt("resolution").takeIf { it > 0 }
            out.add(
                PlaySource(
                    id = "moviebox-mb:$subjectId:$se:$ep:file:${f.optString("resourceId")}",
                    provider = "Server ${n++}",
                    label = label,
                    quality = height?.let { "${it}p" } ?: "Auto",
                    type = "mp4",
                    url = url,
                    headers = mapOf("User-Agent" to cfg.userAgent),
                    codec = f.optString("codecName").ifBlank { "h264" },
                    height = height,
                    why = label,
                    bytes = size,
                    edgeBlind = true,
                    origin = true,
                )
            )
        }
        out
    }
}
