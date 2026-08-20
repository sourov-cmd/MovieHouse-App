package dev.sourovstore.moviehouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.ui.detail.DetailScreen
import dev.sourovstore.moviehouse.ui.home.HomeScreen
import dev.sourovstore.moviehouse.ui.intro.IntroScreen
import dev.sourovstore.moviehouse.ui.search.SearchScreen
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import dev.sourovstore.moviehouse.ui.welcome.WelcomeScreen

private sealed interface Screen {
    data object Intro : Screen
    data object Welcome : Screen
    data object Home : Screen
    data object Search : Screen
    data class Detail(val type: String, val id: Int) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                val stack = remember { mutableStateListOf<Screen>(Screen.Intro) }
                var feed by remember { mutableStateOf<HomeFeed?>(null) }
                var loadError by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    runCatching { Api.home() }
                        .onSuccess { feed = it }
                        .onFailure { loadError = it.message }
                }

                fun push(s: Screen) { stack.add(s) }
                fun replace(s: Screen) { stack.clear(); stack.add(s) }
                fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else finish() }

                BackHandler(enabled = true) { pop() }

                when (val cur = stack.last()) {
                    Screen.Intro -> IntroScreen { replace(Screen.Welcome) }

                    Screen.Welcome -> WelcomeScreen(
                        posters = feed?.rows?.flatMap { it.items }?.distinctBy { it.id } ?: emptyList<Card>(),
                        onGetStarted = { replace(Screen.Home) },
                        onSignIn = { replace(Screen.Home) }
                    )

                    Screen.Home -> HomeScreen(
                        feed = feed,
                        onOpen = { c -> push(Screen.Detail(c.type, c.id)) },
                        onSearch = { push(Screen.Search) }
                    )

                    Screen.Search -> SearchScreen(
                        trending = feed?.rows?.firstOrNull { it.id == "trending" }?.items
                            ?: feed?.rows?.flatMap { it.items }?.take(20) ?: emptyList(),
                        onBack = { pop() },
                        onOpen = { c -> push(Screen.Detail(c.type, c.id)) }
                    )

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
