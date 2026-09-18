package dev.sourovstore.moviehouse.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.R

/**
 * MovieHouse on the home screen.
 *
 * The owner asked for this on 2026-09-18: the reference app offers its widget the first
 * time the app is opened, and he wants the same offer — “আমাদের ব্রান্ডিং মানে আমাদের মতো
 * করেই”. So the system part is theirs (a pinned app widget, offered once, added by the
 * launcher) and everything drawn is ours: our dark grey, our red, our name.
 *
 * Two pieces, kept apart on purpose:
 *  - this provider, which draws the widget and sends taps into the app;
 *  - [WidgetNav], which is the only thing the UI has to know about, so the decision
 *    “what did this tap mean” is a pure function ([destinationFor]) that is tested.
 */
class MhWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, build(context))
    }

    /** The refresh arrow in the corner of the widget, as in the owner's own mock. */
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refreshAll(context)
    }

    companion object {
        /** Shared with the download notification's intent, which uses the same extra. */
        const val EXTRA_OPEN = "mh_open"
        const val OPEN_HOME = "widget_home"
        const val OPEN_SEARCH = "widget_search"
        const val OPEN_CLIPS = "widget_clips"
        /** A poster was tapped: `mh_open_title` carries `type:id`. */
        const val EXTRA_TITLE = "mh_open_title"
        internal const val ACTION_REFRESH = "dev.sourovstore.moviehouse.WIDGET_REFRESH"

        /**
         * Which title a poster tap asks for, or null when the extra is not one.
         *
         * Pure, and deliberately strict: the widget is the one part of the app a stranger's
         * launcher can send an intent to, so a value that is not exactly `type:id` with a
         * type we serve is ignored rather than followed.
         */
        fun titleFor(extra: String?): Pair<String, Int>? {
            val parts = extra?.split(":") ?: return null
            if (parts.size != 2) return null
            val type = parts[0].trim().lowercase()
            if (type != "movie" && type != "tv") return null
            val id = parts[1].trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
            return type to id
        }

        /**
         * Which tab a widget tap asks for, or null when the intent is not from the widget.
         * Pure, so the widget's wiring is checked without a launcher (`OwnerRound129Test`).
         */
        fun destinationFor(extra: String?): String? = when (extra) {
            OPEN_HOME -> "home"
            OPEN_SEARCH -> "search"
            OPEN_CLIPS -> "clips"
            else -> null
        }

        /**
         * Whether this launcher will let the app ask for the widget to be pinned. Android 8
         * and up, and only when the launcher says it supports it — Samsung's One UI and the
         * Pixel launcher do, a few OEM launchers do not, and offering a button that cannot
         * work is worse than not offering it.
         */
        fun canPin(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            return runCatching {
                AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
            }.getOrDefault(false)
        }

        /** Ask the launcher to add the widget. False when it refused or is too old for it. */
        fun requestPin(context: Context): Boolean {
            if (!canPin(context)) return false
            return runCatching {
                AppWidgetManager.getInstance(context).requestPinAppWidget(
                    ComponentName(context, MhWidget::class.java), null, null,
                )
            }.getOrDefault(false)
        }

        /** Redraw every widget of ours that is already on a home screen. */
        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, MhWidget::class.java))
                for (id in ids) manager.updateAppWidget(id, build(context))
            }
        }

        private fun open(context: Context, what: String, request: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_OPEN, what)
            }
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(context, request, intent, flags)
        }

        /** A tap on a poster: the same title's page the app itself would open. */
        private fun openTitle(context: Context, type: String, id: Int, request: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_TITLE, "$type:$id")
                // A unique data URI, or the launcher hands every poster the same intent.
                data = android.net.Uri.parse("moviehouse://title/$type/$id")
            }
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getActivity(context, request, intent, flags)
        }

        private fun refresh(context: Context): PendingIntent {
            val intent = Intent(context, MhWidget::class.java).setAction(ACTION_REFRESH)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, 9, intent, flags)
        }

        private val tileIds = listOf(R.id.mh_tile_0, R.id.mh_tile_1, R.id.mh_tile_2, R.id.mh_tile_3)
        private val tileArt = listOf(
            R.id.mh_tile_0_img, R.id.mh_tile_1_img, R.id.mh_tile_2_img, R.id.mh_tile_3_img,
        )
        private val tileName = listOf(
            R.id.mh_tile_0_name, R.id.mh_tile_1_name, R.id.mh_tile_2_name, R.id.mh_tile_3_name,
        )

        /**
         * The widget as the owner drew it (2026-09-18): our mark, a search line, a refresh
         * arrow, and four real posters with their names under them. Before the app has ever
         * loaded home there are no posters to draw, and the two pills stand in for them
         * rather than four empty grey boxes.
         */
        internal fun build(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.mh_widget).apply {
                setOnClickPendingIntent(R.id.mh_widget_root, open(context, OPEN_HOME, 1))
                setOnClickPendingIntent(R.id.mh_widget_search, open(context, OPEN_SEARCH, 2))
                setOnClickPendingIntent(R.id.mh_widget_clips, open(context, OPEN_CLIPS, 3))
                setOnClickPendingIntent(R.id.mh_widget_open, open(context, OPEN_HOME, 4))
                setOnClickPendingIntent(R.id.mh_widget_refresh, refresh(context))

                val tiles = runCatching { WidgetTiles.load(context) }.getOrDefault(emptyList())
                setViewVisibility(R.id.mh_widget_tiles, if (tiles.isEmpty()) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.mh_widget_pills, if (tiles.isEmpty()) View.VISIBLE else View.GONE)
                for (i in tileIds.indices) {
                    val tile = tiles.getOrNull(i)
                    if (tile == null) {
                        setViewVisibility(tileIds[i], View.GONE)
                        continue
                    }
                    setViewVisibility(tileIds[i], View.VISIBLE)
                    setTextViewText(tileName[i], tile.title)
                    runCatching {
                        android.graphics.BitmapFactory.decodeFile(tile.file)
                    }.getOrNull()?.let { setImageViewBitmap(tileArt[i], it) }
                    setOnClickPendingIntent(
                        tileIds[i], openTitle(context, tile.type, tile.id, 20 + i),
                    )
                }
            }
    }
}

/**
 * Where a widget tap wants to go, held for exactly as long as it takes the UI to read it.
 * Set from the activity's intent, consumed once and put back to null, so coming back to the
 * app later never drags the viewer somewhere they did not just tap.
 */
object WidgetNav {
    var open by mutableStateOf<String?>(null)
    /** A poster tap: the title's own page, as `type` to `id`. Consumed once, then null. */
    var title by mutableStateOf<Pair<String, Int>?>(null)
}
