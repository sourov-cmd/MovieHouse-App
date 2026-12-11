package dev.sourovstore.moviehouse.tv

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.Text
import androidx.tv.material3.MaterialTheme
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.security.Guard
import dev.sourovstore.moviehouse.tv.player.PlayerScreen
import dev.sourovstore.moviehouse.tv.player.TvLiveScreen
import dev.sourovstore.moviehouse.tv.ui.BrowseScreen
import dev.sourovstore.moviehouse.tv.ui.CategoriesScreen
import dev.sourovstore.moviehouse.tv.ui.ClipsScreen
import dev.sourovstore.moviehouse.tv.ui.HistoryScreen
import dev.sourovstore.moviehouse.tv.ui.HomeStore
import dev.sourovstore.moviehouse.tv.ui.LibBrowseScreen
import dev.sourovstore.moviehouse.tv.ui.LiveHubScreen
import dev.sourovstore.moviehouse.tv.ui.MusicSection
import dev.sourovstore.moviehouse.tv.ui.LibraryScreen
import dev.sourovstore.moviehouse.tv.ui.NavRailWidth
import dev.sourovstore.moviehouse.tv.ui.NewScreen
import dev.sourovstore.moviehouse.tv.ui.PinPad
import dev.sourovstore.moviehouse.tv.ui.SettingsScreen
import dev.sourovstore.moviehouse.tv.ui.WhatsNewOverlay
import dev.sourovstore.moviehouse.tv.ui.DetailScreen
import dev.sourovstore.moviehouse.tv.ui.FocusMemory
import dev.sourovstore.moviehouse.tv.ui.LoginScreen
import dev.sourovstore.moviehouse.tv.ui.Mh
import dev.sourovstore.moviehouse.tv.ui.MhButton
import dev.sourovstore.moviehouse.tv.ui.MhTvTheme
import dev.sourovstore.moviehouse.tv.ui.MyListScreen
import dev.sourovstore.moviehouse.tv.ui.PlayRequest
import dev.sourovstore.moviehouse.tv.ui.Route
import dev.sourovstore.moviehouse.tv.ui.SearchScreen
import dev.sourovstore.moviehouse.tv.ui.SideNav
import dev.sourovstore.moviehouse.tv.ui.BrowseBack
import dev.sourovstore.moviehouse.tv.ui.WelcomeScreen
import dev.sourovstore.moviehouse.tv.ui.ExitHint
import dev.sourovstore.moviehouse.tv.ui.TvDailyLimit
import dev.sourovstore.moviehouse.tv.ui.TvDailyLimitOverlay
import dev.sourovstore.moviehouse.tv.ui.TvProfilesDoor
import kotlinx.coroutines.launch

class TvActivity : ComponentActivity() {

    private var lastRepeatAt = 0L

