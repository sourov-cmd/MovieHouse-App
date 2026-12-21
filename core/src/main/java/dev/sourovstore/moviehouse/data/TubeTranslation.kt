package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * MH TUBE — TRANSLATE (Flow's Language & region > Translate group)
 * =============================================================================
 * Translate hands text to the viewer's translator app, or — when the
 * viewer enters their own LibreTranslate or Lingva server in Settings —
 * translates in place through that server. There is no preset server;
 * MH Tube has no server of its own. Only an https address is accepted,
 * or plain http to this device / the local network, where a home server
 * often has no certificate. An address typed without a scheme is taken
 * as https. One tap sends one request; a repeat comes from memory.
 */
enum class TubeTranslationServerType(val key: String, val label: String) {
    LIBRETRANSLATE("libretranslate", "LibreTranslate"),
    LINGVA("lingva", "Lingva"),
    ;

    companion object {
        fun fromKey(key: String?): TubeTranslationServerType =
            entries.firstOrNull { it.key == key } ?: LIBRETRANSLATE
    }
}

data class TubeTranslation(val text: String, val host: String)

sealed interface TubeTranslationResult {
    data class Done(val translation: TubeTranslation) : TubeTranslationResult

    /** Translate is set to the translator app. */
    data object NoServer : TubeTranslationResult

    data class Failed(val host: String) : TubeTranslationResult
}

/** The address with a trailing slash, or null when text must not go there. */
fun tubeNormalizeTranslationUrl(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "https" && scheme != "http") return null
    val host = uri.host ?: return null
    if (uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
    if (scheme != "https" && !tubeIsLocalHost(host)) return null
    val text = uri.toString()
    return if (text.endsWith("/")) text else "$text/"
}

fun tubeTranslationHost(url: String): String =
    runCatching { URI(url).host }.getOrNull() ?: url

internal fun tubeIsLocalHost(host: String): Boolean {
    val name = host.lowercase().trim('[', ']')
    val singleLabel = '.' !in name && ':' !in name
    if (name == "localhost" || singleLabel) return true
    if (listOf(".local", ".lan", ".home.arpa", ".internal").any(name::endsWith)) return true
    if (':' in name) {
        return name == "::1" || name.startsWith("fc") ||
            name.startsWith("fd") || name.startsWith("fe80:")
    }
    val parts = name.split('.').map { it.toIntOrNull() ?: return false }
    if (parts.size != 4) return false
    val (a, b) = parts
    return when (a) {
        10, 127 -> true
        192 -> b == 168
        172 -> b in 16..31
        169 -> b == 254
        100 -> b in 64..127
        else -> false
    }
}

/**
 * The server's code for a language tag from Settings. Both kinds take
 * plain ISO codes for most languages; they differ on Traditional
 * Chinese, Hebrew, Filipino and Norwegian.
 */
fun tubeTranslationTargetCode(tag: String, type: TubeTranslationServerType): String {
    val parts = tag.replace('_', '-').split('-')
    val language = parts.first().lowercase()
    val traditional = language == "zh" && parts.drop(1).any {
        it.equals("TW", true) || it.equals("HK", true) || it.equals("Hant", true)
    }
    val lingva = type == TubeTranslationServerType.LINGVA
    return when {
        traditional -> if (lingva) "zh_HANT" else "zt"
        language == "he" || language == "iw" -> if (lingva) "iw" else "he"
        language == "fil" -> "tl"
        language == "nb" || language == "no" -> if (lingva) "no" else "nb"
        else -> language
    }
}

/**
 * A Lingva request carries its text in the path, and servers cap the
 * URL near 8 KB, so the text goes in pieces of whole lines where they
 * fit — the pieces join back with the line breaks they had.
 */
fun tubeLingvaChunks(text: String): List<String> {
    val chunks = mutableListOf<String>()
    val current = StringBuilder()
    var bytes = 0
    text.lines().flatMap { it.chunked(500) }.forEach { line ->
        val size = line.toByteArray().size
        if (current.isNotEmpty() && bytes + 1 + size > 2_000) {
            chunks += current.toString()
            current.clear()
            bytes = 0
        }
        if (current.isNotEmpty()) {
            current.append('\n')
            bytes++
        }
        current.append(line)
        bytes += size
    }
    if (current.isNotBlank()) chunks += current.toString()
    return chunks
}

/** The translated text in a server's answer, or null for anything else. */
fun tubeParseTranslation(type: TubeTranslationServerType, body: String): String? =
    runCatching {
        val root = Json.parseToJsonElement(body) as? JsonObject ?: return null
        val field = if (type == TubeTranslationServerType.LINGVA) {
            "translation"
        } else {
            "translatedText"
        }
        (root[field] as? JsonPrimitive)?.takeIf { it.isString }?.content
    }.getOrNull()

/** A title and description in one request: the title rides the first line. */
fun tubeTitledText(title: String, body: String): String =
    if (body.isBlank()) title.trim() else title.trim() + "\n\n" + body

data class TubeTitledTranslation(val title: String, val body: String, val host: String)

fun TubeTranslation.splitTitle(): TubeTitledTranslation = TubeTitledTranslation(
    title = text.substringBefore('\n').trim(),
    body = text.substringAfter('\n', "").trimStart('\n'),
    host = host,
)

private val tubeTranslationCache = object : LinkedHashMap<String, TubeTranslation>(
    64, 0.75f, true,
) {
    override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<String, TubeTranslation>?,
    ): Boolean = size > 200
}

