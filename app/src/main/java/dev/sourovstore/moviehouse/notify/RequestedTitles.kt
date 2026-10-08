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
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * "YOUR REQUEST HAS ARRIVED" (owner, 2026-10-08)
 * =============================================================================
 * A viewer who taps Request on a title the library has no file for leaves, and nothing
 * ever told them when the file came. Measured 2026-10-08: "Pressure Cooker" was asked for
 * eleven times while "Happily Married [Bengali]" arrived the same day unannounced.
 *
 * The phone keeps what it asked for ([Settings.askedDetails]) and, on the same rhythm as
 * the recommendations job (app start and every few hours), asks MovieBox's own detail
 * answer whether the subject holds a file now. The moment it does, one notification per
 * title opens that title's page. Nothing on the server changes and nothing is asked more
 * than once per run; a title MovieBox could not be asked about (null) is simply tried
 * again next time. An ask older than [MAX_AGE_MS] is dropped unannounced.
 */
object RequestedTitles {
    private const val CHANNEL_ID = "mh_requests"
    private const val MAX_PER_RUN = 30
    private const val MAX_AGE_MS = 365L * 24 * 3600 * 1000

    private val lock = Mutex()

    suspend fun check(ctx: Context): Int = lock.withLock { checkOnce(ctx) }

    private suspend fun checkOnce(ctx: Context): Int = withContext(Dispatchers.IO) {
        if (!Settings.notifyNewEpisodes || !PromoNotice.permitted(ctx)) {
            Perf.mark("req.skip on=${Settings.notifyNewEpisodes} permitted=${PromoNotice.permitted(ctx)}")
            return@withContext 0
        }
        val asked = Settings.askedDetails()
        if (asked.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        var told = 0
        for (a in asked.take(MAX_PER_RUN)) {
            if (a.at > 0 && now - a.at > MAX_AGE_MS) { Settings.forgetAskedDetail(a.subjectId); continue }
            val has = runCatching { MovieBoxClient.hasFile(a.subjectId) }.getOrNull()
            Perf.mark("req.check ${a.subjectId} ${a.title} has=$has")
            if (has != true) continue
            post(ctx, a)
            Settings.forgetAskedDetail(a.subjectId)
            told++
        }
        told
    }

    private fun post(ctx: Context, a: Settings.Asked) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL_ID) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Requested titles", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "A title you asked for is now on MovieHouse." }
                )
            }
        }
        val card = Card(
            id = MovieBoxCards.idFor(a.subjectId), type = if (a.type == "tv") "tv" else "movie",
            title = a.title, year = a.year, poster = a.poster, source = "moviebox", mbId = a.subjectId,
        )
        val open = PendingIntent.getActivity(
            ctx, 300 + (a.subjectId.hashCode() and 0xFFF),
            Intent(Intent.ACTION_VIEW, PromoNotice.linkFor(card), ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mh)
            .setContentTitle(a.title)
            .setContentText("Now on MovieHouse — the title you asked for is here. Tap to watch.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(76_00 + (a.subjectId.hashCode() and 0xFF), n) }
        Perf.mark("req.told ${a.title}")
    }
}
