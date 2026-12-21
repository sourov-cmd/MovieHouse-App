package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.Collator
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * MH TUBE — CONTENT LANGUAGE AND ORIGINAL TITLES
 * =============================================================================
 * The languages YouTube localizes content into, as its `hl` values
 * (Flow's Language & region page reads the same list from YouTube's own
 * language menu). "Follow app language" stands first in the picker and
 * resolves to English, the app's own language; a picked language stands
 * as the `hl` of every innertube call, beside the content country `gl`.
 * Picker rows show each language's own name, with its English name
 * beside it when the two differ, alphabetical by the own name.
 */
const val TUBE_CONTENT_LANGUAGE_FOLLOW_APP = "app"

val TUBE_CONTENT_LANGUAGE_TAGS: List<String> = listOf(
    "af", "az", "id", "ms", "bs", "ca", "cs", "da", "de", "et",
    "en-IN", "en-GB", "en", "es", "es-419", "es-US", "eu", "fil",
    "fr", "fr-CA", "gl", "hr", "zu", "is", "it", "sw", "lv", "lt",
    "hu", "nl", "no", "uz", "pl", "pt-PT", "pt", "ro", "sq", "sk",
    "sl", "sr-Latn", "fi", "sv", "vi", "tr", "be", "bg", "ky", "kk",
    "mk", "mn", "ru", "sr", "uk", "el", "hy", "iw", "ur", "ar", "fa",
    "ne", "mr", "hi", "as", "bn", "pa", "gu", "or", "ta", "te", "kn",
    "ml", "si", "th", "lo", "my", "ka", "am", "km", "zh-CN", "zh-TW",
    "zh-HK", "ja", "ko",
)

/** A stored choice made safe: "app", a served tag, else null. */
fun tubeNormalizeContentLanguage(raw: String?): String? {
    val tag = raw?.trim().orEmpty()
    if (tag == TUBE_CONTENT_LANGUAGE_FOLLOW_APP) return tag
    return TUBE_CONTENT_LANGUAGE_TAGS.firstOrNull { it.equals(tag, ignoreCase = true) }
}

/** The `hl` a stored choice asks YouTube as. */
fun tubeContentHl(choice: String): String =
    tubeNormalizeContentLanguage(choice)
        ?.takeIf { it != TUBE_CONTENT_LANGUAGE_FOLLOW_APP } ?: "en"

/** One picker row: tag, the language's own name, its English name. */
data class TubeContentLanguageOption(
    val tag: String,
    val nativeName: String,
    val englishName: String?,
)

fun tubeContentLanguageOptions(): List<TubeContentLanguageOption> =
    TUBE_CONTENT_LANGUAGE_TAGS.map { tag ->
        val locale = Locale.forLanguageTag(tag)
        val native = locale.getDisplayName(locale).ifBlank { tag }
        val english = locale.getDisplayName(Locale.ENGLISH)
        TubeContentLanguageOption(tag, native, english.takeIf { it != native })
    }.sortedWith(compareBy(Collator.getInstance(Locale.ENGLISH)) { it.nativeName })

fun tubeFilterContentLanguages(query: String): List<TubeContentLanguageOption> {
    val needle = query.trim().lowercase(Locale.ENGLISH)
    val all = tubeContentLanguageOptions()
    if (needle.isEmpty()) return all
    return all.filter {
        it.nativeName.lowercase(Locale.ENGLISH).contains(needle) ||
            it.englishName?.lowercase(Locale.ENGLISH)?.contains(needle) == true ||
            // Names people search by that the device does not use.
            (it.tag == "bn" && "bengali".contains(needle)) ||
            it.tag.lowercase(Locale.ENGLISH) == needle
    }
}

fun tubeContentLanguageLabel(choice: String): String {
    val tag = tubeNormalizeContentLanguage(choice)
    if (tag == null || tag == TUBE_CONTENT_LANGUAGE_FOLLOW_APP) {
        return "Follow app language"
    }
    return tubeContentLanguageOptions().firstOrNull { it.tag == tag }
        ?.nativeName ?: tag
}

/**
 * Titles in the video's own language (Flow's Original titles switch).
 * List answers arrive translated into the request language and no
 * request setting turns that off; YouTube's oEmbed answer is the one
 * small response that carries the title as uploaded. One request per
 * video per process: answers and refusals are cached (bounded), and a
 * small permit count keeps a fast scroll from filling the network.
 */
object TubeOriginalTitles {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .tubeProxy()
    private val permits = Semaphore(4)
    private val answers = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) =
            size > 1000
    }

    /** What a request already answered, for a card's first frame. */
    @Synchronized
    fun cached(videoId: String): String? = answers[videoId]?.ifEmpty { null }

    suspend fun originalTitle(videoId: String): String? {
        synchronized(this) { answers[videoId] }?.let { return it.ifEmpty { null } }
        return permits.withPermit {
            synchronized(this) { answers[videoId] }?.let { return@withPermit it.ifEmpty { null } }
            fetch(videoId)
        }
    }

    private suspend fun fetch(videoId: String): String? = withContext(Dispatchers.IO) {
        val watch = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$watch&format=json")
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                when {
                    // Embedding turned off, or the video is gone: final.
                    response.code == 401 || response.code == 404 -> {
                        store(videoId, ""); null
                    }
                    !response.isSuccessful -> null
                    else -> tubeParseOEmbedTitle(response.body?.string().orEmpty())
                        .also { store(videoId, it.orEmpty()) }
                }
            }
        }.getOrNull()
    }

    @Synchronized
    private fun store(videoId: String, title: String) {
        answers[videoId] = title
    }
}

/** The title out of an oEmbed answer, or null when it carries none. */
fun tubeParseOEmbedTitle(body: String): String? = runCatching {
    val root = Json.parseToJsonElement(body) as? JsonObject ?: return null
    (root["title"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
}.getOrNull()
