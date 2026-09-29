package dev.sourovstore.moviehouse.ui.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import android.os.Bundle
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.collect.ImmutableList
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.Settings

/**
 * BACKGROUND PLAY THAT SHOWS ITSELF (owner, 2026-09-29)
 * =============================================================================
 * *"আমাদের মনে হয় App থেকে বেড়িয়ে গেলেও YouTube Premium এর মতো সাউন্ড শোনা যায় … এইক্ষেত্রে
 * নোটিফিকেশনে Play, Pause, Previous Video, Next Video, ১০ সেকেন্ড করে কাটাকাটি করে শোনা,
 * Progress বার টেনে কাটাকাটি করে শোনা মানে YouTube premium এর মতো একটা নোটিফিকেশন Panel থাকা
 * উচিৎ … এটা ছাড়া Background এ সাউন্ড চালালে মনে হয় ইউজারা বিভ্রান্ত হবে"*.
 *
 * Measured in 1.2.35 before this file: Settings → "Background play" was written to disk
 * and read by NOTHING. Leaving the app paused the film (WatchActivity.onStop →
 * PlaybackHost.pauseForBackground) unless the page floated into picture-in-picture, so
 * there was no background audio at all — and no media notification either.
 *
 * Now, with the switch ON (it stays OFF by default, exactly as before for everybody who
 * never touched it):
 *  • Home, the power button or another app no longer pause the film — the sound goes on,
 *    the way YouTube Premium does it, and the picture-in-picture window still comes first
 *    when that is on;
 *  • while it plays there is a media notification and lock-screen player (Android's own,
 *    through a Media3 [MediaSession] on the one [PlaybackHost] player): Play/Pause, −10 s,
 *    +10 s, the previous and next episode of a series, and a progress bar that can be
 *    dragged to any point; the title and poster are the film's own;
 *  • a tap on it brings the watch page back; the close cross of the floating window, or
 *    swiping the app away from Recents, ends the film and the notification with it.
 * With the switch OFF none of this exists: no session, no service, no notification.
 */
@OptIn(UnstableApi::class)
object BackgroundPlay {

    /** Whether leaving the app should keep the film going. */
    fun keepsPlaying(): Boolean = Settings.background

    /** A film started on the host while the switch is on: the service (and so the notification) comes up. */
    fun onHostPlaying(context: Context) {
        if (!Settings.background) return
        if (PlaybackService.running) return
        runCatching {
            context.startService(Intent(context.applicationContext, PlaybackService::class.java))
        }.onFailure { Perf.mark("bg.start failed ${it.javaClass.simpleName}") }
    }

    /** The film is over (closed, or the switch turned off): no notification is left behind. */
    fun stop(context: Context) {
        PlaybackService.instance?.shutDown()
            ?: runCatching { context.stopService(Intent(context.applicationContext, PlaybackService::class.java)) }
    }

    fun onSwitch(context: Context, on: Boolean) {
        if (!on) { stop(context); return }
        if (PlaybackHost.live && PlaybackHost.exoOrNull()?.isPlaying == true) onHostPlaying(context)
    }
}

/**
 * Which episodes are either side of the one playing, as the watch page knows them.
 * The page writes it down whenever it changes; the notification's Previous / Next read it.
 */
object MediaNav {
    private data class Spot(val type: String, val id: Int, val season: Int, val episode: Int, val episodes: Int)
    @Volatile private var spot: Spot? = null
    /** Every season of the title with its episode count, so the last episode can lead on. */
    @Volatile private var seasons: Map<Int, Int> = emptyMap()
    /** The page's own season + episode chips, so it is on the new episode when the viewer comes back. */
    @Volatile private var follow: ((Int, Int) -> Unit)? = null

    fun set(
        type: String, id: Int, season: Int?, episode: Int?, episodes: Int,
        allSeasons: Map<Int, Int> = emptyMap(), onPick: (season: Int, episode: Int) -> Unit,
    ) {
        spot = if (type == "tv" && season != null && episode != null && episodes > 0)
            Spot(type, id, season, episode, episodes) else null
        seasons = allSeasons
        follow = onPick
        PlaybackService.instance?.refreshCommands()
    }

    private fun here(): Spot? {
        val t = PlaybackHost.target ?: return null
        val s = spot ?: return null
        return s.takeIf { t.type == s.type && t.id == s.id && t.season == s.season && t.episode == s.episode }
    }

