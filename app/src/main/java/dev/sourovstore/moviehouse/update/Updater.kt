package dev.sourovstore.moviehouse.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import dev.sourovstore.moviehouse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * অ্যাপের ভেতর থেকেই আপডেট — মালিকের নিয়ম।
 * =============================================================================
 * ইউজার কখনো ব্রাউজারে বা কোনো ওয়েবসাইটে যাবে না। অ্যাপ নিজেই নতুন APK নামায়,
 * SHA-256 মিলিয়ে দেখে, তারপর সিস্টেমের ইনস্টলার খোলে।
 *
 * বাধ্যতামূলক আপডেট দুই জায়গা থেকে আসতে পারে:
 *   ১. `/v1/app/latest` → `minVersion` (রিলিজের সাথে বাঁধা)
 *   ২. অ্যাডমিন প্যানেলের `min_app_version` সুইচ (যেকোনো সময়, রিডিপ্লয় ছাড়া)
 * এর নিচের যেকোনো ভার্সন সম্পূর্ণ বন্ধ — সার্ভারও সেই ভার্সনের রিকোয়েস্ট ফিরিয়ে দেয়,
 * তাই পুরনো APK দিয়ে কেউ চালিয়ে যেতে পারবে না (এড ও প্ল্যান এড়ানোর পথ বন্ধ)।
 */
object Updater {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    var latest by mutableStateOf<LatestRelease?>(null); private set
    var progress by mutableFloatStateOf(0f); private set
    var state by mutableStateOf(State.IDLE); private set
    var error by mutableStateOf<String?>(null); private set

    enum class State { IDLE, CHECKING, DOWNLOADING, VERIFYING, READY, FAILED }

    val currentVersion: Int get() = BuildConfig.VERSION_CODE

    /** সার্ভার যা বলে — নতুন ভার্সন আছে কি না, আর সেটা বাধ্যতামূলক কি না */
    suspend fun check(): LatestRelease? = withContext(Dispatchers.IO) {
        state = State.CHECKING
        val r = runCatching {
            val req = Request.Builder()
                .url(BuildConfig.ACCOUNT_BASE + "/v1/app/latest")
                .header("X-App-Version", currentVersion.toString())
                .build()
            client.newCall(req).execute().use { json.decodeFromString<LatestRelease>(it.body?.string() ?: "{}") }
        }.getOrNull()
        state = State.IDLE
        if (!debugSeeded) latest = r
        r
    }

    /** DEBUG-only walk seed (mirrors the TV one): plants a pretend
     * newer release so the update dialog can be photographed in the
     * emulator — the live server offers nothing newer than the walk
     * build, so the dialog can never appear there on its own. The
     * dialog itself is the real one users see; only the release DATA
     * is a stand-in. Release builds never call this (the launch extra
     * is read only under BuildConfig.DEBUG in MainActivity), and
     * [check] refuses to overwrite a seeded release. */
    @Volatile private var debugSeeded = false

    internal fun seedLatestForDebug(
        url: String? = null,
        sha256: String? = null,
        sizeBytes: Long = 0,
        notes: String? = null,
    ) {
        if (!BuildConfig.DEBUG) return
        debugSeeded = true
        val name = runCatching {
            val parts = BuildConfig.VERSION_NAME.split(".").toMutableList()
            val last = parts.lastOrNull()?.toIntOrNull()
            if (last != null) parts[parts.lastIndex] = (last + 1).toString()
            parts.joinToString(".")
        }.getOrDefault("next")
        latest = LatestRelease(
            ok = true,
            versionCode = currentVersion + 1,
            versionName = name,
            minVersion = 0,
            url = url ?: "https://example.invalid/MovieHouse.apk",
            sha256 = sha256,
            sizeBytes = if (sizeBytes > 0) sizeBytes else 9_750_000,
            notes = notes ?: """{"highlights":[{"title":"A new Live section","body":"Live Sports and Live TV now live in one place, with channels you can switch while you watch."},{"title":"Picture in picture","body":"Keep the video playing in a small window while you use other apps, and pick it back up any time."}],"highlightsBn":[{"title":"নতুন Live section","body":"Live Sports আর Live TV এখন এক জায়গায় — দেখতে দেখতেই channel বদলাতে পারবেন।"},{"title":"Picture in picture","body":"অন্য app ব্যবহারের সময়ও video ছোট window-তে চলতে থাকবে, চাইলে যেকোনো সময় ফিরে আসা যাবে।"}]}""",
            mandatory = false,
        )
    }

    fun updateAvailable(): Boolean = (latest?.versionCode ?: 0) > currentVersion

