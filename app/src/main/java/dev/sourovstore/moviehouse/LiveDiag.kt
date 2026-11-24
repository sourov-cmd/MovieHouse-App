package dev.sourovstore.moviehouse

import android.content.Context
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * THE LIVE PLAYER'S OWN WITNESS (owner, 2026-11-24)
 * =====================================================================
 * On the owner's handset the Live player page draws black below the
 * picture, while a clean emulator draws the same page fully - channels,
 * cards and all. The difference lives in state only his phone carries,
 * and no amount of reading the code from here can see it. So the page
 * reports its own state home: the mini / PiP / fullscreen flags and the
 * measured sizes of the page, its column and the picture, once at open
 * and once settled. The gateway keeps the rows for 7 days
 * (POST /v1/live-diag), and the next phone test becomes a measurement
 * instead of another round of guessing.
 * A plain thread and a plain connection, like CrashTrap: no app
 * machinery, nothing the viewer ever sees.
 */
object LiveDiag {
    private const val ENDPOINT = "https://api.sourovstore.dev/v1/live-diag"

    fun report(context: Context, fields: Map<String, Any?>) {
        val app = context.applicationContext
        Thread {
            runCatching {
                val version = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: ""
                val body = JSONObject()
                for ((k, v) in fields) {
                    when (v) {
                        null -> body.put(k, JSONObject.NULL)
                        is Boolean -> body.put(k, v)
                        is Number -> body.put(k, v)
                        else -> body.put(k, v.toString())
                    }
                }
                body.put("app", version)
                body.put("model", Build.MODEL ?: "")
                body.put("sdk", Build.VERSION.SDK_INT)
                val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                conn.responseCode
            }
        }.start()
    }
}