    /** Where "next" leads from [s]: the next episode, else episode 1 of the next season. */
    internal fun nextOf(season: Int, episode: Int, episodes: Int, all: Map<Int, Int>): Pair<Int, Int>? {
        if (episode < episodes) return season to episode + 1
        val ns = all.keys.filter { it > season && (all[it] ?: 0) > 0 }.minOrNull() ?: return null
        return ns to 1
    }

    fun next(): Pair<Int, Int>? = here()?.let { nextOf(it.season, it.episode, it.episodes, seasons) }
    fun hasNext(): Boolean = next() != null
    fun hasPrevious(): Boolean = here()?.let { it.episode > 1 } == true

    fun go(context: Context, delta: Int): Boolean {
        val s = here() ?: return false
        val (sn, e) = if (delta > 0) next() ?: return false else s.season to s.episode - 1
        if (e < 1) return false
        val t = PlaybackHost.target ?: return false
        Perf.mark("bg.nav S${s.season}E${s.episode} -> S${sn}E$e")
        spot = s.copy(season = sn, episode = e, episodes = if (sn == s.season) s.episodes else (seasons[sn] ?: 1))
        runCatching { follow?.invoke(sn, e) }
        PlaybackHost.open(context.applicationContext, t.copy(season = sn, episode = e, runtimeMin = null))
        PlaybackService.instance?.refreshCommands()
        return true
    }
}

/**
 * The player the session sees: the host's own ExoPlayer, with the film's title and poster,
 * Previous / Next meaning episodes (and "back to the start" when there is no earlier one),
 * and the seek buttons fixed at ten seconds.
 */
@OptIn(UnstableApi::class)
internal class HostSessionPlayer(private val context: Context, p: ExoPlayer) : ForwardingPlayer(p) {

