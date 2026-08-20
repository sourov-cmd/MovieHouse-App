package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object Api {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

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

    suspend fun home(): HomeFeed = json.decodeFromString(get("/v1/home"))

    suspend fun search(q: String): SearchResponse =
        json.decodeFromString(get("/v1/search?q=" + enc(q)))

    suspend fun config(): AppConfig = json.decodeFromString(get("/v1/config"))

    suspend fun title(type: String, id: Int): TitleDetail =
        json.decodeFromString(get("/v1/title/$type/$id"))

    suspend fun season(id: Int, season: Int): SeasonDetail =
        json.decodeFromString(get("/v1/season/$id/$season"))
}
