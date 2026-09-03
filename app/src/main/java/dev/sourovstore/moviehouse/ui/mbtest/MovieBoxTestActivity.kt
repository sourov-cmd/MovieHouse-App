package dev.sourovstore.moviehouse.ui.mbtest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme

/**
 * Verification-only entry point, separate from MainActivity so the shipping app
 * is untouched. Launched from its own launcher icon ("MB Test").
 */
class MovieBoxTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MovieHouseTheme { MovieBoxTestScreen() } }
    }
}
