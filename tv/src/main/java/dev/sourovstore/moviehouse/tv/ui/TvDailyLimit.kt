package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.ProfileStore

/**
 * THE DAILY WATCH LIMIT ON TV (owner, 2026-12-10; TV parity 2026-12-11)
 * =====================================================================
 * The phone's rule, on the shared :core [ProfileStore]: a profile may
 * carry a daily watch-time limit (set in the profile editor, changing it
 * proves the account password), the minutes count only while something
 * actually plays, and at the limit playback pauses behind a plain
 * "Time's up for today" screen whose one button leads to switching
 * profile. TvActivity owns the counting loop and the overlay; this file
 * is the small bridge between it and the three TV players (film, Live,
 * Clips), which are the only ExoPlayers on TV.
 *
 * Each player reports [playing] from its own phase and watches
 * [pauseSignal]: a player that opens after a pause was already signalled
 * remembers the count it arrived with, so yesterday's signal can never
 * pause today's film. A profile with no limit (the released default)
 * never counts and never sees the overlay.
 */
object TvDailyLimit {

    /** True while a TV player is actually playing (not paused/buffering). */
    var playing by mutableStateOf(false)

    /** Bumped by TvActivity when the limit runs out; players pause on it. */
    var pauseSignal by mutableIntStateOf(0)
        private set

    fun pauseForLimit() {
        pauseSignal++
    }
}

/**
 * One-shot door into Settings > Profiles: the limit overlay's Switch
 * profile button sets it, SettingsScreen opens on the Profiles pane and
 * clears it, so the viewer lands on the profile list, not on Account.
 */
object TvProfilesDoor {
    var openProfiles by mutableStateOf(false)
}

/** "Off" / "30 min" / "1 hour" / "2 hours" / "3 hours" — the phone's choices. */
fun dailyLimitLabel(minutes: Int): String = when {
    minutes <= 0 -> "Off"
    minutes < 60 -> "$minutes min"
    minutes == 60 -> "1 hour"
    minutes % 60 == 0 -> "${minutes / 60} hours"
    else -> "$minutes min"
}

/** The limit choices the editor offers, the phone's list exactly. */
val DailyLimitChoices: List<Int> = listOf(0, 30, 60, 120, 180)

/**
 * The full-screen stop, the phone's overlay in the television shape:
 * what happened, and one focused button to switch profile. Back does
 * nothing here (TvActivity registers that), so a child cannot dismiss
 * it and keep watching; switching profile is the only way on.
 */
@Composable
fun TvDailyLimitOverlay(onSwitchProfile: () -> Unit) {
    val profile = ProfileStore.active
    val buttonFocus = remember { FocusRequester() }
    Box(
        Modifier.fillMaxSize().background(Color(0xF20B0C0F)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).padding(horizontal = 36.dp).focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Time's up for today",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                (profile?.name ?: "This profile") +
                    " has watched today's limit. It opens again tomorrow.",
                style = MaterialTheme.typography.bodyLarge,
                color = Mh.TextSecondary,
                textAlign = TextAlign.Center,
            )
            MhButton(
                "Switch profile",
                primary = true,
                modifier = Modifier.focusRequester(buttonFocus),
            ) { onSwitchProfile() }
        }
    }
    LaunchedEffect(Unit) { buttonFocus.focusSoon() }
}
