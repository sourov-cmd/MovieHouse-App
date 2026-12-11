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
 *  - [lastCrash]: a second copy of the newest crash stays on the device
 *    after the send, so the viewer can read, copy or share the report
 *    themselves (MH Tube Settings, Crash report). Clearing it there is
 *    the only way it goes; a newer crash replaces it.
 * Nothing here changes what the user sees; a crash still crashes. It just
 * stops being invisible.
 */
object CrashTrap {
    private const val PREFS = "mh_crash"
    private const val KEY_STACK = "stack"
    private const val KEY_THREAD = "thread"
    private const val KEY_WHEN = "when"
    private const val KEY_LAST_STACK = "last_stack"
    private const val KEY_LAST_THREAD = "last_thread"
    private const val KEY_LAST_WHEN = "last_when"
    private const val KEY_LAST_SENT = "last_sent"
    private const val ENDPOINT = "https://api.sourovstore.dev/v1/crash-diag"

    /** The newest crash kept on the device, and whether it reached us. */
    data class LastCrash(
        val stack: String,
        val thread: String,
        val whenMs: Long,
        val sent: Boolean,
    )

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val stack = sw.toString().take(12_000)
                val now = System.currentTimeMillis()
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_STACK, stack)
                    .putString(KEY_THREAD, thread.name)
                    .putLong(KEY_WHEN, now)
                    // The viewer's own copy: survives the send, so the
                    // report page still has something to show afterwards.
                    .putString(KEY_LAST_STACK, stack)
                    .putString(KEY_LAST_THREAD, thread.name)
                    .putLong(KEY_LAST_WHEN, now)
                    .putBoolean(KEY_LAST_SENT, false)
                    .commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /**
     * The newest crash on this device, or null when none is kept. A crash
     * saved by an older build has no viewer copy yet; its still-unsent
     * stack stands in, honestly marked not sent.
     */
    fun lastCrash(context: Context): LastCrash? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getString(KEY_LAST_STACK, null)?.takeIf { it.isNotBlank() }
        if (last != null) {
            return LastCrash(
                stack = last,
                thread = prefs.getString(KEY_LAST_THREAD, "") ?: "",
                whenMs = prefs.getLong(KEY_LAST_WHEN, 0L),
                sent = prefs.getBoolean(KEY_LAST_SENT, false),
            )
        }
        val pending = prefs.getString(KEY_STACK, null)?.takeIf { it.isNotBlank() }
            ?: return null
        return LastCrash(
            stack = pending,
            thread = prefs.getString(KEY_THREAD, "") ?: "",
            whenMs = prefs.getLong(KEY_WHEN, 0L),
            sent = false,
        )
    }

    /**
     * Forget the kept crash. When it had not been sent yet this also
     * drops the waiting send — the report page says so before it asks.
     */
    fun clearLastCrash(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_STACK).remove(KEY_THREAD).remove(KEY_WHEN)
            .remove(KEY_LAST_STACK).remove(KEY_LAST_THREAD)
            .remove(KEY_LAST_WHEN).remove(KEY_LAST_SENT)
            .apply()
    }

    /** Send the last crash home, if there is one. A plain thread and a
     * plain connection: no app machinery, works before sign-in.
     * [onDone] runs on that plain thread with whether it was sent (or
     * there was nothing to send); the report page hops to the main
     * thread itself. */
    fun flush(context: Context, onDone: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stack = prefs.getString(KEY_STACK, null)?.takeIf { it.isNotBlank() }
        if (stack == null) {
            onDone?.invoke(true)
            return
        }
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
                val edit = prefs.edit()
                    .remove(KEY_STACK).remove(KEY_THREAD).remove(KEY_WHEN)
                // Mark the viewer's copy sent only when it is this crash;
                // a newer one may have replaced it while the send ran.
                if (prefs.getString(KEY_LAST_STACK, null) == stack) {
                    edit.putBoolean(KEY_LAST_SENT, true)
                }
                edit.apply()
            }
            onDone?.invoke(sent)
        }.start()
    }
}