    override fun getAvailableCommands(): Player.Commands {
        val b = super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_BACK).add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
        if (MediaNav.hasNext()) b.add(Player.COMMAND_SEEK_TO_NEXT) else b.remove(Player.COMMAND_SEEK_TO_NEXT)
        return b.build()
    }

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun seekToNext() { if (!MediaNav.go(context, +1)) Unit }
    override fun seekToNextMediaItem() = seekToNext()
    override fun seekToPrevious() {
        if (currentPosition > 3_000 || !MediaNav.go(context, -1)) seekTo(0)
    }
    override fun seekToPreviousMediaItem() = seekToPrevious()
    override fun seekBack() = seekTo((currentPosition - 10_000).coerceAtLeast(0))
    override fun seekForward() {
        val d = duration
        val to = currentPosition + 10_000
        seekTo(if (d != C.TIME_UNSET && d > 0) to.coerceAtMost(d - 1_000) else to)
    }
    override fun getSeekBackIncrement(): Long = 10_000
    override fun getSeekForwardIncrement(): Long = 10_000

    override fun getMediaMetadata(): MediaMetadata {
        val t = PlaybackHost.target
        val title = t?.titleHint?.takeIf { it.isNotBlank() } ?: "MovieHouse"
        val sub = if (t?.type == "tv" && t.season != null && t.episode != null) "S${t.season} · E${t.episode}" else "MovieHouse"
        return MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist(sub)
            .setSubtitle(sub)
            .apply { t?.poster?.takeIf { it.startsWith("http") }?.let { setArtworkUri(android.net.Uri.parse(it)) } }
            .setMediaType(if (t?.type == "tv") MediaMetadata.MEDIA_TYPE_TV_SHOW else MediaMetadata.MEDIA_TYPE_MOVIE)
            .build()
    }
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    companion object {
        @Volatile var instance: PlaybackService? = null
            private set
        @Volatile var running = false
            private set
    }

    private var session: MediaSession? = null

    /*
     * ±10 s AS CUSTOM COMMANDS. The phone's own media panel (Android 13+) draws only
     * play/pause, previous/next and the session's CUSTOM actions; a button that is just a
     * player command (seek back/forward) never reaches it — measured on the lab emulator:
     * `custom actions=[]` and no ±10 on the panel. As custom session commands they show on
     * the panel, the lock screen and older phones' notification alike.
     */
    private val cmdBack = SessionCommand(ACTION_BACK_10, Bundle.EMPTY)
    private val cmdFwd = SessionCommand(ACTION_FWD_10, Bundle.EMPTY)

    /*
     * WHERE THE BUTTONS SIT. The phone's panel draws [back slot] [play/pause] [forward slot]
     * and then the overflow buttons; media3 hands the platform only the BACK, FORWARD and
     * OVERFLOW slots (CommandButton.getCustomLayoutFromMediaButtonPreferences — *_SECONDARY
     * never reaches it). So a film reads [-10] [play] [+10]; an episode keeps previous /
     * next episode either side of play, with -10 / +10 beside them.
     */
    private fun buttons(): ImmutableList<CommandButton> {
        val episodes = MediaNav.hasNext() || MediaNav.hasPrevious()
        val back = if (episodes) intArrayOf(CommandButton.SLOT_OVERFLOW)
            else intArrayOf(CommandButton.SLOT_BACK, CommandButton.SLOT_OVERFLOW)
        val fwd = if (episodes) intArrayOf(CommandButton.SLOT_OVERFLOW)
            else intArrayOf(CommandButton.SLOT_FORWARD, CommandButton.SLOT_OVERFLOW)
        return ImmutableList.of(
            CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
                .setSessionCommand(cmdBack)
                .setDisplayName("Back 10 seconds")
                .setSlots(*back)
                .build(),
            CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
                .setSessionCommand(cmdFwd)
                .setDisplayName("Forward 10 seconds")
                .setSlots(*fwd)
                .build(),
        )
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(cmdBack).add(cmdFwd).build()
                )
                .setMediaButtonPreferences(buttons())
                .build()

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_BACK_10 -> session.player.seekBack()
                ACTION_FWD_10 -> session.player.seekForward()
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        running = true
        val exo = PlaybackHost.player(applicationContext)
        val open = PendingIntent.getActivity(
            this, 7401,
            Intent(this, PlayerReturnActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, HostSessionPlayer(applicationContext, exo))
            .setId("mh-host")
            .setSessionActivity(open)
            .setCallback(callback)
            .setMediaButtonPreferences(buttons())
            .build()
        // A session built inside the service must be handed to it: that is what makes the
        // service post the media notification and go foreground while the film plays.
        session?.let { addSession(it) }
        Perf.mark("bg.session up")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Episode buttons follow the page (MediaNav): the session is told the player's commands changed. */
    fun refreshCommands() {
        val s = session ?: return
        runCatching {
            android.os.Handler(mainLooper).post {
                runCatching {
                    s.mediaNotificationControllerInfo?.let { c ->
                        s.setAvailableCommands(
                            c,
                            MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                                .add(cmdBack).add(cmdFwd).build(),
                            s.player.availableCommands,
                        )
                    }
                    s.setMediaButtonPreferences(buttons())
                }
            }
        }
    }

    /** Swiped away from Recents: the film ends, like closing its window. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // A floating window is still a watch page on screen; anything else is the viewer
        // closing the app, and the film goes with it.
        if (Watch.alive().isEmpty()) {
            runCatching { PlaybackHost.close() }
            shutDown()
        }
        super.onTaskRemoved(rootIntent)
    }

    fun shutDown() {
        Perf.mark("bg.session down")
        session?.let { runCatching { it.release() } }
        session = null
        running = false
        instance = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        session?.let { runCatching { it.release() } }
        session = null
        running = false
        instance = null
        super.onDestroy()
    }
}

/**
 * THE NOTIFICATION'S TAP (lab, 2026-09-29). It used to open MainActivity, which is almost
 * always alive already: the launch was "delivered to top" (no new window), so the phone left
 * its notification shade open over the watch page it had just brought forward. This step is
 * a new, invisible window — the shade closes as for any app launch — and it hands over to
 * the right page at once: the watch page that holds the film (floating or not), else that
 * title's page opened afresh on the same stream, else the app.
 */
class PlayerReturnActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val page = Watch.alive().lastOrNull()
        val t = PlaybackHost.target
        when {
            page != null && Watch.expand(this, page) -> Perf.mark("bg.return -> page")
            t != null && PlaybackHost.offlineId == null -> {
                val card = t.mbId?.let { mb ->
                    dev.sourovstore.moviehouse.data.Card(id = t.id, type = t.type, title = t.titleHint, poster = t.poster, mbId = mb)
                }
                Perf.mark("bg.return -> reopen ${t.type}/${t.id}")
                Watch.open(this, dev.sourovstore.moviehouse.ui.nav.Screen.Detail(t.type, t.id, card))
            }
            else -> {
                Perf.mark("bg.return -> app")
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .putExtra(EXTRA_FROM_PLAYER, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        }
        finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}

/** On the notification's own intent: the watch page, not the home page, comes forward. */
const val EXTRA_FROM_PLAYER = "dev.sourovstore.moviehouse.FROM_PLAYER"
private const val ACTION_BACK_10 = "mh.back10"
private const val ACTION_FWD_10 = "mh.fwd10"
