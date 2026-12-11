package dev.sourovstore.moviehouse.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.R
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubeDownloadWidgetEntry
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeWatchStats
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeWidgetDestination
import dev.sourovstore.moviehouse.data.TubeWidgetRules
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.download.sizeText

/**
 * MH TUBE ON THE HOME SCREEN (night queue 1 — widgets, first set)
 * =============================================================================
 * Flow ships nine widgets; MH Tube's set so far is the ones that need no
 * playing session and no configuration screen, drawn in the MovieHouse
 * widget's own RemoteViews shape (our dark grey, the Tube blue, English
 * labels, no emojis) rather than a new widget library:
 *
 *  - [MhTubeQuickWidget] — one row: Search, Shorts, Music, Library.
 *  - [MhTubeRecentWidget] — continue watching: the newest local history
 *    rows, a tap opens that video. No posters: the widget never touches
 *    the network, and the history's poster is a URL, not a file.
 *  - [MhTubeRecognizeWidget] — one tap into the recognize screen.
 *  - [MhTubeWeekWidget] — your week: the last seven calendar days folded
 *    from the local watch-time ledger (total, video/music split, top
 *    channel, one bar per day), a tap opens the Recap screen.
 *  - [MhTubeDownloadsWidget] — downloads: the active profile's Tube shelf
 *    (headline counts and bytes, the newest rows with the shelf's own
 *    state line), a row tap opens that video — the watch page plays the
 *    saved copy — and the header opens the Library tab, where the shelf
 *    itself stands. No posters, like continue watching.
 *  - [MhTubeRepeatWidget] — on repeat: the videos and songs the local
 *    watch-time ledger holds at least twice, most played first, a row
 *    tap opens that video and the header opens the Recap screen, where
 *    the ranked lists stand. Nothing played once is padded in.
 *
 * Now playing / turntable (a playing session to control) and playlist (a
 * configuration screen) are Flow's other widgets and land with their own
 * pieces — not faked here.
 *
 * A tap carries only a destination id (or a video id + title hint) into
 * MainActivity, where [TubeWidgetRules] decides whether it is followed;
 * the UI consumes it once through [TubeWidgetNav]. The recent widget is
 * redrawn when the history changes (MainActivity watches the store), never
 * on a timer.
 */
object TubeWidgets {
    const val EXTRA_TUBE_OPEN = "mh_tube_open"
    const val EXTRA_TUBE_VIDEO = "mh_tube_video"
    const val EXTRA_TUBE_TITLE = "mh_tube_title"
    internal const val ACTION_REFRESH_RECENT =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_REFRESH"
    internal const val ACTION_REFRESH_WEEK =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_WEEK_REFRESH"
    internal const val ACTION_REFRESH_DOWNLOADS =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_DOWNLOADS_REFRESH"
    internal const val ACTION_REFRESH_REPEAT =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_REPEAT_REFRESH"

