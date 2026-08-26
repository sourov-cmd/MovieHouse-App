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

    /**
     * 40 s, not 25. `?full=1` is the complete measured sheet and it measured at 43 s on
     * 2026-08-22, so OkHttp threw before it ever arrived and the phone was left with
     * whatever the quick tap had found. The gateway now answers the deep pass in 13 to 20
     * seconds, and this leaves room for a slow network on top of that.
     */
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** Family Mode is enforced server side as well as in the UI, so it cannot be bypassed. */
    private fun fam(first: Boolean = false) =
        if (Settings.familyMode) (if (first) "?family=1" else "&family=1") else ""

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
                .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
                .build()
            try {
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        // An empty 200 decodes into a serialization error about the shape of
                        // nothing, which is a confusing way to say the gateway sent no body.
                        val body = res.body.string()
                        if (body.isBlank()) throw ApiException(path, res.code, "empty body")
                        return@withContext body
                    }
                    // 4xx is an answer. 5xx is the gateway being cut off mid-answer.
                    if (res.code < 500) throw ApiException(path, res.code, "HTTP " + res.code)
                    last = ApiException(path, res.code, "HTTP " + res.code)
                }
            } catch (e: ApiException) {
                // ApiException is an IOException, so the broad catch below would otherwise
                // swallow the 4xx that was just decided not to be worth a retry.
                throw e
            } catch (e: java.io.IOException) {
                last = e
            }
        }
        // Which call failed, and why, travels with the failure. "HTTP 503" on its own says
        // nothing about whether the home feed or one caption list is the thing that broke.
        throw last?.let { if (it is ApiException) it else ApiException(path, null, describe(it), it) }
            ?: ApiException(path, null, "request failed")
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

    suspend fun searches(): TopSearches = json.decodeFromString(get("/v1/searches"))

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
     * forget: nothing waits on it and no viewer is told about it. A report that never
     * arrives is how the ranking goes stale, though, so a failure is still logged.
     */
    suspend fun report(url: String, ok: Boolean, firstFrameMs: Int?, reason: String?) {
        withContext(Dispatchers.IO) {
            catching("Api.report") {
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

/** A gateway call that did not answer, carrying which call it was and what came back. */
class ApiException(
    val path: String,
    val code: Int?,
    detail: String,
    cause: Throwable? = null,
) : java.io.IOException(path + ": " + detail, cause)
