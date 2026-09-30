package dev.sourovstore.moviehouse.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.R
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * "NEW EPISODES" THAT REALLY TELLS (owner, 2026-09-29: *"Settings এর সাথে সবকিছুই ঠিকঠাক আছে
 * কি না না থাকলে ঠিকঠাক করে দিবেন"*). The switch said "Tell me when a series I follow
 * returns" and nothing read it. A series the viewer follows is now a series in My List:
 * every refresh of the recommendations job (PromoJob, every few hours) counts the episodes
 * of up to [MAX_SERIES] such series from the origin (`season-info`, the same call the
 * page's season chips use) and, when a season has more episodes than last time — or a new
 * season appears — posts one notification for that series that opens its page.
 *
 * The first count of a series is only written down, never announced: adding a series to
 * the list is not news.
 */
object NewEpisodes {
    private const val CHANNEL_ID = "mh_new_episodes"
    private const val PREF = "mh_new_episodes"
    private const val MAX_SERIES = 20

    /** App start and the 6-hourly job can both run it at once; one at a time, so nothing is told twice. */
    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun check(ctx: Context): Int = lock.withLock { checkOnce(ctx) }

    private suspend fun checkOnce(ctx: Context): Int = withContext(Dispatchers.IO) {
        if (!Settings.notifyNewEpisodes || !Account.signedIn || !PromoNotice.permitted(ctx)) {
            Perf.mark("newep.skip on=${Settings.notifyNewEpisodes} signedIn=${Account.signedIn} permitted=${PromoNotice.permitted(ctx)}")
            return@withContext 0
        }
        MyList.init(ctx)
        val series = MyList.items.filter { it.type == "tv" && !it.mbId.isNullOrBlank() }.take(MAX_SERIES)
        Perf.mark("newep.check series=${series.size} list=${MyList.items.size}")
        if (series.isEmpty()) return@withContext 0
        val sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        var told = 0
        for (c in series) {
            val sid = c.mbId ?: continue
            val now = runCatching { MovieBoxClient.seasonsOf(sid) }.getOrNull().orEmpty()
            if (now.isEmpty()) { Perf.mark("newep.noseasons $sid"); continue }
            val before = sp.getString(sid, null)?.let { runCatching { countsOf(it) }.getOrNull() }
            sp.edit().putString(sid, JSONObject(now.mapKeys { it.key.toString() }).toString()).apply()
            if (before == null) continue
            val grew = newest(before, now) ?: continue
            post(ctx, c, grew.first, grew.second)
            told++
        }
        told
    }

    internal fun countsOf(text: String): Map<Int, Int> {
        val j = JSONObject(text)
        return j.keys().asSequence().associate { it.toInt() to j.optInt(it) }
    }

    /** The newest season/episode that was not there before, or null when nothing is new. */
    internal fun newest(before: Map<Int, Int>, now: Map<Int, Int>): Pair<Int, Int>? {
        val se = now.keys.maxOrNull() ?: return null
        val had = before[se] ?: 0
        val eps = now[se] ?: 0
        return if (eps > had) se to eps else null
    }

    private fun post(ctx: Context, c: dev.sourovstore.moviehouse.data.Card, season: Int, episode: Int) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL_ID) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "New episodes", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "A series in My List has a new episode." }
                )
            }
        }
        val open = PendingIntent.getActivity(
            ctx, 200 + ((c.mbId ?: "").hashCode() and 0xFFF),
            Intent(Intent.ACTION_VIEW, PromoNotice.linkFor(c), ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mh)
            .setContentTitle(c.title)
            .setContentText("New episode: Season $season · Episode $episode")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(75_00 + ((c.mbId ?: "").hashCode() and 0xFF), n) }
        Perf.mark("newep ${c.title} S${season}E$episode")
    }
}
