package dev.sourovstore.moviehouse

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.account.AuthScreen
import dev.sourovstore.moviehouse.account.CodeGuard
import dev.sourovstore.moviehouse.account.PendingCode
import dev.sourovstore.moviehouse.account.SetPasswordDialog
import dev.sourovstore.moviehouse.account.SetPasswordScreen
import dev.sourovstore.moviehouse.admin.AdminApi
import dev.sourovstore.moviehouse.admin.AdminScreen
import dev.sourovstore.moviehouse.security.Guard
import dev.sourovstore.moviehouse.update.UpdateDialog
import dev.sourovstore.moviehouse.update.Updater
import dev.sourovstore.moviehouse.update.WhatsNewScreen
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.OfflineShelves
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.data.Episode
import dev.sourovstore.moviehouse.data.SeasonRef
import dev.sourovstore.moviehouse.data.Handoff
import dev.sourovstore.moviehouse.data.PlayCache
import dev.sourovstore.moviehouse.data.PlayResponse
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.AppMode
import dev.sourovstore.moviehouse.data.ModeStore
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.TubeAnimatedArtwork
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeExternalLink
import dev.sourovstore.moviehouse.data.TubeExternalTarget
import dev.sourovstore.moviehouse.data.TubeInterestStore
import dev.sourovstore.moviehouse.data.TubeWidgetDestination
import dev.sourovstore.moviehouse.data.TubeWidgetRules
import dev.sourovstore.moviehouse.data.TubeLikeStore
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TubeRecognitionStore
import dev.sourovstore.moviehouse.data.TubeReactionStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.isMovieBox
import dev.sourovstore.moviehouse.ui.detail.DetailScreen
import dev.sourovstore.moviehouse.ui.downloads.DownloadsScreen
import dev.sourovstore.moviehouse.ui.history.HistoryScreen
import dev.sourovstore.moviehouse.ui.nav.resumePage
import dev.sourovstore.moviehouse.ui.home.HomeScreen
import dev.sourovstore.moviehouse.ui.intro.IntroScreen
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadNav
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadSync
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TubeDownloadLocation
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import dev.sourovstore.moviehouse.ui.clips.ClipsScreen
import dev.sourovstore.moviehouse.ui.mode.MhTubeIntroScreen
import dev.sourovstore.moviehouse.ui.mode.TubeAppLock
import dev.sourovstore.moviehouse.ui.mode.TubeAppLockScreen
import dev.sourovstore.moviehouse.ui.mode.TubeTimesUpScreen
import dev.sourovstore.moviehouse.ui.mode.TubeWellbeing
import dev.sourovstore.moviehouse.ui.mode.MhTubeShellScreen
import dev.sourovstore.moviehouse.ui.mode.TubeCategoriesScreen
import dev.sourovstore.moviehouse.ui.mode.TubeOnboardingScreen
import dev.sourovstore.moviehouse.ui.mode.TubeChannelScreen
import dev.sourovstore.moviehouse.ui.mode.TubeLocalPlaylistScreen
import dev.sourovstore.moviehouse.ui.mode.TubeEqualizerScreen
import dev.sourovstore.moviehouse.ui.mode.TubeMusicAlbumScreen
import dev.sourovstore.moviehouse.ui.mode.TubeMusicArtistScreen
import dev.sourovstore.moviehouse.ui.mode.TubeMusicBrowseScreen
import dev.sourovstore.moviehouse.ui.mode.TubeMusicMoodsScreen
import dev.sourovstore.moviehouse.ui.mode.TubeNotesScreen
import dev.sourovstore.moviehouse.ui.mode.TubeNotificationsScreen
import dev.sourovstore.moviehouse.ui.mode.TubeRecapScreen
import dev.sourovstore.moviehouse.ui.mode.TubePlaylistScreen
import dev.sourovstore.moviehouse.ui.mode.TubePostScreen
import dev.sourovstore.moviehouse.ui.mode.TubePlayOnReceiver
import dev.sourovstore.moviehouse.ui.mode.TubeSettingsScreen
import dev.sourovstore.moviehouse.ui.mode.TubeSyncScreen
import dev.sourovstore.moviehouse.ui.mode.TubeRecognitionScreen
import dev.sourovstore.moviehouse.ui.mode.TubeShortsMemory
import dev.sourovstore.moviehouse.ui.mode.TubeWatchScreen
import dev.sourovstore.moviehouse.ui.mode.TubeSearchMemory
import dev.sourovstore.moviehouse.ui.mode.MySpaceScreen
import dev.sourovstore.moviehouse.ui.music.MusicScreen
import dev.sourovstore.moviehouse.ui.nav.BottomBar
import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.nav.Tab
import dev.sourovstore.moviehouse.ui.nav.gatedStack
import dev.sourovstore.moviehouse.ui.nav.navKey
import dev.sourovstore.moviehouse.ui.notifications.NotificationsScreen
import dev.sourovstore.moviehouse.ui.player.MiniWindow
import dev.sourovstore.moviehouse.ui.player.WatchWindow
import dev.sourovstore.moviehouse.ui.player.Watch
import dev.sourovstore.moviehouse.ui.player.PipStage
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.clips.ClipsSeed
import dev.sourovstore.moviehouse.ui.player.PlaybackHost
import dev.sourovstore.moviehouse.ui.player.backFromFullscreenReturnsToPage
import dev.sourovstore.moviehouse.ui.player.backShrinksToWindow
import dev.sourovstore.moviehouse.ui.player.PlayerScreen
import dev.sourovstore.moviehouse.ui.search.SearchScreen
import dev.sourovstore.moviehouse.ui.settings.SettingsScreen
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import dev.sourovstore.moviehouse.ui.profile.ProfileScreen
import dev.sourovstore.moviehouse.ui.welcome.WelcomeScreen
import dev.sourovstore.moviehouse.ui.common.WidgetOffer
import dev.sourovstore.moviehouse.widget.MhWidget
import dev.sourovstore.moviehouse.widget.TubeWidgetNav
import dev.sourovstore.moviehouse.widget.TubeWidgetRequest
import dev.sourovstore.moviehouse.widget.TubeWidgets
import dev.sourovstore.moviehouse.widget.WidgetNav
import dev.sourovstore.moviehouse.widget.WidgetTiles

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : FragmentActivity() {

    /**
     * The download notification asks for the shelf. Read here for a cold start and in
     * [onNewIntent] for the far commoner case: the app is already open behind the shade.
     */
    /**
     * The platform telling us the app is now the floating window, or is not any more.
     * The player reads [Pip.active] and takes its controls away while it is — see Pip.
     */
    override fun onPictureInPictureModeChanged(inPip: Boolean, config: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPip, config)
        /*
         * ONE WINDOW, NOT TWO THAT MERELY LOOK ALIKE (owner, 2026-09-26)
         * ---------------------------------------------------------------------------
         * *“PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা যায় না … ওইটা
         * সবদিক দিয়েই পার্ফেক্ট”*. Measured on the lab handset (1080×2400): the platform's
         * own window is 598×336 px and the app's floating window was 515×289 — the same
         * shape, a different size, which is exactly what makes them look like two things.
         *
         * The platform decides that size itself, and every phone decides it differently,
         * so it is not a number to copy into the code: when the system window exists, its
         * own size arrives here in `config` (a PiP activity is configured to its window).
         * It is written down once and the in-app window is then built to the very same
         * size on that phone — see Pip.windowSizeDp and Stages.MiniWindow.
         */
        if (inPip && dev.sourovstore.moviehouse.ui.player.Pip.plausibleWindow(
                config.screenWidthDp, config.screenHeightDp, screenWidthDp, screenHeightDp,
            )
        ) {
            dev.sourovstore.moviehouse.data.Settings.rememberPipWindow(
                config.screenWidthDp, config.screenHeightDp,
            )
        }
        dev.sourovstore.moviehouse.ui.player.Pip.active = inPip
        // This activity is the window, or has stopped being it — see Pip.claimWindow.
        if (inPip) dev.sourovstore.moviehouse.ui.player.Pip.claimWindow(this)
        else dev.sourovstore.moviehouse.ui.player.Pip.windowGone(this)
        /*
         * WHOSE WINDOW IT IS (2026-09-28)
         * ---------------------------------------------------------------------------
         * Since the floating window inside the app became the platform's own window —
         * held by [WatchWindowActivity], so the app's pages stay on screen underneath it
         * — `Pip.active` means "a window is up somewhere", not "this activity is the
         * window". Only this flag may decide whether THIS activity draws the picture
         * alone instead of the app; reading the shared one made the whole app turn into
         * a bare picture while the window floated over it.
         */
        inOwnPip = inPip
        // Flow's app lock: PiP starts the away wait, only opening the
        // full app can lock, so the window keeps playing.
        TubeAppLock.onPictureInPictureChanged(inPip)
    }

    /** True only while THIS activity is itself the floating window (Home from a page). */
    private var inOwnPip by mutableStateOf(false)

    /**
     * The size of the screen this activity lives on, in dp, kept from the last moment it
     * was NOT a floating window — because a picture-in-picture activity is configured to
     * its window, so once the window is up `resources.configuration` is the window and the
     * screen is no longer readable from here. [Pip.plausibleWindow] needs the screen.
     */
    private var screenWidthDp = 0
    private var screenHeightDp = 0

    private fun rememberScreenSize() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode) return
        val c = resources.configuration
        if (c.screenWidthDp > 0 && c.screenHeightDp > 0) {
            screenWidthDp = c.screenWidthDp
            screenHeightDp = c.screenHeightDp
        }
    }

    /**
     * Keep the middle button showing what the film is doing while the window is open.
     *
     * The window's own three buttons (back 10, play/pause, forward 10) come back as a broadcast, and the
     * receiver for it lives in [MovieHouseApp] — for the whole process, not for this
     * activity — because since 1.2.31 the window outlives this activity's visible life:
     * measured 2026-09-28, with the window over the launcher this activity is stopped, and
     * a receiver unregistered in `onStop` left every button on the window doing nothing.
     */
    private fun refreshPipActions() {
        val pip = dev.sourovstore.moviehouse.ui.player.Pip
        val front = dev.sourovstore.moviehouse.ui.player.Pip.Frontmost
        if (!pip.active) return
        // To whichever activity is the window right now — this one, or the window's own.
        pip.update(front.aspect, front.playing)
    }

    /*
     * HOME, WHILE SOMETHING IS PLAYING (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *“সরাসরি পর্দা থেকে Home বাটন দিয়ে বের হলেতো অ্যাপের বাইরেই PIP চালু হয় কিন্তু এখন
     * আমাদের তা হয় না”*. The platform tells an activity that the viewer is leaving it, and
     * that is the one moment PiP may be asked for. Only when something is really playing,
     * and only when the viewer's own Settings switch says so.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        rememberScreenSize()
        val pip = dev.sourovstore.moviehouse.ui.player.Pip
        /*
         * FROM THE FULL SCREEN TOO (owner, 2026-09-18)
         * ---------------------------------------------------------------------
         * *“আমাদের বড় পর্দা থেকে ইউজার সরাসরি ফোনের Home দিয়ে Back করলে বাইরের দিকে PIP
         * চালু হয় না কেনো?”* — because this used to require `!host.handedOver`, and the
         * full screen player sets exactly that flag while it runs its own player. Asking
         * Pip.Frontmost instead covers both routes: the watch page's player and the full
         * screen one.
         */
        val front = dev.sourovstore.moviehouse.ui.player.Pip.Frontmost
        // NEVER A SECOND WINDOW (2026-09-28): the film may already be floating in the
        // window's own activity while the viewer browses the app. Home must then leave
        // that one window exactly where it is, not ask for another one over it.
        dev.sourovstore.moviehouse.data.Perf.mark(
            "leaveHint pipOn=${Settings.pip} live=${front.live} started=${front.started} " +
                "playing=${front.playing} active=${pip.active} up=${pip.windowUp} " +
                "handingOff=${dev.sourovstore.moviehouse.ui.player.WatchWindow.handingOff} " +
                "handingOffNow=${dev.sourovstore.moviehouse.ui.player.WatchWindow.handingOffNow} " +
                "supported=${pip.supported(this)}"
        )
        /*
         * A WINDOW THAT IS REALLY THERE, AND A HAND-OVER THAT IS REALLY RUNNING
         * ---------------------------------------------------------------------
         * Both of these used to be plain flags, and either of them left standing meant
         * Home never floated anything again for the rest of the session — the owner's
         * *“ফোনের Home বাটনে ক্লিক করে বের হলেও দেখি PIP টা আসে না”* (2026-09-28). They are
         * now asked of the holder ([Pip.windowUp]) and of the clock
         * ([WatchWindow.handingOffNow]).
         */
        if (pip.windowUp) return
        /*
         * ONLY CLIPS FLOAT FROM HERE (1.2.34). Title pages and the full screen player live in
         * WatchActivity and float themselves; a watch page left in the background must never
         * make home ask for a window with nothing of its own to show in it.
         */
        // MH TUBE FLOATS FROM HERE TOO (night queue 1): its watch page lives
        // in this activity on its own player, so Home while a Tube video
        // plays shrinks this activity into the window — when the Tube's own
        // PiP switch is on. With it off, background play (its own switch)
        // is what keeps the sound going, through its media session.
        val tube = front.tube
        if (tube != null) {
            if (TubeSettingsStore.pictureInPicture && tube.started &&
                tube.wantsToPlay && pip.supported(this)
            ) {
                pip.enter(this, tube.aspect)
            }
            return
        }
        val clips = front.clips
        if (clips != null) {
            if (Settings.pip && clips.started && clips.playing && pip.supported(this)) {
                pip.enter(this, clips.aspect)
            }
            return
        }
        // The live player floats ITSELF now (owner, 2026-11-24): it lives in
        // LiveActivity, whose own onUserLeaveHint asks for the window — the
        // same rule (a running match floats on Home), in its own home.
    }

    override fun onStart() {
        super.onStart()
        rememberScreenSize()
        if (drawnWindowPaused) {
            drawnWindowPaused = false
            dev.sourovstore.moviehouse.ui.player.PlaybackHost.resumeFromBackground()
        }
    }

    /**
     * Back from the launcher icon: the watch page the viewer left (a paused film, or no
     * film) is in another task, and would otherwise stay hidden behind home.
     */
    override fun onRestart() {
        super.onRestart()
        dev.sourovstore.moviehouse.ui.player.Watch.restoreIfLeft(this)
    }

    private var drawnWindowPaused = false

    /*
     * The playback belongs to the watch page's activity since 1.2.34, and this activity is
     * stopped every time a title page opens over it — so it no longer pauses anything,
     * except the drawn window of a phone with no platform window, which lives on home.
     */
    override fun onStop() {
        super.onStop()
        val host = dev.sourovstore.moviehouse.ui.player.PlaybackHost
        val drawn = dev.sourovstore.moviehouse.ui.player.WatchWindow.fallback && host.mini && host.live
        if (drawn && !isChangingConfigurations && !dev.sourovstore.moviehouse.ui.player.BackgroundPlay.keepsPlaying() &&
            dev.sourovstore.moviehouse.ui.player.Watch.alive().isEmpty()
        ) {
            drawnWindowPaused = true
            host.pauseForBackground()
        }
    }

    private fun readIntent(intent: android.content.Intent?) {
        if (intent == null) return
        // The player's notification was tapped: its watch page comes forward, not home.
        if (intent.getBooleanExtra(dev.sourovstore.moviehouse.ui.player.EXTRA_FROM_PLAYER, false)) {
            intent.removeExtra(dev.sourovstore.moviehouse.ui.player.EXTRA_FROM_PLAYER)
            val page = dev.sourovstore.moviehouse.ui.player.Watch.alive().lastOrNull()
            if (page != null) {
                window?.decorView?.post { dev.sourovstore.moviehouse.ui.player.Watch.expand(this, page) }
                return
            }
            // No page left (the system reclaimed it): the title's page opens on the film that
            // is still playing — the same stream, so the page carries it on (PlaybackHost.open).
            val t = dev.sourovstore.moviehouse.ui.player.PlaybackHost.target
            if (t != null && dev.sourovstore.moviehouse.ui.player.PlaybackHost.offlineId == null) {
                val card = t.mbId?.let { mb ->
                    dev.sourovstore.moviehouse.data.Card(id = t.id, type = t.type, title = t.titleHint, poster = t.poster, mbId = mb)
                }
                window?.decorView?.post {
                    dev.sourovstore.moviehouse.ui.player.Watch.open(this, Screen.Detail(t.type, t.id, card))
                }
                return
            }
        }
        // The expand button on the floating window: the watch page it belongs to comes forward again,
        // at the same second, with the same playback (see WatchWindow).
        if (intent.getBooleanExtra(dev.sourovstore.moviehouse.ui.player.WatchWindow.EXTRA_REOPEN, false)) {
            dev.sourovstore.moviehouse.ui.player.WatchWindow.reopen = true
            intent.removeExtra(dev.sourovstore.moviehouse.ui.player.WatchWindow.EXTRA_REOPEN)
        }
        val open = intent.getStringExtra(DownloadNav.EXTRA_OPEN)
        if (DownloadNav.wantsShelf(intent.action, open)) {
            DownloadNav.openShelf = true
        }
        // Tapped on the home-screen widget: it says which part of the app it wants, and the
        // UI consumes that once. Nothing else in the intent is trusted.
        MhWidget.destinationFor(open)?.let { WidgetNav.open = it }
        MhWidget.titleFor(intent.getStringExtra(MhWidget.EXTRA_TITLE))?.let { WidgetNav.title = it }
        // Tapped on an MH Tube widget (night queue 1): only a destination or a
        // video id in the shape we serve is followed (TubeWidgetRules); the UI
        // consumes it once, after sign-in and first-run onboarding.
        TubeWidgetRules.destinationFor(intent.getStringExtra(TubeWidgets.EXTRA_TUBE_OPEN))
            ?.let { TubeWidgetNav.pending = TubeWidgetRequest.Destination(it) }
        TubeWidgetRules.videoIdFor(intent.getStringExtra(TubeWidgets.EXTRA_TUBE_VIDEO))
            ?.let { id ->
                TubeWidgetNav.pending = TubeWidgetRequest.Video(
                    id,
                    TubeWidgetRules.titleFor(intent.getStringExtra(TubeWidgets.EXTRA_TUBE_TITLE)),
                )
            }
        TubeWidgetRules.playlistIdFor(intent.getStringExtra(TubeWidgets.EXTRA_TUBE_PLAYLIST))
            ?.let { id ->
                TubeWidgetNav.pending = TubeWidgetRequest.LocalPlaylist(
                    id,
                    TubeWidgetRules.titleFor(intent.getStringExtra(TubeWidgets.EXTRA_TUBE_TITLE)),
                )
            }
        // A YouTube link was tapped outside the app (Flow parity): it
        // waits for sign-in and the Tube intro like a widget tap, then
        // opens the video, playlist or channel it names.
        TubeExternalLink.parse(intent.data?.toString())?.let { target ->
            TubeWidgetNav.pending = when (target) {
                is TubeExternalTarget.Video -> TubeWidgetRequest.Video(target.videoId, "")
                is TubeExternalTarget.Playlist -> TubeWidgetRequest.Playlist(target.playlistId)
                is TubeExternalTarget.Channel -> TubeWidgetRequest.Channel(target.channelId)
                is TubeExternalTarget.Post -> TubeWidgetRequest.Post(target.postId)
                is TubeExternalTarget.ChannelUrl -> TubeWidgetRequest.ChannelUrl(target.url)
            }
            intent.data = null
        }
        // A shared link was tapped: that title's page, once the shell is up (see ShareLink).
        dev.sourovstore.moviehouse.share.ShareLink.parse(intent.data)?.let {
            dev.sourovstore.moviehouse.share.ShareLink.pending = it
            intent.data = null
        }
        // A shared LIVE MATCH was tapped: the match's page, once the shell is
        // up — and the shell only exists after sign-in, which is the login
        // wall the owner ordered (no guest system; see LiveShareLink).
        dev.sourovstore.moviehouse.ui.live.LiveShareLink.parse(intent.data)?.let {
            dev.sourovstore.moviehouse.ui.live.LiveNav.pending = it to ""
            intent.data = null
        }
        // A live-match reminder was tapped: that match's page, once the shell is up
        // (see ui.live.LiveNotify).
        intent.getStringExtra(dev.sourovstore.moviehouse.ui.live.LiveNotify.EXTRA_LINKS)?.let { links ->
            val t = intent.getStringExtra(dev.sourovstore.moviehouse.ui.live.LiveNotify.EXTRA_TITLE) ?: ""
            dev.sourovstore.moviehouse.ui.live.LiveNav.pending = links to t
            intent.removeExtra(dev.sourovstore.moviehouse.ui.live.LiveNotify.EXTRA_LINKS)
            intent.removeExtra(dev.sourovstore.moviehouse.ui.live.LiveNotify.EXTRA_TITLE)
        }
        // The TV's QR was scanned with any camera (or the link page's "Open it in the app"):
        // the "Sign in on TV" page with that code, once the shell is up — after the usual
        // sign-in if the phone is not signed in yet (see TvLink).
        dev.sourovstore.moviehouse.tvlink.TvLink.parse(intent.data)?.let {
            dev.sourovstore.moviehouse.tvlink.TvLink.pending = it
            intent.data = null
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    /**
     * If this activity was the window, there is no window any more once it is gone — and
     * a `Pip.active` left standing is what stops the NEXT Home from floating at all.
     */
    override fun onDestroy() {
        super.onDestroy()
        dev.sourovstore.moviehouse.ui.player.Pip.windowGone(this)
    }

    /**
     * Asked once, after sign-in, on Android 13+: without it no notification of this app can
     * appear at all — not the recommendations one, not a finished download, not the player's
     * own controls (owner, 2026-09-29).
     */
    private val askNotify = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) dev.sourovstore.moviehouse.notify.PromoNotice.start(applicationContext) }

    private fun askNotifyOnce() {
        if (Build.VERSION.SDK_INT < 33 || !Account.signedIn) return
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val sp = getSharedPreferences("mh_promo", MODE_PRIVATE)
        if (sp.getBoolean("asked_notify_v1", false)) return
        sp.edit().putBoolean("asked_notify_v1", true).apply()
        runCatching { askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        readIntent(intent)
        // Profiles first (owner, 2026-12-10 — the My Space spec): which
        // profile is active decides the data scope Settings loads under.
        ProfileStore.init(applicationContext)
        Settings.init(applicationContext)
        // The mode system (owner, 2026-12-10): which mode the viewer is inside,
        // read beside Settings so the door and the shell agree from the first frame.
        ModeStore.init(applicationContext)
        // MH Tube's innertube client (queue step 4): restores the visitor
        // identity so the mode's calls carry it from the first frame.
        TubeClient.init(applicationContext)
        // MH Tube's followed channels (queue step 5, channel screen): the
        // local Subscribe store, so the button shows the saved state.
        TubeFollowStore.init(applicationContext)
        // MH Tube's liked Shorts (queue step 5, Shorts tab): the local
        // Like store, so the button shows the saved state.
        TubeLikeStore.init(applicationContext)
        // MH Tube's liked/disliked videos (night queue 1, watch page):
        // the local marks, so the Like/Dislike buttons show the saved state.
        TubeReactionStore.init(applicationContext)
        // MH Tube's hidden videos/channels (Shorts More sheet, Home
        // and Search rows): the local hides, so the reel, the feed
        // and the results filter them from the first page.
        TubeHiddenStore.init(applicationContext)
        // MH Tube's watch history (queue step 5, Library screen): the
        // local history store, so the Library tab shows what was watched.
        TubeHistoryStore.init(applicationContext)
        // MH Tube's "I want more like this" marks: the local interest
        // counts the Home mixes read as stated taste.
        TubeInterestStore.init(applicationContext)
        // MH Tube's recent searches (queue step 5, search refinements):
        // the local list the search panel shows before typing.
        TubeRecentSearchStore.init(applicationContext)
        // MH Tube's own playlists (queue step 5, playlist screen): the
        // local list store, so the Library tab shows the viewer's lists.
        TubePlaylistStore.init(applicationContext)
        // MH Tube's liked songs + saved albums/playlists (Music save):
        // the local keeps, so Like/Save show their saved state.
        TubeMusicSaveStore.init(applicationContext)
        // MH Tube's settings (queue step 5, settings screen): the mode's
        // own preferences, so the screens read the saved values.
        TubeSettingsStore.init(applicationContext)
        TubeAppLock.install(applicationContext)
        TubeWellbeing.install(applicationContext)
        dev.sourovstore.moviehouse.data.TubeProxy.install(applicationContext)
        dev.sourovstore.moviehouse.data.TubeAutoBackup
            .ensureScheduled(applicationContext)
        TubeAiList.init(applicationContext)
        dev.sourovstore.moviehouse.data.TubeScrobble
            .init(applicationContext)
        // MH Tube's older-downloads tag pass: once per install, in the
        // background, after the start-up burst.
        TubeDownloadLocation.scheduleRetagOnce(applicationContext)
        // MH Tube's animated artwork (Music re-audit): the kept
        // album-loop / Canvas answers, so each album is asked once.
        TubeAnimatedArtwork.init(applicationContext)
        // MH Tube's notifications (queue step 5, notifications screen): the
        // local new-uploads list, so the shell's bell shows its unread count.
        TubeNotificationStore.init(applicationContext)
        // MH Tube's notes (queue step 5, notes screen): the viewer's own
        // notes about a video or a channel, so the Library tab shows them.
        TubeNoteStore.init(applicationContext)
        // MH Tube's recap (queue step 5, recap screen): the local
        // watch-time ledger, so the Recap screen folds it into periods.
        TubeWatchStatsStore.init(applicationContext)
        // MH Tube's equalizer (queue step 5, equalizer screen): the
        // viewer's sound-shaping pick, so the Tube players apply it.
        TubeEqStore.init(applicationContext)
        // MH Tube's onboarding (Flow parity, night queue 1): whether the
        // first-run topics flow has been through, and the topics picked.
        TubeOnboardingStore.init(applicationContext)
        // MH Tube's recognised songs (night queue 1, recognition): the
        // local history, so the Recognize screen shows it from the first frame.
        TubeRecognitionStore.init(applicationContext)
        // DEBUG-only: the emulator walk relaunches with this extra to
        // photograph the real update dialog (see Updater.seedLatestForDebug).
        // The cycle walk also passes the REAL current release's url, hash
        // and size, so the dialog's own Download button then downloads,
        // verifies and installs the file users actually get.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("mh_show_update", false) == true) {
            Updater.seedLatestForDebug(
                url = intent.getStringExtra("mh_update_url"),
                sha256 = intent.getStringExtra("mh_update_sha"),
                sizeBytes = intent.getLongExtra("mh_update_size", 0),
                notes = intent.getStringExtra("mh_update_notes"),
            )
        }
        // The saved recipe, so the first frame of home is already the right home — no
        // flash of the old page while the network answers, and offline keeps the shape.
        MovieBoxClient.init(applicationContext)
        OfflineShelves.init(applicationContext)
        // What this viewer watches in Clips, so the feed can lean their way (see ClipTaste).
        ClipTaste.init(applicationContext)
        Account.init(applicationContext)
        // Who is in the app and for how long (the Admin Panel's active users; owner, 2026-10-08).
        dev.sourovstore.moviehouse.account.Presence.install(application)
        dev.sourovstore.moviehouse.data.MyList.init(applicationContext)
        dev.sourovstore.moviehouse.ui.search.SearchHints.init(applicationContext)
        CodeGuard.init(applicationContext)
        // কোড চাওয়ার পর অ্যাপ বন্ধ হলেও ইউজার যেন ঐ ধাপেই ফেরে (মেইল বাঁচে)
        PendingCode.init(applicationContext)
        // অ্যাডমিন প্যানেলের টোকেন এখন ফোনে টেকে (৩০ দিন) — অ্যাপ বন্ধ করলেই
        // আর নতুন OTP মেইল লাগে না।
        AdminApi.init(applicationContext)
        Connectivity.init(applicationContext)
        // Live-match reminders the viewer asked for are re-armed on every start, so an
        // app update (which clears alarms) never silently drops one (see ui.live.LiveNotify).
        runCatching {
            dev.sourovstore.moviehouse.ui.live.LiveNotify.all(applicationContext)
                .forEach { dev.sourovstore.moviehouse.ui.live.LiveNotify.schedule(applicationContext, it) }
        }
        // ডাউনলোডের ইঞ্জিন অ্যাপ চালুর সময়েই দাঁড়ায়: অর্ধেক হয়ে থাকা ট্রান্সফার
        // নিজে থেকেই আবার চলতে শুরু করে, আর শেল্ফ সঙ্গে সঙ্গে সত্যিকারের তালিকা দেখায়।
        runCatching {
            Downloads.init(applicationContext)
            // ডাউনলোডের হিসাব: কোন ফাইল কার, আর কোনটার মেয়াদ শেষ। অ্যাপ খোলা মানেই
            // নিজের ডাউনলোডের ৩০ দিন আবার নতুন করে শুরু (YouTube যেভাবে করে), আর
            // মেয়াদ শেষ হওয়া ফাইল মুছে গিয়ে জায়গাটা ফেরত পাওয়া।
            DownloadShelf.init(applicationContext)
            DownloadShelf.sync(applicationContext)
            Downloads.resumeAll(applicationContext)
        }
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                // আগেই সাইন-ইন করা থাকলে ইন্ট্রো/ওয়েলকাম আর দেখানো হয় না
                val stack = remember {
                    mutableStateListOf<Screen>(if (Account.signedIn) Screen.Shell else Screen.Intro)
                }
                // অ্যাপ চালু হওয়ার তিনটি পাহারা: (১) ফোনটা কি বিশ্বস্ত,
                // (২) সেশন এখনো বৈধ কি না, (৩) এই ভার্সন এখনো চলে কি না।
                val guard = remember { Guard.check(applicationContext, BuildConfig.CERT_SHA256.ifBlank { null }) }
                var startupDone by remember { mutableStateOf(false) }
                var forceUpdate by remember { mutableStateOf(false) }
                var updateSkipped by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    // The words the search box on Home turns over (SearchHints), side by side
                    // with the rest of start-up so the box is not waiting on the syncs below.
                    launch { runCatching { dev.sourovstore.moviehouse.ui.search.SearchHints.warm() } }
                    Account.refresh()
                    Updater.check()
                    forceUpdate = Updater.mustUpdate(Account.minAppVersion)
                    startupDone = true
                    // The account's shelf: tell the server what this phone holds (which also
                    // restarts the 30 days) and learn what the account's other phones hold.
                    // Signed out or offline, this does nothing at all.
                    runCatching { DownloadSync.sync(applicationContext) }
                    // এবং ইতিহাসও অ্যাকাউন্টের: অন্য ফোনে যা দেখা হয়েছে তা এখানে আসে,
                    // আর এখানে যা দেখা হয়েছে তা ওখানে যায়। সাইন-ইন না থাকলে কিছুই হয় না।
                    runCatching { HistorySync.sync() }
                    // And the account's list (MyList): the same list on every phone.
                    runCatching { dev.sourovstore.moviehouse.data.MyList.sync() }
                    // The recommendations notification (PromoNotice) and, once, the permission
                    // every notification of this app needs on Android 13+.
                    runCatching { dev.sourovstore.moviehouse.notify.PromoNotice.start(applicationContext) }
                    runCatching { askNotifyOnce() }
                }
                // A sign-in on this phone (or a different account) brings that account's list.
                LaunchedEffect(Account.signedIn, Account.email) {
                    if (Account.signedIn) dev.sourovstore.moviehouse.data.MyList.syncLater()
                    else dev.sourovstore.moviehouse.data.MyList.reload()
                }
                var tab by remember { mutableStateOf(Tab.HOME) }
                // Whether the My Space front door was opened from the My Space tab
                // (land back on its contents after a profile entry) or after sign-in
                // (land on Home, Netflix-style).
                var mySpaceFromTab by remember { mutableStateOf(false) }
                // The home avatar opens the door straight at the profiles.
                var doorAtProfiles by remember { mutableStateOf(false) }
                // The active profile's daily watch limit (owner, 2026-12-10):
                // while a title plays under a limited profile, the minutes
                // count; at the limit the film pauses and this overlay shows.
                var limitHit by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    while (true) {
                        kotlinx.coroutines.delay(30_000)
                        val profile = ProfileStore.active ?: continue
                        if (profile.dailyLimitMinutes <= 0) {
                            limitHit = false
                            continue
                        }
                        if (PlaybackHost.playing) {
                            ProfileStore.addWatchSeconds(profile.id, 30)
                        }
                        if (ProfileStore.limitReached(profile) && !limitHit) {
                            PlaybackHost.pauseForLimit()
                            limitHit = true
                        }
                    }
                }

                // Which tab Clips was opened FROM, or null when it was opened by its own tab in
                // the bottom bar. A short shelf on the home page sets this to Home, so Back returns
                // to that shelf's place on the home page rather than to the front of it (owner,
                // 2026-09-20); the bar's own Clips tab leaves it null and keeps the old behaviour.
                var clipsBackTo by remember { mutableStateOf<Tab?>(null) }
                var feed by remember { mutableStateOf<HomeFeed?>(null) }
                var reload by remember { mutableStateOf(0) }

                // Family Mode changes what the server is allowed to send, so the feed is refetched.
                LaunchedEffect(reload, Settings.familyModeEffective) {
                    feed = null
                    runCatching { Api.home() }.onSuccess { feed = it }
                }

                /*
                 * NO CONNECTION NO LONGER THROWS THE VIEWER INTO DOWNLOADS (owner, 2026-09-29)
                 * -------------------------------------------------------------------------
                 * *“বর্তমানেরটা মনে হয় ঠিক নাই তাই না সরাসরি Download অপশনে নিয়ে যায় অফলাইনে অ্যাপে
                 * ঢুকলে”* — measured on his recording of MovieBox: offline, their app stays
                 * where the viewer is, shows the page it last had (see OfflineShelves) with a
                 * "Connect to the internet" card, and Downloads is one tap away in the bar.
                 * This used to wipe the stack and switch tabs. When the line comes back, the
                 * page redraws itself from the network, once, by itself.
                 */
                LaunchedEffect(Connectivity.online) {
                    if (Connectivity.online && Connectivity.wasOffline) {
                        Connectivity.acknowledgeReturn()
                        OfflineShelves.networkReturned()
                        if (feed == null) reload += 1
                    }
                }

                // Tapped the download notification: land on the shelf, not on whatever page
                // the app happened to be left on. Consumed once, so coming back later does
                // not drag the viewer here again.
                LaunchedEffect(DownloadNav.openShelf) {
                    if (DownloadNav.openShelf) {
                        stack.clear()
                        stack.add(Screen.Shell)
                        tab = Tab.DOWNLOADS
                        DownloadNav.openShelf = false
                    }
                }

                // পর্দা কম্পোজিশন থেকে সরে গেলেও তার স্ক্রল-পজিশন এখানে জমা থাকে,
                // তাই হোম থেকে কোনো ভিডিও খুলে ফিরে এলে ইউজার যেখানে ছিল সেখানেই থাকে।
                val screenState = rememberSaveableStateHolder()
                /** Which watch page the floating window belongs to, so a tap reopens it. */
                var miniFrom by remember { mutableStateOf<Screen.Detail?>(null) }
                /**
                 * THE PAGE THE VIEWER WALKED FORWARD TO (owner, 2026-09-27)
                 * -------------------------------------------------------------
                 * *“PIP থাকা অবস্থায় অন্য ভিডিও চালু করলে PIP বন্ধ হয়ে ভিডিও চালু হবে এরকমটাইতো
                 * স্বাভাবিক”*. A title page starts its own film unless the floating window is
                 * holding another one — a rule written for Back, which uncovers pages the
                 * viewer did not ask for. It also silenced the poster he had just tapped.
                 *
                 * Only the shell can tell the two apart, because only the shell knows whether
                 * a page was pushed or uncovered. This is that one bit: set by every forward
                 * move, cleared by Back, and read by the page below as `openedByViewer`.
                 */
                var openedForward by remember { mutableStateOf<Pair<String, Int>?>(null) }
                fun push(s: Screen, poster: String? = null) {
                    /*
                     * THE WATCH PAGE IS ITS OWN ACTIVITY (1.2.34) — see WatchActivity. A title
                     * page, the full screen player and offline playback open there, so that
                     * Back and Home float the page itself, the way the reference app does.
                     */
                    // Offline, a title page has nothing it can load or play; the reference
                    // app answers a tap with a short note and stays put (owner, 2026-09-29).
                    // Downloads still open — they are [Screen.OfflineWatch].
                    if ((s is Screen.Detail || s is Screen.Play) && !Connectivity.online) {
                        android.widget.Toast.makeText(
                            this@MainActivity, "No network connection", android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        return
                    }
                    if (s is Screen.Detail || s is Screen.Play || s is Screen.PlayOffline || s is Screen.OfflineWatch) {
                        Watch.open(this@MainActivity, s, byViewer = true, poster = poster)
                        return
                    }
                    if (s is Screen.Detail) openedForward = s.type to s.id
                    stack.add(s)
                }
                fun replace(s: Screen) {
                    openedForward = if (s is Screen.Detail) s.type to s.id else null
                    stack.forEach { screenState.removeState(navKey(it)) }
                    stack.clear(); stack.add(s)
                }
                /**
                 * BACK FROM THE WATCH PAGE (owner, 2026-09-18)
                 * -------------------------------------------------------------
                 * *“তাদের কিন্তু ছোটো পর্দার স্ক্রিনের ওইখান থেকে Back করলেই কিন্তু PIP Screen
                 * আসে … App এর ভিতরেই PIP Screen টা আসে”*. So Back does not stop the film:
                 * it shrinks it into the floating window inside the app ([MiniWindow]),
                 * which keeps playing, can be dragged anywhere, reopens the page at the
                 * same second on a tap, and stops only on its own close cross.
                 */
                fun pop() {
                    // Back never asks for a film: whatever this uncovers stays quiet.
                    openedForward = null
                    val leaving = stack.lastOrNull()
                    val playingNow = PlaybackHost.target
                    /*
                     * BACK FROM THE FULL SCREEN LANDS ON THE SMALL PLAYER (owner, 2026-09-25)
                     * ------------------------------------------------------------------
                     * Not the floating window — see [backFromFullscreenReturnsToPage]. The
                     * title's own page is underneath, it draws the same running player on its
                     * own surface, so this is a plain Back with nothing to load. When the
                     * viewer arrived at the full screen by another route (the History shelf,
                     * a widget) there is no page underneath, so the title's page takes the
                     * full screen player's place in the stack rather than being pushed on top
                     * of it — either way Back leaves the viewer on the small player.
                     */
                    if (leaving is Screen.Play && backFromFullscreenReturnsToPage(
                            live = PlaybackHost.live,
                            playingId = playingNow?.id,
                            playingType = playingNow?.type,
                            leavingId = leaving.id,
                            leavingType = leaving.type,
                        )
                    ) {
                        PlaybackHost.mini = false
                        PlaybackHost.claimPage()
                        val below = stack.getOrNull(stack.lastIndex - 1)
                        val landing = below is Screen.Detail &&
                            below.type == leaving.type && below.id == leaving.id
                        screenState.removeState(navKey(leaving))
                        if (landing && stack.size > 1) {
                            stack.removeAt(stack.lastIndex)
                        } else {
                            stack[stack.lastIndex] = Screen.Detail(leaving.type, leaving.id)
                        }
                        return
                    }
                    // Back on a watch page shrinks ITS film into the floating window, and the
                    // test is the page rather than a flag: the film shrinks when the page in
                    // front was showing the stream that is live, whichever screen came before
                    // it (owner, 2026-09-20). Reading the full screen player's hand-over flag
                    // here meant one un-cleared flag turned every later Back into a walk back
                    // through the pages left behind, one small video at a time.
                    val held = when (leaving) {
                        is Screen.Detail -> leaving.id to leaving.type
                        is Screen.Play -> leaving.id to leaving.type
                        else -> null
                    }
                    val holdsTheFilm = held != null && PlaybackHost.live &&
                        playingNow?.id == held.first && playingNow.type == held.second
                    if (held != null && Settings.pip && backShrinksToWindow(
                            live = PlaybackHost.live,
                            playingId = playingNow?.id,
                            playingType = playingNow?.type,
                            leavingId = held.first,
                            leavingType = held.second,
                            // Nothing shrinks into a window before the first frame.
                            started = PlaybackHost.started,
                        )
                    ) {
                        miniFrom = when (leaving) {
                            is Screen.Detail -> leaving
                            is Screen.Play -> Screen.Detail(leaving.type, leaving.id)
                            else -> miniFrom
                        }
                        /*
                         * ONE WINDOW (owner, 2026-09-28)
                         * ----------------------------------------------------------
                         * *“PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা
                         * যায় না কারন ওইটা সবদিক দিয়েই পার্ফেক্ট”*.
                         *
                         * So Back no longer draws a window of ours over the app: it hands
                         * the playback to [WatchWindow], whose own activity asks the
                         * platform for the very window he calls perfect and lets this
                         * task — the app, with its pages — stand underneath it. The one
                         * phone that cannot have that window (Android 7, or no PiP
                         * feature at all) says so, and only there is the drawn window
                         * used, because there a drawn window is the only window possible.
                         */
                        // Unreachable since 1.2.34: watch pages are not on this stack.
                    } else if (holdsTheFilm && (!PlaybackHost.started || !Settings.pip)) {
                        /*
                         * LEFT BEFORE IT STARTED (owner, 2026-09-25)
                         * --------------------------------------------------------------
                         * *“ভিডিও চালু করতে গিয়ে ভিডিও চালু না হয়ে বের হয়ে গেলেও … একটু অপেক্ষা
                         * করলে ভিডিও ভিতরে ভিতরে চালু হয়ে ভিডিওর সাউন্ড পাওয়া যায়”* — and he is
                         * right: the resolve carried on and the player started with no surface
                         * anywhere, so the film was heard and not seen. Nobody is watching it
                         * and no window is holding it, so the playback ends here.
                         *
                         * The same is true for a viewer who turned the floating window off in
                         * Settings (*“Shrink the player into a floating window”*): with no
                         * window to hold it, leaving the page is the end of the playback —
                         * never a film that plays on where nobody can see it.
                         */
                        PlaybackHost.close()
                    }
                    if (stack.size > 1) {
                        // যে পাতাটা ছেড়ে আসা হলো তার জমানো অবস্থাও ছেড়ে দেওয়া হয়,
                        // নইলে অনেক পাতা ঘুরলে জমাটা বাড়তেই থাকবে।
                        screenState.removeState(navKey(stack.last()))
                        stack.removeAt(stack.lastIndex)
                    } else if (tab != Tab.HOME) tab = Tab.HOME
                    else finish()
                }

                BackHandler(enabled = true) { pop() }

                val allCards = feed?.rows?.flatMap { it.items }?.distinctBy { it.id } ?: emptyList()
                val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                var scrolling by remember { mutableStateOf(false) }
                // Whether this gateway offers the Clips and Music sections (see BottomBar).
                var hasClips by remember { mutableStateOf(false) }
                var hasMusic by remember { mutableStateOf(false) }

                // Tapped on the home-screen widget. Signed-out users still have to sign in
                // first, so this only ever moves the tab once the shell is the screen.
                LaunchedEffect(WidgetNav.open, stack.last()) {
                    val want = WidgetNav.open ?: return@LaunchedEffect
                    if (stack.last() != Screen.Shell) return@LaunchedEffect
                    tab = when (want) {
                        "search" -> Tab.SEARCH
                        "clips" -> if (hasClips) Tab.CLIPS else Tab.HOME
                        else -> Tab.HOME
                    }
                    WidgetNav.open = null
                }

                // A poster on the widget was tapped: the title's own page, the same one the
                // app itself opens. The extra is checked in MhWidget.titleFor, so a launcher
                // cannot send us anywhere else.
                LaunchedEffect(dev.sourovstore.moviehouse.share.ShareLink.pending, stack.last()) {
                    val c = dev.sourovstore.moviehouse.share.ShareLink.pending ?: return@LaunchedEffect
                    if (stack.last() != Screen.Shell) return@LaunchedEffect
                    dev.sourovstore.moviehouse.share.ShareLink.pending = null
                    Watch.open(
                        this@MainActivity,
                        Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null),
                        byViewer = true, poster = c.poster,
                    )
                }
                LaunchedEffect(dev.sourovstore.moviehouse.tvlink.TvLink.pending, stack.last()) {
                    val c = dev.sourovstore.moviehouse.tvlink.TvLink.pending ?: return@LaunchedEffect
                    if (stack.last() != Screen.Shell) return@LaunchedEffect
                    dev.sourovstore.moviehouse.tvlink.TvLink.pending = null
                    push(Screen.TvSignIn(c))
                }
                // A live-match reminder was tapped: that match's own page (see ui.live.LiveNotify).
                LaunchedEffect(dev.sourovstore.moviehouse.ui.live.LiveNav.pending, stack.last()) {
                    val c = dev.sourovstore.moviehouse.ui.live.LiveNav.pending ?: return@LaunchedEffect
                    if (stack.last() != Screen.Shell) return@LaunchedEffect
                    dev.sourovstore.moviehouse.ui.live.LiveNav.pending = null
                    push(Screen.LiveWatch(c.first, c.second, "", null, 0, 0))
                }
                // Tapped on an MH Tube widget: it waits for a signed-in screen,
                // then enters the mode the same way the door does — the Tube
                // intro in full (owner: intros are never skipped), first-run
                // onboarding after it — keeping the request until the Tube home
                // can honour it. Already inside MH Tube, no intro replays.
                LaunchedEffect(TubeWidgetNav.pending, stack.last()) {
                    val want = TubeWidgetNav.pending ?: return@LaunchedEffect
                    val top = stack.last()
                    if (!top.requiresSession || top == Screen.ProfileIntro ||
                        top == Screen.MhTubeIntro || top is Screen.MhTubeOnboarding
                    ) return@LaunchedEffect
                    val insideTube = navKey(top).let {
                        it.startsWith("tube") || it.startsWith("MhTube")
                    }
                    if (!insideTube) {
                        ModeStore.select(AppMode.MH_TUBE)
                        replace(Screen.MhTubeIntro)
                        return@LaunchedEffect
                    }
                    if (!TubeOnboardingStore.done) {
                        replace(Screen.MhTubeOnboarding())
                        return@LaunchedEffect
                    }
                    TubeWidgetNav.pending = null
                    ModeStore.select(AppMode.MH_TUBE)
                    when (want) {
                        is TubeWidgetRequest.Video -> {
                            replace(Screen.MhTubeShell)
                            push(Screen.MhTubeWatch(want.videoId, want.title))
                        }
                        is TubeWidgetRequest.LocalPlaylist -> {
                            replace(Screen.MhTubeShell)
                            push(Screen.MhTubeLocalPlaylist(want.playlistId, want.name))
                        }
                        is TubeWidgetRequest.Playlist -> {
                            replace(Screen.MhTubeShell)
                            push(Screen.MhTubePlaylist(want.playlistId, ""))
                        }
                        is TubeWidgetRequest.Channel -> {
                            replace(Screen.MhTubeShell)
                            push(Screen.MhTubeChannel(want.channelId, ""))
                        }
                        is TubeWidgetRequest.Post -> {
                            replace(Screen.MhTubeShell)
                            push(Screen.MhTubePost(want.postId))
                        }
                        is TubeWidgetRequest.ChannelUrl -> {
                            replace(Screen.MhTubeShell)
                            val channelId =
                                dev.sourovstore.moviehouse.data.TubeClient
                                    .resolveChannelId(want.url)
                            if (channelId != null) {
                                push(Screen.MhTubeChannel(channelId, ""))
                            }
                        }
                        is TubeWidgetRequest.Destination -> {
                            if (want.dest == TubeWidgetDestination.RECOGNIZE) {
                                replace(Screen.MhTubeShell)
                                push(Screen.MhTubeRecognition)
                            } else if (want.dest == TubeWidgetDestination.RECAP) {
                                replace(Screen.MhTubeShell)
                                push(Screen.MhTubeRecap)
                            } else {
                                TubeWidgetNav.shellRequest = want.dest
                                if (top != Screen.MhTubeShell) replace(Screen.MhTubeShell)
                            }
                        }
                    }
                }

                // PlayOn remote control (night queue 1): the controlling
                // device asked this one to open a video. The receiver is
                // only ever started from inside MH Tube (Sync screen), so
                // the watch page pushes over wherever the viewer stands
                // in the mode; Back returns there. Consumed once.
                LaunchedEffect(TubePlayOnReceiver.openRequest, stack.last()) {
                    val want = TubePlayOnReceiver.openRequest
                        ?: return@LaunchedEffect
                    val top = stack.last()
                    if (!top.requiresSession) return@LaunchedEffect
                    TubePlayOnReceiver.openRequest = null
                    push(
                        Screen.MhTubeWatch(
                            want.videoId,
                            want.title,
                            want.positionMs,
                        ),
                    )
                }

                // The continue-watching widget redraws when the history changes,
                // never on a timer (see widget/MhTubeWidgets).
                LaunchedEffect(TubeHistoryStore.history) {
                    TubeWidgets.refreshRecent(this@MainActivity)
                }

                // The your-week widget redraws when a session lands in the
                // watch-time ledger, never on a timer of ours (the launcher
                // rolls its days over hourly — see widget/MhTubeWidgets).
                LaunchedEffect(TubeWatchStatsStore.sessions) {
                    TubeWidgets.refreshWeek(this@MainActivity)
                    // On repeat folds the same ledger, so it redraws with it.
                    TubeWidgets.refreshRepeat(this@MainActivity)
                }

                // The downloads widget redraws when the download engine
                // reports a change (a transfer moving, finishing, failing,
                // or a removal), never on a timer (see widget/MhTubeWidgets).
                LaunchedEffect(Downloads.revision) {
                    TubeWidgets.refreshDownloads(this@MainActivity)
                }

                // The playlist widgets redraw when a list or a video in
                // one changes, never on a timer (see widget/MhTubeWidgets).
                LaunchedEffect(TubePlaylistStore.playlists, TubePlaylistStore.allItems()) {
                    TubeWidgets.refreshPlaylist(this@MainActivity)
                }

                LaunchedEffect(WidgetNav.title, stack.last()) {
                    val want = WidgetNav.title ?: return@LaunchedEffect
                    if (stack.last() != Screen.Shell) return@LaunchedEffect
                    WidgetNav.title = null
                    Watch.open(this@MainActivity, Screen.Detail(want.first, want.second))
                }

                /*
                 * WHAT THE WIDGET DRAWS (owner, 2026-09-18)
                 * -------------------------------------------------------------------------
                 * The four posters on the home-screen widget are the first four of this
                 * viewer's own home page, written out whenever home loads. The widget itself
                 * never touches the network — see WidgetTiles.
                 */
                LaunchedEffect(allCards.size) {
                    if (allCards.isEmpty()) return@LaunchedEffect
                    WidgetTiles.publish(
                        this@MainActivity,
                        allCards.take(12).map { c ->
                            Triple(c.type, c.id, c.title to (c.poster ?: c.backdrop))
                        },
                    )
                }
                var episodeList by remember { mutableStateOf<List<Episode>>(emptyList()) }
                var seasonList by remember { mutableStateOf<List<SeasonRef>>(emptyList()) }
                var nextUp by remember { mutableStateOf<Card?>(null) }
                /** Which watch page the floating window belongs to, so a tap reopens it. */
                val scope = rememberCoroutineScope()

                // Resolving starts on the tap itself, so the servers are being measured
                // while the detail page is still painting.
                fun warm(c: Card) = dev.sourovstore.moviehouse.ui.nav.warm(scope, c)
                var lastPoster by remember { mutableStateOf<String?>(null) }

                // (৩) সেশনের পাহারা — শুধু অ্যাপ চালুর সময় নয়, সব সময়।
                // সাইন-আউট করলে বা সার্ভার সেশন বাতিল করলে (ব্যান, ডিভাইস সরানো,
                // ৯০ দিন শেষ) এই মুহূর্তেই স্ট্যাক ফেলে দিয়ে সাইন-ইন পর্দা আসে।
                // আগে টোকেন মুছে যেত কিন্তু পর্দা Shell-এই থাকত, তাই লগআউট করেও
                // ব্রাউজ ও প্লে চালিয়ে যাওয়া যেত — সেই ফাঁকটা এখানে বন্ধ।
                LaunchedEffect(Account.signedIn) {
                    val next = gatedStack(Account.signedIn, stack.toList())
                    if (next != stack.toList()) {
                        stack.clear()
                        stack.addAll(next)
                        tab = Tab.HOME
                        feed = null
                        episodeList = emptyList()
                        seasonList = emptyList()
                        nextUp = null
                        lastPoster = null
                        PlayCache.clear()
                        Handoff.clear()
                    }
                }


                // ১) বদলে ফেলা APK, root করা ফোন বা hooking টুল — এখানেই থামা
                if (guard.hostile) {
                    Box(Modifier.fillMaxSize().background(MhBg), contentAlignment = Alignment.Center) {
                        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("MovieHouse can't run here", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            Text(guard.reason, color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                    return@MovieHouseTheme
                }

                // ২) আপডেট — বাধ্যতামূলক হলে এখানেই আটকে যায়, ব্রাউজার ছাড়াই।
                //
                // ১.০.৯ পর্যন্ত শর্ত ছিল `mandatory == true`, অর্থাৎ নতুন ভার্সন থাকলেও
                // সেটা বাধ্যতামূলক ঘোষণা না করলে ইউজার কিছুই দেখত না — মালিক নিজেই
                // ১.০.৮-এ বসে থেকে ধরেছেন। এখন নিয়মটা বড় প্লাটফর্মের মতো: নতুন ভার্সন
                // থাকলেই একবার দেখানো হয়, “Later” চাপলে ওই ভার্সনের জন্য আর জ্বালানো
                // হয় না (ফোনেই মনে থাকে), আর Settings-এ সারিটা থেকে যায় যাতে যেকোনো
                // সময় নিজে থেকে আপডেট করা যায়।
                //
                // ২০২৬-১০-০৪ (মালিক): এটা আর পুরো পাতা নয়, পপ-আপ — পাসওয়ার্ড বসানোর
                // পপ-আপটার মতোই: ইউজার যেখানে ছিল সেখানেই থাকে, পেছনটা ঝাপসা হয়, উপরে
                // কার্ড ওঠে ([UpdateDialog])। বাধ্যতামূলক হলে কার্ডটা সরানো যায় না — নিয়ম
                // একই, শুধু চেহারা বদলেছে। কার্ডটা নিচে, পর্দার সবার উপরে আঁকা হয়।
                val newVersion = Updater.latest?.versionCode ?: 0
                val optionalUpdate = Updater.updateAvailable() && !updateSkipped &&
                    newVersion > Settings.skippedUpdate
                val showUpdate = startupDone && (forceUpdate || optionalUpdate)

                // ২.৫) পুরনো ইউজার, পাসওয়ার্ড এখনো বসায়নি — মালিকের নিয়ম: পাসওয়ার্ড
                // বসানোর আগে অ্যাপ চালানো যাবে না। কেউ লগআউট হয় না, কোনো মেইলও যায় না;
                // সার্ভার চলতি সেশনটাকেই প্রমাণ ধরে (`/v1/auth/password/set`)।
                // সুইচটা সার্ভারের হাতে (`app_config.password_required`), তাই নিয়ম
                // বদলাতে নতুন APK লাগে না।
                //
                // v8: এটা আর পুরো পাতা দখল করে না। ইউজার যেখানে ছিল সেখানেই থাকে,
                // পেছনের পর্দাটা ঝাপসা হয় আর তার উপরে পপ-আপ ওঠে — মালিকের চাওয়া
                // ঠিক এটাই। পপ-আপ বাইরে চাপ দিয়ে বা back চেপে বন্ধ করা যায় না,
                // তাই “পাসওয়ার্ড না বসিয়ে অ্যাপ চালানো যাবে না” নিয়মটা অটুট থাকে।
                // (আপডেটের পপ-আপ উঠে থাকলে পাসওয়ার্ডেরটা অপেক্ষা করে — একসাথে দুটো পপ-আপ নয়।)
                val mustSetPassword = startupDone && Account.needsPassword && !showUpdate

                Box(
                    Modifier
                        .fillMaxSize()
                        // blur() Android 12+ (API 31) থেকে কাজ করে; নিচের ভার্শনে সেটা
                        // চুপচাপ কিছু করে না, তাই সেখানে কালো পর্দাটাই আড়াল করে।
                        .then(if (mustSetPassword || showUpdate) Modifier.blur(18.dp) else Modifier)
                ) {
                /*
                 * THE SYSTEM'S FLOATING WINDOW HOLDS THE PICTURE, NOTHING ELSE.
                 * -------------------------------------------------------------
                 * The owner's screenshot of 1.2.5 in PiP is a black rectangle with our
                 * Download pill across it: the whole page was being shrunk into a window
                 * two inches wide. While the window is up, this draws the picture alone —
                 * the player itself is not touched, only which surface it draws on, so
                 * nothing reloads on the way in or on the way out.
                 */
                // Not while the full screen player is the one playing: it has its own
                // picture and its own PiP, and drawing this one over it would show a
                // paused surface in the window instead of the film.
                // The window's play/pause button follows the watch page's player too.
                LaunchedEffect(PlaybackHost.playing, Pip.active) { refreshPipActions() }
                // ONLY when THIS activity is the window (Home pressed on a watch page). The
                // in-app window is another activity's, and the app must go on showing its
                // pages underneath it — see WatchWindow.
                run {
                val cur = stack.last()
                screenState.SaveableStateProvider(navKey(cur)) {
                when (cur) {
                    Screen.Intro -> IntroScreen { replace(Screen.Welcome) }

                    Screen.Welcome -> WelcomeScreen(
                        posters = allCards,
                        // অ্যাকাউন্ট ছাড়া ভেতরে ঢোকা যায় না — দুই বোতামই একই পথে যায়
                        // (সাইন-ইন থাকলে mode picker, নইলে সাইন-ইন)।
                        onGetStarted = { replace(if (Account.signedIn) Screen.MySpace else Screen.Auth) },
                        onSignIn = { replace(if (Account.signedIn) Screen.MySpace else Screen.Auth) }
                    )

                    // সাইন-ইন/সাইন-আপ শেষ — পাসওয়ার্ড ঐ পর্দাতেই বসে গেছে, তাই mode
                    // picker-এ; MovieHouse বাছলে সেখান থেকে আজকের home-ই খোলে।
                    Screen.Auth -> AuthScreen(topInset = topInset) { replace(Screen.MySpace) }

                    // MY SPACE, THE FRONT DOOR (owner, 2026-12-10 — see ui.mode.MySpaceScreen):
                    // the animated branded screen behind the My Space tab and after sign-in.
                    // MovieHouse raises the profiles; entering one plays that profile's own
                    // intro in full, then the shell under that profile. MH Tube plays its own
                    // intro, then its home. Back walks out the way it came in.
                    Screen.MySpace -> MySpaceScreen(
                        onBack = {
                            doorAtProfiles = false
                            if (stack.size > 1) pop() else replace(Screen.Shell)
                        },
                        onEnterTube = { doorAtProfiles = false; replace(Screen.MhTubeIntro) },
                        onEnterProfile = { doorAtProfiles = false; replace(Screen.ProfileIntro) },
                        startAtProfiles = doorAtProfiles,
                    )

                    // A PROFILE'S OWN INTRO (owner, 2026-12-10): the MovieHouse ident in
                    // full, never skippable, then the shell under that profile — landing on
                    // the My Space contents when the door was opened from the My Space tab.
                    Screen.ProfileIntro -> IntroScreen {
                        tab = if (mySpaceFromTab) Tab.PROFILE else Tab.HOME
                        mySpaceFromTab = false
                        replace(Screen.Shell)
                    }

                    // MH TUBE INTRO (owner, 2026-12-10 — queue step 2, see ui.mode.MhTubeIntroScreen):
                    // plays only when entering MH Tube, never while moving inside it. After it,
                    // the Tube home shell (queue step 3).
                    Screen.MhTubeIntro -> MhTubeIntroScreen {
                        // First entry only: the topics + notifications flow
                        // (Flow parity, night queue 1) before the Tube home.
                        replace(
                            if (TubeOnboardingStore.done) Screen.MhTubeShell
                            else Screen.MhTubeOnboarding(),
                        )
                    }

                    // MH TUBE ONBOARDING (owner, 2026-12-10 — Flow parity,
                    // night queue 1, see ui.mode.MhTubeOnboarding): finishing
                    // or skipping lands on the Tube home; editing from the
                    // Tube settings returns to the settings page.
                    is Screen.MhTubeOnboarding -> TubeOnboardingScreen(
                        topInset = topInset,
                        editing = cur.editing,
                        onFinished = {
                            if (cur.editing) pop() else replace(Screen.MhTubeShell)
                        },
                        onCancel = { pop() },
                    )

                    // MH TUBE SHELL (owner, 2026-12-10 — queue step 3, see ui.mode.MhTubeShell):
                    // the mode's own home: Flow's bottom-tab arrangement, empty states until
                    // the innertube client (step 4) fills the tabs. Back inside the shell
                    // steps out to the picker; picking MovieHouse there lands on Shell.
                    // A Home feed row opens the watch page (queue step 5, second screen);
                    // a channel row opens the channel screen (fourth screen).
                    Screen.MhTubeShell -> MhTubeShellScreen(
                        topInset = topInset,
                        onSwitchMode = { replace(Screen.MySpace) },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onExpandMini = { id, title, positionMs, playedSeconds ->
                            push(Screen.MhTubeWatch(id, title, positionMs, playedSeconds))
                        },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenPost = { id -> push(Screen.MhTubePost(id)) },
                        onOpenLocalPlaylist = { id, name -> push(Screen.MhTubeLocalPlaylist(id, name)) },
                        onOpenMusicArtist = { id, name -> push(Screen.MhTubeMusicArtist(id, name)) },
                        onOpenMusicAlbum = { id, title -> push(Screen.MhTubeMusicAlbum(id, title)) },
                        onOpenSettings = { push(Screen.MhTubeSettings) },
                        onOpenCategories = { push(Screen.MhTubeCategories) },
                        onOpenNotifications = { push(Screen.MhTubeNotifications) },
                        onOpenNotes = { push(Screen.MhTubeNotes) },
                        onOpenRecap = { push(Screen.MhTubeRecap) },
                        onOpenRecognition = { push(Screen.MhTubeRecognition) },
                        onOpenMusicMoods = { push(Screen.MhTubeMusicMoods) },
                        onOpenMusicSeeAll = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params ?: "", title))
                        },
                    )

                    // MH TUBE WATCH (owner, 2026-12-10 — queue step 5, see ui.mode.MhTubeWatch):
                    // the player call + related videos on the innertube client, with its
                    // own small player — NOT the MovieHouse player (PlaybackHost), whose
                    // design is MovieBox titles only. A related row pushes the next video
                    // on top; Back walks back through the videos to the shell. The channel
                    // name opens the channel screen (fourth screen).
                    is Screen.MhTubeWatch -> TubeWatchScreen(
                        videoId = cur.videoId,
                        titleHint = cur.title,
                        startPositionMs = cur.startPositionMs,
                        initialPlayedSeconds = cur.initialPlayedSeconds,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onOpenVideoAt = { id, title, startMs ->
                            push(
                                Screen.MhTubeWatch(
                                    id, title,
                                    startPositionMs = startMs,
                                ),
                            )
                        },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenEqualizer = { push(Screen.MhTubeEqualizer) },
                        onOpenSearch = { query ->
                            // Flow's hashtag door: back to the shell,
                            // which stands on Search with these words.
                            TubeSearchMemory.pendingQuery = query
                            if (stack.any { it == Screen.MhTubeShell }) {
                                while (stack.last() != Screen.MhTubeShell) {
                                    screenState.removeState(navKey(stack.last()))
                                    stack.removeAt(stack.lastIndex)
                                }
                            } else {
                                replace(Screen.MhTubeShell)
                            }
                        },
                        onPlayAsShort = { video ->
                            // Flow closes the player and opens the
                            // reel at this video; here every watch
                            // page above the shell leaves and the
                            // shell stands on the Shorts tab.
                            TubeShortsMemory.requestOpen(video)
                            TubeShortsMemory.pendingTabOpen = true
                            if (stack.any { it == Screen.MhTubeShell }) {
                                while (stack.last() != Screen.MhTubeShell) {
                                    screenState.removeState(navKey(stack.last()))
                                    stack.removeAt(stack.lastIndex)
                                }
                            } else {
                                replace(Screen.MhTubeShell)
                            }
                        },
                    )

                    // MH TUBE CHANNEL (owner, 2026-12-10 — queue step 5, see ui.mode.MhTubeChannel):
                    // header + videos on the innertube client, opened from a channel row
                    // (Home feed, search) or a watch page's channel name. A video row
                    // pushes the watch page on top; a Community-tab post pushes its
                    // own page (fourteenth screen); Back returns to where the channel
                    // was opened from.
                    is Screen.MhTubeChannel -> TubeChannelScreen(
                        channelId = cur.channelId,
                        nameHint = cur.name,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onOpenPost = { id -> push(Screen.MhTubePost(id)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                    )

                    // MH TUBE POST (owner, 2026-12-10 — queue step 5, see ui.mode.MhTubePost):
                    // one community post from its /post/ link id, on the innertube client,
                    // opened from a post in a channel's Community tab. A shared video or
                    // playlist in the post pushes its own screen on top; Back returns to
                    // where the post was opened from.
                    is Screen.MhTubePost -> TubePostScreen(
                        postId = cur.postId,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                    )

                    // MH TUBE PLAYLIST (owner, 2026-12-10 — queue step 5, see ui.mode.MhTubePlaylist):
                    // header + numbered videos on the innertube client, opened from a
                    // playlist row (Home feed, search). A video row pushes the watch
                    // page on top; Back returns to where the playlist was opened from.
                    is Screen.MhTubePlaylist -> TubePlaylistScreen(
                        playlistId = cur.playlistId,
                        titleHint = cur.title,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                    )

                    // MH TUBE LOCAL PLAYLIST (owner, 2026-12-10 — queue step 5, see
                    // ui.mode.MhTubeLocalPlaylist): one of the viewer's own lists,
                    // on the local store — NOT a YouTube playlist. Opened from
                    // the Library tab; a video row pushes the watch page on top,
                    // Back returns to where the list was opened from.
                    is Screen.MhTubeLocalPlaylist -> TubeLocalPlaylistScreen(
                        playlistId = cur.playlistId,
                        nameHint = cur.name,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                    )

                    // MH TUBE MUSIC ARTIST (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeMusicArtist): header + Top songs +
                    // Albums + the answer's similar-to shelves as WEB_REMIX,
                    // opened from an artist name in a song row (Music tab,
                    // album page). An album, similar artist or playlist
                    // pushes its page on top, and a shelf's See all door
                    // pushes the generic Music browse page; Back returns
                    // to where the artist was opened from.
                    is Screen.MhTubeMusicArtist -> TubeMusicArtistScreen(
                        browseId = cur.browseId,
                        nameHint = cur.name,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenArtist = { id, name -> push(Screen.MhTubeMusicArtist(id, name)) },
                        onOpenAlbum = { id, title -> push(Screen.MhTubeMusicAlbum(id, title)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenSeeAll = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params ?: "", title))
                        },
                    )

                    // MH TUBE MUSIC ALBUM (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeMusicArtist): header + the songs in
                    // track order + the answer's similar-to shelves as
                    // WEB_REMIX, opened from an album name in a song row or
                    // an album card on an artist page. The artist name (or
                    // a similar album, artist or playlist) pushes its page
                    // on top; Back returns to where the album was opened
                    // from.
                    is Screen.MhTubeMusicAlbum -> TubeMusicAlbumScreen(
                        browseId = cur.browseId,
                        titleHint = cur.title,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenArtist = { id, name -> push(Screen.MhTubeMusicArtist(id, name)) },
                        onOpenAlbum = { id, title -> push(Screen.MhTubeMusicAlbum(id, title)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenSeeAll = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params ?: "", title))
                        },
                    )

                    // MH TUBE MOODS & GENRES (2026-12-12 — Music PART
                    // re-audit, see ui.mode.MhTubeMusicMoods): the mood/
                    // genre categories as WEB_REMIX, opened from the Music
                    // tab's door. A button pushes its browse page on top;
                    // Back returns to the shell.
                    Screen.MhTubeMusicMoods -> TubeMusicMoodsScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenMood = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params, title))
                        },
                    )

                    // MH TUBE MUSIC BROWSE (2026-12-12 — Music PART
                    // re-audit, see ui.mode.MhTubeMusicMoods): one mood's
                    // shelves as WEB_REMIX — and, since the artist see-all
                    // piece, one artist shelf's whole list the same way.
                    // A song plays in the screen's mini player; an album,
                    // artist or playlist row pushes its page on top; Back
                    // returns to the page that opened it.
                    is Screen.MhTubeMusicBrowse -> TubeMusicBrowseScreen(
                        browseId = cur.browseId,
                        params = cur.params,
                        titleHint = cur.title,
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenArtist = { id, name -> push(Screen.MhTubeMusicArtist(id, name)) },
                        onOpenAlbum = { id, title -> push(Screen.MhTubeMusicAlbum(id, title)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenSeeAll = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params ?: "", title))
                        },
                    )

                    // MH TUBE SETTINGS (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeSettings): the mode's own sectioned
                    // settings — playback, history & privacy, about — opened
                    // from the gear in the shell's top bar. Back returns to
                    // the shell.
                    Screen.MhTubeSettings -> TubeSettingsScreen(
                        onBack = { pop() },
                        onOpenEqualizer = { push(Screen.MhTubeEqualizer) },
                        onOpenSync = { push(Screen.MhTubeSync) },
                        onOpenTopics = { push(Screen.MhTubeOnboarding(editing = true)) },
                    )

                    // MH TUBE CATEGORIES (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeCategories): YouTube's Explore
                    // destinations — Live, Gaming, Music, News, Sports,
                    // Learning, Fashion — opened from the grid button in
                    // the shell's top bar. A video row pushes the watch
                    // page on top, a channel or playlist row its own page,
                    // a song row plays in the screen's mini player; an
                    // artist or album name pushes that page. Back returns
                    // to the shell.
                    Screen.MhTubeCategories -> TubeCategoriesScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                        onOpenPlaylist = { id, title -> push(Screen.MhTubePlaylist(id, title)) },
                        onOpenMusicArtist = { id, name -> push(Screen.MhTubeMusicArtist(id, name)) },
                        onOpenMusicAlbum = { id, title -> push(Screen.MhTubeMusicAlbum(id, title)) },
                        onOpenPost = { id -> push(Screen.MhTubePost(id)) },
                        onOpenMusicSeeAll = { id, params, title ->
                            push(Screen.MhTubeMusicBrowse(id, params ?: "", title))
                        },
                    )

                    // MH TUBE NOTIFICATIONS (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeNotifications): new uploads from the
                    // followed channels, grouped by channel — a local list,
                    // not YouTube's signed-in feed. Opened from the bell in
                    // the shell's top bar; a video row pushes the watch page
                    // on top, a channel header its channel screen; Back
                    // returns to the shell.
                    Screen.MhTubeNotifications -> TubeNotificationsScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                    )

                    // MH TUBE NOTES (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeNotes): the viewer's own notes
                    // about a video or a channel — a local list, not
                    // YouTube's signed-in feed. Opened from the Notes
                    // section of the Library tab; a moment tap pushes the
                    // watch page at that position, a subject tap its video
                    // or channel; Back returns to the shell.
                    Screen.MhTubeNotes -> TubeNotesScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title, at -> push(Screen.MhTubeWatch(id, title, at)) },
                        onOpenChannel = { id, name -> push(Screen.MhTubeChannel(id, name)) },
                    )

                    // MH TUBE RECAP (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeRecap): what the viewer actually
                    // watched and listened to, folded from the local
                    // watch-time ledger. Opened from the Recap section of
                    // the Library tab; a video row pushes the watch page;
                    // Back returns to the shell.
                    Screen.MhTubeRecap -> TubeRecapScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                    )

                    // MH TUBE EQUALIZER (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeEqualizer): the phone's own
                    // equalizer on the Tube players' sound — the device's
                    // preset names, and the viewer's own mix as faders.
                    // Opened from the Tube's settings and from the watch
                    // page's EQ button; Back returns to the opener.
                    Screen.MhTubeEqualizer -> TubeEqualizerScreen(
                        onBack = { pop() },
                    )

                    // MH TUBE SYNC (owner, 2026-12-10 — queue step 5,
                    // see ui.mode.MhTubeSync): a copy of this device's
                    // Tube lists as one file, sent through the share
                    // sheet and merged in from the file picker. Opened
                    // from the Tube's settings; Back returns to the shell.
                    Screen.MhTubeSync -> TubeSyncScreen(
                        onBack = { pop() },
                    )

                    // MH TUBE RECOGNIZE MUSIC (owner, 2026-12-10 — night
                    // queue 1, see ui.mode.MhTubeRecognition): the phone
                    // listens through the microphone; recognised songs are
                    // kept in a local history and a row opens its song.
                    // Opened from the microphone in the Music tab; Back
                    // returns to the shell.
                    Screen.MhTubeRecognition -> TubeRecognitionScreen(
                        topInset = topInset,
                        onBack = { pop() },
                        onOpenVideo = { id, title -> push(Screen.MhTubeWatch(id, title)) },
                    )

                    // সেটিংস → পাসওয়ার্ড বদলানো (এখানে ফেরার পথ আছে)
                    Screen.SetPassword -> SetPasswordScreen(
                        topInset = topInset,
                        mandatory = false,
                        onDone = { if (stack.size > 1) pop() else replace(Screen.Shell) },
                        onBack = { if (stack.size > 1) pop() else replace(Screen.Shell) },
                    )

                    // কী কী নতুন + সাপোর্ট (Telegram, Facebook)। সেটিংস থেকে খোলা যায়,
                    // তাই আপডেট না থাকলেও ইউজার সাপোর্টের দরজা খুঁজে পায়।
                    Screen.WhatsNewPage -> WhatsNewScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                    )

                    Screen.Admin -> AdminScreen(topInset = topInset, bottomInset = bottomInset, onBack = { pop() })

                    Screen.Shell -> Box(Modifier.fillMaxSize().background(MhBg)) {
                        // Whether the gateway offers Clips and Music at all. Asked once, and
                        // false until it answers: a bar entry that leads nowhere is worse
                        // than one that appears a moment late.
                        LaunchedEffect(Unit) {
                            runCatching { MovieBoxClient.hasClips() }.onSuccess { hasClips = it }
                            runCatching { MovieBoxClient.hasMusic() }.onSuccess { hasMusic = it }
                        }
                        // প্রতিটি ট্যাবের নিজের অবস্থান আলাদা করে জমা থাকে — ট্যাব বদলে
                        // ফিরে এলেও হোমের স্ক্রল যেখানে ছিল সেখানেই।
                        screenState.SaveableStateProvider("shell:" + tab.name) {
                        when (tab) {
                            Tab.HOME -> HomeScreen(
                                feed = feed,
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                                onSearch = { tab = Tab.SEARCH },
                                onNotifications = { push(Screen.Notifications) },
                                onProfile = {
                                    // Quick-switch: the door, straight at the profiles.
                                    doorAtProfiles = true
                                    mySpaceFromTab = false
                                    push(Screen.MySpace)
                                },
                                onScrolling = { scrolling = it },
                                // A SHORT SHELF OPENS CLIPS, AND BACK COMES STRAIGHT BACK
                                // (owner, 2026-09-20). *“ট্যাপ করলে Clips খুলবে, Back করলে ঠিক
                                // আগের হোমপেজের জায়গায় ফিরবে”*. Clips is a tab, so this is a
                                // tab switch; where the home page was is the page's own saved
                                // state (MbHomeMemory + SaveableStateProvider), so the position
                                // is waiting when this switch comes back. Home is remembered as
                                // the tab to return to only when the viewer was already on
                                // Home — a tap on the Clips tab in the bar must still be able
                                // to leave by the bar.
                                onOpenClips = { shelf, cards, at ->
                                    ClipsSeed.open(shelf.id, cards, at)
                                    clipsBackTo = Tab.HOME
                                    tab = Tab.CLIPS
                                },
                                // A platform logo on the Library row opens that platform's
                                // grid (owner, 2026-10-08); Back comes straight back to Home.
                                onOpenPlatform = { p -> push(Screen.LibraryBrowse(p.slug, p.name, p.logo)) },
                                // Live Sports (owner, 2026-11-18): the top bar's pill and the
                                // rail's See All open the hub; a banner opens its match.
                                onOpenLiveHub = { push(Screen.LiveHub) },
                                onOpenLiveEvent = { e ->
                                    push(
                                        Screen.LiveWatch(
                                            links = e.links,
                                            title = e.title,
                                            sub = e.category + if (e.eventName.isNotBlank() && e.eventName != e.title) " · " + e.eventName else "",
                                            logo = e.eventLogo,
                                            startUtc = e.startUtc,
                                            endUtc = e.endUtc,
                                        )
                                    )
                                },
                            )
                            /*
                             * Clips and Music: their own sections, side by side, exactly as
                             * the owner asked on 2026-09-15 — and off the home page.
                             */
                            Tab.CLIPS -> ClipsScreen(
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                                // A clip owns the whole screen for as long as Clips is on it
                                // (owner, 2026-09-16): the bar used to come back on a pause
                                // and on every sheet, covering the very sheet it opened. The
                                // way out is the arrow in the top-left corner, below.
                                onImmersive = { scrolling = it },
                                // BACK GOES WHERE CLIPS WAS OPENED FROM (owner, 2026-09-20):
                                // from a short shelf on the home page, back to that shelf's
                                // own place on the home page; from the bar's own Clips tab,
                                // back to home as before.
                                onBack = {
                                    val to = clipsBackTo
                                    clipsBackTo = null
                                    if (to == null) ClipsSeed.clear()
                                    tab = to ?: Tab.HOME
                                    scrolling = false
                                },
                            )
                            Tab.MUSIC -> MusicScreen(
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                            )
                            Tab.SEARCH -> SearchScreen(
                                trending = feed?.rows?.firstOrNull { it.id == "trending" }?.items
                                    ?: allCards.take(20),
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onBack = { tab = Tab.HOME },
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                                onScrolling = { scrolling = it }
                            )
                            Tab.DOWNLOADS -> DownloadsScreen(
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onPlay = { downloadId ->
                                    push(Screen.OfflineWatch(downloadId))
                                },
                                // A row that sits on another phone of this account: the file
                                // cannot travel, so the tap goes to the title's own page where
                                // Download works exactly as it always has.
                                onOpenTitle = { type, id -> push(Screen.Detail(type, id)) },
                                onOpenCard = { c -> push(Screen.Detail(c.type, c.id, c)) },
                            )
                            Tab.PROFILE -> ProfileScreen(
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onSettings = { push(Screen.SettingsPage) },
                                onNotifications = { push(Screen.Notifications) },
                                onFeedback = { push(Screen.Feedback) },
                                onHistory = { push(Screen.History) },
                                onAdmin = { push(Screen.Admin) },
                                onMyList = { push(Screen.MyListPage) },
                                onDownloads = { tab = Tab.DOWNLOADS },
                                onPlatforms = { push(Screen.PlatformsPage) },
                                onTvSignIn = { push(Screen.TvSignIn()) },
                                onLegal = { page -> push(Screen.Legal(page)) },
                                // Continue watching: the same resume as Watch history.
                                onResume = { h ->
                                    lastPoster = h.poster
                                    push(resumePage(h), poster = h.poster)
                                },
                            )
                        }
                        }
                        // First open, once: the home-screen widget is offered the way the
                        // reference app offers its own, in our colours (WidgetOffer). It waits
                        // for the feed so it never covers an empty page, and it is never shown
                        // where the launcher cannot pin a widget at all.
                        val canOfferWidget = remember { MhWidget.canPin(this@MainActivity) }
                        if (!Settings.widgetOffered && canOfferWidget && feed != null &&
                            tab == Tab.HOME && !mustSetPassword && !showUpdate
                        ) {
                            WidgetOffer(
                                onAdd = {
                                    Settings.markWidgetOffered()
                                    MhWidget.requestPin(this@MainActivity)
                                },
                                onSkip = { Settings.markWidgetOffered() },
                            )
                        }
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            BottomBar(
                                selected = tab,
                                visible = !scrolling,
                                bottomInset = bottomInset,
                                // Drawn only when the gateway really offers them, so an
                                // entry never leads to an empty section.
                                clips = hasClips,
                                music = hasMusic,
                                onSelect = {
                                    if (it == Tab.PROFILE) {
                                        // My Space is a front door (owner, 2026-12-10):
                                        // the animated mode/profile screen opens first.
                                        mySpaceFromTab = true
                                        push(Screen.MySpace)
                                    } else {
                                        tab = it; scrolling = false
                                    }
                                }
                            )
                        }
                    }

                    Screen.Notifications -> NotificationsScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        newReleases = feed?.rows?.firstOrNull { it.id == "new" }?.items
                            ?: feed?.rows?.firstOrNull { it.id == "airing" }?.items ?: emptyList(),
                        onBack = { pop() },
                        onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) }
                    )

                    Screen.Feedback -> dev.sourovstore.moviehouse.ui.profile.FeedbackScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                    )

                    Screen.SettingsPage -> SettingsScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onWhatsNew = { push(Screen.WhatsNewPage) },
                        onSetPassword = { push(Screen.SetPassword) },
                        // “Later” is remembered per version; asking for the update from
                        // Settings simply forgets that answer, and the update page opens.
                        onUpdate = {
                            Settings.updateSkippedUpdate(0)
                            updateSkipped = false
                        },
                    )

                    Screen.PlatformsPage -> dev.sourovstore.moviehouse.ui.about.PlatformsScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onTvSignIn = { push(Screen.TvSignIn()) },
                    )

                    is Screen.TvSignIn -> dev.sourovstore.moviehouse.tvlink.TvSignInScreen(
                        initialCode = cur.code,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                    )

                    is Screen.Legal -> dev.sourovstore.moviehouse.ui.about.LegalScreen(
                        page = cur.page,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                    )

                    is Screen.LibraryBrowse -> dev.sourovstore.moviehouse.ui.library.LibraryBrowseScreen(
                        ott = cur.ott,
                        name = cur.name,
                        logo = cur.logo,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                    )

                    Screen.LiveHub -> dev.sourovstore.moviehouse.ui.live.LiveHubScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onOpenEvent = { e ->
                            push(
                                Screen.LiveWatch(
                                    links = e.links,
                                    title = e.title,
                                    sub = e.category + if (e.eventName.isNotBlank() && e.eventName != e.title) " · " + e.eventName else "",
                                    logo = e.eventLogo,
                                    startUtc = e.startUtc,
                                    endUtc = e.endUtc,
                                )
                            )
                        },
                    )

                    // Never a stack page any more (owner, 2026-11-23): the live player
                    // lives at the app root in LiveHost, so its mini window survives
                    // leaving for the main Home. Every door that used to push this
                    // screen — the hub, the Home rail, share links — lands in the host
                    // instead, and this entry takes itself off the stack.
                    is Screen.LiveWatch -> LaunchedEffect(cur) {
                        dev.sourovstore.moviehouse.ui.live.LiveHost.openSports(
                            this@MainActivity,
                            links = cur.links,
                            title = cur.title,
                            sub = cur.sub,
                            logo = cur.logo,
                            startUtc = cur.startUtc,
                            endUtc = cur.endUtc,
                        )
                        if (stack.size > 1 && stack.last() == cur) stack.removeAt(stack.lastIndex)
                    }

                    Screen.MyListPage -> dev.sourovstore.moviehouse.ui.history.MyListScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onOpen = { c -> push(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null)) },
                    )

                    Screen.History -> HistoryScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onResume = { h ->
                            lastPoster = h.poster
                            push(resumePage(h), poster = h.poster)
                        }
                    )

                    // Never on this stack any more (see push): if something puts one here, it
                    // goes where watch pages live.
                    is Screen.Detail, is Screen.Play, is Screen.PlayOffline, is Screen.OfflineWatch -> LaunchedEffect(cur) {
                        if (stack.size > 1 && stack.last() == cur) stack.removeAt(stack.lastIndex)
                        Watch.open(this@MainActivity, cur)
                    }
                }
                }

                /**
                 * THE WINDOW HANDS THE PAGE BACK, AND IT IS THE SAME PAGE
                 * (owner, 2026-09-25: the window expands and the film restarts from 0:00
                 * with a spinner.)
                 * ------------------------------------------------------------------
                 * The page used to be rebuilt from the title's type and id alone, without
                 * the card it was opened with, so it was a DIFFERENT `Screen.Detail` —
                 * Compose pushed a second page, the fresh page did not know the subject the
                 * film is playing from, and asking for “this title” with an unknown subject
                 * is not the running stream, so the host stopped it and started again at
                 * zero. That is the 0:00/0:00 in his recording. The page the window belongs
                 * to is kept whole ([WatchWindow.from]), and when it is still in the stack
                 * the viewer is taken back to it instead of a copy being laid on top.
                 *
                 * The expand button now arrives here as an intent from the window's own activity, so
                 * this one route serves both the platform's window and the drawn one.
                 */
                fun reopenWatchPage() {
                    val back = WatchWindow.from ?: miniFrom ?: return
                    PlaybackHost.mini = false
                    WatchWindow.clearFallback()
                    Watch.open(this@MainActivity, back, byViewer = false)
                }

                // The drawn window: on a phone that cannot have the platform's — Android 7
                // (minSdk 24, PiP starts at 26) or a device without the picture-in-picture
                // feature — and on a phone whose platform window came out as the whole page
                // instead of a window (owner's recording, 2026-09-28; see
                // WatchWindowActivity.onPictureInPictureModeChanged). Never together with
                // the platform's window: two windows is what the owner spent 1.2.31 asking
                // us to stop doing.
                if (WatchWindow.fallback && !Pip.windowUp && PlaybackHost.mini && PlaybackHost.live) {
                    MiniWindow(onOpen = { reopenWatchPage() })
                }

                // The live player is NOT composed here any more (owner,
                // 2026-11-24): it lives in its own activity (LiveActivity),
                // so the platform's window can float it over this task —
                // one window, inside the app and outside it. See LiveHost.
                }
                }

                if (showUpdate) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                    UpdateDialog(
                        mandatory = forceUpdate,
                        onSkip = {
                            updateSkipped = true
                            if (newVersion > 0) Settings.updateSkippedUpdate(newVersion)
                        },
                    )
                }
                if (limitHit) {
                    val profile = ProfileStore.active
                    Box(
                        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 36.dp),
                        ) {
                            Text(
                                "Time's up for today",
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                (profile?.name ?: "This profile") +
                                    " has watched today's limit. It opens again tomorrow.",
                                color = Color(0xFFB3B3B3),
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(28.dp))
                            Button(
                                onClick = {
                                    limitHit = false
                                    doorAtProfiles = true
                                    mySpaceFromTab = false
                                    push(Screen.MySpace)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MhRed),
                            ) {
                                Text("Switch profile", color = Color.White)
                            }
                        }
                    }
                }
                // Flow's Hide in recent apps: blank preview on
                // Android 13+, FLAG_SECURE (also blocks screenshots)
                // below it, only while the app lock is on.
                LaunchedEffect(
                    TubeSettingsStore.appLockEnabled,
                    TubeSettingsStore.appLockHideInRecents,
                ) {
                    val hide = TubeSettingsStore.appLockEnabled &&
                        TubeSettingsStore.appLockHideInRecents
                    if (Build.VERSION.SDK_INT >= 33) {
                        setRecentsScreenshotEnabled(!hide)
                    } else if (hide) {
                        window.addFlags(
                            android.view.WindowManager.LayoutParams
                                .FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(
                            android.view.WindowManager.LayoutParams
                                .FLAG_SECURE,
                        )
                    }
                }
                if (mustSetPassword) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                    SetPasswordDialog(
                        onDone = {
                            /* সাইন-ইনের পথে থাকলে mode picker-এ ঢুকিয়ে দাও; অন্যথায় ইউজার
                               যেখানে ছিল ঠিক সেখানেই থাকে — পপ-আপ শুধু মিলিয়ে যায়। */
                            if (stack.last() == Screen.Welcome || stack.last() == Screen.Intro ||
                                stack.last() == Screen.Auth
                            ) replace(Screen.MySpace)
                        },
                    )
                }
                // The app lock stands over everything (never over the
                // PiP window itself, which keeps playing like Flow's).
                if (TubeAppLock.locked == true && !inOwnPip) {
                    TubeAppLockScreen()
                }
                // Flow's Time's up page stands over the app, held
                // back from the PiP window like the app lock.
                if (TubeWellbeing.timesUp && !inOwnPip) {
                    TubeTimesUpScreen()
                }
            }
        }
    }
}

