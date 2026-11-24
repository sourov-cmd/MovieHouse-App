package dev.sourovstore.moviehouse.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.data.Site
import dev.sourovstore.moviehouse.data.SupportLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * "কী কী নতুন" — লেখা + আসল স্ক্রিনশট, আর সাপোর্টের লিংক।
 * =============================================================================
 * মালিকের নিয়ম: আপডেটের পাতায় দেখাতে হবে ঠিক কী কী বদলালো, স্ক্রিনশটসহ, আর
 * সেখানেই Telegram ও Facebook পেজ থাকবে যাতে ইউজার সাপোর্ট চাইতে পারে।
 *
 * ডেটা কোথা থেকে আসে:
 *   একটা ছোট পাবলিক রিপো — `sourov-cmd/moviehouse-releases/whatsnew.json`।
 *   অ্যাপের সোর্স রিপো প্রাইভেট, তাই raw.githubusercontent সেখান থেকে পড়তে পারত না।
 *   আলাদা ফাইল রাখার আসল লাভ: নতুন APK ছাড়াই আপডেটের পাতার লেখা ও ছবি বদলানো যায়,
 *   আর পুরনো ভার্সনের ফোনও নতুন ভার্সনের ছবি দেখতে পায় (নিজের APK-তে সেই ছবি নেই)।
 *
 * নেটওয়ার্ক না থাকলে বা ফাইল না পড়া গেলে কিছুই ভাঙে না: `/v1/app/latest`-এর
 * `notes` লেখাটাই দেখানো হয়, আর সাপোর্টের লিংক দুটো APK-র ভেতরেই আছে
 * (BuildConfig.SUPPORT_TELEGRAM / SUPPORT_FACEBOOK), তাই সেগুলো সব সময় কাজ করে।
 */
object WhatsNew {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    var doc by mutableStateOf<WhatsNewDoc?>(null); private set
    var loading by mutableStateOf(false); private set

    /** একবার নামলে আর নামানো হয় না — পাতাটা বারবার খুললেও ডেটা একই। */
    suspend fun load(): WhatsNewDoc? {
        doc?.let { return it }
        loading = true
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(BuildConfig.WHATSNEW_URL)
                    .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
                    .header("X-App-Version", BuildConfig.VERSION_CODE.toString())
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("HTTP " + res.code)
                    json.decodeFromString<WhatsNewDoc>(res.body.string())
                }
            }.getOrNull()
        }
        loading = false
        if (r != null) {
            doc = r
            Site.setFromDoc(r.support)
        }
        return r
    }

    /**
     * সাপোর্ট লিংক — সার্ভার যা বলে, নইলে APK-র ভেতরের মান। কখনোই খালি নয়।
     * 2026-10-03: the compiled fallbacks moved to the shared [Site] (SupportLinks.DEFAULT) —
     * the ones that were here, t.me/moviehousebdpro and facebook.com/moviehousebdpro, were
     * both dead — and the server's block is the same `support` object, read once, here.
     */
    fun telegram(): String = Site.links.telegram

    fun facebook(): String = Site.links.facebook
}

@Serializable
data class WhatsNewItem(
    val title: String = "",
    val body: String = "",
    /** ঐ ফিচারের আসল স্ক্রিনশট (পুরো URL অথবা `baseUrl`-এর সাপেক্ষে নাম)। */
    val shot: String? = null,
)

@Serializable
data class WhatsNewRelease(
    val versionCode: Int = 0,
    val versionName: String = "",
    val date: String = "",
    val highlights: List<WhatsNewItem> = emptyList(),
    /**
     * The same points in Bangla (owner, 2026-11-25): the update page
     * carries Bangla and English tabs, Bangla selected first. Older
     * releases predate the field and simply have none — the Bangla tab
     * then shows the English points rather than an empty page. Old app
     * versions ignore the field entirely (the reader is lenient), so
     * publishing it changes nothing for them.
     */
    val highlightsBn: List<WhatsNewItem> = emptyList(),
)