    /** The running download's job, so the update page can offer a real
     * Cancel (owner, 2026-11-25 — the reference app's update screen has
     * one; a Cancel that does not cancel would be a lie). Set by
     * [downloadAndInstall] itself while it runs. */
    @Volatile private var downloadJob: kotlinx.coroutines.Job? = null

    /** Stop the download in flight: the partial file is thrown away and
     * the page returns to its idle state, ready to start again. */
    fun cancelDownload() {
        if (state != State.DOWNLOADING && state != State.VERIFYING) return
        downloadJob?.cancel()
    }

    /** সার্ভারের দুই সীমার যেটা বড়, সেটাই আসল বাধ্যবাধকতা */
    fun mustUpdate(serverMin: Int): Boolean {
        val min = maxOf(serverMin, latest?.minVersion ?: 0)
        return min > currentVersion
    }

    /**
     * APK নামিয়ে যাচাই করে ইনস্টলার খোলা।
     * ফাইলটা অ্যাপের নিজের ফোল্ডারে যায় (files/updates), বাইরের কেউ পড়তে পারে না,
     * আর FileProvider দিয়ে শুধু ইনস্টলারকেই এক-বারের অনুমতি দেওয়া হয়।
     */
    suspend fun downloadAndInstall(ctx: Context) {
        val rel = latest ?: return
        error = null
        state = State.DOWNLOADING
        progress = 0f
        val myJob = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        downloadJob = myJob
        val dir = File(ctx.filesDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }                 // পুরনো ফাইল রাখা হয় না
        val out = File(dir, "MovieHouse-${rel.versionCode}.apk")

        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(rel.url).header("X-App-Version", currentVersion.toString()).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                    val total = res.body?.contentLength() ?: -1L
                    val sink = out.outputStream()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var read = 0L
                    sink.use { s ->
                        val buf = ByteArray(64 * 1024)
                        val src = res.body!!.byteStream()
                        while (true) {
                            val n = src.read(buf)
                            if (n <= 0) break
                            s.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            read += n
                            if (total > 0) progress = (read.toFloat() / total).coerceIn(0f, 1f)
                        }
                    }
                    state = State.VERIFYING
                    val hex = digest.digest().joinToString("") { "%02x".format(it) }
                    // সার্ভার হ্যাশ দিলে সেটা অবশ্যই মিলতে হবে — মাঝপথে কেউ ফাইল বদলে
                    // দিলে ইনস্টল হবে না।
                    if (!rel.sha256.isNullOrBlank() && !hex.equals(rel.sha256, ignoreCase = true)) {
                        throw IllegalStateException("checksum_mismatch")
                    }
                    true
                }
            }.getOrElse {
                if (myJob?.isCancelled == true) {
                    // Cancelled from the page: not a failure, and no
                    // error line — the cancelled check after this block
                    // puts the page back to idle and drops the file.
                    false
                } else {
                error = when (it.message) {
                    "checksum_mismatch" -> "The downloaded file failed its security check. Try again."
                    else -> "Download failed. Check your connection and try again."
                }
                false
                }
            }
        }
        if (myJob?.isCancelled == true) { state = State.IDLE; out.delete(); return }
        if (!ok) { state = State.FAILED; out.delete(); return }

        state = State.READY
        downloaded = out
        install(ctx)
    }

    /** যাচাই হয়ে যাওয়া ফাইলটা — ইনস্টলার বন্ধ করে ফিরে এলে আবার খোলা যায়, নতুন করে না নামিয়ে। */
    private var downloaded: File? = null

    /**
     * THE INSTALLER CAN BE OPENED AGAIN (2026-10-04). Android's installer is a separate screen;
     * when the viewer presses Cancel on it (or on the "allow this source" prompt) and comes back,
     * the app used to sit on "Opening the installer…" with nothing to press. Now the card offers
     * Install again, which re-opens the installer on the file already downloaded and verified —
     * or downloads afresh if that file is gone.
     */
    suspend fun install(ctx: Context) {
        val out = downloaded?.takeIf { it.isFile && it.length() > 0 }
        if (out == null) { downloadAndInstall(ctx); return }
        error = null
        state = State.READY
        val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", out)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(intent) }.onFailure {
            error = "Could not open the installer. Allow installs from MovieHouse in Android settings."
            state = State.FAILED
        }
    }
}

@Serializable
data class LatestRelease(
    val ok: Boolean = false,
    val versionCode: Int = 0,
    val versionName: String = "",
    val minVersion: Int = 0,
    val url: String = "",
    val sha256: String? = null,
    val sizeBytes: Long = 0,
    val notes: String = "",
    val mandatory: Boolean = false,
)
