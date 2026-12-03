package dev.sourovstore.moviehouse

import android.content.Context
import android.os.Build
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * THE CRASH TRAP (owner, 2026-11-24) — moved to :core 2026-12-03 so the TV app wires it too (it lived in the app module, which TV cannot see); behaviour unchanged.
 * =====================================================================
 * A crash on a phone we cannot attach a debugger to used to leave no trace
 * at all - the Live TV full-screen-exit crash survived round after round of
 * guessing for exactly that reason. The trap is two halves:
 *  - [install]: when the process dies on an uncaught exception, the dying
 *    thread writes the stack to disk first (a synchronous commit - the
 *    process has milliseconds), then the system's own handler runs as it
 *    always did.
 *  - [flush]: when the app next opens, a saved stack is posted to the
 *    gateway's /v1/crash-diag and cleared. One reopen after a crash and the
 *    stack is in our hands - the exact exception, file and line.
 * Nothing here changes what the user sees; a crash still crashes. It just
 * stops being invisible.
 */
object CrashTrap {
    private const val PREFS = "mh_crash"
    private const val KEY_STACK = "stack"
    private const val KEY_THREAD = "thread"
    private const val KEY_WHEN = "when"
    private const val ENDPOINT = "https://api.sourovstore.dev/v1/crash-diag"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_STACK, sw.toString().take(12_000))
                    .putString(KEY_THREAD, thread.name)
                    .putLong(KEY_WHEN, System.currentTimeMillis())
                    .commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Send the last crash home, if there is one. A plain thread and a
     * plain connection: no app machinery, works before sign-in. */
    fun flush(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stack = prefs.getString(KEY_STACK, null)?.takeIf { it.isNotBlank() } ?: return
        val threadName = prefs.getString(KEY_THREAD, "") ?: ""
        Thread {
            val sent = runCatching {
                val version = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: ""
                val body = JSONObject()
                    .put("stack", stack)
                    .put("thread", threadName)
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
                conn.responseCode in 200..299
            }.getOrDefault(false)
            if (sent) {
                prefs.edit().remove(KEY_STACK).remove(KEY_THREAD).remove(KEY_WHEN).apply()
            }
        }.start()
    }
}
