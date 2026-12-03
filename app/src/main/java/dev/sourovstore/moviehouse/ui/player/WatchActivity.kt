package dev.sourovstore.moviehouse.ui.player

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.Lifecycle
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Episode
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.PlayCache
import dev.sourovstore.moviehouse.data.SeasonRef
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.isMovieBox
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadNav
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.detail.DetailScreen
import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.nav.navKey
import dev.sourovstore.moviehouse.ui.nav.warm
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import java.lang.ref.WeakReference

/**
 * THE WATCH PAGE IS ITS OWN ACTIVITY, AND IT IS THE FLOATING WINDOW ITSELF (1.2.34)
 * =============================================================================
 * THE OWNER, 2026-09-29, on his recording of the in-app window: *“App এর বাইরেরটা প্রায় ঠিক
 * থাকলেও ভিতরেরটা একদম বাজে মার্কা কাজ-বাজ করে … যখন তখন আবার কোনো ভিডিও থেকে Back করলে একটা
 * পূর্ণ পেজের মতো PIP আসে”*.
 *
 * Measured frame by frame (990 frames, 30 fps): every Back — 0.67 s, 18.1 s, 25.8 s — shows
 * ~0.3 s of an empty page, one frame of home, then a BLACK FULL-SCREEN page with the film in
 * the middle, which only then shrinks. Dragging the in-app window moved the platform's menu
 * while the picture chased it a frame or three behind, at another size, leaving black
 * rectangles on the page; ⏸ in that menu did nothing; and at 31.75 s the audio went to
 * absolute zero with only the gear left in the window.
 *
 * Cause: up to 1.2.33 Back did not float the page the viewer was looking at. It went home
 * first, then STARTED a second activity in a new task, full screen and black, moved the
 * picture onto a new surface there, and only then asked the platform for a window — on a
 * brand-new task that had not finished appearing. That black activity is the "full page";
 * the surface moving between two activities in two tasks is the picture lagging behind the
 * menu. Outside the app none of it happened, because Home put the page that was ALREADY on
 * screen into the window.
 *
 * The reference app does exactly that, everywhere. Read out of its own manifest with aapt2
 * (2026-09-29, no decompilation): `com.transsion.moviedetail.activity.MovieDetailActivity` —
 * their whole title page, player included — carries `supportsPictureInPicture=true` and its
 * own `taskAffinity`, standard launch mode; their home is another activity. So this is now
 * our shape too: the title page and the full screen player live here, and Back or Home ask
 * the platform to float THIS activity, already on screen, with its picture already drawing.
 * No second activity, no black page, no surface hand-over between tasks, and home stays a
 * real, touchable page in its own task underneath.
 */
internal object Watch {

    /** What the next [WatchActivity] should show. In-process only: the Screen carries a Card. */
    private data class Pending(val screen: Screen, val byViewer: Boolean, val poster: String?)

    @Volatile
    private var pending: Pending? = null

    /** Every watch page alive right now, oldest first. */
    private val pages = ArrayList<WeakReference<WatchActivity>>()

    internal fun register(a: WatchActivity) {
        pages.removeAll { it.get() == null || it.get() === a }
        pages.add(WeakReference(a))
    }

    internal fun unregister(a: WatchActivity) {
        pages.removeAll { it.get() == null || it.get() === a }
    }

    internal fun alive(): List<WatchActivity> =
        pages.mapNotNull { it.get() }.filter { !it.isFinishing && !it.isDestroyed }

    /** The watch page that is the floating window at this moment, if any. */
    internal fun floating(): WatchActivity? = alive().firstOrNull { it.inPip }

    /**
     * Set when the viewer left the app (Home, recents) from a watch page that did NOT float.
     * The launcher icon opens the app's own task, so without this he would come back to
     * home instead of the page he left.
     */
    @Volatile
    internal var leftFromWatch = false

    internal fun take(): Triple<Screen, Boolean, String?>? {
        val p = pending ?: return null
        pending = null
        return Triple(p.screen, p.byViewer, p.poster)
    }

