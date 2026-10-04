package dev.sourovstore.moviehouse.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * THE SITE, THE CHANNELS AND THE LEGAL PAGES — ONE PLACE, SERVER-FIRST (owner, 2026-10-03)
 * =============================================================================================
 * *"আমাদের এখানে app এও কি privacy policy, User Agreement ইত্যাদি এরকম বিষয়গুলো দেখানো উচিৎ না …
 * আর এখানে এখনো মনে হয় Facebook, Tiktok, YouTube, Email ইত্যাদি এরকম সবগুলোই দেখানো হয় নাই
 * (আর লিংক বর্তমানে আলাদাও হতে পারে পরিবর্তন করেছিতো কিছু কিছুর)"*.
 *
 * Measured before writing this (2026-10-03): the two links the apps carried —
 * `t.me/moviehousebdpro` and `facebook.com/moviehousebdpro` — are both DEAD (Telegram answers
 * "Contact @moviehousebdpro" with no channel behind it; Facebook redirects to its login page,
 * which is what it does for a page that does not exist). The channels that do exist are the
 * ones the website links: YouTube and TikTok `@moviehouse_bd`, Facebook
 * `moviehousebangladesh`, Telegram `moviehouse_release` (MovieHouse Releases) and
 * `sourovstore`, and the mailbox `support@moviehouse.bond`.
 *
 * Because links change ("পরিবর্তন করেছিতো কিছু কিছুর"), none of them is the app's last word:
 * the `support` block of the public `whatsnew.json` (the file the What's New page already
 * reads, editable without a release) overrides every one of them. What is compiled in here
 * is only the fallback for a phone that has never been online.
 *
 * Both apps share this, so the phone and the TV can never disagree about where the team is.
 */
object Site {
    const val URL = "https://moviehouse.bond"
    const val PRIVACY = "$URL/privacy"
    const val TERMS = "$URL/terms"
    const val COPYRIGHT = "$URL/copyright"
    const val ABOUT = "$URL/about"
    const val TV_PATH = "moviehouse.bond/tv"

    /** The public file the links are read from — same as the What's New page's. */
    const val SUPPORT_URL = "https://raw.githubusercontent.com/sourov-cmd/moviehouse-releases/main/whatsnew.json"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** What the server last said, or null until it has answered once in this process. */
    var support by mutableStateOf<SupportLinks?>(null); private set

    /**
     * The links as they stand: the server's where it gave one, the compiled fallback where it
     * did not. Never blank.
     */
    val links: SupportLinks get() = SupportLinks.DEFAULT.overlaid(support)

    /** Loads the server's `support` block once per process. Quiet on failure. */
    suspend fun load(): SupportLinks? {
        support?.let { return it }
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(SUPPORT_URL)
                    .header("User-Agent", AppIdentity.userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("HTTP " + res.code)
                    json.decodeFromString<SupportDoc>(res.body.string()).support
                }
            }.getOrNull()
        }
        if (r != null) support = r
        return r
    }

    /** The phone's What's New page reads the same file; what it read counts here too. */
    fun setFromDoc(s: SupportLinks?) { if (s != null) support = s }

    /** Test seam: what the server said, without a network. */
    fun setForTest(s: SupportLinks?) { support = s }

    @Serializable
    private data class SupportDoc(val support: SupportLinks = SupportLinks())
}

/**
 * Where the team can be reached. Every field may be blank in the server's file; blank means
 * "keep the fallback", never "show nothing" — see [overlaid].
 */
@Serializable
data class SupportLinks(
    val telegram: String = "",
    val facebook: String = "",
    val youtube: String = "",
    val tiktok: String = "",
    val email: String = "",
    val website: String = "",
    val privacy: String = "",
    val terms: String = "",
    val copyright: String = "",
) {
    fun overlaid(over: SupportLinks?): SupportLinks {
        if (over == null) return this
        fun pick(a: String, b: String) = b.trim().ifBlank { a }
        return SupportLinks(
            telegram = pick(telegram, over.telegram),
            facebook = pick(facebook, over.facebook),
            youtube = pick(youtube, over.youtube),
            tiktok = pick(tiktok, over.tiktok),
            email = pick(email, over.email),
            website = pick(website, over.website),
            privacy = pick(privacy, over.privacy),
            terms = pick(terms, over.terms),
            copyright = pick(copyright, over.copyright),
        )
    }

    /** `mailto:` for the e-mail, the address itself for everything else. */
    val emailUrl: String get() = "mailto:$email"

    /** The handle a person can type on another device: "@moviehouse_bd", "t.me/moviehouse_release". */
    fun handle(url: String): String = url
        .removePrefix("https://").removePrefix("http://").removePrefix("www.")
        .removeSuffix("/")

    companion object {
        /** Verified live on 2026-10-03 (see the file comment). */
        val DEFAULT = SupportLinks(
            telegram = "https://t.me/moviehouse_release",
            facebook = "https://www.facebook.com/moviehousebangladesh",
            youtube = "https://www.youtube.com/@moviehouse_bd",
            tiktok = "https://www.tiktok.com/@moviehouse_bd",
            email = "support@moviehouse.bond",
            website = Site.URL,
            privacy = Site.PRIVACY,
            terms = Site.TERMS,
            copyright = Site.COPYRIGHT,
        )
    }
}