@Serializable
data class WhatsNewDoc(
    /** ছবির নাম আপেক্ষিক হলে এর সাথে জোড়া লাগে, তাই হোস্ট বদলালেও অ্যাপ বদলাতে হয় না। */
    val baseUrl: String = "",
    val releases: List<WhatsNewRelease> = emptyList(),
    val support: SupportLinks = SupportLinks(),
)

/**
 * কোন রিলিজের কথা দেখানো হবে।
 *
 * ঠিক ঐ versionCode-টা থাকলে সেটাই। না থাকলে তার চেয়ে ছোট নয় এমন সবচেয়ে
 * কাছের রিলিজ — কারণ ফাইলটা এখনো নতুন ভার্সনের জন্য হালনাগাদ না হলেও ইউজারকে
 * পুরনো ভার্সনের বদল দেখানো ভুল হবে। কিছুই না মিললে null, তখন `notes` দেখানো হয়।
 */
fun pickRelease(doc: WhatsNewDoc?, versionCode: Int): WhatsNewRelease? {
    val list = doc?.releases?.filter { it.versionCode > 0 } ?: return null
    if (list.isEmpty()) return null
    list.firstOrNull { it.versionCode == versionCode }?.let { return it }
    return list.filter { it.versionCode >= versionCode }.minByOrNull { it.versionCode }
}

/**
 * একটা পয়েন্টের ছবির পুরো URL। নাম আপেক্ষিক হলে `baseUrl`-এর সাথে জোড়া লাগে।
 * ছবি না থাকলে null — তখন কার্ডে শুধু লেখাই থাকে, অন্য কারো ছবি বসে না।
 */
fun shotUrlFor(doc: WhatsNewDoc?, item: WhatsNewItem): String? {
    val raw = item.shot?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
    val base = doc?.baseUrl?.trim().orEmpty()
    if (base.isEmpty()) return null
    return base.trimEnd('/') + "/" + raw.trimStart('/')
}

/**
 * ফাঁকা লেখা বাদ দিয়ে দেখানোর মতো পয়েন্টগুলো।
 * শিরোনাম না থাকলে ঐ পয়েন্টটাই দেখানো হয় না — অর্ধেক লেখা কার্ড দেখানোর চেয়ে
 * কিছু না দেখানো ভালো।
 */
fun visibleHighlights(release: WhatsNewRelease?): List<WhatsNewItem> =
    release?.highlights.orEmpty().filter { it.title.isNotBlank() }

/** The Bangla points of a release, with the English ones as the fallback
 * for a release that predates them — the Bangla tab is never empty while
 * the release itself has points. */
fun visibleHighlightsBn(release: WhatsNewRelease?): List<WhatsNewItem> =
    release?.highlightsBn.orEmpty().filter { it.title.isNotBlank() }
        .ifEmpty { visibleHighlights(release) }

private val notesJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

/** True when the server's note is JSON rather than words a person wrote. */
private fun looksLikeJson(notes: String): Boolean {
    val t = notes.trim()
    return (t.startsWith("{") && t.endsWith("}")) || (t.startsWith("[") && t.endsWith("]"))
}

/**
 * The server's note read as a release, when it is one written as JSON — either a single
 * release (`{"versionCode":…,"highlights":[…]}`) or a whole what's-new file, in which case
 * its newest release. Null for an ordinary note or JSON that cannot be read.
 */
fun notesAsRelease(notes: String): WhatsNewRelease? {
    if (!looksLikeJson(notes)) return null
    val t = notes.trim()
    runCatching { notesJson.decodeFromString<WhatsNewRelease>(t) }.getOrNull()
        ?.takeIf { it.highlights.isNotEmpty() }?.let { return it }
    return runCatching { notesJson.decodeFromString<WhatsNewDoc>(t) }.getOrNull()
        ?.releases?.filter { it.highlights.isNotEmpty() }?.maxByOrNull { it.versionCode }
}

/** The note as text to print: itself, or nothing when it is JSON (never shown raw). */
fun notesAsText(notes: String): String = if (looksLikeJson(notes)) "" else notes.trim()
