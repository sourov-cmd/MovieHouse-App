package dev.sourovstore.moviehouse.data

import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Song matching the way Flow does it (owner, 2026-12-12): the phone builds
 * the signature itself ([TubeShazamSignature]) and posts it to Shazam's
 * discovery endpoint. No API key and no account — that is how Flow
 * recognises for free. A refusal or no match comes back as null and the
 * screen says so plainly; no song is ever invented.
 */
object TubeShazamClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .tubeProxy()
    }

    private val userAgents = listOf(
        "Dalvik/2.1.0 (Linux; U; Android 14; Pixel 8 Build/UQ1A.240105.004)",
        "Dalvik/2.1.0 (Linux; U; Android 13; SM-S918B Build/TP1A.220624.014)",
        "Dalvik/2.1.0 (Linux; U; Android 12; Pixel 6 Build/SP2A.220405.004)",
    )

    /** Recognises [pcm] (16 kHz mono); null when there is no match. */
    suspend fun recognize(pcm: ShortArray): TubeRecognizedSong? = withContext(Dispatchers.IO) {
        val signature = TubeShazamSignature.fromPcm(pcm)
        val sampleMs = pcm.size * 1000L / 16_000L
        val timestamp = System.currentTimeMillis() / 1000
        val body = buildJsonObject {
            putJsonObject("geolocation") {
                put("altitude", Random.nextDouble() * 400 + 100)
                put("latitude", Random.nextDouble() * 180 - 90)
                put("longitude", Random.nextDouble() * 360 - 180)
            }
            putJsonObject("signature") {
                put("samplems", sampleMs)
                put("timestamp", timestamp)
                put("uri", signature)
            }
            put("timestamp", timestamp)
            put("timezone", "Asia/Dhaka")
        }
        val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgents.random())
            .header("Content-Language", "en_US")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string() ?: return@use null
                parse(text)
            }
        }.getOrNull()
    }

    private fun parse(text: String): TubeRecognizedSong? {
        val root = Json.parseToJsonElement(text).jsonObject
        val track = root["track"]?.jsonObject ?: return null
        val title = track.str("title") ?: return null
        val artist = track.str("subtitle") ?: ""
        val images = track["images"]?.jsonObject
        val cover = images?.str("coverarthq") ?: images?.str("coverart")
        return TubeRecognizedSong(
            trackId = track.str("key") ?: root.str("tagid") ?: "",
            title = title,
            artist = artist,
            coverArtUrl = cover,
            recognizedAt = System.currentTimeMillis(),
        )
    }

    private fun JsonObject.str(name: String): String? =
        this[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
}
