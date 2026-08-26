package dev.sourovstore.moviehouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.data.Episode
import dev.sourovstore.moviehouse.data.SeasonRef
import dev.sourovstore.moviehouse.data.PlayCache
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.catching
import dev.sourovstore.moviehouse.data.readable
import dev.sourovstore.moviehouse.ui.detail.DetailScreen
import dev.sourovstore.moviehouse.ui.downloads.DownloadsScreen
import dev.sourovstore.moviehouse.ui.history.HistoryScreen
import dev.sourovstore.moviehouse.ui.home.HomeScreen
import dev.sourovstore.moviehouse.ui.intro.IntroScreen
import dev.sourovstore.moviehouse.ui.nav.BottomBar
import dev.sourovstore.moviehouse.ui.nav.Tab
import dev.sourovstore.moviehouse.ui.notifications.NotificationsScreen
import dev.sourovstore.moviehouse.ui.player.PlayerScreen
import dev.sourovstore.moviehouse.ui.search.SearchScreen
import dev.sourovstore.moviehouse.ui.settings.SettingsScreen
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import dev.sourovstore.moviehouse.ui.profile.ProfileScreen
import dev.sourovstore.moviehouse.ui.welcome.WelcomeScreen

private sealed interface Screen {
    data object Intro : Screen
    data object Welcome : Screen
    data object Shell : Screen
    data object Notifications : Screen
    data object SettingsPage : Screen
    data object History : Screen
    data class Detail(val type: String, val id: Int) : Screen
    data class Play(val type: String, val id: Int, val season: Int?, val episode: Int?, val title: String) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        Settings.init(applicationContext)
        Connectivity.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                val stack = remember { mutableStateListOf<Screen>(Screen.Intro) }
                var tab by remember { mutableStateOf(Tab.HOME) }
                var feed by remember { mutableStateOf<HomeFeed?>(null) }
                var feedError by remember { mutableStateOf<String?>(null) }
                var reload by remember { mutableStateOf(0) }

                // Family Mode changes what the server is allowed to send, so the feed is refetched.
                //
                // A feed that cannot be fetched has to say so. It used to leave `feed` null,
                // which is the same state as "still loading", so the home screen span its
                // spinner for as long as the app was open and offered nothing to tap.
                LaunchedEffect(reload, Settings.familyMode) {
                    feed = null
                    feedError = null
                    catching("Api.home") { Api.home() }
                        .onSuccess { feed = it }
                        .onFailure { feedError = readable(it) }
                }

                // No connection means nothing can be streamed, so the app goes where the
                // viewer's own downloads are. When it comes back, the feed is refetched
                // once, by itself.
                LaunchedEffect(Connectivity.online) {
                    if (!Connectivity.online) {
                        stack.clear(); stack.add(Screen.Shell)
                        tab = Tab.DOWNLOADS
                    } else if (Connectivity.wasOffline) {
                        Connectivity.acknowledgeReturn()
                        if (feed == null) reload += 1
                    }
                }

                fun push(s: Screen) { stack.add(s) }
                fun replace(s: Screen) { stack.clear(); stack.add(s) }
                fun pop() {
                    if (stack.size > 1) stack.removeAt(stack.lastIndex)
                    else if (tab != Tab.HOME) tab = Tab.HOME
                    else finish()
                }

                BackHandler(enabled = true) { pop() }

                val allCards = feed?.rows?.flatMap { it.items }?.distinctBy { it.id } ?: emptyList()
                val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                var scrolling by remember { mutableStateOf(false) }
                var episodeList by remember { mutableStateOf<List<Episode>>(emptyList()) }
                var seasonList by remember { mutableStateOf<List<SeasonRef>>(emptyList()) }
                var nextUp by remember { mutableStateOf<Card?>(null) }
                val scope = rememberCoroutineScope()

                // Resolving starts on the tap itself, so the servers are being measured
                // while the detail page is still painting.
                fun warm(c: Card) {
                    val sn = if (c.type == "tv") 1 else null
                    val ep = if (c.type == "tv") 1 else null
                    if (PlayCache.get(c.type, c.id, sn, ep) != null) return
                    scope.launch {
                        catching("Api.play warm") { Api.play(c.type, c.id, sn, ep) }
                            .onSuccess { PlayCache.put(c.type, c.id, sn, ep, it) }
                        catching("Api.play warm full") { Api.play(c.type, c.id, sn, ep, full = true) }
                            .onSuccess { if (it.sources.isNotEmpty()) PlayCache.put(c.type, c.id, sn, ep, it) }
                    }
                }
                var lastPoster by remember { mutableStateOf<String?>(null) }

