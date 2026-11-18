package dev.sourovstore.moviehouse.ui.live

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.sourovstore.moviehouse.data.LiveEvent
import java.net.HttpURLConnection
import java.net.URL

/**
 * NOTIFY ME FOR A MATCH THAT HAS NOT STARTED (owner, 2026-11-18)
 * =====================================================================
 * *“Upcoming গুলোতে Notify অপশন থাকবে… Live শুরু হওয়ার ১৫ মিনিট আগে এবং শুরু হলেই
 * App থেকে নোটিফিকেশন পাঠাবে, টিমের Image ইত্যাদিসহ।”*
 *
 * The bell lives on every upcoming card — Home rail, hub, and under the player.
 * Tapping it stores the match on this phone and sets two alarms: one fifteen
 * minutes before the start, one at the start. Nothing is sent from any server;
 * the phone already knows the start time from the feed, so the reminders work
 * offline too. The notification carries the match title and a team flag, and
 * tapping it opens that match in the app.
 */
object LiveNotify {
    private const val PREFS = "live_notify"
    private const val SEP = "\u0001"
    const val CHANNEL = "live_matches"
    const val EXTRA_LINKS = "live_links"
    const val EXTRA_TITLE = "live_title"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun key(e: LiveEvent): String = e.links

    fun isOn(ctx: Context, e: LiveEvent): Boolean =
        e.links.isNotBlank() && prefs(ctx).contains(e.links)

    /** All stored matches, for rescheduling after a reboot or an app update. */
    fun all(ctx: Context): List<LiveEvent> = prefs(ctx).all.mapNotNull { (k, v) ->
        val p = (v as? String)?.split(SEP) ?: return@mapNotNull null
        if (p.size < 5) return@mapNotNull null
        LiveEvent(
            links = k,
            teamAName = p[1], teamBName = p[2],
            teamAFlag = p[3], teamBFlag = p[4],
            category = p.getOrElse(5) { "" },
            eventName = p.getOrElse(6) { "" },
            startUtc = p[0].toLongOrNull() ?: 0L,
        )
    }

    fun toggle(ctx: Context, e: LiveEvent): Boolean {
        if (e.links.isBlank()) return false
        return if (isOn(ctx, e)) {
            cancel(ctx, e)
            prefs(ctx).edit().remove(e.links).apply()
            false
        } else {
            val rec = listOf(
                e.startUtc.toString(), e.teamAName, e.teamBName,
                e.teamAFlag, e.teamBFlag, e.category, e.eventName,
            ).joinToString(SEP)
            prefs(ctx).edit().putString(e.links, rec).apply()
            schedule(ctx, e)
            true
        }
    }

    fun schedule(ctx: Context, e: LiveEvent) {
        if (e.startUtc <= 0L) return
        val now = System.currentTimeMillis()
        val warn = e.startUtc - 15 * 60_000L
        if (warn > now) setAlarm(ctx, e, warn, 0)
        if (e.startUtc > now) setAlarm(ctx, e, e.startUtc, 1)
    }

    fun cancel(ctx: Context, e: LiveEvent) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (kind in 0..1) {
            pending(ctx, e, kind, create = false)?.let { am.cancel(it) }
        }
    }

    private fun pending(ctx: Context, e: LiveEvent, kind: Int, create: Boolean = true): PendingIntent? {
        val intent = Intent(ctx, LiveNotifyReceiver::class.java).apply {
            action = "dev.sourovstore.moviehouse.LIVE_NOTIFY"
            putExtra("links", e.links)
            putExtra("title", e.title)
            putExtra("flag", e.teamAFlag)
            putExtra("kind", kind)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val rc = (e.links.hashCode() * 31 + kind) and 0x7fffffff
        return if (create) PendingIntent.getBroadcast(ctx, rc, intent, flags)
        else PendingIntent.getBroadcast(ctx, rc, intent, flags or PendingIntent.FLAG_NO_CREATE)
    }

    private fun setAlarm(ctx: Context, e: LiveEvent, at: Long, kind: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx, e, kind) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Live match reminders", NotificationManager.IMPORTANCE_HIGH)
                        .apply { description = "A reminder before a match you chose starts, and when it goes live." }
                )
            }
        }
    }
}

/** Where a tapped reminder asks the app to go; MainActivity consumes it once the shell is up. */
object LiveNav {
    var pending by androidx.compose.runtime.mutableStateOf<Pair<String, String>?>(null)
}

/** Fires the two reminders LiveNotify scheduled; also re-arms them after a reboot. */
class LiveNotifyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            LiveNotify.all(ctx).forEach { LiveNotify.schedule(ctx, it) }
            return
        }
        val links = intent.getStringExtra("links") ?: return
        val title = intent.getStringExtra("title") ?: "Live match"
        val flag = intent.getStringExtra("flag") ?: ""
        val kind = intent.getIntExtra("kind", 1)
        LiveNotify.ensureChannel(ctx)
        val pending = goAsync()
        Thread {
            try {
                val bmp = if (flag.isNotBlank()) runCatching {
                    val c = URL(flag).openConnection() as HttpURLConnection
                    c.connectTimeout = 6000; c.readTimeout = 6000
                    c.inputStream.use { BitmapFactory.decodeStream(it) }
                }.getOrNull() else null
                val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(LiveNotify.EXTRA_LINKS, links)
                    putExtra(LiveNotify.EXTRA_TITLE, title)
                }
                val content = open?.let {
                    PendingIntent.getActivity(
                        ctx, links.hashCode() and 0x7fffffff, it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }
                val n = NotificationCompat.Builder(ctx, LiveNotify.CHANNEL)
                    .setSmallIcon(ctx.applicationInfo.icon)
                    .setContentTitle(if (kind == 0) "Starting in 15 minutes" else "Live now")
                    .setContentText(title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(title))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .apply {
                        if (bmp != null) setLargeIcon(bmp)
                        if (content != null) setContentIntent(content)
                    }
                    .build()
                runCatching { NotificationManagerCompat.from(ctx).notify(links.hashCode(), n) }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