    /**
     * Open a title page (or the full screen player) from home, search, history, downloads,
     * the widget. The owner's rule of 2026-09-27 — *“PIP থাকা অবস্থায় অন্য ভিডিও চালু করলে PIP
     * বন্ধ হয়ে ভিডিও চালু হবে”* — so any watch page still around is closed first (a floating
     * one ends its film on the way out), except when he opened the very film that is
     * floating: then the window simply grows back into its page, at the same second.
     */
    internal fun open(context: Context, screen: Screen, byViewer: Boolean = true, poster: String? = null) {
        // A FILM START CLOSES A FLOATING LIVE WINDOW (owner, 2026-11-26,
        // his 1.2.70 test): the mirror of the Live door's step in
        // LiveHost.present. Mutual pause alone left the match's window
        // floating over the film — two windows at once, where the big
        // platforms keep one. Only a window that really is floating is
        // closed; a Live player merely open in its own task is left to
        // the pause it already gets.
        dev.sourovstore.moviehouse.ui.live.LiveHost.activityAlive()
            ?.takeIf { Pip.activeFor(it) }
            ?.let {
                dev.sourovstore.moviehouse.ui.live.LiveHost.close()
                it.finish()
            }
        val floating = floating()
        // Which route asked, in the log: a page that grew back without the viewer's tap on the
        // window must be traceable to the caller that opened it (t90 c3, 2026-09-29).
        Perf.mark("watch.open ${screen::class.simpleName} byViewer=$byViewer floating=${floating != null} same=${floating?.shows(screen) == true} from=${Throwable().stackTrace.drop(1).take(4).joinToString(">") { it.fileName + ":" + it.lineNumber }}")
        if (floating != null && floating.shows(screen) && expand(context, floating)) return
        alive().forEach { it.finishQuietly() }
        pending = Pending(screen, byViewer, poster)
        context.startActivity(
            // NO_USER_ACTION: home's onUserLeaveHint floats a playing clip; opening a title
            // is not the viewer leaving the app.
            Intent(context, WatchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        )
    }

    internal fun openOnTop(from: WatchActivity, screen: Screen, poster: String?) {
        pending = Pending(screen, true, poster)
        /*
         * NOT A "USER LEAVING" (measured 2026-09-29, t87): a user-started launch calls the
         * page's onUserLeaveHint, which is where Home floats the page — so opening For you
         * asked the platform to float the page being covered. This flag says it is not the
         * viewer leaving; it is the viewer going deeper.
         */
        from.startActivity(
            Intent(from, WatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        )
    }

    /** Bring a floating watch page back to full size. */
    internal fun expand(context: Context, page: WatchActivity): Boolean = runCatching {
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        val task = am.appTasks.firstOrNull { t ->
            val info = t.taskInfo
            val id = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.taskId else info.persistentId
            id == page.taskId
        } ?: return false
        task.moveToFront()
        Perf.mark("watch.expand moveToFront task=${page.taskId}")
        true
    }.getOrDefault(false)

    /** The app's own task (home) in front, under a window that is floating. */
    /** Set by [homeToFront]: the page being covered by home is not the viewer leaving. */
    @Volatile
    internal var homeBroughtAt = 0L

    internal fun homeToFront(context: Context) {
        homeBroughtAt = android.os.SystemClock.elapsedRealtime()
        val moved = runCatching {
            val am = context.getSystemService(ActivityManager::class.java) ?: return@runCatching false
            val task = am.appTasks.firstOrNull {
                it.taskInfo?.baseActivity?.className == dev.sourovstore.moviehouse.MainActivity::class.java.name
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
        Perf.mark("watch.homeToFront moved=$moved")
    }

    /** From the launcher icon: the watch page the viewer left is brought back in front. */
    internal fun restoreIfLeft(context: Context): Boolean {
        if (!leftFromWatch) return false
        leftFromWatch = false
        val page = alive().lastOrNull { !it.inPip } ?: return false
        return expand(context, page)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class WatchActivity : FragmentActivity() {

    private val stack = mutableStateListOf<Screen>()
    private var openedForward by mutableStateOf<Pair<String, Int>?>(null)

    /** True while THIS activity is the platform's floating window. */
    internal var inPip by mutableStateOf(false)
        private set

    /** The page's size before it floated, so it can stay laid out, unseen, while floating. */
    private var pageWidthPx = 0
    private var pageHeightPx = 0

    private var closingQuietly = false
    private var wasPlayingWhenStopped = false

    internal fun shows(screen: Screen): Boolean {
        val top = stack.lastOrNull() ?: return false
        return when {
            screen is Screen.Detail && top is Screen.Detail -> screen.type == top.type && screen.id == top.id
            screen is Screen.Detail && top is Screen.Play -> screen.type == top.type && screen.id == top.id
            screen is Screen.OfflineWatch && top is Screen.OfflineWatch -> screen.downloadId == top.downloadId
            screen is Screen.OfflineWatch && top is Screen.PlayOffline -> screen.downloadId == top.downloadId
            else -> false
        }
    }

    /** True when the film the host is playing belongs to a page of this activity. */
    private fun ownsFilm(): Boolean {
        val t = PlaybackHost.target ?: return false
        return stack.any { s ->
            when (s) {
                is Screen.Detail -> PlaybackHost.offlineId == null && s.type == t.type && s.id == t.id
                is Screen.Play -> PlaybackHost.offlineId == null && s.type == t.type && s.id == t.id
                is Screen.OfflineWatch -> PlaybackHost.offlineId == s.downloadId
                is Screen.PlayOffline -> PlaybackHost.offlineId == s.downloadId
                else -> false
            }
        }
    }

    /** A page that floats as itself: a title's watch page, or a download's. */
    private fun floatsAsPage(s: Screen?): Boolean = s is Screen.Detail || s is Screen.OfflineWatch

    /** Closed by the app (another title was opened from home): leave without a sound. */
    internal fun finishQuietly() {
        closingQuietly = true
        // A floating page is holding the film the viewer is walking away from: it ends here,
        // and the new page starts its own (owner, 2026-09-27).
        if (inPip && ownsFilm()) PlaybackHost.close()
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val first = Watch.take()
        if (first == null || !Account.signedIn) {
            // Recreated by the system after the process died: there is no page to rebuild
            // (the Screen is not parcelable), and home is the honest place to land.
            finish()
            return
        }
        Watch.register(this)
        Settings.init(applicationContext)
        stack.add(first.first)
        if (first.second) {
            (first.first as? Screen.Detail)?.let { openedForward = it.type to it.id }
        }
        // A page is open: any drawn stand-in window (phones without PiP) steps aside.
        if (WatchWindow.fallback) {
            WatchWindow.clearFallback()
            PlaybackHost.mini = false
        }
        setContent { MovieHouseTheme { Content(first.third) } }
    }

    @Composable
    private fun Content(firstPoster: String?) {
        val scope = rememberCoroutineScope()
        val screenState = rememberSaveableStateHolder()
        var episodeList by remember { mutableStateOf<List<Episode>>(emptyList()) }
        var seasonList by remember { mutableStateOf<List<SeasonRef>>(emptyList()) }
        var nextUp by remember { mutableStateOf<Card?>(null) }
        var lastPoster by remember { mutableStateOf(firstPoster) }
        var lastBlur by remember { mutableStateOf<String?>(null) }
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        // Signed out anywhere (or the session revoked): no watch page survives it.
        LaunchedEffect(Account.signedIn) { if (!Account.signedIn) finish() }

        // The window's ⏯ follows the film, from the activity that IS the window.
        LaunchedEffect(Pip.Frontmost.playing, inPip) {
            if (inPip) Pip.update(Pip.Frontmost.aspect, Pip.Frontmost.playing)
        }

        // A floating page whose film is over — closed, failed, or replaced by a film another
        // page started — has nothing left to float. NOT while the next episode is being
        // fetched: the notification's ⏭ (BackgroundPlay/MediaNav) re-opens the host, and for
        // that moment `live` is false (no source chosen yet) — measured on the lab emulator,
        // 2026-09-29: the window closed itself on ⏭ ("watch.pip film gone -> finish") and the
        // sound went on with no page to come back to.
        LaunchedEffect(inPip, PlaybackHost.target, PlaybackHost.failed, Pip.Frontmost.fullscreen) {
            val top = stack.lastOrNull()
            if (inPip && floatsAsPage(top) && (PlaybackHost.target == null || PlaybackHost.failed || !ownsFilm())) {
                Perf.mark("watch.pip film gone -> finish")
                closingQuietly = true
                finish()
            }
        }

        fun openTitle(c: Card) {
            warm(scope, c)
            startWatchPage(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null), c.poster)
        }

        BackHandler(enabled = !inPip) { back() }

        val cur = stack.lastOrNull() ?: return
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .then(
                    if (inPip && floatsAsPage(cur) && pageWidthPx > 0 && pageHeightPx > 0) {
                        /*
                         * FLOATING: THE PAGE STAYS, UNSEEN, AT ITS OWN SIZE
                         * -------------------------------------------------------------
                         * Kept composed and laid out at the size it had on screen, but
                         * placed outside the window, so that expand brings back the very
                         * same page — same scroll, same Resources, nothing reloaded (his
                         * recording shows Resources loading again on every expand, 14.8 s and
                         * 24.1 s) — while the window itself shows the picture only.
                         */
                        Modifier.layout { m, c ->
                            val p = m.measure(Constraints.fixed(pageWidthPx, pageHeightPx))
                            layout(c.maxWidth, c.maxHeight) { p.place(c.maxWidth * 3, 0) }
                        }.alpha(0f)
                    } else Modifier
                )
        ) {
            screenState.SaveableStateProvider(navKey(cur)) {
                when (cur) {
                    is Screen.Detail -> DetailScreen(
                        type = cur.type,
                        id = cur.id,
                        mbCard = cur.mbCard,
                        openedByViewer = openedForward == (cur.type to cur.id),
                        startSeason = cur.startSeason,
                        startEpisode = cur.startEpisode,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { back() },
                        onFeedback = { stack.add(Screen.Feedback) },
                        onViewDownloads = { showDownloads() },
                        onOpen = { c -> openTitle(c) },
                        onPlay = { d, s2, e ->
                            lastPoster = d.poster
                            lastBlur = cur.mbCard?.blur
                            stack.add(Screen.Play(d.type, d.id, s2, e, d.title, cur.mbCard?.mbId))
                        },
                        onEpisodesLoaded = { episodeList = it },
                        onDetailLoaded = { d ->
                            seasonList = d.seasons
                            nextUp = if (d.type == "tv") null
                            else (d.recommendations + d.similar).firstOrNull { it.id != d.id }
                        },
                        onFullscreen = { d, s2, e ->
                            lastPoster = d.poster
                            lastBlur = cur.mbCard?.blur
                            stack.add(Screen.Play(d.type, d.id, s2, e, d.title, cur.mbCard?.mbId))
                        },
                    )

                    is Screen.OfflineWatch -> key(cur.downloadId) {
                        OfflineWatchPage(
                            downloadId = cur.downloadId,
                            topInset = topInset,
                            bottomInset = bottomInset,
                            onBack = { back() },
                            onExpand = { stack.add(Screen.PlayOffline(cur.downloadId, cur.title)) },
                            onSwitch = { other -> stack[stack.lastIndex] = Screen.OfflineWatch(other) },
                        )
                    }

                    is Screen.PlayOffline -> key(cur.downloadId) {
                        val m = remember(cur.downloadId) {
                            runCatching {
                                Downloads.init(applicationContext)
                                Downloads.byId(cur.downloadId)?.request?.data?.let { DownloadMeta.fromBytes(it) }
                            }.getOrNull()
                        }
                        // The same identity the small screen's playback has, so the position
                        // is saved under one key whichever screen the download was watched on.
                        val hostT = PlaybackHost.target?.takeIf { PlaybackHost.offlineId == cur.downloadId }
                        PlayerScreen(
                            type = hostT?.type ?: m?.type ?: "movie",
                            id = hostT?.id ?: m?.tmdbId ?: 0,
                            season = m?.season,
                            episode = m?.episode,
                            titleHint = m?.title ?: cur.title,
                            posterHint = m?.poster,
                            preloaded = null,
                            mbId = m?.mbId?.takeIf { it.isNotBlank() },
                            offlineId = cur.downloadId,
                            seasons = emptyList(),
                            episodes = emptyList(),
                            nextUp = null,
                            onEpisode = { _, _ -> },
                            onOpenTitle = { },
                            onBack = { back() },
                        )
                    }

                    is Screen.Play -> key(cur.type, cur.id, cur.season, cur.episode) {
                        PlayerScreen(
                            type = cur.type,
                            id = cur.id,
                            season = cur.season,
                            episode = cur.episode,
                            titleHint = cur.title,
                            posterHint = lastPoster,
                            blurHint = lastBlur,
                            preloaded = PlayCache.get(cur.type, cur.id, cur.season, cur.episode),
                            mbId = cur.mbId,
                            seasons = if (cur.type == "tv") seasonList else emptyList(),
                            episodes = if (cur.type == "tv") episodeList else emptyList(),
                            nextUp = nextUp,
                            onEpisode = { sn, ep ->
                                stack.removeAt(stack.lastIndex)
                                stack.add(Screen.Play(cur.type, cur.id, sn, ep, cur.title, cur.mbId))
                            },
                            onOpenTitle = { c ->
                                warm(scope, c)
                                openedForward = c.type to c.id
                                stack.removeAt(stack.lastIndex)
                                stack.add(Screen.Detail(c.type, c.id, if (c.isMovieBox) c else null))
                            },
                            onBack = { back() },
                        )
                    }

                    is Screen.Feedback -> dev.sourovstore.moviehouse.ui.profile.FeedbackScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { back() },
                    )

                    else -> LaunchedEffect(Unit) { finish() }
                }
            }
        }
        // The window's own picture: fitted, never stretched, over the unseen page.
        if (inPip && floatsAsPage(cur)) PipStage()
    }

    /**
     * A title opened from this page (For you, a card): its own watch page, on top of this one
     * in the same task — the reference app's shape — so Back returns here, and Back from a
     * page whose film is running floats that page with this one underneath.
     */
    private fun startWatchPage(screen: Screen, poster: String?) {
        Watch.openOnTop(this, screen, poster)
    }

    /**
     * BACK
     * -------------------------------------------------------------------------
     * - From the full screen player: the small player on the title page (owner, 2026-09-25).
     * - From a title page whose film is running: THIS page floats, as it is. Home is
     *   underneath in its own task, touchable, with nothing drawn over it but the window.
     * - Otherwise the page closes; a film that had not started yet ends with it
     *   (owner, 2026-09-25: nothing plays on where nobody can see it).
     */
    /**
     * "VIEW DOWNLOADS" ON THE PAGE GOES TO THE SHELF — NOW, NOT AFTER BACK (owner, 2026-10-03)
     * -------------------------------------------------------------------------
     * *"যখন ছোটো পর্দা থেকে আমি View Download এ ক্লিক করতেছি তখনই নিয়ে যাওয়া উচিৎ ছিলো … আর
     * ডাউনলোড না করেও View Download কাজ করে না"*. He is right, and the cause was in the
     * shape of 1.2.34: the pill only set [DownloadNav.openShelf], and the one place that
     * reads it is MainActivity — the activity UNDER this one, in another task, which does
     * not recompose while it is covered. So nothing happened until Back uncovered it
     * (measured on the lab phone, 2026-10-03: five seconds after the tap this activity
     * still had the focus; the tab switched only once home was in front again).
     *
     * Now the tap does what Back does and then some: every other watch page is closed
     * (the viewer asked for the shelf, not for the page under this one), THIS page floats
     * as the window when its film is playing — the way Back floats it — or closes when
     * nothing plays, and home is brought in front in both cases, where it reads the flag
     * on the spot and lands on Downloads.
     */
    private fun showDownloads() {
        Perf.mark("watch.viewDownloads live=${PlaybackHost.live} alive=${Watch.alive().size} stack=${stack.size}")
        DownloadNav.openShelf = true
        Watch.alive().filter { it !== this }.forEach { it.finishQuietly() }
        // The page is the root of what is left: Back from a full screen player on top of it
        // would only pop, and the viewer would still be here.
        while (stack.size > 1) stack.removeAt(0)
        back(toShelf = true)
    }

    private fun back(toShelf: Boolean = false) {
        openedForward = null
        val leaving = stack.lastOrNull() ?: run { finish(); return }
        val playingNow = PlaybackHost.target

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
            val landing = below is Screen.Detail && below.type == leaving.type && below.id == leaving.id
            if (landing && stack.size > 1) stack.removeAt(stack.lastIndex)
            else stack[stack.lastIndex] = Screen.Detail(leaving.type, leaving.id)
            return
        }
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            return
        }
        val held = when (leaving) {
            is Screen.Detail -> leaving.id to leaving.type
            is Screen.Play -> leaving.id to leaving.type
            is Screen.OfflineWatch -> PlaybackHost.target?.takeIf { PlaybackHost.offlineId == leaving.downloadId }
                ?.let { it.id to it.type }
            else -> null
        }
        val holdsTheFilm = held != null && PlaybackHost.live &&
            playingNow?.id == held.first && playingNow.type == held.second
        val shrink = held != null && Settings.pip && backShrinksToWindow(
            live = PlaybackHost.live,
            playingId = playingNow?.id,
            playingType = playingNow?.type,
            leavingId = held.first,
            leavingType = held.second,
            started = PlaybackHost.started,
        )
        if (shrink && WatchWindow.platformWindow(this)) {
            rememberPageSize()
            val ok = runCatching { Pip.enter(this, PlaybackHost.aspect) }.getOrDefault(false)
            Perf.mark("watch.back -> pip ok=$ok")
            if (ok) {
                // Back is "into the app", not "out of it": what stands under the window must be
                // MovieHouse's home — also when this page was last expanded from a window over
                // the launcher, which left the launcher, not home, underneath (measured
                // 2026-09-29, t87). Home keeps the launcher; only Back brings home forward.
                if (toShelf || (stack.size == 1 && Watch.alive().size == 1)) Watch.homeToFront(this)
                return
            }
        }
        /*
         * NO PLATFORM WINDOW — OR ONE THAT WAS REFUSED (2026-09-29)
         * The phone may have the feature and still say no: "Allow picture-in-picture" switched
         * off for this app in the phone's own settings makes the call return false. Ending the
         * film there would punish the viewer for a system switch, so a refusal lands in the
         * same drawn window on home that phones without the feature get.
         */
        if (shrink) {
            if (WatchWindow.platformWindow(this)) Perf.mark("watch.back pip refused -> drawn window")
            // Android 7 / no PiP feature / refused: the drawn window on home is the only one there is.
            WatchWindow.from = leaving as? Screen.Detail
            WatchWindow.useDrawnWindow()
            closingQuietly = true
            if (toShelf) Watch.homeToFront(this)
            finish()
            return
        }
        /*
         * A PAGE OPENED FROM THIS ONE IS FLOATING (For you → Back): it was lifted out of this
         * task into its own window, and on Android 14 finishing the task it came from takes
         * the window down with it (measured 2026-09-29, t87: "closed by the cross" the moment
         * this page finished). So this page steps back instead of ending, and home comes
         * forward under the window — which is exactly what the viewer asked for with Back.
         */
        val other = Watch.floating()
        if (other != null && other !== this) {
            Perf.mark("watch.back under a floating page -> home, page kept")
            Watch.homeToFront(this)
            return
        }
        if (holdsTheFilm) PlaybackHost.close()
        closingQuietly = true
        // The shelf was asked for: home must be what this page uncovers, whatever task it was
        // opened over (a shared link, the launcher, a notification).
        if (toShelf) Watch.homeToFront(this)
        finish()
    }

    private fun rememberPageSize() {
        val v = window?.decorView ?: return
        if (v.width > 0 && v.height > 0) {
            pageWidthPx = v.width
            pageHeightPx = v.height
        }
    }

    /** Home (or recents) on a page with a running film: the page floats, as it is. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val front = Pip.Frontmost
        Perf.mark("watch.leaveHint inPip=$inPip pipOn=${Settings.pip} live=${front.live} " +
            "started=${front.started} playing=${front.playing} wants=${front.wantsToPlay} owns=${ownsFilm()}")
        if (inPip) return
        // Home was brought forward by the app itself (Back under a floating page): this page
        // is not being left by the viewer, and must neither float nor be "restored" later.
        if (android.os.SystemClock.elapsedRealtime() - Watch.homeBroughtAt < 2_000L) return
        // The offline player plays its own copy, not the host's: it is still this page's film.
        val mine = ownsFilm() || (stack.lastOrNull() is Screen.PlayOffline && front.fullscreen != null)
        if (Settings.pip && front.live && front.started && front.wantsToPlay && mine &&
            WatchWindow.platformWindow(this)
        ) {
            rememberPageSize()
            val ok = runCatching { Pip.enter(this, front.aspect) }.getOrDefault(false)
            Perf.mark("watch.home -> pip ok=$ok")
            if (ok) return
        }
        Watch.leftFromWatch = true
    }

    override fun onResume() {
        super.onResume()
        Watch.leftFromWatch = false
    }

    override fun onStart() {
        super.onStart()
        if (wasPlayingWhenStopped) {
            wasPlayingWhenStopped = false
            PlaybackHost.resumeFromBackground()
        }
    }

    override fun onStop() {
        super.onStop()
        // Gone from sight without a window (Home on a paused film, the screen switched
        // off): the film waits, and continues on the way back (battery report 2026-08-24).
        // Background play on (Settings): the film goes on, with its notification (BackgroundPlay).
        if (!inPip && !isFinishing && ownsFilm() && PlaybackHost.live && !isInPictureInPictureModeSafe() &&
            !BackgroundPlay.keepsPlaying()
        ) {
            wasPlayingWhenStopped = true
            PlaybackHost.pauseForBackground()
        }
    }

    private fun isInPictureInPictureModeSafe(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    override fun onPictureInPictureModeChanged(inPip: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(inPip, config)
        Perf.mark("watch.pip inPip=$inPip ${config.screenWidthDp}x${config.screenHeightDp}dp " +
            "state=${lifecycle.currentState}")
        this.inPip = inPip
        Pip.active = inPip
        if (inPip) {
            Pip.claimWindow(this)
            return
        }
        Pip.windowGone(this)
        // Two ways out of the window: expand (the activity comes back to the front, STARTED)
        // or the close cross (the platform stops it and removes its task).
        val closed = isFinishing || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (closed) {
            Perf.mark("watch.pip closed by the cross pos=${PlaybackHost.position}")
            // Background play changes what the cross means (owner, 2026-12-03): with the
            // switch on, closing the window hands the film to the background service and
            // the sound goes on; with it off, the cross ends the film as it always has
            // (the 2026-09-28 rule below predates the switch and never consulted it).
            if (ownsFilm() && BackgroundPlay.keepsPlaying() && PlaybackHost.live) {
                BackgroundPlay.onHostPlaying(this)
            } else if (ownsFilm()) {
                PlaybackHost.close()
            }
            closingQuietly = true
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Watch.unregister(this)
        Pip.windowGone(this)
        if (inPip) Pip.active = false
        /*
         * THE CLOSE CROSS ENDS THE FILM (owner, 2026-09-28: *“শুধু PIP টা কেটে দিলেই Video চলতে
         * হবে নাহলে নয়”*). On some phones dismissing the window destroys the activity without
         * a "left the window" call first; a finishing page that still owns the film and was
         * not closed on purpose by the app is exactly that case.
         */
        if (isFinishing && !closingQuietly && ownsFilm() && !WatchWindow.fallback) {
            if (inPip && BackgroundPlay.keepsPlaying() && PlaybackHost.live) {
                // The same handover as the cross path above, for phones that destroy the
                // page without the window callback first.
                BackgroundPlay.onHostPlaying(this)
            } else {
                Perf.mark("watch.destroyed holding the film -> close")
                PlaybackHost.close()
            }
        }
    }
}
