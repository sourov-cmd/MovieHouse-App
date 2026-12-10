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
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeWidgetDestination
import dev.sourovstore.moviehouse.data.TubeWidgetRules

/**
 * MH TUBE ON THE HOME SCREEN (night queue 1 — widgets, first set)
 * =============================================================================
 * Flow ships nine widgets; MH Tube's first set is the three that need no
 * playing session and no configuration screen, drawn in the MovieHouse
 * widget's own RemoteViews shape (our dark grey, the Tube blue, English
 * labels, no emojis) rather than a new widget library:
 *
 *  - [MhTubeQuickWidget] — one row: Search, Shorts, Music, Library.
 *  - [MhTubeRecentWidget] — continue watching: the newest local history
 *    rows, a tap opens that video. No posters: the widget never touches
 *    the network, and the history's poster is a URL, not a file.
 *  - [MhTubeRecognizeWidget] — one tap into the recognize screen.
 *
 * Now playing / turntable (a playing session to control), playlist (a
 * configuration screen), on repeat, your week and downloads are Flow's
 * other widgets and land with their own pieces — not faked here.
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

/** What a Tube widget tap asked for, held until the UI can honour it. */
sealed interface TubeWidgetRequest {
    data class Destination(val dest: TubeWidgetDestination) : TubeWidgetRequest
    data class Video(val videoId: String, val title: String) : TubeWidgetRequest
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