    /** Redraw every continue-watching widget already on a home screen. */
    fun refreshRecent(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeRecentWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildRecent(context))
        }
    }

    /** Redraw every your-week widget already on a home screen. */
    fun refreshWeek(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeWeekWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildWeek(context))
        }
    }

    /** Redraw every downloads widget already on a home screen. */
    fun refreshDownloads(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeDownloadsWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildDownloads(context))
        }
    }

    /** Redraw every on-repeat widget already on a home screen. */
    fun refreshRepeat(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeRepeatWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildRepeat(context))
        }
    }

    private fun flags(): Int {
        var f = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f = f or PendingIntent.FLAG_IMMUTABLE
        return f
    }

    internal fun open(context: Context, dest: TubeWidgetDestination, request: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TUBE_OPEN, dest.id)
            // A unique data URI, or the launcher hands every button the same intent.
            data = Uri.parse("moviehouse://tube/${dest.id}")
        }
        return PendingIntent.getActivity(context, request, intent, flags())
    }

    internal fun openVideo(
        context: Context,
        videoId: String,
        title: String,
        request: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TUBE_VIDEO, videoId)
            putExtra(EXTRA_TUBE_TITLE, title)
            data = Uri.parse("moviehouse://tube/watch/$videoId")
        }
        return PendingIntent.getActivity(context, request, intent, flags())
    }

    internal fun buildQuick(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_quick).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_quick_search,
                open(context, TubeWidgetDestination.SEARCH, 101),
            )
            setOnClickPendingIntent(
                R.id.mh_tube_quick_shorts,
                open(context, TubeWidgetDestination.SHORTS, 102),
            )
            setOnClickPendingIntent(
                R.id.mh_tube_quick_music,
                open(context, TubeWidgetDestination.MUSIC, 103),
            )
            setOnClickPendingIntent(
                R.id.mh_tube_quick_library,
                open(context, TubeWidgetDestination.LIBRARY, 104),
            )
        }

    private val rowIds = listOf(
        R.id.mh_tube_recent_row_0, R.id.mh_tube_recent_row_1, R.id.mh_tube_recent_row_2,
    )
    private val rowTitles = listOf(
        R.id.mh_tube_recent_title_0, R.id.mh_tube_recent_title_1, R.id.mh_tube_recent_title_2,
    )
    private val rowChannels = listOf(
        R.id.mh_tube_recent_channel_0,
        R.id.mh_tube_recent_channel_1,
        R.id.mh_tube_recent_channel_2,
    )

    internal fun buildRecent(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_recent).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_recent_header,
                open(context, TubeWidgetDestination.LIBRARY, 110),
            )
            val refresh = Intent(context, MhTubeRecentWidget::class.java)
                .setAction(ACTION_REFRESH_RECENT)
            setOnClickPendingIntent(
                R.id.mh_tube_recent_refresh,
                PendingIntent.getBroadcast(context, 111, refresh, flags()),
            )
            // The store reads its own preferences; the widget process may be
            // the first thing of ours the phone started.
            val rows = runCatching {
                TubeHistoryStore.init(context)
                TubeWidgetRules.recentRows(TubeHistoryStore.history)
            }.getOrDefault(emptyList())
            setViewVisibility(
                R.id.mh_tube_recent_empty,
                if (rows.isEmpty()) View.VISIBLE else View.GONE,
            )
            setOnClickPendingIntent(
                R.id.mh_tube_recent_empty,
                open(context, TubeWidgetDestination.HOME, 112),
            )
            for (i in rowIds.indices) {
                val row = rows.getOrNull(i)
                if (row == null) {
                    setViewVisibility(rowIds[i], View.GONE)
                    continue
                }
                setViewVisibility(rowIds[i], View.VISIBLE)
                setTextViewText(rowTitles[i], row.title)
                setTextViewText(rowChannels[i], row.channelName)
                setOnClickPendingIntent(
                    rowIds[i],
                    openVideo(context, row.videoId, row.title, 120 + i),
                )
            }
        }

    internal fun buildRecognize(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_recognize).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_recognize_root,
                open(context, TubeWidgetDestination.RECOGNIZE, 130),
            )
        }
    private val weekDayIds = listOf(
        R.id.mh_tube_week_day_0, R.id.mh_tube_week_day_1, R.id.mh_tube_week_day_2,
        R.id.mh_tube_week_day_3, R.id.mh_tube_week_day_4, R.id.mh_tube_week_day_5,
        R.id.mh_tube_week_day_6,
    )
    private val weekBarIds = listOf(
        R.id.mh_tube_week_bar_0, R.id.mh_tube_week_bar_1, R.id.mh_tube_week_bar_2,
        R.id.mh_tube_week_bar_3, R.id.mh_tube_week_bar_4, R.id.mh_tube_week_bar_5,
        R.id.mh_tube_week_bar_6,
    )
    private val weekTimeIds = listOf(
        R.id.mh_tube_week_time_0, R.id.mh_tube_week_time_1, R.id.mh_tube_week_time_2,
        R.id.mh_tube_week_time_3, R.id.mh_tube_week_time_4, R.id.mh_tube_week_time_5,
        R.id.mh_tube_week_time_6,
    )

    /** A day column's time, short enough for its column: "0m", "<1m", "42m", "1h 5m". */
    private fun weekDayTime(seconds: Long): String = when {
        seconds <= 0 -> "0m"
        seconds < 60 -> "<1m"
        else -> TubeWatchStats.formatWatchTime(seconds)
    }

    internal fun buildWeek(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_week).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_week_root,
                open(context, TubeWidgetDestination.RECAP, 140),
            )
            val refresh = Intent(context, MhTubeWeekWidget::class.java)
                .setAction(ACTION_REFRESH_WEEK)
            setOnClickPendingIntent(
                R.id.mh_tube_week_refresh,
                PendingIntent.getBroadcast(context, 141, refresh, flags()),
            )
            // The store reads its own preferences; the widget process may be
            // the first thing of ours the phone started.
            val week = runCatching {
                TubeWatchStatsStore.init(context)
                TubeWidgetRules.weekSummary(TubeWatchStatsStore.sessions)
            }.getOrNull()
            val empty = week == null || week.sessions == 0
            setViewVisibility(
                R.id.mh_tube_week_empty,
                if (empty) View.VISIBLE else View.GONE,
            )
            setViewVisibility(
                R.id.mh_tube_week_body,
                if (empty) View.GONE else View.VISIBLE,
            )
            if (week == null || empty) return@apply
            setTextViewText(
                R.id.mh_tube_week_total,
                TubeWatchStats.formatWatchTime(week.totalSeconds),
            )
            val sessionWord = if (week.sessions == 1) "session" else "sessions"
            setTextViewText(
                R.id.mh_tube_week_split,
                "Video ${TubeWatchStats.formatWatchTime(week.videoSeconds)}" +
                    " · Music ${TubeWatchStats.formatWatchTime(week.songSeconds)}" +
                    " · ${week.sessions} $sessionWord",
            )
            setViewVisibility(
                R.id.mh_tube_week_top,
                if (week.topChannelName == null) View.GONE else View.VISIBLE,
            )
            if (week.topChannelName != null) {
                setTextViewText(
                    R.id.mh_tube_week_top,
                    "Top: ${week.topChannelName} · " +
                        TubeWatchStats.formatWatchTime(week.topChannelSeconds),
                )
            }
            val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            for (i in week.days.indices) {
                val day = week.days[i]
                val weekday = java.util.Calendar.getInstance().apply {
                    timeInMillis = day.dayStart
                }.get(java.util.Calendar.DAY_OF_WEEK)
                setTextViewText(weekDayIds[i], dayNames[weekday - 1])
                setProgressBar(weekBarIds[i], 100, (day.fraction * 100).toInt(), false)
                setTextViewText(weekTimeIds[i], weekDayTime(day.seconds))
            }
        }

    private val downloadRowIds = listOf(
        R.id.mh_tube_downloads_row_0, R.id.mh_tube_downloads_row_1,
        R.id.mh_tube_downloads_row_2,
    )
    private val downloadTitleIds = listOf(
        R.id.mh_tube_downloads_title_0, R.id.mh_tube_downloads_title_1,
        R.id.mh_tube_downloads_title_2,
    )
    private val downloadStateIds = listOf(
        R.id.mh_tube_downloads_state_0, R.id.mh_tube_downloads_state_1,
        R.id.mh_tube_downloads_state_2,
    )

    @androidx.annotation.OptIn(UnstableApi::class)
    internal fun buildDownloads(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_downloads).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_downloads_header,
                open(context, TubeWidgetDestination.LIBRARY, 150),
            )
            val refresh = Intent(context, MhTubeDownloadsWidget::class.java)
                .setAction(ACTION_REFRESH_DOWNLOADS)
            setOnClickPendingIntent(
                R.id.mh_tube_downloads_refresh,
                PendingIntent.getBroadcast(context, 151, refresh, flags()),
            )
            // The shelf is the active profile's, and the widget process may
            // be the first thing of ours the phone started: read who is
            // active before asking, or a fresh process would show the Main
            // profile's shelf under whoever is really signed in.
            val entries = runCatching {
                ProfileStore.init(context)
                TubeDownloads.all(context).mapNotNull { download ->
                    val meta = DownloadMeta.fromBytes(download.request.data)
                    val videoId = meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                        ?: TubeDownloadRules.videoIdOf(download.request.id)
                        ?: return@mapNotNull null
                    TubeDownloadWidgetEntry(
                        videoId = videoId,
                        title = meta?.title.orEmpty(),
                        channelName = meta?.tubeChannel.orEmpty(),
                        stateText = TubeDownloads.stateText(download),
                        bytesDownloaded = download.bytesDownloaded,
                        completed = download.state == Download.STATE_COMPLETED,
                        active = download.state == Download.STATE_DOWNLOADING ||
                            download.state == Download.STATE_QUEUED,
                    )
                }
            }.getOrDefault(emptyList())
            val summary = TubeWidgetRules.downloadSummary(entries)
            val rows = TubeWidgetRules.downloadRows(entries)
            setViewVisibility(
                R.id.mh_tube_downloads_empty,
                if (rows.isEmpty()) View.VISIBLE else View.GONE,
            )
            setOnClickPendingIntent(
                R.id.mh_tube_downloads_empty,
                open(context, TubeWidgetDestination.LIBRARY, 152),
            )
            setViewVisibility(
                R.id.mh_tube_downloads_summary,
                if (rows.isEmpty()) View.GONE else View.VISIBLE,
            )
            if (rows.isNotEmpty()) {
                val videoWord = if (summary.videos == 1) "video" else "videos"
                val parts = mutableListOf("${summary.videos} $videoWord")
                if (summary.ready > 0) parts += "${summary.ready} ready offline"
                if (summary.active > 0) parts += "${summary.active} downloading"
                sizeText(summary.bytesDownloaded)?.let { parts += it }
                setTextViewText(
                    R.id.mh_tube_downloads_summary,
                    parts.joinToString(" · "),
                )
            }
            for (i in downloadRowIds.indices) {
                val row = rows.getOrNull(i)
                if (row == null) {
                    setViewVisibility(downloadRowIds[i], View.GONE)
                    continue
                }
                setViewVisibility(downloadRowIds[i], View.VISIBLE)
                setTextViewText(downloadTitleIds[i], row.title)
                setTextViewText(
                    downloadStateIds[i],
                    listOf(row.channelName, row.stateText)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                )
                setOnClickPendingIntent(
                    downloadRowIds[i],
                    openVideo(context, row.videoId, row.title, 160 + i),
                )
            }
        }

    private val repeatRowIds = listOf(
        R.id.mh_tube_repeat_row_0, R.id.mh_tube_repeat_row_1,
        R.id.mh_tube_repeat_row_2,
    )
    private val repeatTitleIds = listOf(
        R.id.mh_tube_repeat_title_0, R.id.mh_tube_repeat_title_1,
        R.id.mh_tube_repeat_title_2,
    )
    private val repeatStateIds = listOf(
        R.id.mh_tube_repeat_state_0, R.id.mh_tube_repeat_state_1,
        R.id.mh_tube_repeat_state_2,
    )

    internal fun buildRepeat(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_repeat).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_repeat_header,
                open(context, TubeWidgetDestination.RECAP, 170),
            )
            val refresh = Intent(context, MhTubeRepeatWidget::class.java)
                .setAction(ACTION_REFRESH_REPEAT)
            setOnClickPendingIntent(
                R.id.mh_tube_repeat_refresh,
                PendingIntent.getBroadcast(context, 171, refresh, flags()),
            )
            // The store reads its own preferences; the widget process may be
            // the first thing of ours the phone started.
            val rows = runCatching {
                TubeWatchStatsStore.init(context)
                TubeWidgetRules.onRepeatRows(TubeWatchStatsStore.sessions)
            }.getOrDefault(emptyList())
            setViewVisibility(
                R.id.mh_tube_repeat_empty,
                if (rows.isEmpty()) View.VISIBLE else View.GONE,
            )
            setOnClickPendingIntent(
                R.id.mh_tube_repeat_empty,
                open(context, TubeWidgetDestination.HOME, 172),
            )
            setViewVisibility(
                R.id.mh_tube_repeat_summary,
                if (rows.isEmpty()) View.GONE else View.VISIBLE,
            )
            if (rows.isNotEmpty()) {
                setTextViewText(
                    R.id.mh_tube_repeat_summary,
                    "Played at least twice · most played first",
                )
            }
            for (i in repeatRowIds.indices) {
                val row = rows.getOrNull(i)
                if (row == null) {
                    setViewVisibility(repeatRowIds[i], View.GONE)
                    continue
                }
                setViewVisibility(repeatRowIds[i], View.VISIBLE)
                setTextViewText(repeatTitleIds[i], row.title)
                setTextViewText(
                    repeatStateIds[i],
                    listOf(
                        if (row.isSong) "Song" else "Video",
                        row.channelName,
                        "played ${row.plays} times",
                        TubeWatchStats.formatWatchTime(row.secondsWatched),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                )
                setOnClickPendingIntent(
                    repeatRowIds[i],
                    openVideo(context, row.videoId, row.title, 180 + i),
                )
            }
        }

}