                when (val cur = stack.last()) {
                    Screen.Intro -> IntroScreen { replace(Screen.Welcome) }

                    Screen.Welcome -> WelcomeScreen(
                        posters = allCards,
                        onGetStarted = { replace(Screen.Shell) },
                        onSignIn = { replace(Screen.Shell) }
                    )

                    Screen.Shell -> Box(Modifier.fillMaxSize().background(MhBlack)) {
                        when (tab) {
                            Tab.HOME -> HomeScreen(
                                feed = feed,
                                error = feedError,
                                onRetry = { reload += 1 },
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id)) },
                                onSearch = { tab = Tab.SEARCH },
                                onNotifications = { push(Screen.Notifications) },
                                onProfile = { tab = Tab.PROFILE },
                                onScrolling = { scrolling = it }
                            )
                            Tab.SEARCH -> SearchScreen(
                                trending = feed?.rows?.firstOrNull { it.id == "trending" }?.items
                                    ?: allCards.take(20),
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onBack = { tab = Tab.HOME },
                                onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id)) },
                                onScrolling = { scrolling = it }
                            )
                            Tab.DOWNLOADS -> DownloadsScreen(topInset, bottomInset)
                            Tab.PROFILE -> ProfileScreen(
                                topInset = topInset,
                                bottomInset = bottomInset,
                                onSettings = { push(Screen.SettingsPage) },
                                onNotifications = { push(Screen.Notifications) },
                                onHistory = { push(Screen.History) }
                            )
                        }
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            BottomBar(
                                selected = tab,
                                visible = !scrolling,
                                bottomInset = bottomInset,
                                onSelect = { tab = it; scrolling = false }
                            )
                        }
                    }

                    Screen.Notifications -> NotificationsScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        newReleases = feed?.rows?.firstOrNull { it.id == "new" }?.items
                            ?: feed?.rows?.firstOrNull { it.id == "airing" }?.items ?: emptyList(),
                        onBack = { pop() },
                        onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id)) }
                    )

                    Screen.SettingsPage -> SettingsScreen(topInset = topInset, bottomInset = bottomInset, onBack = { pop() })

                    Screen.History -> HistoryScreen(
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onResume = { h ->
                            lastPoster = h.poster
                            push(Screen.Play(h.type, h.id, h.season, h.episode, h.title))
                        }
                    )

                    is Screen.Detail -> DetailScreen(
                        type = cur.type,
                        id = cur.id,
                        topInset = topInset,
                        bottomInset = bottomInset,
                        onBack = { pop() },
                        onOpen = { c -> warm(c); push(Screen.Detail(c.type, c.id)) },
                        onPlay = { d, s2, e ->
                            lastPoster = d.poster
                            push(Screen.Play(d.type, d.id, s2, e, d.title))
                        },
                        onEpisodesLoaded = { episodeList = it },
                        onDetailLoaded = { d ->
                            seasonList = d.seasons
                            // For a film there is no next episode, so the next thing to
                            // watch is the first real recommendation, never an invention.
                            nextUp = if (d.type == "tv") null
                            else (d.recommendations + d.similar).firstOrNull { it.id != d.id }
                        },
                        onFullscreen = { d, s2, e ->
                            lastPoster = d.poster
                            push(Screen.Play(d.type, d.id, s2, e, d.title))
                        }
                    )

                    // Keyed on the episode, so switching episode really does load the new
                    // one instead of leaving the previous stream running underneath.
                    is Screen.Play -> key(cur.type, cur.id, cur.season, cur.episode) {
                        PlayerScreen(
                            type = cur.type,
                            id = cur.id,
                            season = cur.season,
                            episode = cur.episode,
                            titleHint = cur.title,
                            posterHint = lastPoster,
                            preloaded = PlayCache.get(cur.type, cur.id, cur.season, cur.episode),
                            seasons = if (cur.type == "tv") seasonList else emptyList(),
                            episodes = if (cur.type == "tv") episodeList else emptyList(),
                            nextUp = nextUp,
                            onEpisode = { sn, ep ->
                                stack.removeAt(stack.lastIndex)
                                stack.add(Screen.Play(cur.type, cur.id, sn, ep, cur.title))
                            },
                            onOpenTitle = { c ->
                                warm(c)
                                stack.removeAt(stack.lastIndex)
                                stack.add(Screen.Detail(c.type, c.id))
                            },
                            onBack = { pop() }
                        )
                    }
                }
            }
        }
    }
}
