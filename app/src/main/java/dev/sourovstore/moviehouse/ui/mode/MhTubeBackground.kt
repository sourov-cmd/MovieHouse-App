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
import dev.sourovstore.moviehouse.data.TubeSettingsStore

/**
 * MH TUBE — BACKGROUND PLAY (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * The watch page's own player, shown to the phone as a Media3 session while
 * the viewer's Background play switch is on — the same shape the MovieHouse
 * film uses (ui/player/BackgroundPlay), on this mode's separate player: a
 * media notification and lock-screen player with Play/Pause, -10 s, +10 s
 * and a progress bar that can be dragged, the video's own title, channel
 * and poster. A tap brings the app forward again, to the watch page that
 * is still holding the video.
 *
 * The page registers its player here while it shows and takes it back when
 * it goes, so leaving the page ends the session with the player. With the
 * switch off none of this exists: no session, no service, no notification,
 * and the watch page pauses when the app leaves the screen (unless the
 * picture is floating in PiP, which is its own window).
 *
 * While the service runs it also hears the screen going off: with the
 * Lock screen player switch on and a video playing, it asks for the
 * whole-screen lock player ([MhTubeLockScreenActivity]) so waking the
 * phone shows that instead of a bare keyguard. The phone may refuse a
 * background activity start; then the media notification's lock-screen
 * player is what shows, exactly as before this screen existed.
 */
@OptIn(UnstableApi::class)
object TubeBackgroundPlay {

    /** What the session shows for the video now on the watch page. */
    data class NowPlaying(
        val videoId: String,
        val title: String,
        val channelName: String,
        val posterUrl: String?,
    )

    @Volatile
    var player: ExoPlayer? = null
        private set

    @Volatile
    var nowPlaying: NowPlaying? = null
        private set

    /** The watch page is showing this player; the session may come up. */
    fun register(context: Context, exo: ExoPlayer, now: NowPlaying) {
        player = exo
        nowPlaying = now
        if (TubeSettingsStore.backgroundPlay && exo.isPlaying) start(context)
    }

    /** The watch page is gone: no session is left behind its player. */
    fun unregister(context: Context, exo: ExoPlayer) {
        if (player !== exo) return
        player = null
        nowPlaying = null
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
        if (TubePlaybackService.running) return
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
 * The player the session sees: the watch page's own ExoPlayer, with the
 * video's title/channel/poster and the seek buttons fixed at ten seconds.
 * No previous/next — a Tube video's "next" is a related row the viewer
 * picks, not an episode order, so none is pretended at.
 */
@OptIn(UnstableApi::class)
internal class TubeSessionPlayer(p: ExoPlayer) : ForwardingPlayer(p) {

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .remove(Player.COMMAND_SEEK_TO_NEXT)
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
            .build()

    override fun isCommandAvailable(command: Int): Boolean =
        availableCommands.contains(command)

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
            .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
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
        val open = PendingIntent.getActivity(
            this, 7402,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, TubeSessionPlayer(exo))
            .setId("mh-tube")
            .setSessionActivity(open)
            .setCallback(callback)
            .setMediaButtonPreferences(buttons())
            .build()
        // A session built inside the service must be handed to it: that
        // is what makes the service post the media notification and go
        // foreground while the video plays.
        session?.let { addSession(it) }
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

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo,
    ): MediaSession? = session

    /** Swiped away from Recents: the video ends, like closing its page. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        runCatching { TubeBackgroundPlay.player?.pause() }
        shutDown()
        super.onTaskRemoved(rootIntent)
    }

    fun shutDown() {
        Perf.mark("tube.bg.session down")
        session?.let { runCatching { it.release() } }
        session = null
        running = false
        instance = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOffReceiver) }
        session?.let { runCatching { it.release() } }
        session = null
        running = false
        instance = null
        super.onDestroy()
    }
}

private const val ACTION_TUBE_BACK_10 = "mh.tube.back10"
private const val ACTION_TUBE_FWD_10 = "mh.tube.fwd10"
