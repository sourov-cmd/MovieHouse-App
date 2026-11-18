package dev.sourovstore.moviehouse.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.R
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.live.LiveNotify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * THE "FREE MOVIE & HOT TV SERIES" NOTIFICATION (owner, 2026-09-29)
 * =============================================================================
 * *"নতুন কম ডিউরেশনের ভিডিওটাতে দেখালাম [ref app] এর ভিডিওটা এইরকম নোটিফিকেশন ইউজাররা পাবে
 * ঠিক [ref app] যেভাবে করে সেভাবেই তবে তাদের এই নোটিফিকেশনটা (X) Close করা যায় না কিন্তু
 * আমাদেরটা যাবে। আর এখানে থাকা Poster গুলো কি একই থাকবে নাকি [ref app] এর মতো করে [ref app]
 * এরও পরিবর্তন হলে আমাদেরও অটোমেটিক পরিবর্তন হবে?"*
 *
 * Measured off his recording (InShot_20260930_005131677.mp4, 30 fps): folded, their
 * notification is one bold line — "Free Movie & Hot TV Series" — with three posters on the
 * right; opened (t=2.0-3.5 s) it is the line on top and two rows of five posters, the tenth
 * a "More >" tile over a poster. It sits under "Alerting notifications" and cannot be
 * swiped away.
 *
 * Ours is the same shape, with the two differences he asked for / that follow from it:
 *  • it CAN be swiped away (not ongoing). Once dismissed it stays away for a day
 *    ([QUIET_AFTER_DISMISS_MS]) rather than coming straight back at the next refresh;
 *  • the posters are not fixed: they are the origin's own most-searched films and series
 *    (`search-rank`, the same list their search page opens on and the same titles his
 *    recording shows — Toxic, Lenin, Mirzapur…), fetched again every [REFRESH_HOURS] hours
 *    by a system job and whenever the app opens. When their list changes, ours follows.
 *
 * Every poster opens its own title's page (moviehouse://t/… — the same door as a shared
 * link, see ShareLink), "More" opens the app. It is shown to any viewer — signed in or
 * a guest (owner's upgrade, 2026-11-19) — with Settings → Notifications →
 * Recommendations on (the switch existed and did nothing until now) and with the
 * phone's notification permission granted; refreshes stay silent (`setOnlyAlertOnce`),
 * except one real alert a day (see [refreshNow]).
 *
 * THE 1.2.60 UPGRADE (owner, 2026-11-19)
 * =============================================================================
 * Four changes on top of the shape above:
 *  • guests are included — the sign-in gate is gone; the switch and the phone's
 *    permission are the only gates left;
 *  • one real ALERT a day: the evening refresh (17:00–21:59 local) posts once
 *    with sound and a heads-up instead of silently, so the wall is noticed
 *    afresh each day; every other refresh stays silent as before;
 *  • the wall ROTATES daily — which ranking leads (everyone / films / series)
 *    and the headline line change with the day, so it never looks frozen;
 *  • a big live match gets its own alert ([checkLiveMatch]): a HOT match that
 *    is live right now posts once on the live-matches channel, and tapping it
 *    opens that match through the reminders' own door (LiveNotify extras).
 */
object PromoNotice {
    const val CHANNEL_ID = "mh_recommendations"
    const val NOTIFICATION_ID = 73_01
    private const val JOB_ID = 73_02
    const val REFRESH_HOURS = 6L
    const val QUIET_AFTER_DISMISS_MS = 24L * 3600 * 1000
    private const val PREF = "mh_promo"
    private const val K_DISMISSED = "dismissed_at"
    private const val K_SHOWN = "shown_ids"
    private const val K_ALERT_DAY = "alert_day"
    private const val K_MATCH_ALERT = "match_alert_links"
    private const val MATCH_NOTIFICATION_ID = 73_03
    const val ACTION_DISMISSED = "dev.sourovstore.moviehouse.PROMO_DISMISSED"

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val SMALL = intArrayOf(R.id.promo_s0, R.id.promo_s1, R.id.promo_s2)
    private val BIG = intArrayOf(
        R.id.promo_b0, R.id.promo_b1, R.id.promo_b2, R.id.promo_b3, R.id.promo_b4,
        R.id.promo_b5, R.id.promo_b6, R.id.promo_b7, R.id.promo_b8, R.id.promo_b9,
    )

    /** Everything a process started by the system job needs before it can ask anything. */
    private fun ready(ctx: Context) {
        runCatching { Settings.init(ctx) }
        runCatching { Account.init(ctx) }
        runCatching { MovieBoxClient.init(ctx) }
        runCatching { dev.sourovstore.moviehouse.data.OfflineShelves.init(ctx) }
        runCatching { Connectivity.init(ctx) }
    }

    fun permitted(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** Guests included (owner, 2026-11-19): the switch and the permission are the only gates. */
    private fun wanted(ctx: Context): Boolean =
        Settings.notifyRecommendations && permitted(ctx)

    /** App start: make sure the job exists, and refresh now (in the background). */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        schedule(app)
        scope.launch {
            runCatching { refresh(app, force = false) }
            runCatching { checkLiveMatch(app) }
            runCatching { NewEpisodes.check(app) }
            runCatching { RequestedTitles.check(app) }
        }
    }

    /** The Settings switch. On: show now (a dismissal is forgiven). Off: gone at once. */
    fun onSwitch(ctx: Context, on: Boolean) {
        val app = ctx.applicationContext
        if (!on) { cancel(app); return }
        prefs(app).edit().remove(K_DISMISSED).apply()
        schedule(app)
        scope.launch { runCatching { refresh(app, force = true) } }
    }

    fun cancel(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID) }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(JOB_ID) != null) return
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, PromoJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.HOURS.toMillis(REFRESH_HOURS))
            .setPersisted(true)
            .build()
        runCatching { js.schedule(info) }
    }

    private fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, ctx.getString(R.string.promo_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.promo_channel_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
    }

    /** Film, series, film, series … — their two rankings, the way their notification mixes them. */
    internal fun pick(everyone: List<Card>, films: List<Card>, series: List<Card>, n: Int = 10): List<Card> {
        val out = ArrayList<Card>()
        everyone.forEach { out.add(it) }
        for (i in 0 until maxOf(films.size, series.size)) {
            films.getOrNull(i)?.let { out.add(it) }
            series.getOrNull(i)?.let { out.add(it) }
        }
        return out.filter { !it.poster.isNullOrBlank() && !it.mbId.isNullOrBlank() }
            .distinctBy { it.mbId }.take(n)
    }

    /**
     * Builds and posts the notification from the origin's current lists. Answers true when
     * it is on screen afterwards. [force] ignores the day of quiet after a dismissal.
     */
    private val once = kotlinx.coroutines.sync.Mutex()
    @Volatile private var lastRefreshAt = 0L

    suspend fun refresh(ctx: Context, force: Boolean): Boolean = once.withLock { refreshNow(ctx, force) }

    private suspend fun refreshNow(ctx: Context, force: Boolean): Boolean = withContext(Dispatchers.IO) {
        ready(ctx)
        // The day's one real alert (owner, 2026-11-19): the evening refresh posts
        // audibly, once; the 10-minute courtesy guard must not swallow it.
        val cal = java.util.Calendar.getInstance()
        val dayKey = cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)
        val alertDue = cal.get(java.util.Calendar.HOUR_OF_DAY) in 17..21 &&
            prefs(ctx).getInt(K_ALERT_DAY, -1) != dayKey
        // The app start and the system job often ask within the same second: one is enough.
        if (!force && !alertDue && System.currentTimeMillis() - lastRefreshAt < 10 * 60_000L &&
            NotificationManagerCompat.from(ctx).activeNotifications.any { it.id == NOTIFICATION_ID }
        ) return@withContext true
        if (!wanted(ctx)) { cancel(ctx); return@withContext false }
        val dismissed = prefs(ctx).getLong(K_DISMISSED, 0L)
        if (!force && dismissed > 0 && System.currentTimeMillis() - dismissed < QUIET_AFTER_DISMISS_MS) {
            return@withContext false
        }
        val parts = runCatching { MovieBoxClient.topSearchedByList() }.getOrNull().orEmpty()
        fun cardsOf(k: String) = MovieBoxCards.cards(
            parts[k].orEmpty(), have = emptySet(), collapseEditions = true,
            adultAllowed = Settings.adultOnHome(),
        )
        // The wall rotates with the day (owner, 2026-11-19): a different ranking
        // leads and the headline changes, so it never looks like the same poster
        // frozen in place. Day 0 is the original mix.
        val everyone = cardsOf("everyoneSearch")
        val films = cardsOf("movie")
        val series = cardsOf("tv")
        val cards = when (dayKey % 3) {
            1 -> pick(films, series, everyone)
            2 -> pick(series, everyone, films)
            else -> pick(everyone, films, series)
        }
        if (cards.size < 10) return@withContext false
        val arts = coroutineScope {
            cards.map { c -> async { poster(MbImg.thumb(c.poster) ?: c.poster!!) } }.awaitAll()
        }
        if (arts.count { it != null } < 8) return@withContext false
        channel(ctx)
        val small = RemoteViews(ctx.packageName, R.layout.mh_promo_small)
        val big = RemoteViews(ctx.packageName, R.layout.mh_promo_big)
        for (i in SMALL.indices) {
            arts[i]?.let { small.setImageViewBitmap(SMALL[i], it) }
            small.setOnClickPendingIntent(SMALL[i], openTitle(ctx, cards[i], i))
        }
        for (i in BIG.indices) {
            arts[i]?.let { big.setImageViewBitmap(BIG[i], it) }
            if (i < 9) big.setOnClickPendingIntent(BIG[i], openTitle(ctx, cards[i], i))
        }
        big.setOnClickPendingIntent(R.id.promo_more, openApp(ctx, 90))
        big.setOnClickPendingIntent(R.id.promo_b9, openApp(ctx, 90))
        val dismiss = PendingIntent.getBroadcast(
            ctx, 91, Intent(ctx, PromoDismissed::class.java).setAction(ACTION_DISMISSED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val headline = when (dayKey % 3) {
            1 -> "Most-watched movies & series"
            2 -> "Fresh picks, ready when you are"
            else -> ctx.getString(R.string.promo_title)
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mh)
            .setContentTitle(headline)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setContentIntent(openApp(ctx, 92))
            .setDeleteIntent(dismiss)
            .setOnlyAlertOnce(!alertDue)
            .setSilent(!alertDue)
            .setShowWhen(false)
            .setOngoing(false)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        val ok = runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n) }.isSuccess
        if (ok) lastRefreshAt = System.currentTimeMillis()
        if (ok && alertDue) prefs(ctx).edit().putInt(K_ALERT_DAY, dayKey).apply()
        if (ok) prefs(ctx).edit().putString(K_SHOWN, cards.joinToString(",") { it.mbId.orEmpty() }).apply()
        Perf.mark("promo.posted ok=$ok titles=" + cards.joinToString("|") { it.title })
        ok
    }

    /** The ids on screen now — for the lab probe and for the test. */
    fun shownIds(ctx: Context): List<String> =
        prefs(ctx).getString(K_SHOWN, "").orEmpty().split(",").filter { it.isNotBlank() }

    /**
     * The big-match alert (owner, 2026-11-19): when a HOT match is live right
     * now, post ONE alert for it on the live-matches channel — a match is
     * alerted once, ever — and let the tap open that match through the
     * reminders' own door (the LiveNotify extras MainActivity already reads).
     * Runs from the same places the poster wall refreshes from.
     */
    suspend fun checkLiveMatch(ctx: Context) = withContext(Dispatchers.IO) {
        ready(ctx)
        if (!wanted(ctx)) return@withContext
        val feed = runCatching { Api.liveEvents() }.getOrNull() ?: return@withContext
        val now = System.currentTimeMillis()
        val big = feed.events
            .filter { it.statusAt(now) == "live" && (it.isHot || it.priority >= 10) && it.links.isNotBlank() }
            .maxByOrNull { it.priority } ?: return@withContext
        if (prefs(ctx).getString(K_MATCH_ALERT, "") == big.links) return@withContext
        LiveNotify.ensureChannel(ctx)
        val flag = if (big.teamAFlag.isNotBlank()) posterPlain(big.teamAFlag, 192) else null
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(LiveNotify.EXTRA_LINKS, big.links)
            putExtra(LiveNotify.EXTRA_TITLE, big.title)
        }
        val content = open?.let {
            PendingIntent.getActivity(
                ctx, big.links.hashCode() and 0x7fffffff, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val n = NotificationCompat.Builder(ctx, LiveNotify.CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mh)
            .setContentTitle("Live now")
            .setContentText(big.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big.title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply {
                if (flag != null) setLargeIcon(flag)
                if (content != null) setContentIntent(content)
            }
            .build()
        val ok = runCatching { NotificationManagerCompat.from(ctx).notify(MATCH_NOTIFICATION_ID, n) }.isSuccess
        if (ok) prefs(ctx).edit().putString(K_MATCH_ALERT, big.links).apply()
    }

    internal fun linkFor(c: Card): Uri = Uri.Builder()
        .scheme("moviehouse").authority("t")
        .appendPath(if (c.type == "tv") "tv" else "movie")
        .appendPath("m" + c.mbId)
        .appendQueryParameter("n", c.title)
        .apply {
            c.year?.let { appendQueryParameter("y", it) }
            c.poster?.takeIf { it.startsWith("https://") }?.let { appendQueryParameter("p", it) }
            c.mbPath?.takeIf { it.isNotBlank() }?.let { appendQueryParameter("d", it) }
        }
        .build()

    private fun openTitle(ctx: Context, c: Card, slot: Int): PendingIntent = PendingIntent.getActivity(
        ctx, 100 + slot,
        Intent(Intent.ACTION_VIEW, linkFor(c), ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(ctx: Context, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * One poster at its natural shape for a single-title notification (RequestedTitles):
     * the small icon beside the text and the picture it expands to. Capped at [maxW] wide so
     * the whole notification stays well under the system's size budget.
     */
    internal fun posterPlain(url: String, maxW: Int = 480): Bitmap? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val bytes = r.body?.bytes() ?: return@use null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxW) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()

    /** A poster, small enough for a notification (they are capped at a few MB in total). */
    private fun poster(url: String): Bitmap? = runCatching {
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val bytes = r.body?.bytes() ?: return@use null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 150) sample *= 2
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@use null
            rounded(cover(raw, 150, 225), 10f)
        }
    }.getOrNull()

    /** Centre-crops to the poster shape so every tile lines up. */
    private fun cover(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cw = src.width * scale; val ch = src.height * scale
        Canvas(out).drawBitmap(src, null, RectF((w - cw) / 2f, (h - ch) / 2f, (w + cw) / 2f, (h + ch) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun rounded(src: Bitmap, r: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src, 0f, 0f, p)
        return out
    }

    internal fun markDismissed(ctx: Context) {
        prefs(ctx).edit().putLong(K_DISMISSED, System.currentTimeMillis()).apply()
    }
}

/** Swiped away: a day of quiet (see PromoNotice). */
class PromoDismissed : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PromoNotice.ACTION_DISMISSED) PromoNotice.markDismissed(context)
    }
}

/** The system's periodic call: fresh posters from the origin's current lists. */
class PromoJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun onStartJob(params: JobParameters?): Boolean {
        scope.launch {
            runCatching { PromoNotice.refresh(applicationContext, force = false) }
            runCatching { PromoNotice.checkLiveMatch(applicationContext) }
            runCatching { NewEpisodes.check(applicationContext) }
            runCatching { RequestedTitles.check(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