private val tubeTranslationClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .tubeProxy()
}

/**
 * Translates [text] through the viewer's own server when Translate is
 * set to it; [TubeTranslationResult.NoServer] when it hands text to a
 * translator app instead. The target is the Translate-to choice, or
 * the content language when that choice follows it.
 */
suspend fun tubeTranslateText(text: String): TubeTranslationResult {
    val baseUrl = TubeSettingsStore.translationServerUrl
        .takeIf { TubeSettingsStore.translateWithServer }
        ?.let(::tubeNormalizeTranslationUrl)
        ?: return TubeTranslationResult.NoServer
    val type = TubeSettingsStore.translationServerType
    val target = TubeSettingsStore.translationTarget.ifBlank {
        TubeSettingsStore.contentHl
    }
    val host = tubeTranslationHost(baseUrl)
    val key = listOf(type.key, baseUrl, target, text).joinToString("\u0000")
    synchronized(tubeTranslationCache) { tubeTranslationCache[key] }
        ?.let { return TubeTranslationResult.Done(it) }
    val pieces = withContext(Dispatchers.IO) {
        runCatching {
            val requests = when (type) {
                TubeTranslationServerType.LIBRETRANSLATE -> listOf(
                    libreTranslateRequest(baseUrl, text, target),
                )
                TubeTranslationServerType.LINGVA ->
                    tubeLingvaChunks(text).map { lingvaRequest(baseUrl, it, target) }
            }
            requests.map { request ->
                tubeTranslationClient.newCall(request).execute().use { response ->
                    response.body.string()
                        .takeIf { response.isSuccessful }
                        ?.let { tubeParseTranslation(type, it) }
                        ?: return@runCatching null
                }
            }
        }.getOrNull()
    } ?: return TubeTranslationResult.Failed(host)
    val translation = TubeTranslation(pieces.joinToString("\n"), host)
    synchronized(tubeTranslationCache) { tubeTranslationCache[key] = translation }
    return TubeTranslationResult.Done(translation)
}

private fun libreTranslateRequest(baseUrl: String, text: String, target: String): Request {
    val body = buildJsonObject {
        put("q", text)
        put("source", "auto")
        put("target", tubeTranslationTargetCode(
            target, TubeTranslationServerType.LIBRETRANSLATE,
        ))
        put("format", "text")
        TubeSettingsStore.translationApiKey.takeIf { it.isNotBlank() }
            ?.let { put("api_key", it) }
    }
    return Request.Builder()
        .url(baseUrl + "translate")
        .post(body.toString().toRequestBody("application/json".toMediaType()))
        .build()
}

private fun lingvaRequest(baseUrl: String, text: String, target: String): Request {
    val code = tubeTranslationTargetCode(target, TubeTranslationServerType.LINGVA)
    val encoded = java.net.URLEncoder.encode(text, "UTF-8")
        .replace("+", "%20")
    return Request.Builder()
        .url(baseUrl + "api/v1/auto/" + code + "/" + encoded)
        .get()
        .build()
}
