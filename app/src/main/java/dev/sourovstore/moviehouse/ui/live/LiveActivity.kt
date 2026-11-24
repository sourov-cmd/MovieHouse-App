package dev.sourovstore.moviehouse.ui.live

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme

/**
 * THE LIVE PLAYER IS ITS OWN ACTIVITY, AND IT FLOATS AS ITSELF
 * (owner, 2026-11-24 — the PiP round)
 * =============================================================================
 * His 1.2.65 test, proven from his screenshots and the code both: Live's
 * in-app floating window was a box DRAWN inside MainActivity (a copy of
 * the film window's chrome at an approximated size), while the outside
 * window was the platform's own — two windows, two sizes, and his rule
 * since 1.2.62 is one PiP, the same inside and outside.
 *
 * The film player settled this in 1.2.34 by giving the watch page its own
 * activity (WatchActivity — the reference app's own shape, read out of
 * its manifest): the page that is already on screen, picture already
 * drawing, asks the platform for its window. No second activity, no
 * surface handed between tasks, home a real page underneath. Live takes
 * the same shape here: the hub and Home stay in MainActivity; the player
 * lives in this activity, in its own task; Back and Home float THIS
 * activity. The drawn mini inside the player survives only on a phone
 * where the platform window cannot run at all.
 *
 * The player itself is unchanged — LiveHostPlayer over LiveSession; this
 * activity is only its new home, plus the three lifecycle duties
 * MainActivity used to perform for it (the PiP callback, the Home float,
 * and stopping the sound when the viewer truly leaves).
 */
class LiveActivity : ComponentActivity() {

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LiveHost.register(this)
        if (LiveHost.target == null) {
            // Started with nothing to play (a stale intent): go away.
            finish()
            return
        }
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                // The player closed itself (the page's Back out): this
                // activity's work is done.
                if (LiveHost.target == null) {
                    LaunchedEffect(Unit) { finish() }
                }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    val status = WindowInsets.statusBars.asPaddingValues()
                    val nav = WindowInsets.navigationBars.asPaddingValues()
                    LiveHostPlayer(
                        topInset = status.calculateTopPadding(),
                        bottomInset = nav.calculateBottomPadding(),
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        LiveHost.unregister(this)
        // On some phones dismissing the window destroys the activity
        // without a "left the window" call first (the film watch page's
        // note, and the owner's 2026-11-25 test): a finishing activity
        // ends the session, so no sound outlives the player.
        if (isFinishing) LiveSession.close()
        super.onDestroy()
    }

    /** The platform telling us this activity is now the floating window,
     * or is not any more — the same bookkeeping MainActivity keeps. */
    override fun onPictureInPictureModeChanged(inPip: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(inPip, config)
        if (inPip && Pip.plausibleWindow(
                config.screenWidthDp, config.screenHeightDp, screenWidthDp, screenHeightDp,
            )
        ) {
            Settings.rememberPipWindow(config.screenWidthDp, config.screenHeightDp)
        }
        Pip.active = inPip
        if (inPip) Pip.claimWindow(this) else Pip.windowGone(this)
        if (!inPip) {
            // Two ways out of the window: expand (this activity comes back
            // to the front, STARTED) or the close cross (the platform stops
            // it). The cross ends the session here and now - the film watch
            // page's own step (WatchActivity), taken after the owner's
            // 2026-11-25 test: he closed the window and the sound played on
            // until the whole app was closed, because nothing on this
            // activity ever closed the session on the way out.
            val closed = isFinishing || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (closed) {
                LiveSession.close()
                finish()
            }
        }
    }

    /** Home, while a match is playing: float this activity (the duty
     * MainActivity performed for Live until the player moved here). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        rememberScreenSize()
        if (Pip.windowUp) return
        val live = Pip.Frontmost.fullscreen ?: return
        if (Settings.pip && live.started && live.wantsToPlay && Pip.supported(this)) {
            Pip.enter(this, live.aspect)
        }
    }

    override fun onStop() {
        super.onStop()
        // Truly leaving the player (not into its window — in the window
        // this activity is still the visible picture): the sound stops
        // with the page, the owner's standing rule.
        if (!isInPictureInPictureMode && !isChangingConfigurations) {
            LiveSession.player?.pause()
        }
    }
}
