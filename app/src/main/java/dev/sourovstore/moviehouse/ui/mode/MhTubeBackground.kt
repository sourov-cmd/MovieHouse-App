package dev.sourovstore.moviehouse.ui.mode

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.TubeLyricLine
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.widget.TubeWidgets

/**
 * MH TUBE — BACKGROUND PLAY (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * The playing page's own player, shown to the phone as a Media3 session
 * while the viewer's Background play switch is on — the same shape the
 * MovieHouse film uses (ui/player/BackgroundPlay), on this mode's separate
 * players: a media notification and lock-screen player with Play/Pause,
 * -10 s, +10 s and a progress bar that can be dragged, the item's own
 * title, channel or artist, and poster. A tap brings the app forward
 * again, to the page that is still holding the item. The watch page
 * landed first (night queue 1); the Music mini player and the Shorts reel
 * register here too (2026-12-11), so a song or a short keeps playing —
 * with the same notification — when the viewer leaves the app or locks
 * the screen. A song also hands over its queue's next/previous, so the
 * notification can walk the list the song was tapped in.
 *
 * The page registers its player here while it shows and takes it back when
 * it goes, so leaving the page ends the session with the player. Only one
 * player is registered at a time: a Shorts swipe registers the new page's
 * player over the old one's, and the service rebinds its session to it.
 * With the switch off none of this exists: no session, no service, no
 * notification, and the playing page pauses when the app leaves the
 * screen (unless the picture is floating in PiP, which is its own
 * window).
 *
 * While the service runs it also hears the screen going off: with the
 * Lock screen player switch on and a video playing, it asks for the
 * whole-screen lock player ([MhTubeLockScreenActivity]) so waking the
 * phone shows that instead of a bare keyguard. The phone may refuse a
 * background activity start; then the media notification's lock-screen
 * player is what shows, exactly as before this screen existed.
 */
/**
 * Which queue-walk buttons a song's session may offer, kept pure so it
 * can be tested: next only while there is a next song (or repeat-all to
 * wrap to), previous always — at the head of the list it restarts the
 * song, like the full player's own button. While the loaded song is not
 * the host's current one (the next song is still loading), neither is
 * offered, so a notification tap cannot skip past the loading song.
 */
internal data class TubeSessionWalk(val next: Boolean, val previous: Boolean)

internal fun tubeMusicSessionWalk(
    loadedIsCurrent: Boolean,
    hasNext: Boolean,
    repeatAll: Boolean,
): TubeSessionWalk =
    if (!loadedIsCurrent) TubeSessionWalk(next = false, previous = false)
    else TubeSessionWalk(next = hasNext || repeatAll, previous = true)

@OptIn(UnstableApi::class)
object TubeBackgroundPlay {

    /**
     * What the session shows for the item now playing — a watch-page
     * video, a song ([isMusic], [channelName] carries the artist), or a
     * short. [onNext]/[onPrevious] are a song queue's walk, handed over
     * only while that walk has somewhere to go; without them the session
     * offers no next/previous at all, as the watch page always has.
     * A song also hands over its synced lyrics ([lyricLines], from its
     * own caption track — the same lines the full player shows) so the
     * lock screen player can show the line being sung;
     * [lyricsLoading] tells "still fetching" from "this song has none".
     * Videos and shorts hand over neither, so no lyric is ever shown
     * for them. [isShort] only names the item honestly on the
     * now-playing widget; the session treats it as a video either way.
     */
    data class NowPlaying(
        val videoId: String,
        val title: String,
        val channelName: String,
        val posterUrl: String?,
        val isMusic: Boolean = false,
        val isShort: Boolean = false,
        val onNext: (() -> Unit)? = null,
        val onPrevious: (() -> Unit)? = null,
        val lyricLines: List<TubeLyricLine> = emptyList(),
        val lyricsLoading: Boolean = false,
    )

    @Volatile
    var player: ExoPlayer? = null
        private set

    @Volatile
    var nowPlaying: NowPlaying? = null
        private set

