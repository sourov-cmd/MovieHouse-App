package dev.sourovstore.moviehouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.weight
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.detail.DetailScreen
import dev.sourovstore.moviehouse.ui.downloads.DownloadsScreen
import dev.sourovstore.moviehouse.ui.home.HomeScreen
import dev.sourovstore.moviehouse.ui.intro.IntroScreen
import dev.sourovstore.moviehouse.ui.nav.BottomBar
import dev.sourovstore.moviehouse.ui.nav.Tab
import dev.sourovstore.moviehouse.ui.notifications.NotificationsScreen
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
    data class Detail(val type: String, val id: Int) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        Settings.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                val stack = remember { mutableStateListOf<Screen>(Screen.Intro) }
                var tab by remember { mutableStateOf(Tab.HOME) }
                var feed by remember { mutableStateOf<HomeFeed?>(null) }
                var reload by remember { mutableStateOf(0) }

                // Family Mode changes what the server is allowed to send, so the feed is refetched.
                LaunchedEffect(reload, Settings.familyMode) {
                    feed = null
                    runCatching { Api.home() }.onSuccess { feed = it }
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

                when (val cur = stack.last()) {
                    Screen.Intro -> IntroScreen { replace(Screen.Welcome) }

                    Screen.Welcome -> WelcomeScreen(
                        posters = allCards,
                        onGetStarted = { replace(Screen.Shell) },
                        onSignIn = { replace(Screen.Shell) }
                    )

                    Screen.Shell -> Column(Modifier.fillMaxSize().background(MhBlack)) {
                        Box(Modifier.weight(1f)) {
                            when (tab) {
                                Tab.HOME -> HomeScreen(
                                    feed = feed,
                                    onOpen = { c -> push(Screen.Detail(c.type, c.id)) },
                                    onSearch = { tab = Tab.SEARCH },
                                    onNotifications = { push(Screen.Notifications) },
                                    onProfile = { tab = Tab.PROFILE },
                                    onBrowse = { tab = Tab.SEARCH }
                                )
                                Tab.SEARCH -> SearchScreen(
                                    trending = feed?.rows?.firstOrNull { it.id == "trending" }?.items
                                        ?: allCards.take(20),
                                    onBack = { tab = Tab.HOME },
                                    onOpen = { c -> push(Screen.Detail(c.type, c.id)) }
                                )
                                Tab.DOWNLOADS -> DownloadsScreen()
                                Tab.PROFILE -> ProfileScreen(
                                    onSettings = { push(Screen.SettingsPage) },
                                    onNotifications = { push(Screen.Notifications) }
                                )
                            }
                        }
                        BottomBar(tab) { tab = it }
                    }

                    Screen.Notifications -> NotificationsScreen(
                        newReleases = feed?.rows?.firstOrNull { it.id == "new" }?.items
                            ?: feed?.rows?.firstOrNull { it.id == "airing" }?.items ?: emptyList(),
                        onBack = { pop() },
                        onOpen = { c -> push(Screen.Detail(c.type, c.id)) }
                    )

                    Screen.SettingsPage -> SettingsScreen(onBack = { pop() })

                    is Screen.Detail -> DetailScreen(
                        type = cur.type,
                        id = cur.id,
                        onBack = { pop() },
                        onOpen = { c -> push(Screen.Detail(c.type, c.id)) },
                        onPlay = { _, _, _ -> /* phase 3: Media3 player */ }
                    )
                }
            }
        }
    }
}
