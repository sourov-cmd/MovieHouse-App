package dev.sourovstore.moviehouse.ui.live

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import dev.sourovstore.moviehouse.data.liveServers
import java.lang.ref.WeakReference

/**
 * THE LIVE PLAYER'S HOME IS THE APP ROOT (owner, 2026-11-23)
 * =====================================================================
 * His 1.2.62 test, in his words: the Live mini window is a different kind from
 * the Movie/Series one — it died the moment he left the hub for the main Home,
 * because the player was composed INSIDE the hub (TV) or as a nav-stack page
 * (Sports), so leaving the page unmounted it and the match was gone.
 *
 * The film player solved this long ago by living at the root ([PlaybackHost]):
 * the page asks the host to play, and the host — composed once, above the nav
 * stack, in MainActivity — owns the player until it is closed. Live now works
 * the same way. Every door leads here: the hub's event cards and TV grid, the
 * Home live rail, and share links (Screen.LiveWatch redirects into this host).
 *
 * What this buys, concretely:
 *  - shrink to the mini window, walk anywhere in the app — Home included —
 *    and the match plays on, because nothing about the player belongs to the
 *    page that opened it;
 *  - the hub underneath keeps its own state (tab, source, category, scroll),
 *    since it is never unmounted by the player opening over it;
 *  - Home (the phone's button) floats the match into the system window
 *    through the same Frontmost registration the player already makes —
 *    MainActivity's onUserLeaveHint asks for it from here too.
 */
sealed interface LiveTarget {
    data class Sports(
        val links: String,
        val title: String,
        val sub: String,
        val logo: String?,
        val startUtc: Long,
        val endUtc: Long,
    ) : LiveTarget

    data class Tv(val target: TvPlayTarget) : LiveTarget
}

object LiveHost {
    var target by mutableStateOf<LiveTarget?>(null)
        private set

    // THE PLAYER IS ITS OWN ACTIVITY NOW (owner, 2026-11-24 — the PiP
    // round): like the film watch page (WatchActivity, 1.2.34), the Live
    // player lives in LiveActivity, in its own task, and Back / Home float
    // THAT activity into the platform's window — the same window inside
    // the app and outside it, because there is only the one activity with
    // the picture. The drawn mini survives only where no platform window
    // can run. This host stays the in-process door: it holds the target
    // and the one activity showing it.
    private var activityRef: WeakReference<LiveActivity>? = null

    internal fun register(a: LiveActivity) {
        activityRef = WeakReference(a)
    }

    internal fun unregister(a: LiveActivity) {
        if (activityRef?.get() === a) activityRef = null
    }

    internal fun activityAlive(): LiveActivity? =
        activityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    private fun present(context: Context) {
        // A LIVE START CLOSES A FLOATING FILM WINDOW (owner, 2026-11-26,
        // his 1.2.70 test): mutual pause stopped the film's SOUND but
        // left its window floating over the match — two windows at once.
        // His rule, the big platforms' rule, and this app's own film
        // rule at Watch.open are one: a new playback replaces the
        // window. The watch page is told the same way a new film tells
        // it — quietly, and only when it really is floating; a film
        // merely paused in its page keeps its place, as agreed.
        dev.sourovstore.moviehouse.ui.player.Watch.floating()?.finishQuietly()
        dev.sourovstore.moviehouse.ui.player.WatchWindow.requestClose()
        val alive = activityAlive()
        if (alive === context) return // the player itself asked (a TV pick)
        val intent = Intent(context, LiveActivity::class.java)
        if (alive != null) {
            // One player activity, ever: bring its task forward — the new
            // target is state, and it recomposes onto it.
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * The app's own task (home) brought to the front, UNDER a window that
     * is floating — the film watch page's own step (Watch.homeToFront),
     * taken for Live after the owner's 1.2.67 test: Back from the player
     * is "into the app", not "out of it". A page last expanded from a
     * window over the launcher has the LAUNCHER under it, not home, so
     * without this step the next Back / PiP-icon float lands outside the
     * app and the in-app behaviour never comes back. Home's own float
     * does NOT call this — over the launcher is where Home belongs.
     */
    internal fun homeToFront(context: Context) {
        val moved = runCatching {
            val am = context.getSystemService(ActivityManager::class.java) ?: return@runCatching false
            val task = am.appTasks.firstOrNull {
                val info = runCatching { it.taskInfo }.getOrNull() ?: return@firstOrNull false
                val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.baseActivity else info.baseIntent.component
                base?.className == dev.sourovstore.moviehouse.MainActivity::class.java.name
            } ?: return@runCatching false
            task.moveToFront()
            true
        }.getOrDefault(false)
        if (!moved) runCatching {
            context.startActivity(
                Intent(context, dev.sourovstore.moviehouse.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openSports(context: Context, links: String, title: String, sub: String, logo: String?, startUtc: Long, endUtc: Long) {
        target = LiveTarget.Sports(links, title, sub, logo, startUtc, endUtc)
        present(context)
    }

    fun openTv(context: Context, t: TvPlayTarget) {
        target = LiveTarget.Tv(t)
        present(context)
    }

    fun close() {
        target = null
    }
}

/** The player itself, composed once at the app root by MainActivity. */
@Composable
fun LiveHostPlayer(topInset: Dp, bottomInset: Dp) {
    val context = LocalContext.current
    when (val t = LiveHost.target) {
        null -> Unit
        is LiveTarget.Sports -> {
            LivePlayerScreen(
                links = t.links,
                title = t.title,
                sub = t.sub,
                logo = t.logo,
                startUtc = t.startUtc,
                endUtc = t.endUtc,
                topInset = topInset,
                bottomInset = bottomInset,
                onBack = { LiveHost.close() },
            )
        }
        is LiveTarget.Tv -> {
            val target = t.target
            LivePlayerScreen(
                links = "tv:" + target.sourceLabel + ":" + target.channel.sid,
                title = target.channel.name,
                sub = target.sourceLabel,
                logo = target.channel.logo,
                startUtc = 0,
                endUtc = 0,
                topInset = topInset,
                bottomInset = bottomInset,
                onBack = { LiveHost.close() },
                presetServers = target.channel.liveServers(),
                tvChannels = target.siblings,
                tvCurrentSid = target.channel.sid,
                tvSourceLabel = target.sourceLabel,
                tvCatNames = target.catNames,
                onTvPick = { LiveHost.openTv(context, it) },
            )
        }
    }
}
