package dev.sourovstore.moviehouse.ui.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import dev.sourovstore.moviehouse.data.liveServers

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

    fun openSports(links: String, title: String, sub: String, logo: String?, startUtc: Long, endUtc: Long) {
        target = LiveTarget.Sports(links, title, sub, logo, startUtc, endUtc)
    }

    fun openTv(t: TvPlayTarget) {
        target = LiveTarget.Tv(t)
    }

    fun close() {
        target = null
    }
}

/** The player itself, composed once at the app root by MainActivity. */
@Composable
fun LiveHostPlayer(topInset: Dp, bottomInset: Dp) {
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
                onTvPick = { LiveHost.openTv(it) },
            )
        }
    }
}
