package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * "DOWNLOAD SUBTITLE", THE WAY THEIR APP DOES IT (owner, 2026-09-30, round 5)
 * ---------------------------------------------------------------------------------
 * *“Moviebox এর Subtitle Download অপশনের ভিতর টাইটেল অনুযায়ী যেগুলো আছে সেগুলোর ব্যাবস্থা করেন”*
 * and *“লিমিট ছাড়া কোনো উপায় আছে কি না”*.
 *
 * WHERE THEIR LIST COMES FROM — read, not guessed. Their newest build (4.0.03, the
 * unprotected channel build `…moviebox_app-50020131-ps-1945.apk` on their own server) does
 * exactly what 3.0.13 did (com.transsion.subtitle.helper.d):
 *  - GET  api.opensubtitles.com/api/v1/subtitles?query=<title>&languages=<chip>
 *         (+ season_number / episode_number for a series), headers `Api-Key`, `User-Agent`;
 *  - the query is the title with `\ / : # * ? " < > | & ,` removed, lower-cased, and the
 *    `[Hindi]` tag KEPT; the chip codes zh→zh-cn, pt→pt-pt, in_id→id;
 *  - each row is `files[0].file_name`; a tap POSTs /download {"file_id": n}.
 * The host, key and agent come from their remote config key `sa_st_rq_v2`, fetched live
 * the same day from /wefeed-mobile-bff/app/config and decoded (xor 37,79,19,106,49,88):
 * `https://api.opensubtitles.com/api/v1/ # ZRN9Qp… # player2024` — the defaults below.
 * Searching "awarapan 2 [hindi]" / English returned, row for row, the list in the owner's
 * screen recording (Awarapan.2.2026.1080p.AMZN.WEB-DL…, 2 Fast 2 Furious, Zombi 2_eng …).
 *
 * THE LIMIT. That /download is what their app is stuck with: 5 files a day per network
 * (measured: "remaining 4" after one). On a mobile carrier, where one public address is
 * shared by many phones, that is 5 a day for all of them. The same subtitles are also
 * served by OpenSubtitles' older API (rest.opensubtitles.org), whose own download links
 * (`dl.opensubtitles.org/…/src-api/vrf-…/filead/<id>.gz`) carry no daily quota — measured
 * 2026-09-30: 200+ files from one address, none refused, 28/28 rows of seven different
 * searches (movies, episodes, Bangla, Arabic, Hindi) fetched in ~0.6 s each. So a tap
 * looks the row up there first (same subtitle: `legacy_subtitle_id` == `IDSubtitle`) and
 * only falls back to the quota'd /download when that API is down (it answered 503
 * "backups and upgrades" for a few minutes the same morning). Every call is made from the
 * phone itself, never from our Worker, so no one's use is counted against anyone else.
 */
object OpenSubs {

    const val HOST = "https://api.opensubtitles.com/api/v1/"
    const val API_KEY = "ZRN9QpqcTxje5UH3bV1RuugwitxkqB53"
    const val AGENT = "player2024"
    const val LEGACY = "https://rest.opensubtitles.org/search/"
    const val LEGACY_AGENT = "MovieHouse v1"
    const val SCHEME = "opensub://"

    /**
     * Their chips, in their order, with their own labels (assets/sub_def_la.json — the same
     * file, byte for byte, in 3.0.13 and 4.0.03). [os] is the code the search takes and
     * [legacy] the three-letter one the older API takes.
     */
    data class Lang(val code: String, val label: String, val os: String, val legacy: String)

    val LANGS = listOf(
        Lang("en", "English", "en", "eng"),
        Lang("bn", "বাংলা", "bn", "ben"),
        Lang("hi", "हिन्दी", "hi", "hin"),
        Lang("fr", "Français", "fr", "fre"),
        Lang("in_id", "Indonesia", "id", "ind"),
        Lang("pt", "Português", "pt-pt", "por"),
        Lang("ar", "عربي", "ar", "ara"),
        Lang("ur", "اردو", "ur", "urd"),
        Lang("pa", "ਪੰਜਾਬੀ", "pa", "pan"),
        Lang("ha", "Hausa", "ha", "hau"),
        Lang("sw", "Kiswahili", "sw", "swa"),
        Lang("zh", "中文(简体)", "zh-cn", "chi"),
        Lang("ru", "Русский", "ru", "rus"),
    )

