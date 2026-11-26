package dev.sourovstore.moviehouse.tv

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import dev.sourovstore.moviehouse.data.AppIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * THE TV BUILD UPDATES ITSELF — AND ONLY FROM A TV ANSWER (2026-10-01)
 * -----------------------------------------------------------------------------------------
 * Same flow as the phone's Updater (download, verify sha256, hand to the system installer),
 * with one hard rule: the answer must say `"app":"tv"`. Today's live mh-account ignores the
 * `?app=tv` query and answers with the PHONE release; a TV that trusted that answer would
 * download the phone APK. So until the server has a TV release line (a separate, reviewed
 * deploy), this check simply finds nothing — it can never install the wrong app.
 */
object TvUpdater {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    var latest by mutableStateOf<TvRelease?>(null); private set
    var progress by mutableFloatStateOf(0f); private set
    var state by mutableStateOf("idle"); private set
    var error by mutableStateOf<String?>(null); private set

    @Serializable
    data class TvRelease(
        val ok: Boolean = false,
        val app: String = "",
        val versionCode: Int = 0,
        val versionName: String = "",
        val minVersion: Int = 0,
        val url: String = "",
        val sha256: String? = null,
        val notes: String = "",
        val mandatory: Boolean = false,
        /** The APK's size when the server sends it (the update page's
         *  table and progress line); 0 = not sent, shown as nothing. */
        val sizeBytes: Long = 0,
    )

    suspend fun check(): TvRelease? = withContext(Dispatchers.IO) {
        val r = runCatching {
            val req = Request.Builder()
                .url(BuildConfig.ACCOUNT_BASE + "/v1/app/latest?app=tv")
                .header("User-Agent", AppIdentity.userAgent)
                .header("X-App-Variant", "tv")
                .header("X-Client-Version", BuildConfig.VERSION_CODE.toString())
                .build()
            client.newCall(req).execute().use { json.decodeFromString<TvRelease>(it.body?.string() ?: "{}") }
        }.getOrNull()?.takeIf { it.ok && it.app == "tv" && it.url.startsWith("https://") }
        // A debug-seeded release survives the startup check (the walk's
        // seed is the only release the emulator can ever show; the
        // startup check would otherwise wipe it with null a few seconds
        // in, before the page is photographed — v12's CHECK-U1).
        if (!debugSeeded) latest = r
        r
    }

    fun updateAvailable(): Boolean = (latest?.versionCode ?: 0) > BuildConfig.VERSION_CODE
    fun mustUpdate(): Boolean = (latest?.minVersion ?: 0) > BuildConfig.VERSION_CODE

    suspend fun downloadAndInstall(ctx: Context) {
        val rel = latest ?: return
        error = null; state = "downloading"; progress = 0f
        val dir = File(ctx.filesDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "MovieHouse-TV-${rel.versionCode}.apk")
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                client.newCall(Request.Builder().url(rel.url).build()).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    val total = res.body?.contentLength() ?: -1L
                    val digest = MessageDigest.getInstance("SHA-256")
                    var read = 0L
                    out.outputStream().use { s ->
                        val buf = ByteArray(64 * 1024)
                        val src = res.body!!.byteStream()
                        while (true) {
                            val n = src.read(buf); if (n <= 0) break
                            s.write(buf, 0, n); digest.update(buf, 0, n); read += n
                            if (total > 0) progress = (read.toFloat() / total).coerceIn(0f, 1f)
                            // A cancel lands between chunks, not after the file.
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        }
                    }
                    val hex = digest.digest().joinToString("") { "%02x".format(it) }
                    if (rel.sha256.isNullOrBlank() || !hex.equals(rel.sha256, true)) error("checksum_mismatch")
                    true
                }
            }.getOrElse {
                if (it is kotlinx.coroutines.CancellationException) {
                    // The viewer's own Cancel: back to idle, no error, no file.
                    state = "idle"; progress = 0f; error = null; out.delete(); throw it
                }
                error = if (it.message == "checksum_mismatch") "The update failed its security check." else "Download failed. Check the connection."
                false
            }
        }
        if (!ok) { state = "failed"; out.delete(); return }
        state = "ready"
        downloaded = out
        install(ctx)
    }

    private var downloaded: File? = null

    /**
     * The installer can be opened again (2026-10-04): Cancel on the TV's installer or on its
     * "allow this source" prompt used to leave the card on a dead end. Install re-opens the
     * installer on the verified file; if the file is gone it downloads again.
     */
    suspend fun install(ctx: Context) {
        val out = downloaded?.takeIf { it.isFile && it.length() > 0 }
        if (out == null) { downloadAndInstall(ctx); return }
        error = null
        state = "ready"
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", out)
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }.onFailure { error = "Allow installs from MovieHouse in the TV's settings, then try again."; state = "failed" }
    }

    // ------------------------------------------------------------------
    // The update page's own handle on the download (owner, 2026-11-26:
    // the TV update screen in the phone's design — its Cancel really
    // cancels, like the phone's). The download runs on this scope, not
    // the caller's, so leaving the page cannot strand it half-written
    // and Cancel can always reach it.
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main,
    )
    private var downloadJob: kotlinx.coroutines.Job? = null

    fun startDownload(ctx: Context) {
        if (downloadJob?.isActive == true) return
        val appCtx = ctx.applicationContext
        downloadJob = scope.launch { runCatching { downloadAndInstall(appCtx) } }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        if (state == "downloading") { state = "idle"; progress = 0f; error = null }
    }

    /** The update page's Install button, on the same scope. */
    fun startInstall(ctx: Context) {
        val appCtx = ctx.applicationContext
        scope.launch { runCatching { install(appCtx) } }
    }

    /** Debug builds only (the emulator walk photographs the update page
     *  with a seeded release — the live server has no TV release line
     *  yet, so no real check can ever show it there). TvActivity calls
     *  this only under BuildConfig.DEBUG. */
    private var debugSeeded = false
    fun seedLatestForDebug(rel: TvRelease) { debugSeeded = true; latest = rel }
}