    /**
     * The now-playing and turntable widgets read this registration, so it redraws when
     * the item or its playing state changes — a pause from the
     * notification must not leave a Pause button standing on the home
     * screen. One listener, moved to whichever player is registered;
     * [appContext] is the application context, held for the redraw only.
     */
    private var watched: ExoPlayer? = null
    private var appContext: Context? = null
    private val widgetListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            appContext?.let { TubeWidgets.refreshPlayback(it) }
            TubeWellbeing.onPlaybackChanged()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            appContext?.let { TubeWidgets.refreshPlayback(it) }
        }
    }

    /**
     * The playing page is showing this player; the session may come up.
     * Registering over another page's player (a Shorts swipe, a song after
     * a video) replaces it — the old page's later unregister then finds a
     * different player registered and leaves the session alone.
     */
    fun register(context: Context, exo: ExoPlayer, now: NowPlaying) {
        player = exo
        nowPlaying = now
        appContext = context.applicationContext
        if (watched !== exo) {
            watched?.removeListener(widgetListener)
            exo.addListener(widgetListener)
            watched = exo
        }
        TubeWidgets.refreshPlayback(context)
        TubeWellbeing.onPlaybackChanged()
        if (TubeSettingsStore.backgroundPlay && exo.isPlaying) start(context)
    }

    /** The playing page is gone: no session is left behind its player. */
    fun unregister(context: Context, exo: ExoPlayer) {
        if (player !== exo) return
        player = null
        nowPlaying = null
        if (watched === exo) {
            exo.removeListener(widgetListener)
            watched = null
        }
        TubeWidgets.refreshPlayback(context)
        TubeWellbeing.onPlaybackChanged()
        stop(context)
    }

    /** Play started (or the switch was turned on) while the page shows. */
    fun onPlaying(context: Context) {
        if (!TubeSettingsStore.backgroundPlay) return
        if (player == null) return
        start(context)
    }

    /** The switch was turned off: the notification goes with it. */
    fun onSwitchOff(context: Context) = stop(context)

    private fun start(context: Context) {
        // Already up: hand it the player now registered. The session was
        // built around one player, so a different one (the next short's,
        // a song's after a video's) needs the session rebuilt around it;
        // the same one only needs its notification re-read, which is how
        // a new song's title replaces the last one's.
        TubePlaybackService.instance?.let {
            it.rebind()
            return
        }
        runCatching {
            context.startService(
                Intent(context.applicationContext, TubePlaybackService::class.java)
            )
        }.onFailure { Perf.mark("tube.bg.start failed ${it.javaClass.simpleName}") }
    }

    private fun stop(context: Context) {
        TubePlaybackService.instance?.shutDown()
            ?: runCatching {
                context.stopService(
                    Intent(context.applicationContext, TubePlaybackService::class.java)
                )
            }
    }
}

/**
 * The player the session sees: the playing page's own ExoPlayer, with the
 * item's title/channel-or-artist/poster and the seek buttons fixed at ten
 * seconds. Previous/next exist only while a song queue hands them over —
 * a Tube video's or short's "next" is a row or a swipe the viewer picks,
 * not an order, so none is pretended at for those.
 */
@OptIn(UnstableApi::class)
internal class TubeSessionPlayer(p: ExoPlayer) : ForwardingPlayer(p) {

    override fun getAvailableCommands(): Player.Commands {
        val now = TubeBackgroundPlay.nowPlaying
        return super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .apply {
                if (now?.onNext != null) {
                    add(Player.COMMAND_SEEK_TO_NEXT)
                    add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                } else {
                    remove(Player.COMMAND_SEEK_TO_NEXT)
                    remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                }
                if (now?.onPrevious != null) {
                    add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                } else {
                    remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                    remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                }
            }
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean =
        availableCommands.contains(command)

    // The queue walk itself lives in the mini player that registered it;
    // the session only passes the tap along, on the player's own thread.
    override fun seekToNext() {
        TubeBackgroundPlay.nowPlaying?.onNext?.invoke()
    }

    override fun seekToNextMediaItem() = seekToNext()

    override fun seekToPrevious() {
        TubeBackgroundPlay.nowPlaying?.onPrevious?.invoke()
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
        val now = TubeBackgroundPlay.nowPlaying
        val title = now?.title?.takeIf { it.isNotBlank() } ?: "MH Tube"
        val sub = now?.channelName?.takeIf { it.isNotBlank() } ?: "MH Tube"
        return MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist(sub)
            .setSubtitle(sub)
            .apply {
                now?.posterUrl?.takeIf { it.startsWith("http") }
                    ?.let { setArtworkUri(android.net.Uri.parse(it)) }
            }
            .setMediaType(
                if (now?.isMusic == true) MediaMetadata.MEDIA_TYPE_MUSIC
                else MediaMetadata.MEDIA_TYPE_VIDEO
            )
            .build()
    }
}

@OptIn(UnstableApi::class)
class TubePlaybackService : MediaSessionService() {
    companion object {
        @Volatile
        var instance: TubePlaybackService? = null
            private set

        @Volatile
        var running = false
            private set
    }

    private var session: MediaSession? = null