    /**
     * HOLDING THE D-PAD MUST NEVER FLOOD THE APP (owner, 2026-10-01: "দ্রুত D-Pad দিয়ে স্ক্রোল
     * করলে অ্যাপ ক্রাস করবে না তো")
     * -------------------------------------------------------------------------------------
     * A held key on many remotes repeats 20–30 times a second, and a cheap box cannot lay out
     * and draw a new row of posters that fast; the events queue up, the UI falls behind, and
     * the system eventually calls it not responding. Auto-repeated arrow presses are therefore
     * let through at most every 70 ms (~14 moves a second — still very fast scrolling). The
     * first press of a key is never touched, so a normal press always moves exactly once.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount > 0 && isArrow(event.keyCode)) {
            val now = SystemClock.uptimeMillis()
            if (now - lastRepeatAt < REPEAT_GAP_MS) return true
            lastRepeatAt = now
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isArrow(code: Int) = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN ||
        code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Startup work off the first frame: who is signed in, the list and history from the account.
        lifecycleScope.launch {
            runCatching { Account.refresh() }
            runCatching { HistorySync.sync() }
            runCatching { MyList.sync() }
            runCatching { TvUpdater.check() }
        }
        setContent { MhTvTheme { App() } }
    }

    @Composable
    private fun App() {
        // Root, modified: blocked. A rooted box is NOT blocked on TV (unlike the phone): a large
        // share of Android TV boxes are shipped rooted / test-keys by their makers, and blocking
        // them would block ordinary viewers who did nothing.
        val guard = remember { Guard.check(applicationContext, BuildConfig.CERT_SHA256.ifBlank { null }) }
        if (guard.repackaged || guard.hooked) {
            Box(Modifier.fillMaxSize().background(Mh.Bg), contentAlignment = Alignment.Center) {
                Text(guard.reason, style = MaterialTheme.typography.titleMedium)
            }
            return
        }
        // THE TV CANNOT BE USED WITHOUT THE UPDATE (owner, 2026-10-04). The server's `min`
        // (tv/latest.json, published with --min) names the oldest build still allowed; below it,
        // the account API answers 426 and this screen is all there is: the full update card —
        // progress, installer hand-off, errors — with no "Later" and Back doing nothing.
        if (TvUpdater.mustUpdate()) {
            dev.sourovstore.moviehouse.tv.ui.UpdateOverlay(onLater = {}, mandatory = true)
            BackHandler { /* nothing: this build may not be used any more */ }
            return
        }
        val stack = remember {
            mutableStateListOf<Route>(if (Account.signedIn) Route.Main(Route.Section.HOME) else Route.Welcome)
        }
        LaunchedEffect(Account.signedIn) {
            if (!Account.signedIn && stack.lastOrNull() != Route.Login && stack.lastOrNull() != Route.Welcome) { stack.clear(); stack.add(Route.Welcome) }
            // Just signed in on this TV: bring the account's history and list over at once, so
            // Continue watching shows what was watched on the phone.
            if (Account.signedIn) {
                runCatching { HistorySync.sync() }
                runCatching { MyList.sync() }
            }
        }
        // "What's new" once per version, after sign-in (TvPrefs.whatsNewSeen).
        var whatsNew by remember { mutableStateOf(false) }
        LaunchedEffect(Account.signedIn) {
            if (Account.signedIn && TvPrefs.whatsNewSeen(this@TvActivity) < BuildConfig.VERSION_CODE) whatsNew = true
        }
        // A new TV version (v1.2): offered once per app start, on the browse pages only.
        var updateLater by remember { mutableStateOf(false) }
        // DEBUG ONLY: the emulator walk photographs the update page with a seeded
        // release (the live server has no TV release line yet, so a real check can
        // never show the page there). Release builds ignore the extra entirely.
        LaunchedEffect(Unit) {
            if (BuildConfig.DEBUG && intent?.getBooleanExtra("mh_show_update", false) == true) {
                TvUpdater.seedLatestForDebug(
                    TvUpdater.TvRelease(
                        ok = true, app = "tv",
                        versionCode = BuildConfig.VERSION_CODE + 1, versionName = "1.2.13",
                        url = intent?.getStringExtra("mh_update_url") ?: "https://example.invalid/MovieHouse-TV.apk",
                        sizeBytes = intent?.getLongExtra("mh_update_size", 0)?.takeIf { it > 0 } ?: 7_864_320,
                        sha256 = intent?.getStringExtra("mh_update_sha"),
                        notes = intent?.getStringExtra("mh_update_notes") ?: """{"versionCode":16,"versionName":"1.2.13","highlights":[{"title":"Live Sports, rebuilt","body":"Match cards now carry both team flags, the live clock and the red date, exactly like the phone."},{"title":"The update screen, redesigned","body":"This page itself — with the Bangla and English tabs."}],"highlightsBn":[{"title":"Live Sports, নতুন করে সাজানো","body":"ম্যাচের কার্ডে এখন দুই দলের পতাকা, লাইভ ঘড়ি আর লাল তারিখ — ঠিক ফোনের মতো।"},{"title":"আপডেটের পর্দা, নতুন design","body":"এই পাতাটাই — বাংলা আর English tab-সহ।"}]}""",
                    ),
                )
            }
        }
        // The Midnight PIN, asked once per app session before the 18+ tab opens.
        // Every pick in the menu, so picking the page you are already on still moves focus into it.
        var navPicks by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var askPinFor by remember { mutableStateOf<dev.sourovstore.moviehouse.data.MovieBoxClient.Tab?>(null) }

        fun push(r: Route) {
            // A title opened afresh starts at its top on Play, not on the card it was left
            // from last time (that memory is for coming BACK to it).
            if (r is Route.Detail) FocusMemory.forget("detail:" + r.card.mbId.orEmpty())
            stack.add(r)
        }
        fun screenOf(r: Route): String? = when (r) {
            is Route.Main -> when (r.section) {
                Route.Section.HOME -> "browse:home"
                Route.Section.MOVIES -> "browse:movie"
                Route.Section.SERIES -> "browse:tv"
                Route.Section.MUSIC -> "browse:music"
                Route.Section.MY_LIST -> "mylist"
                else -> r.section.name.lowercase()
            }
            is Route.Browse -> "browse:" + r.tabId
            is Route.LibBrowse -> "libbrowse:" + r.slug
            is Route.Detail -> "detail:" + r.card.mbId.orEmpty()
            else -> null
        }
        fun pop() {
            if (stack.size > 1) {
                stack.removeAt(stack.lastIndex)
                screenOf(stack.last())?.let { FocusMemory.arm(it) }
            } else finish()
        }
        fun openTab(tab: dev.sourovstore.moviehouse.data.MovieBoxClient.Tab) { push(Route.Browse(tab.id, tab.title)) }
        val top = stack.last()
        // The active profile's daily watch limit (owner, 2026-12-10; TV
        // parity 2026-12-11): while a player actually plays under a
        // limited profile the minutes count (TvDailyLimit.playing, fed by
        // the film/Live/Clips players); at the limit playback pauses and
        // the overlay below shows — the phone's rule on the shared store.
        // Settings is exempt from the overlay so switching profile (the
        // overlay's own button lands there) is never fought by it, and a
        // profile with no limit — the released default — never counts.
        var limitHit by remember { mutableStateOf(false) }
        val topNow by androidx.compose.runtime.rememberUpdatedState(top)
        fun inSettings() = (topNow as? Route.Main)?.section == Route.Section.SETTINGS
        fun checkLimit() {
            val profile = ProfileStore.active
            if (profile == null || profile.dailyLimitMinutes <= 0) {
                limitHit = false
                return
            }
            if (!inSettings() && ProfileStore.limitReached(profile) && !limitHit) {
                TvDailyLimit.pauseForLimit()
                limitHit = true
            }
        }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                val profile = ProfileStore.active ?: continue
                if (profile.dailyLimitMinutes > 0 && TvDailyLimit.playing) {
                    ProfileStore.addWatchSeconds(profile.id, 30)
                }
                checkLimit()
            }
        }
        // Entering a profile already over today's limit (or leaving
        // Settings under one) stops at once, not up to 30 s later.
        LaunchedEffect(top, ProfileStore.active?.id) { checkLimit() }
        val showUpdate = !updateLater && !whatsNew && askPinFor == null && top is Route.Main &&
            TvUpdater.updateAvailable() && TvUpdater.state != "ready"
        // BACK ON HOME NEVER CLOSES THE APP BY ACCIDENT (v1.2, owner 2026-10-01). v1.1 closed it
        // on the first press. Now: from the shelves, Back goes up to the billboard first; from
        // the top of Home (or the menu), the first press shows "Press Back again to exit" and
        // only a second press within 2.5 s leaves — the big TV apps' rule.
        var exitHintAt by remember { mutableStateOf(0L) }
        var navFocused by remember { mutableStateOf(false) }
        LaunchedEffect(routeKey(top)) { navFocused = false }
        LaunchedEffect(exitHintAt) { if (exitHintAt > 0L) { kotlinx.coroutines.delay(2_500); exitHintAt = 0L } }
        BackHandler(enabled = top !is Route.Player && top !is Route.LivePlay && !whatsNew && askPinFor == null && !showUpdate && !limitHit) {
            // Back on a top-level page other than Home goes to Home first, like every TV app.
            if (top is Route.Main && top.section != Route.Section.HOME && stack.size == 1) {
                stack[0] = Route.Main(Route.Section.HOME)
            } else if (top is Route.Main && top.section == Route.Section.HOME && stack.size == 1) {
                val now = SystemClock.uptimeMillis()
                if (!navFocused && !BrowseBack.atTop) BrowseBack.toTop++
                else if (exitHintAt > 0L && now - exitHintAt < 2_500) finish()
                else exitHintAt = now
            } else pop()
        }
        val onOpen: (dev.sourovstore.moviehouse.data.Card) -> Unit = { push(Route.Detail(it)) }
        val onPlayCard: (dev.sourovstore.moviehouse.data.Card) -> Unit = { push(Route.Detail(it, autoPlay = true)) }
        val onResume: (dev.sourovstore.moviehouse.tv.ui.HomeStore.ResumeItem) -> Unit = { r -> push(Route.Detail(r.card, r.season, r.episode)) }
        val onClips: (List<dev.sourovstore.moviehouse.data.Card>, Int) -> Unit = { cards, at -> push(Route.ClipFeed("shelf", cards, at)) }
        val holder = rememberSaveableStateHolder()
        Box(Modifier.fillMaxSize().background(Mh.Bg)) {
            // An overlay REPLACES the page while it is up: a page left underneath kept its own
            // focus, and OK went to a card behind "What's new" (found on the lab TV, v1.1).
            // The page comes back exactly where it was (saveable state + FocusMemory).
            if (!whatsNew && askPinFor == null && !showUpdate && !limitHit) holder.SaveableStateProvider(key = routeKey(top)) {
                when (top) {
                    Route.Welcome -> WelcomeScreen(onStart = { push(Route.Login) })
                    Route.Login -> LoginScreen(onSignedIn = { stack.clear(); stack.add(Route.Main(Route.Section.HOME)) })
                    is Route.ClipFeed -> ClipsScreen(onOpen = onOpen, seed = top.cards, seedAt = top.at, onDead = { c -> stack[stack.lastIndex] = Route.Detail(c) })
                    is Route.Main, is Route.Browse, is Route.LibBrowse -> {
                        val section = (top as? Route.Main)?.section ?: if (top is Route.LibBrowse) Route.Section.LIBRARY else Route.Section.CATEGORIES
                        // A page chosen from the menu (or reached with Back) gets the focus: most
                        // pages place it themselves; when one does not within ~3/4 s (a second
                        // visit, a page with no remembered card), focus is moved into the page
                        // instead of being left on the menu (lab v1.1: New, Home after Back).
                        val pageReq = remember { androidx.compose.ui.focus.FocusRequester() }
                        var pageFocused by remember { mutableStateOf(false) }
                        LaunchedEffect(routeKey(top), navPicks) {
                            repeat(45) { androidx.compose.runtime.withFrameNanos { }; if (pageFocused) return@LaunchedEffect }
                            if (!pageFocused) runCatching { pageReq.requestFocus(androidx.compose.ui.focus.FocusDirection.Enter) }
                        }
                        Box(Modifier.fillMaxSize()) {
                            Box(
                                Modifier.fillMaxSize().padding(start = NavRailWidth)
                                    .focusRequester(pageReq)
                                    .onFocusChanged { pageFocused = it.hasFocus }
                                    .focusGroup(),
                            ) {
                                if (top is Route.LibBrowse) {
                                    LibBrowseScreen(top.slug, top.title, onOpen = onOpen)
                                } else if (top is Route.Browse) {
                                    BrowseScreen(top.tabId, home = false, label = top.title, onOpen = onOpen, onPlay = onPlayCard, onResume = onResume, onClips = onClips)
                                } else when (section) {
                                    Route.Section.HOME -> BrowseScreen("home", home = true, label = null, onOpen = onOpen, onPlay = onPlayCard, onResume = onResume, onClips = onClips, onOpenPlatform = { p -> push(Route.LibBrowse(p.slug, p.name)) }, onOpenLive = { stack[stack.lastIndex] = Route.Main(Route.Section.LIVE) })
                                    Route.Section.LIVE -> LiveHubScreen(onPlay = { r -> push(r) })
                                    Route.Section.MOVIES -> BrowseScreen("movie", home = false, label = "Movies", onOpen = onOpen, onPlay = onPlayCard, onResume = onResume, onClips = onClips)
                                    Route.Section.SERIES -> BrowseScreen("tv", home = false, label = "Series", onOpen = onOpen, onPlay = onPlayCard, onResume = onResume, onClips = onClips)
                                    Route.Section.MUSIC -> MusicSection(onOpen = onOpen, onPlay = onPlayCard, onResume = onResume, onClips = onClips)
                                    Route.Section.CATEGORIES -> CategoriesScreen(
                                        onOpenTab = { openTab(it) },
                                        onMidnight = { t -> if (TvPrefs.midnightUnlocked) openTab(t) else askPinFor = t },
                                    )
                                    Route.Section.LIBRARY -> LibraryScreen(
                                        onOpenBrowse = { slug, title -> push(Route.LibBrowse(slug, title)) },
                                    )
                                    Route.Section.CLIPS -> ClipsScreen(onOpen = onOpen)
                                    Route.Section.SEARCH -> SearchScreen(onOpen = onOpen)
                                    Route.Section.MY_LIST -> MyListScreen(onOpen = onOpen)
                                    Route.Section.HISTORY -> HistoryScreen(onResume = onResume)
                                    Route.Section.NEW -> NewScreen(onOpen = onOpen, onWhatsNew = { whatsNew = true })
                                    Route.Section.SETTINGS -> SettingsScreen(
                                        onSignedOut = { stack.clear(); stack.add(Route.Welcome) },
                                        onWhatsNew = { whatsNew = true },
                                    )
                                }
                            }
                            SideNav(section, modifier = Modifier.onFocusChanged { navFocused = it.hasFocus }, onSelect = { s ->
                                navPicks++
                                if (top is Route.Browse || top is Route.LibBrowse) { stack.clear(); stack.add(Route.Main(s)) }
                                else if (top != Route.Main(s)) stack[stack.lastIndex] = Route.Main(s)
                            })
                        }
                    }
                    is Route.Detail -> DetailScreen(
                        card = top.card, startSeason = top.startSeason, startEpisode = top.startEpisode,
                        autoPlay = top.autoPlay,
                        onPlay = { req ->
                            // Played once: coming back from the player must not start it again.
                            if (top.autoPlay) stack[stack.lastIndex] = top.copy(autoPlay = false)
                            push(Route.Player(req))
                        },
                        onOpen = onOpen,
                    )
                    is Route.Player -> PlayerScreen(top.request, onExit = { pop() }, onOpenTitle = onOpen)
                    is Route.LivePlay -> TvLiveScreen(top, onExit = { pop() })
                }
            }
            askPinFor?.let { t ->
                PinPad(
                    "Midnight is locked", "Enter the 4-digit PIN you set for this TV.",
                    onDone = { pin ->
                        if (!TvPrefs.pinMatches(this@TvActivity, pin)) "Wrong PIN."
                        else { TvPrefs.midnightUnlocked = true; askPinFor = null; openTab(t); null }
                    },
                    onCancel = { askPinFor = null },
                )
                BackHandler { askPinFor = null }
            }
            if (limitHit) {
                TvDailyLimitOverlay(onSwitchProfile = {
                    limitHit = false
                    TvProfilesDoor.openProfiles = true
                    stack.clear()
                    stack.add(Route.Main(Route.Section.SETTINGS))
                })
                BackHandler { /* switching profile is the only way on */ }
            }
            if (exitHintAt > 0L) ExitHint(Modifier.align(Alignment.BottomCenter))
            if (showUpdate) {
                dev.sourovstore.moviehouse.tv.ui.UpdateOverlay(onLater = { updateLater = true })
                BackHandler { updateLater = true }
            }
            if (whatsNew) {
                WhatsNewOverlay(BuildConfig.VERSION_NAME) {
                    whatsNew = false; TvPrefs.setWhatsNewSeen(this@TvActivity, BuildConfig.VERSION_CODE)
                }
                BackHandler { whatsNew = false; TvPrefs.setWhatsNewSeen(this@TvActivity, BuildConfig.VERSION_CODE) }
            }
        }
    }

    private fun routeKey(r: Route): String = when (r) {
        Route.Login -> "login"
        Route.Welcome -> "welcome"
        is Route.ClipFeed -> "clipfeed:" + r.railId + ":" + r.at
        is Route.Main -> "main:" + r.section
        is Route.Browse -> "browse:" + r.tabId
        is Route.LibBrowse -> "libbrowse:" + r.slug
        is Route.Detail -> "detail:" + r.card.mbId + ":" + r.card.id
        is Route.Player -> "player:" + r.request.card.mbId + ":" + r.request.season + ":" + r.request.episode
        is Route.LivePlay -> "liveplay:" + r.title + ":" + r.at + ":" + r.startServer
    }

    companion object { private const val REPEAT_GAP_MS = 70L }
}
