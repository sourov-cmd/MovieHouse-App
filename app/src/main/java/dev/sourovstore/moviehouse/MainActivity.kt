package dev.sourovstore.moviehouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.ui.home.HomeScreen
import dev.sourovstore.moviehouse.ui.intro.IntroScreen
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import dev.sourovstore.moviehouse.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch

private enum class Route { INTRO, WELCOME, HOME }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                var route by remember { mutableStateOf(Route.INTRO) }
                var feed by remember { mutableStateOf<HomeFeed?>(null) }
                var error by remember { mutableStateOf<String?>(null) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    scope.launch {
                        runCatching { Api.home() }
                            .onSuccess { feed = it }
                            .onFailure { error = it.message }
                    }
                }

                when (route) {
                    Route.INTRO -> IntroScreen { route = Route.WELCOME }
                    Route.WELCOME -> WelcomeScreen(
                        posters = feed?.rows?.flatMap { it.items }?.distinctBy { it.id } ?: emptyList<Card>(),
                        onGetStarted = { route = Route.HOME },
                        onSignIn = { route = Route.HOME }
                    )
                    Route.HOME -> HomeScreen(feed) { }
                }
            }
        }
    }
}
