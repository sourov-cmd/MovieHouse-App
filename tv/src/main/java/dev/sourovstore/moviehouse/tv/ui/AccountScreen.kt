package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.AppIdentity
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.BuildConfig
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.TvPrefs
import dev.sourovstore.moviehouse.tv.TvUpdater
import kotlinx.coroutines.launch

/** Account and settings in one page: who is signed in, playback choices, app version. */
@Composable
fun AccountScreen(onSignedOut: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tunneling by remember { mutableStateOf(TvPrefs.tunneling(ctx)) }
    var confirmOut by remember { mutableStateOf(false) }
    var updateNote by remember { mutableStateOf<String?>(null) }
    val firstFr = remember { androidx.compose.ui.focus.FocusRequester() }
    val cancelFr = remember { androidx.compose.ui.focus.FocusRequester() }
    // The pressed button is replaced by the confirm pair, so focus must be placed on purpose:
    // Cancel (the safe one) while asking, Sign out again after Cancel. Lab 2026-10-01: focus
    // fell out to the side menu and the confirm could not be reached without hunting.
    androidx.compose.runtime.LaunchedEffect(confirmOut) { if (confirmOut) cancelFr.focusSoon() else firstFr.focusSoon() }
    LazyColumn(
        Modifier.fillMaxSize().background(Mh.Bg).focusRestorer().focusGroup(),
        contentPadding = PaddingValues(start = 56.dp, top = 40.dp, bottom = 48.dp, end = 56.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Account", style = MaterialTheme.typography.headlineMedium)
                Text(Account.email.orEmpty(), style = MaterialTheme.typography.titleMedium)
                Account.entitlement?.let { Text("Plan: " + it.plan.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 10.dp)) {
                    if (!confirmOut) MhButton("Sign out", modifier = androidx.compose.ui.Modifier.focusRequester(firstFr)) { confirmOut = true }
                    else {
                        MhButton("Yes, sign out", primary = true) { scope.launch { Account.signOut(); onSignedOut() } }
                        MhButton("Cancel", modifier = androidx.compose.ui.Modifier.focusRequester(cancelFr)) { confirmOut = false }
                    }
                }
            }
        }
        item { Options("Streaming quality", listOf("Auto", "High", "Medium", "Low"), Settings.streamQuality) { Settings.updateStreamQuality(it) } }
        item {
            // The player stores the track's own language ("en", "eng", "English"…); show it on
            // the chip it means (lab 2026-10-01: after picking English in the player, no chip
            // was lit here).
            val subOptions = listOf("Off", "English", "Bengali", "Hindi", "Arabic")
            val cur = Settings.subtitleLanguage
            val lit = subOptions.firstOrNull { it.equals(cur, true) }
                ?: subOptions.drop(1).firstOrNull { cur != "Off" && dev.sourovstore.moviehouse.ui.player.langBase(it) == dev.sourovstore.moviehouse.ui.player.langBase(cur) }
                ?: cur
            Options("Subtitles", subOptions, lit) { Settings.updateSubtitleLanguage(it) }
        }
        item { Options("Subtitle size", listOf("Small", "Medium", "Large"), Settings.subtitleSize) { Settings.updateSubtitleSize(it) } }
        item { Options("Play next episode automatically", listOf("On", "Off"), if (Settings.autoplayNext) "On" else "Off") { Settings.updateAutoplayNext(it == "On") } }
        item { Options("Family mode", listOf("On", "Off"), if (Settings.familyMode) "On" else "Off") { Settings.updateFamilyMode(it == "On") } }
        item {
            Options("Tunneled playback (smoother 4K on good boxes; turn off if picture and sound drift)", listOf("On", "Off"), if (tunneling) "On" else "Off") {
                tunneling = it == "On"; TvPrefs.setTunneling(ctx, tunneling)
            }
        }
        item {
            Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("About", style = MaterialTheme.typography.titleMedium)
                Text("MovieHouse TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · core ${AppIdentity.apiVersionName}", style = MaterialTheme.typography.bodyMedium)
                Text("This TV: " + MemoryProfile.current.describe(), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MhButton("Check for update") {
                        scope.launch {
                            val r = TvUpdater.check()
                            updateNote = when {
                                r == null -> "You have the latest version."
                                TvUpdater.updateAvailable() -> "Version ${r.versionName} is available. Installing…".also { TvUpdater.downloadAndInstall(ctx) }
                                else -> "You have the latest version."
                            }
                        }
                    }
                }
                updateNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                TvUpdater.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun Options(title: String, values: List<String>, current: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.focusRestorer().focusGroup()) {
            items(values, key = { it }) { v -> Chip(v, v.equals(current, true)) { onPick(v) } }
        }
    }
}
