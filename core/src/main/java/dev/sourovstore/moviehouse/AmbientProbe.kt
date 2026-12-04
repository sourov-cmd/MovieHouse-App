package dev.sourovstore.moviehouse

import android.content.Context
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * THE AMBIENT PROBE (owner's phone verdict, 2026-12-04: ambient mode and
 * ambient glow "কাজ করে না" — switches on, nothing on screen, for the second
 * build in a row, while every line of the drawing code reads correctly).
 *
 * The lesson of the crash trap applies: a fault on a phone we cannot attach
 * a debugger to is not chased by reading the code a fourth time — the phone
 * is asked. This probe posts a short key=value report through the same
 * /v1/crash-diag door the crash trap uses (thread "AMBIENT"), naming each
 * link of the ambient chain as the phone itself sees it: the switch as read,
 * the surface's size, how many frame copies were attempted and how many
 * succeeded, the last PixelCopy result, whether a wash was ever set, and
 * whether the poster/hash fallbacks had anything to draw. Whichever link is
 * broken names itself in the report; the fix then repairs that link, not a
 * guess.
 *
 * Fire-and-forget, a plain thread and a plain connection, capped per process
 * so it can never become noise: at most [MAX_POSTS] reports, and never the
 * same text twice.
 */
object AmbientProbe {
    private const val ENDPOINT = "https://api.sourovstore.dev/v1/crash-diag"
    private const val MAX_POSTS = 6

    @Volatile private var posts = 0
    @Volatile private var lastText: String? = null

    fun report(context: Context, text: String) {
        if (posts >= MAX_POSTS || text == lastText) return
        posts += 1
        lastText = text
        val app = context.applicationContext
        Thread {
            runCatching {
                val version = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: ""
                val body = JSONObject()
                    .put("stack", text.take(2_000))
                    .put("thread", "AMBIENT")
                    .put("app", version)
                    .put("model", Build.MODEL ?: "")
                    .toString()
                val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
            }
        }.start()
    }
}
