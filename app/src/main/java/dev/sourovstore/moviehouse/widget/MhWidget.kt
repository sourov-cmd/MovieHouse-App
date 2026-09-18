package dev.sourovstore.moviehouse.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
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

    companion object {
        /** Shared with the download notification's intent, which uses the same extra. */
        const val EXTRA_OPEN = "mh_open"
        const val OPEN_HOME = "widget_home"
        const val OPEN_SEARCH = "widget_search"
        const val OPEN_CLIPS = "widget_clips"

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

        internal fun build(context: Context): RemoteViews =
            RemoteViews(context.packageName, R.layout.mh_widget).apply {
                setOnClickPendingIntent(R.id.mh_widget_root, open(context, OPEN_HOME, 1))
                setOnClickPendingIntent(R.id.mh_widget_search, open(context, OPEN_SEARCH, 2))
                setOnClickPendingIntent(R.id.mh_widget_clips, open(context, OPEN_CLIPS, 3))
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
}