/** Quick actions: Search, Shorts, Music, Library in one row. */
class MhTubeQuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildQuick(context))
    }
}

/** Continue watching: the newest local history rows. */
class MhTubeRecentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildRecent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TubeWidgets.ACTION_REFRESH_RECENT) {
            TubeWidgets.refreshRecent(context)
        }
    }
}

/** Recognize music: one tap into the listening screen. */
class MhTubeRecognizeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildRecognize(context))
    }
}

/** Your week: the last seven calendar days from the watch-time ledger. */
class MhTubeWeekWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildWeek(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TubeWidgets.ACTION_REFRESH_WEEK) {
            TubeWidgets.refreshWeek(context)
        }
    }
}

/** Downloads: the active profile's Tube shelf, newest first. */
class MhTubeDownloadsWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildDownloads(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TubeWidgets.ACTION_REFRESH_DOWNLOADS) {
            TubeWidgets.refreshDownloads(context)
        }
    }
}

/** What a Tube widget tap asked for, held until the UI can honour it. */
sealed interface TubeWidgetRequest {
    data class Destination(val dest: TubeWidgetDestination) : TubeWidgetRequest
    data class Video(val videoId: String, val title: String) : TubeWidgetRequest
}

/** On repeat: the videos and songs played at least twice, most played first. */
class MhTubeRepeatWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildRepeat(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TubeWidgets.ACTION_REFRESH_REPEAT) {
            TubeWidgets.refreshRepeat(context)
        }
    }
}

/**
 * Where a Tube widget tap wants to go, consumed once and put back to null,
 * so coming back to the app later never drags the viewer somewhere they
 * did not just tap (the [WidgetNav] shape). [shellRequest] is the tab (or
 * Search) the Tube shell should show when it next composes — the shell
 * applies and clears it, whether it was already showing or the tap just
 * brought it forward.
 */
object TubeWidgetNav {
    var pending by mutableStateOf<TubeWidgetRequest?>(null)
    var shellRequest by mutableStateOf<TubeWidgetDestination?>(null)
}
