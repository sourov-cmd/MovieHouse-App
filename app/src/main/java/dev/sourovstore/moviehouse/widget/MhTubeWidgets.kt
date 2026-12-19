package dev.sourovstore.moviehouse.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubeDownloadWidgetEntry
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeNowPlayingAction
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStats
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeWidgetDestination
import dev.sourovstore.moviehouse.data.TubeWidgetRules
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.mode.TubeBackgroundPlay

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
 *  - [MhTubeNowPlayingWidget] — now playing: the item the background
 *    registration ([TubeBackgroundPlay]) holds, with play/pause and
 *    -10/+10, and a song queue's previous/next while it handed them
 *    over. No poster and no progress line: the poster is a URL the
 *    widget never fetches, and a position drawn once would stand stale.
 *    With Background play off it never starts sound from the home
 *    screen — a play tap opens the app to the page holding the item.
 *  - [MhTubePlaylistWidget] — playlist: the first videos of one of the
 *    viewer's own local lists. Placing it asks which list (the
 *    configuration screen; "always the newest" is a choice too), each
 *    widget keeps its own choice, a row tap opens that video and the
 *    header opens the list itself. A chosen list since deleted shows
 *    an honest empty state, never a different list in its place.
 *  - [MhTubeTurntableWidget] — turntable: the registered item as a
 *    record with the one play/pause control. The disc is drawn on the
 *    phone (grooves, a steady label colour, the title's first letter)
 *    because the poster is a URL the widget never fetches; a playing
 *    record stands full size, paused or finished smaller. It does not
 *    spin — a still RemoteViews drawing claiming motion would be a
 *    fake — and with Background play off its play tap opens the app,
 *    like now playing.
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
    const val EXTRA_TUBE_PLAYLIST = "mh_tube_playlist"
    internal const val ACTION_REFRESH_RECENT =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_REFRESH"
    internal const val ACTION_REFRESH_WEEK =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_WEEK_REFRESH"
    internal const val ACTION_REFRESH_DOWNLOADS =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_DOWNLOADS_REFRESH"
    internal const val ACTION_REFRESH_REPEAT =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_REPEAT_REFRESH"
    internal const val ACTION_REFRESH_NOW_PLAYING =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_NOW_PLAYING_REFRESH"
    internal const val ACTION_REFRESH_PLAYLIST =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_PLAYLIST_REFRESH"
    internal const val ACTION_REFRESH_TURNTABLE =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_TURNTABLE_REFRESH"
    internal const val ACTION_NOW_PLAYING_CONTROL =
        "dev.sourovstore.moviehouse.TUBE_WIDGET_NOW_PLAYING_CONTROL"
    internal const val EXTRA_NOW_PLAYING_ACTION = "mh_tube_now_playing_action"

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

    /** Redraw every now-playing widget already on a home screen. */
    fun refreshNowPlaying(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeNowPlayingWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildNowPlaying(context))
        }
    }

    /** Redraw every turntable widget already on a home screen. */
    fun refreshTurntable(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubeTurntableWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildTurntable(context))
        }
    }

    /** Both widgets that stand for the registered item, redrawn together. */
    fun refreshPlayback(context: Context) {
        refreshNowPlaying(context)
        refreshTurntable(context)
    }

    /** Redraw every playlist widget, each under its own saved choice. */
    fun refreshPlaylist(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MhTubePlaylistWidget::class.java),
            )
            for (id in ids) manager.updateAppWidget(id, buildPlaylist(context, id))
        }
    }

    // Which list each playlist widget stands for, by widget id. An
    // empty choice is "always the newest list" (also the never-chosen
    // state, which behaves the same — see TubeWidgetRules).
    private const val PLAYLIST_PREF = "mh_tube_widget_playlist"

    internal fun playlistChoice(context: Context, widgetId: Int): String? =
        context.getSharedPreferences(PLAYLIST_PREF, Context.MODE_PRIVATE)
            .getString("widget_$widgetId", null)

    internal fun savePlaylistChoice(context: Context, widgetId: Int, playlistId: String?) {
        context.getSharedPreferences(PLAYLIST_PREF, Context.MODE_PRIVATE).edit()
            .putString("widget_$widgetId", playlistId.orEmpty())
            .apply()
    }

    internal fun clearPlaylistChoice(context: Context, widgetId: Int) {
        context.getSharedPreferences(PLAYLIST_PREF, Context.MODE_PRIVATE).edit()
            .remove("widget_$widgetId")
            .apply()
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

    internal fun openPlaylist(
        context: Context,
        playlistId: String,
        name: String,
        request: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TUBE_PLAYLIST, playlistId)
            putExtra(EXTRA_TUBE_TITLE, name)
            data = Uri.parse("moviehouse://tube/playlist/$playlistId")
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

    /** Bring the app forward as it stands — the page holding the item. */
    private fun openApp(context: Context, request: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            data = Uri.parse("moviehouse://tube/now-playing")
        }
        return PendingIntent.getActivity(context, request, intent, flags())
    }

    private fun control(
        context: Context,
        action: TubeNowPlayingAction,
        request: Int,
        target: Class<*> = MhTubeNowPlayingWidget::class.java,
    ): PendingIntent {
        val intent = Intent(context, target)
            .setAction(ACTION_NOW_PLAYING_CONTROL)
            .putExtra(EXTRA_NOW_PLAYING_ACTION, action.id)
            .setData(Uri.parse("moviehouse://tube/now-playing/${action.id}"))
        return PendingIntent.getBroadcast(context, request, intent, flags())
    }

    internal fun buildNowPlaying(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_now_playing).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_now_header,
                openApp(context, 190),
            )
            val refresh = Intent(context, MhTubeNowPlayingWidget::class.java)
                .setAction(ACTION_REFRESH_NOW_PLAYING)
            setOnClickPendingIntent(
                R.id.mh_tube_now_refresh,
                PendingIntent.getBroadcast(context, 191, refresh, flags()),
            )
            // The registration lives in this process: a widget process the
            // phone started first holds no player, and the empty state is
            // the honest answer there. The settings store was read when
            // the app opened — a registered player means it has — so its
            // Background play switch stands as the viewer left it.
            val state = runCatching {
                val now = TubeBackgroundPlay.nowPlaying
                val exo = TubeBackgroundPlay.player
                if (now == null || exo == null) {
                    null
                } else {
                    TubeWidgetRules.nowPlayingState(
                        videoId = now.videoId,
                        title = now.title,
                        channelName = now.channelName,
                        isMusic = now.isMusic,
                        isShort = now.isShort,
                        wantsToPlay = exo.playWhenReady,
                        ended = exo.playbackState == Player.STATE_ENDED,
                        hasNext = now.onNext != null,
                        hasPrevious = now.onPrevious != null,
                        backgroundPlay = TubeSettingsStore.backgroundPlay,
                    )
                }
            }.getOrNull()
            setViewVisibility(
                R.id.mh_tube_now_empty,
                if (state == null) View.VISIBLE else View.GONE,
            )
            setOnClickPendingIntent(
                R.id.mh_tube_now_empty,
                open(context, TubeWidgetDestination.HOME, 192),
            )
            setViewVisibility(
                R.id.mh_tube_now_body,
                if (state == null) View.GONE else View.VISIBLE,
            )
            if (state == null) return@apply
            setOnClickPendingIntent(R.id.mh_tube_now_title, openApp(context, 193))
            setTextViewText(R.id.mh_tube_now_title, state.title)
            setTextViewText(
                R.id.mh_tube_now_sub,
                listOf(state.kindLabel, state.channelName, state.stateLabel)
                    .filter { it.isNotBlank() }.joinToString(" · "),
            )
            setImageViewResource(
                R.id.mh_tube_now_toggle,
                if (state.showPause) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
            )
            // Starting sound from here needs the Background play switch;
            // without it, a play tap opens the app to the item's page.
            val resumeTap = state.canResume || state.showPause
            setOnClickPendingIntent(
                R.id.mh_tube_now_toggle,
                if (resumeTap) {
                    control(context, TubeNowPlayingAction.TOGGLE, 194)
                } else {
                    openApp(context, 194)
                },
            )
            setOnClickPendingIntent(
                R.id.mh_tube_now_back,
                control(context, TubeNowPlayingAction.BACK_10, 195),
            )
            setOnClickPendingIntent(
                R.id.mh_tube_now_forward,
                control(context, TubeNowPlayingAction.FORWARD_10, 196),
            )
            setViewVisibility(
                R.id.mh_tube_now_previous,
                if (state.hasPrevious) View.VISIBLE else View.GONE,
            )
            setViewVisibility(
                R.id.mh_tube_now_next,
                if (state.hasNext) View.VISIBLE else View.GONE,
            )
            if (state.hasPrevious) {
                setOnClickPendingIntent(
                    R.id.mh_tube_now_previous,
                    if (resumeTap) {
                        control(context, TubeNowPlayingAction.PREVIOUS, 197)
                    } else {
                        openApp(context, 197)
                    },
                )
            }
            if (state.hasNext) {
                setOnClickPendingIntent(
                    R.id.mh_tube_now_next,
                    if (resumeTap) {
                        control(context, TubeNowPlayingAction.NEXT, 198)
                    } else {
                        openApp(context, 198)
                    },
                )
            }
        }

    /**
     * The record itself, drawn here: black grooves, a coloured label
     * with the title's first letter, and the spindle hole. No poster is
     * fetched — the widget never touches the network — and nothing
     * spins; [scalePermille] is the whole motion (full playing,
     * smaller paused), drawn as clear margin around a smaller disc.
     */
    private fun turntableDisc(
        initial: String,
        colourIndex: Int,
        scalePermille: Int,
        empty: Boolean,
    ): Bitmap {
        val size = 360
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val centre = size / 2f
        val radius = centre * scalePermille / 1000f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = if (empty) 0xFF2A2C31.toInt() else 0xFF111214.toInt()
        canvas.drawCircle(centre, centre, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = 0xFF2E3036.toInt()
        var groove = radius * 0.94f
        while (groove > radius * 0.46f) {
            canvas.drawCircle(centre, centre, groove, paint)
            groove -= radius * 0.075f
        }
        val labelColours = listOf(
            0xFFE50914.toInt(), 0xFF3EA6FF.toInt(),
            0xFF2FBF71.toInt(), 0xFFF5A623.toInt(),
        )
        paint.style = Paint.Style.FILL
        paint.color = if (empty) {
            0xFF3A3D44.toInt()
        } else {
            labelColours[colourIndex.mod(labelColours.size)]
        }
        canvas.drawCircle(centre, centre, radius * 0.42f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * 0.42f
        paint.isFakeBoldText = true
        val baseline = centre - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(initial, centre, baseline, paint)
        paint.color = 0xFF111214.toInt()
        canvas.drawCircle(centre, centre, radius * 0.07f, paint)
        return bitmap
    }

    internal fun buildTurntable(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_turntable).apply {
            setOnClickPendingIntent(
                R.id.mh_tube_turn_header,
                openApp(context, 220),
            )
            val refresh = Intent(context, MhTubeTurntableWidget::class.java)
                .setAction(ACTION_REFRESH_TURNTABLE)
            setOnClickPendingIntent(
                R.id.mh_tube_turn_refresh,
                PendingIntent.getBroadcast(context, 221, refresh, flags()),
            )
            // The registration lives in this process, as now playing: a
            // widget process the phone started first holds no player,
            // and the empty record is the honest answer there.
            val state = runCatching {
                val now = TubeBackgroundPlay.nowPlaying
                val exo = TubeBackgroundPlay.player
                if (now == null || exo == null) {
                    null
                } else {
                    TubeWidgetRules.turntableState(
                        videoId = now.videoId,
                        title = now.title,
                        channelName = now.channelName,
                        isMusic = now.isMusic,
                        isShort = now.isShort,
                        wantsToPlay = exo.playWhenReady,
                        ended = exo.playbackState == Player.STATE_ENDED,
                        backgroundPlay = TubeSettingsStore.backgroundPlay,
                    )
                }
            }.getOrNull()
            if (state == null) {
                setImageViewBitmap(
                    R.id.mh_tube_turn_disc,
                    turntableDisc("M", 0, 840, empty = true),
                )
                setOnClickPendingIntent(
                    R.id.mh_tube_turn_disc,
                    open(context, TubeWidgetDestination.MUSIC, 222),
                )
                setTextViewText(
                    R.id.mh_tube_turn_title,
                    context.getString(R.string.tube_widget_turn_empty),
                )
                setTextViewText(
                    R.id.mh_tube_turn_sub,
                    context.getString(R.string.tube_widget_turn_empty_sub),
                )
                setViewVisibility(R.id.mh_tube_turn_toggle, View.GONE)
                return@apply
            }
            val now = state.nowPlaying
            setImageViewBitmap(
                R.id.mh_tube_turn_disc,
                turntableDisc(
                    state.labelInitial, state.labelColourIndex,
                    state.discScalePermille, empty = false,
                ),
            )
            setOnClickPendingIntent(R.id.mh_tube_turn_disc, openApp(context, 222))
            setTextViewText(R.id.mh_tube_turn_title, now.title)
            setTextViewText(
                R.id.mh_tube_turn_sub,
                listOf(now.kindLabel, now.channelName, now.stateLabel)
                    .filter { it.isNotBlank() }.joinToString(" · "),
            )
            setViewVisibility(R.id.mh_tube_turn_toggle, View.VISIBLE)
            setImageViewResource(
                R.id.mh_tube_turn_toggle,
                if (now.showPause) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
            )
            // Starting sound needs the Background play switch, as now
            // playing: without it, a play tap opens the app instead.
            val resumeTap = now.canResume || now.showPause
            setOnClickPendingIntent(
                R.id.mh_tube_turn_toggle,
                if (resumeTap) {
                    control(
                        context, TubeNowPlayingAction.TOGGLE, 223,
                        MhTubeTurntableWidget::class.java,
                    )
                } else {
                    openApp(context, 223)
                },
            )
        }

    private val playlistRowIds = listOf(
        R.id.mh_tube_playlist_row_0, R.id.mh_tube_playlist_row_1,
        R.id.mh_tube_playlist_row_2,
    )
    private val playlistTitleIds = listOf(
        R.id.mh_tube_playlist_title_0, R.id.mh_tube_playlist_title_1,
        R.id.mh_tube_playlist_title_2,
    )
    private val playlistStateIds = listOf(
        R.id.mh_tube_playlist_state_0, R.id.mh_tube_playlist_state_1,
        R.id.mh_tube_playlist_state_2,
    )

    internal fun buildPlaylist(context: Context, widgetId: Int): RemoteViews =
        RemoteViews(context.packageName, R.layout.mh_tube_widget_playlist).apply {
            val refresh = Intent(context, MhTubePlaylistWidget::class.java)
                .setAction(ACTION_REFRESH_PLAYLIST)
            setOnClickPendingIntent(
                R.id.mh_tube_playlist_refresh,
                PendingIntent.getBroadcast(context, 201, refresh, flags()),
            )
            // The store reads its own preferences; the widget process may
            // be the first thing of ours the phone started.
            val chosen = playlistChoice(context, widgetId)
            val list = runCatching {
                TubePlaylistStore.init(context)
                TubeWidgetRules.playlistForWidget(TubePlaylistStore.playlists, chosen)
            }.getOrNull()
            if (list == null) {
                // No list at all, or the chosen one was deleted: say which,
                // and the tap opens the Library where the lists stand.
                setTextViewText(
                    R.id.mh_tube_playlist_name,
                    context.getString(R.string.tube_widget_playlist_title),
                )
                setOnClickPendingIntent(
                    R.id.mh_tube_playlist_header,
                    open(context, TubeWidgetDestination.LIBRARY, 200),
                )
                setViewVisibility(R.id.mh_tube_playlist_empty, View.VISIBLE)
                setTextViewText(
                    R.id.mh_tube_playlist_empty,
                    if (chosen.isNullOrBlank()) {
                        context.getString(R.string.tube_widget_playlist_empty)
                    } else {
                        "That playlist was deleted. Tap to open your Library."
                    },
                )
                setOnClickPendingIntent(
                    R.id.mh_tube_playlist_empty,
                    open(context, TubeWidgetDestination.LIBRARY, 202),
                )
                setViewVisibility(R.id.mh_tube_playlist_summary, View.GONE)
                for (rowId in playlistRowIds) setViewVisibility(rowId, View.GONE)
                return@apply
            }
            setTextViewText(R.id.mh_tube_playlist_name, "MH Tube · ${list.name}")
            setOnClickPendingIntent(
                R.id.mh_tube_playlist_header,
                openPlaylist(context, list.playlistId, list.name, 200),
            )
            val items = runCatching {
                TubePlaylistStore.allItems()
                    .filter { it.playlistId == list.playlistId }
                    .sortedBy { it.addedAt }
            }.getOrDefault(emptyList())
            val rows = TubeWidgetRules.playlistRows(items)
            val count = items.size
            setViewVisibility(
                R.id.mh_tube_playlist_empty,
                if (rows.isEmpty()) View.VISIBLE else View.GONE,
            )
            if (rows.isEmpty()) {
                setTextViewText(
                    R.id.mh_tube_playlist_empty,
                    "No videos in ${list.name} yet. Tap to open it.",
                )
                setOnClickPendingIntent(
                    R.id.mh_tube_playlist_empty,
                    openPlaylist(context, list.playlistId, list.name, 202),
                )
            }
            setViewVisibility(
                R.id.mh_tube_playlist_summary,
                if (rows.isEmpty()) View.GONE else View.VISIBLE,
            )
            if (rows.isNotEmpty()) {
                val videoWord = if (count == 1) "video" else "videos"
                setTextViewText(
                    R.id.mh_tube_playlist_summary,
                    "$count $videoWord · in the order they were added",
                )
            }
            for (i in playlistRowIds.indices) {
                val row = rows.getOrNull(i)
                if (row == null) {
                    setViewVisibility(playlistRowIds[i], View.GONE)
                    continue
                }
                setViewVisibility(playlistRowIds[i], View.VISIBLE)
                setTextViewText(playlistTitleIds[i], row.title)
                setTextViewText(
                    playlistStateIds[i],
                    listOf("${i + 1}", row.channelName)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                )
                setOnClickPendingIntent(
                    playlistRowIds[i],
                    openVideo(context, row.videoId, row.title, 210 + i),
                )
            }
        }

    /**
     * A now-playing button was tapped. Runs on the main thread, where the
     * registered player lives; with no player registered (the process
     * was restarted under the widget) there is nothing to control and
     * the redraw says so. The Background play switch is read again here,
     * not trusted from when the widget was drawn.
     */
    internal fun handleNowPlayingControl(context: Context, extra: String?) {
        val action = TubeWidgetRules.nowPlayingActionFor(extra) ?: return
        runCatching {
            val exo = TubeBackgroundPlay.player
            val now = TubeBackgroundPlay.nowPlaying
            if (exo != null && now != null) {
                val ended = exo.playbackState == Player.STATE_ENDED
                val allowed = TubeWidgetRules.nowPlayingControlAllowed(
                    action = action,
                    wantsToPlay = exo.playWhenReady,
                    ended = ended,
                    backgroundPlay = TubeSettingsStore.backgroundPlay,
                )
                if (allowed) {
                    when (action) {
                        TubeNowPlayingAction.TOGGLE ->
                            if (exo.playWhenReady && !ended) {
                                exo.pause()
                            } else {
                                if (ended) exo.seekTo(0)
                                exo.play()
                            }
                        TubeNowPlayingAction.BACK_10 ->
                            exo.seekTo((exo.currentPosition - 10_000).coerceAtLeast(0))
                        TubeNowPlayingAction.FORWARD_10 -> {
                            val d = exo.duration
                            val to = exo.currentPosition + 10_000
                            exo.seekTo(
                                if (d > 0) to.coerceAtMost(d - 1_000) else to,
                            )
                        }
                        TubeNowPlayingAction.NEXT -> now.onNext?.invoke()
                        TubeNowPlayingAction.PREVIOUS -> now.onPrevious?.invoke()
                    }
                }
            }
        }
        refreshPlayback(context)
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
    data class LocalPlaylist(val playlistId: String, val name: String) : TubeWidgetRequest
    /** A YouTube playlist link tapped outside the app. */
    data class Playlist(val playlistId: String) : TubeWidgetRequest
    /** A YouTube channel link tapped outside the app. */
    data class Channel(val channelId: String) : TubeWidgetRequest
    /** A YouTube community post link tapped outside the app. */
    data class Post(val postId: String) : TubeWidgetRequest
    /** An @handle, /c/ or /user/ channel link to resolve first. */
    data class ChannelUrl(val url: String) : TubeWidgetRequest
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
 * Now playing: the registered item and its controls. The control taps
 * land here as broadcasts; only the actions [TubeWidgetRules] serves
 * are followed, and starting sound needs the Background play switch.
 */
class MhTubeNowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildNowPlaying(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TubeWidgets.ACTION_REFRESH_NOW_PLAYING ->
                TubeWidgets.refreshNowPlaying(context)
            TubeWidgets.ACTION_NOW_PLAYING_CONTROL ->
                TubeWidgets.handleNowPlayingControl(
                    context,
                    intent.getStringExtra(TubeWidgets.EXTRA_NOW_PLAYING_ACTION),
                )
        }
    }
}

/**
 * Playlist: one local list, chosen per widget when it is placed.
 * Removing the widget forgets its choice, so a widget id the launcher
 * later reuses never inherits a stranger's list.
 */
class MhTubePlaylistWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildPlaylist(context, id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TubeWidgets.ACTION_REFRESH_PLAYLIST) {
            TubeWidgets.refreshPlaylist(context)
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        for (id in ids) TubeWidgets.clearPlaylistChoice(context, id)
    }
}

/**
 * Turntable: the registered item as a record with one play/pause
 * control. Its control tap lands here and is acted on by the same
 * handler as now playing, switch re-read and all.
 */
class MhTubeTurntableWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, TubeWidgets.buildTurntable(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            TubeWidgets.ACTION_REFRESH_TURNTABLE ->
                TubeWidgets.refreshTurntable(context)
            TubeWidgets.ACTION_NOW_PLAYING_CONTROL ->
                TubeWidgets.handleNowPlayingControl(
                    context,
                    intent.getStringExtra(TubeWidgets.EXTRA_NOW_PLAYING_ACTION),
                )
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