    /** The chip a viewer starts on: their subtitle setting when it is one of these, else English. */
    fun defaultLang(setting: String): Lang {
        val s = setting.trim().lowercase(Locale.ROOT)
        val byName = mapOf("english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi")
        val code = byName[s] ?: s
        return LANGS.firstOrNull { it.code == code || it.os == code } ?: LANGS.first()
    }

    /** Their query rule, exactly: strip `\ / : # * ? " < > | & ,`, lower-case, keep the tag. */
    fun query(title: String): String =
        title.replace(Regex("[\\\\/:#*?\"<>|&,]"), "").lowercase(Locale.ROOT).trim()

    /** One row of the list. */
    data class Hit(
        val fileId: Long,
        val legacyId: Long,
        val fileName: String,
        val language: String,
        val imdb: Long,
        val parentImdb: Long,
        val episodeKind: Boolean,
        val season: Int,
        val episode: Int,
        val downloads: Int,
        val hearingImpaired: Boolean,
        /** Set only for rows that came from the older API: its own download link. */
        val direct: String = "",
        /** The older API's own word for the file's code page (UTF-8, CP1256, GB18030 …). */
        val encoding: String = "",
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** The search URL, parameters in the order their server redirects to (saves a 301). */
    fun searchUrl(title: String, lang: Lang, season: Int?, episode: Int?): String {
        val q = URLEncoder.encode(query(title), "UTF-8").replace("+", "%20")
        val series = season != null && season > 0 && episode != null && episode > 0
        return buildString {
            append(HOST).append("subtitles?")
            if (series) append("episode_number=").append(episode).append('&')
            append("languages=").append(lang.os)
            append("&query=").append(q)
            if (series) append("&season_number=").append(season)
        }
    }

    /**
     * Their list for this title and chip. Their API first; when it will not answer (a
     * key withdrawn, a network that blocks it) the older API is asked the same question,
     * so the panel is never empty just because one door closed.
     */
    suspend fun search(title: String, lang: Lang, season: Int?, episode: Int?): List<Hit> =
        withContext(Dispatchers.IO) {
            val main = runCatching { getText(searchUrl(title, lang, season, episode), official = true) }
                .getOrNull()?.let { parseSearch(it, lang.code) }
            if (!main.isNullOrEmpty()) return@withContext main
            runCatching { getText(legacySearchUrl(title, lang, season, episode), official = false) }
                .getOrNull()?.let { parseLegacy(it, lang.code) }.orEmpty()
        }

    fun legacySearchUrl(title: String, lang: Lang, season: Int?, episode: Int?): String {
        val q = URLEncoder.encode(query(title), "UTF-8").replace("+", "%20")
        val series = season != null && season > 0 && episode != null && episode > 0
        return if (series) "${LEGACY}episode-$episode/query-$q/season-$season/sublanguageid-${lang.legacy}"
        else "${LEGACY}query-$q/sublanguageid-${lang.legacy}"
    }

    /** Rows of the official answer, in its order. Rows without a file are dropped. */
    fun parseSearch(body: String, langCode: String): List<Hit> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { el ->
            val a = (el as? JsonObject)?.get("attributes") as? JsonObject ?: return@mapNotNull null
            val file = (a["files"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return@mapNotNull null
            val fd = a["feature_details"] as? JsonObject
            val name = file.str("file_name").ifBlank { a.str("release") }
            val fid = file.long("file_id")
            if (fid <= 0 || name.isBlank()) return@mapNotNull null
            Hit(
                fileId = fid,
                legacyId = a.long("legacy_subtitle_id"),
                fileName = name,
                language = langCode,
                imdb = fd?.long("imdb_id") ?: 0,
                parentImdb = fd?.long("parent_imdb_id") ?: 0,
                episodeKind = fd?.str("feature_type").equals("Episode", true),
                season = fd?.int("season_number") ?: 0,
                episode = fd?.int("episode_number") ?: 0,
                downloads = a.int("download_count"),
                hearingImpaired = a["hearing_impaired"].bool(),
            )
        }
    }

    /** Rows of the older API's answer; each already carries its own download link. */
    fun parseLegacy(body: String, langCode: String): List<Hit> {
        val arr = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val link = o.str("SubDownloadLink")
            if (link.isBlank()) return@mapNotNull null
            Hit(
                fileId = 0,
                legacyId = o.str("IDSubtitle").toLongOrNull() ?: 0,
                fileName = o.str("SubFileName").replace(Regex("\\.(srt|sub|vtt|txt|ass|ssa)$", RegexOption.IGNORE_CASE), ""),
                language = langCode,
                imdb = o.str("IDMovieImdb").toLongOrNull() ?: 0,
                parentImdb = o.str("SeriesIMDBParent").toLongOrNull() ?: 0,
                episodeKind = o.str("MovieKind").equals("episode", true),
                season = o.str("SeriesSeason").toIntOrNull() ?: 0,
                episode = o.str("SeriesEpisode").toIntOrNull() ?: 0,
                downloads = o.str("SubDownloadsCnt").toIntOrNull() ?: 0,
                hearingImpaired = o.str("SubHearingImpaired") == "1",
                direct = link,
                encoding = o.str("SubEncoding"),
            )
        }
    }

    /** A row as a caption track. The URL is ours; [fetchText] knows how to turn it into a file. */
    fun track(hit: Hit): SubtitleTrack {
        val lang = LANGS.firstOrNull { it.code == hit.language } ?: LANGS.first()
        val params = buildList {
            if (hit.fileId > 0) add("f=${hit.fileId}")
            if (hit.legacyId > 0) add("l=${hit.legacyId}")
            if (hit.imdb > 0) add("i=${hit.imdb}")
            if (hit.parentImdb > 0) add("p=${hit.parentImdb}")
            if (hit.episodeKind) add("s=${hit.season}&e=${hit.episode}")
            add("g=${lang.legacy}")
            if (hit.direct.isNotBlank()) add("d=" + URLEncoder.encode(hit.direct, "UTF-8"))
            if (hit.encoding.isNotBlank()) add("c=" + URLEncoder.encode(hit.encoding, "UTF-8"))
        }
        return SubtitleTrack(
            language = langBaseOf(lang),
            label = hit.fileName,
            hearingImpaired = hit.hearingImpaired,
            url = SCHEME + "sub?" + params.joinToString("&"),
        )
    }

    /** The two-letter code the rest of the app files a caption under. */
    private fun langBaseOf(lang: Lang): String = when (lang.code) {
        "in_id" -> "id"
        "zh" -> "zh"
        else -> lang.code
    }

    fun isOurs(url: String) = url.startsWith(SCHEME)

    fun params(url: String): Map<String, String> =
        url.substringAfter('?', "").split('&').filter { '=' in it }.associate {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }

    /**
     * The caption text behind one of our rows. In order:
     *  1. the row's own older-API link, when it came from there;
     *  2. the older API looked up by film (or series + season + episode), matched on the
     *     subtitle's own id, and its quota-free link;
     *  3. their API's /download (5 a day per network) — only when 1 and 2 could not.
     * Null only when all three failed.
     */
    suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
        val p = params(url)
        p["d"]?.takeIf { it.isNotBlank() }?.let { d -> runCatching { gunzipText(d, p["c"].orEmpty()) }.getOrNull()?.let { return@withContext it } }
        val legacyId = p["l"].orEmpty()
        val lang3 = p["g"].orEmpty()
        if (legacyId.isNotBlank() && lang3.isNotBlank()) {
            val paths = buildList {
                val s = p["s"]; val e = p["e"]; val parent = p["p"]
                if (!s.isNullOrBlank() && !e.isNullOrBlank() && !parent.isNullOrBlank()) {
                    add("episode-$e/imdbid-$parent/season-$s/sublanguageid-$lang3")
                }
                p["i"]?.takeIf { it.isNotBlank() }?.let { add("imdbid-$it/sublanguageid-$lang3") }
            }
            for (path in paths) {
                val body = runCatching { getText(LEGACY + path, official = false) }.getOrNull() ?: continue
                val row = parseLegacy(body, "").firstOrNull { it.legacyId.toString() == legacyId } ?: continue
                runCatching { gunzipText(row.direct, row.encoding) }.getOrNull()?.let { return@withContext it }
            }
        }
        val fid = p["f"].orEmpty()
        if (fid.isNotBlank()) {
            val link = runCatching { downloadLink(fid) }.getOrNull()
            if (!link.isNullOrBlank()) {
                runCatching { plainText(link) }.getOrNull()?.let { return@withContext it }
            }
        }
        null
    }

