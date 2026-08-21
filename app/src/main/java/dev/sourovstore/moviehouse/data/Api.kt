package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.BuildConfig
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

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** Family Mode is enforced server side as well as in the UI, so it cannot be bypassed. */
    private fun fam(first: Boolean = false) =
        if (Settings.familyMode) (if (first) "?family=1" else "&family=1") else ""

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(BuildConfig.API_BASE + path)
            .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP " + res.code)
            res.body?.string() ?: throw IllegalStateException("empty body")
        }
    }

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

    suspend fun config(): AppConfig = json.decodeFromString(get("/v1/config"))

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
    suspend fun play(type: String, id: Int, season: Int?, episode: Int?, full: Boolean = false): PlayResponse =
        json.decodeFromString(
            get("/v1/play/$type/$id" +
                (if (type == "tv") "?season=${season ?: 1}&episode=${episode ?: 1}" else "?x=1") +
                (if (full) "&full=1" else "") + Device.capabilityQuery() + fam())
        )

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

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
