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
 * MOVIEHOUSE ON EVERY SCREEN — THE LIST THE APPS SHOW (owner, 2026-10-03)
 * =============================================================================================
 * *"আমাদের app এও আমরা Moviebox এর মতো করে TV App Download, Web Link, iOS app, Windows, Mac,
 * Linux এরকম … দেখাতে পারি না … Mobile App এ ডাউনলোডেরটা দেখাবে না আর TV তে থাকলে TV App এরটা
 * দেখাবে না"*, and: *"যেগুলো এখনো coming soon … যখন তৈরী করবো তখন কিভাবে এদেরমতো করে দেখাবেন"*.
 *
 * So the list is NOT compiled into the apps. It is `moviehouse.bond/app/platforms.json`, the
 * same source the website's "Pick your screen" section describes, and the day a platform ships
 * the owner changes one word there (`status: "soon"` → `"available"`), adds its picture, and
 * every phone and TV shows it in a frame like the others — no release. What is compiled in
 * ([FALLBACK]) is only what a device shows before it has ever reached the site, and it is
 * kept identical to the file.
 *
 * Version and size of the two apps are never written anywhere by hand: they come from the
 * site's `/api/latest`, which is what the download site itself shows.
 */
object Platforms {
    const val CATALOG_URL = Site.URL + "/app/platforms.json"
    const val LATEST_URL = Site.URL + "/api/latest"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    var catalog by mutableStateOf<Catalog?>(null); private set
    private val catalogNow: Catalog get() = catalog ?: FALLBACK
    var latest by mutableStateOf<Latest?>(null); private set
    var loaded by mutableStateOf(false); private set

    /** Reads the catalogue and the live versions. Each is optional; failure keeps what was there. */
    suspend fun load() {
        withContext(Dispatchers.IO) {
            runCatching { get(CATALOG_URL)?.let { json.decodeFromString<Catalog>(it) } }
                .getOrNull()?.takeIf { it.platforms.isNotEmpty() }?.let { catalog = it }
            runCatching { get(LATEST_URL)?.let { json.decodeFromString<Latest>(it) } }
                .getOrNull()?.let { latest = it }
        }
        loaded = true
    }

    private fun get(url: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", AppIdentity.userAgent).build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP " + res.code)
            res.body.string()
        }
    }

    /**
     * The platforms to show on THIS device: everything but the one it is (the phone app does
     * not advertise the phone app), available ones first, in the file's order otherwise.
     */
    fun forDevice(tv: Boolean): List<Platform> = visible(catalogNow.platforms, if (tv) "tv" else "android")

    fun visible(all: List<Platform>, here: String): List<Platform> =
        all.filter { it.id != here }.sortedBy { if (it.available) 0 else 1 }

    /** "1.2.1 · 3.9 MB" for an app the site knows, else null. */
    fun versionLine(p: Platform): String? {
        val l = latest ?: return null
        val a = when (p.latest) { "phone" -> l.phone; "tv" -> l.tv; else -> null } ?: return null
        if (a.versionName.isBlank()) return null
        val size = sizeText(a.sizeBytes)
        return if (size != null) "${a.versionName} · $size" else a.versionName
    }

    /** Same arithmetic as the website (MiB shown as "MB"), so the TV and moviehouse.bond agree. */
    fun sizeText(bytes: Long): String? {
        if (bytes <= 0) return null
        val mb = bytes / 1_048_576.0
        return if (mb >= 10) "${mb.toInt()} MB" else String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    /** Test seams. */
    fun setForTest(c: Catalog? = null, l: Latest? = null) {
        if (c != null) catalog = c
        latest = l
    }

    @Serializable
    data class Catalog(val version: Int = 1, val platforms: List<Platform> = emptyList())

    @Serializable
    data class Platform(
        /** "android", "tv", "ios", "windows", "macos", "linux", "web". */
        val id: String = "",
        /** "Android TV and Google TV" */
        val name: String = "",
        /** "MovieHouse for TV" */
        val app: String = "",
        /** "available" or "soon". */
        val status: String = "soon",
        /** One of the glyphs both apps can draw: android, tv, apple, windows, linux, globe, desktop, phone. */
        val icon: String = "",
        val blurb: String = "",
        val points: List<String> = emptyList(),
        /** A screenshot of the app on that screen (absolute URL), shown in a frame of [frame] shape. */
        val image: String = "",
        /** "tv" (16:9 screen on a stand), "phone" (tall), "desktop", or "" for none. */
        val frame: String = "",
        /** Which `/api/latest` entry carries its version: "phone", "tv" or "". */
        val latest: String = "",
        /** Where the installer comes from, when it exists. */
        val download: String = "",
        /** The address a person types on that device, when that is the way in: "moviehouse.bond/tv". */
        val address: String = "",
        /** How to get it onto that screen, in order. */
        val install: List<String> = emptyList(),
    ) {
        val available: Boolean get() = status == "available"
    }

    @Serializable
    data class Latest(val ok: Boolean = false, val phone: AppLatest? = null, val tv: AppLatest? = null)

    @Serializable
    data class AppLatest(
        val versionCode: Int = 0,
        val versionName: String = "",
        val url: String = "",
        val sizeBytes: Long = 0,
    )

    /** Mirror of moviehouse.bond/app/platforms.json as first published (2026-10-03). */
    val FALLBACK = Catalog(
        version = 1,
        platforms = listOf(
            Platform(
                id = "android", name = "Android phones and tablets", app = "MovieHouse for Android",
                status = "available", icon = "android",
                blurb = "The full app: downloads, the floating window, Clips and Music.",
                points = listOf("Android 7.0 or later", "Works on tablets too", "Downloads for offline", "Floating mini player"),
                image = Site.URL + "/app/img/phone-home.webp", frame = "phone", latest = "phone",
                download = Site.URL + "/api/dl?app=phone", address = "moviehouse.bond",
                install = listOf(
                    "On the phone, open moviehouse.bond and tap Download.",
                    "Open the file and allow this one install when Android asks.",
                    "Sign in with the same account. Your list and progress are already there.",
                ),
            ),
            Platform(
                id = "tv", name = "Android TV and Google TV", app = "MovieHouse for TV",
                status = "available", icon = "tv",
                blurb = "A separate app built around the remote, not a stretched phone layout.",
                points = listOf("Built for the remote", "Voice search", "Sign in with your phone", "Any Android TV box or set"),
                image = Site.URL + "/app/img/tv-home.webp", frame = "tv", latest = "tv",
                download = Site.URL + "/api/dl?app=tv", address = Site.TV_PATH,
                install = listOf(
                    "On the TV, open a browser or the Downloader app.",
                    "Enter moviehouse.bond/tv. The TV app downloads straight away.",
                    "Open the file, allow the install, then sign in with your phone.",
                ),
            ),
            Platform(id = "ios", name = "iPhone and iPad", app = "iOS app", status = "soon", icon = "apple",
                blurb = "The same account, your list and your progress, on the day it ships."),
            Platform(id = "windows", name = "Windows", app = "Desktop app", status = "soon", icon = "windows",
                blurb = "A desktop app for Windows PCs and laptops."),
            Platform(id = "macos", name = "macOS", app = "Desktop app", status = "soon", icon = "apple",
                blurb = "A desktop app for Mac."),
            Platform(id = "linux", name = "Linux", app = "Desktop app", status = "soon", icon = "linux",
                blurb = "A desktop app for Linux."),
            Platform(id = "web", name = "Web browser", app = "moviehouse.cyou", status = "soon", icon = "globe",
                blurb = "Watch in any browser, with nothing to install."),
        ),
    )
}