    /** True when the quota'd /download said the day's files are used up (for the note). */
    @Volatile var quotaHit = false
        private set

    private fun downloadLink(fileId: String): String? {
        val req = Request.Builder().url(HOST + "download")
            .header("User-Agent", AGENT).header("Api-Key", API_KEY)
            .header("Accept", "application/json")
            .post("{\"file_id\":$fileId}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (res.code == 406 || body.contains("downloaded your allowed", true)) quotaHit = true
            if (!res.isSuccessful) return null
            val o = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
            return o.str("link").ifBlank { null }
        }
    }

    private fun getText(url: String, official: Boolean): String? {
        val b = Request.Builder().url(url).header("Accept", "application/json")
        if (official) b.header("User-Agent", AGENT).header("Api-Key", API_KEY)
        else b.header("User-Agent", LEGACY_AGENT)
        client.newCall(b.build()).execute().use { res ->
            if (!res.isSuccessful) return null
            return res.body?.string()
        }
    }

    private fun gunzipText(url: String, encoding: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", LEGACY_AGENT).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val bytes = res.body?.bytes() ?: return null
            // A refusal is an HTML page, never gzip; only a real file gets past here.
            if (bytes.size < 20 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return null
            val raw = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
            return decodeText(raw, encoding)
        }
    }