    /** The player the live session was built around, for [rebind]. */
    private var boundPlayer: ExoPlayer? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_OFF) return
            val exo = TubeBackgroundPlay.player
            if (!tubeLockScreenShouldShow(
                    backgroundPlay = TubeSettingsStore.backgroundPlay,
                    lockScreenPlayer = TubeSettingsStore.lockScreenPlayer,
                    hasPlayer = exo != null,
                    isPlaying = exo?.isPlaying == true,
                )
            ) return
            runCatching {
                startActivity(
                    Intent(this@TubePlaybackService, MhTubeLockScreenActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP,
                        )
                )
            }.onFailure {
                Perf.mark("tube.lock.start failed ${it.javaClass.simpleName}")
            }
        }
    }

    // +-10 s as custom commands, for the same reason as the film's
    // session: the phone's media panel draws only play/pause,
    // previous/next and the session's custom actions.
    private val cmdBack = SessionCommand(ACTION_TUBE_BACK_10, Bundle.EMPTY)
    private val cmdFwd = SessionCommand(ACTION_TUBE_FWD_10, Bundle.EMPTY)

    private fun buttons(): ImmutableList<CommandButton> = ImmutableList.of(
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
            .setSessionCommand(cmdBack)
            .setDisplayName("Back 10 seconds")
            .setSlots(CommandButton.SLOT_BACK, CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
            .setSessionCommand(cmdFwd)
            .setDisplayName("Forward 10 seconds")
            .setSlots(CommandButton.SLOT_FORWARD, CommandButton.SLOT_OVERFLOW)
            .build(),
    )

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(cmdBack).add(cmdFwd).build()
                )
                .setMediaButtonPreferences(buttons())
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TUBE_BACK_10 -> session.player.seekBack()
                ACTION_TUBE_FWD_10 -> session.player.seekForward()
                else -> return Futures.immediateFuture(
                    SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED)
                )
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /** One session around [exo], handed to the service (see [rebind]). */
    private fun buildSession(exo: ExoPlayer): MediaSession {
        val open = PendingIntent.getActivity(
            this, 7402,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return MediaSession.Builder(this, TubeSessionPlayer(exo))
            .setId("mh-tube")
            .setSessionActivity(open)
            .setCallback(callback)
            .setMediaButtonPreferences(buttons())
            .build()
            .also {
                // A session built inside the service must be handed to
                // it: that is what makes the service post the media
                // notification and go foreground while the item plays.
                addSession(it)
                boundPlayer = exo
            }
    }

    /**
     * The registered player changed under a running service — a Shorts
     * swipe, or a song after a video, while the notification was already
     * up. The session wraps one player for its whole life, so it is
     * rebuilt around the new one; the same player (the next song on the
     * mini player's one player) only needs the notification re-read.
     */
    fun rebind() {
        val exo = TubeBackgroundPlay.player ?: return
        val live = session
        if (live != null && boundPlayer === exo) {
            runCatching { onUpdateNotification(live) }
            return
        }
        if (live != null) {
            runCatching { removeSession(live) }
            runCatching { live.release() }
            session = null
            boundPlayer = null
        }
        instance = this
        running = true
        session = buildSession(exo)
        Perf.mark("tube.bg.session rebound")
    }

    override fun onCreate() {
        super.onCreate()
        val exo = TubeBackgroundPlay.player
        if (exo == null) {
            // Started with nothing registered (a stale start after the
            // page went): there is nothing to show, so do not linger.
            stopSelf()
            return
        }
        instance = this
        running = true
        session = buildSession(exo)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    screenOffReceiver,
                    IntentFilter(Intent.ACTION_SCREEN_OFF),
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            }
        }.onFailure { Perf.mark("tube.lock.receiver failed ${it.javaClass.simpleName}") }
        Perf.mark("tube.bg.session up")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A page can go and the next one start playing before Android
        // destroys this service: the start then lands here, not in
        // onCreate, on a service whose session shutDown already released.
        // Rebuild around the player now registered instead of lingering
        // session-less; with nothing registered there is nothing to show.
        if (session == null) {
            val exo = TubeBackgroundPlay.player
            if (exo == null) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
            instance = this
            running = true
            session = buildSession(exo)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo,
    ): MediaSession? = session

    /** Swiped away from Recents: the item ends, like closing its page. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { TubeBackgroundPlay.player?.pause() }
        shutDown()
        super.onTaskRemoved(rootIntent)
    }

    fun shutDown() {
        Perf.mark("tube.bg.session down")
        session?.let { runCatching { it.release() } }
        session = null
        boundPlayer = null
        running = false
        if (instance === this) instance = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        session?.let { runCatching { it.release() } }
        session = null
        boundPlayer = null
        running = false
        if (instance === this) instance = null
        super.onDestroy()
    }
}

private const val ACTION_TUBE_BACK_10 = "mh.tube.back10"
private const val ACTION_TUBE_FWD_10 = "mh.tube.fwd10"