    private fun plainText(url: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", AGENT).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            return decodeText(res.body?.bytes() ?: return null)
        }
    }

    /**
     * UTF-8 when it is; otherwise the code page the older API says the file is in (every
     * single-byte code page decodes ANY bytes without complaint, so guessing Arabic before
     * Chinese would turn a GB18030 file into Arabic letters — measured: "Awarapan" / English
     * row 5 is GB18030, Inception / Arabic rows 1–2 are CP1256); a guess only when unsaid.
     */
    fun decodeText(bytes: ByteArray, encoding: String = ""): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8.removePrefix("\uFEFF")
        val named = encoding.trim().let { e ->
            when {
                e.isBlank() || e.equals("ASCII", true) || e.equals("UTF-8", true) -> null
                e.startsWith("CP", true) -> "windows-" + e.drop(2)
                else -> e
            }
        }
        named?.let { n -> runCatching { charset(n) }.getOrNull()?.let { return String(bytes, it).removePrefix("\uFEFF") } }
        for (name in listOf("windows-1256", "GB18030", "windows-1251", "windows-1252")) {
            val cs = runCatching { charset(name) }.getOrNull() ?: continue
            val t = String(bytes, cs)
            if (!t.contains('\uFFFD')) return t
        }
        return utf8
    }

    private fun JsonObject.str(k: String): String = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.long(k: String): Long =
        (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() } ?: 0
    private fun JsonObject.int(k: String): Int =
        (this[k] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: 0
    private fun JsonElement?.bool(): Boolean = (this as? JsonPrimitive)?.contentOrNull == "true"
}
