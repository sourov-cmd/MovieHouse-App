package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.AppIdentity
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.BuildConfig
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.TvPrefs
import dev.sourovstore.moviehouse.tv.TvUpdater
import kotlinx.coroutines.launch

private enum class Pane(val label: String, val icon: ImageVector) {
    ACCOUNT("Account", TvIcons.Person),
    PLAYBACK("Playback", TvIcons.Play),
    SUBTITLES("Subtitles", TvIcons.Captions),
    PARENTAL("Parental controls", TvIcons.Lock),
    ABOUT("About & updates", TvIcons.Info),
}

/** The steps of turning 18+ on: age, then the PIN twice. */
private enum class AdultStep { NONE, AGE, PIN1, PIN2, ASK_OFF, ASK_CHANGE, CHANGE_NEW }

/**
 * SETTINGS (v1.1) — the TV settings layout: sections on the left, their choices on the right.
 * Everything that is shared with the phone (quality, subtitles, Family Mode, the 18+ switch
 * and its age confirmation) is the same :core Settings value; the TV adds tunneled playback
 * and the Midnight PIN (TvPrefs).
 */
@Composable
fun SettingsScreen(onSignedOut: () -> Unit, onWhatsNew: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pane by remember { mutableStateOf(Pane.ACCOUNT) }
    var step by remember { mutableStateOf(AdultStep.NONE) }
    var firstPin by remember { mutableStateOf("") }
    val paneFr = remember { Pane.entries.associateWith { FocusRequester() } }

    if (step == AdultStep.NONE) Row(Modifier.fillMaxSize().background(Mh.Bg)) {
        Column(
            Modifier.width(280.dp).fillMaxHeight().background(Mh.Page).padding(start = 28.dp, end = 16.dp, top = 36.dp)
                .focusRestorer().focusGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 12.dp, bottom = 18.dp))
            Pane.entries.forEach { p ->
                PaneItem(p, p == pane, Modifier.focusRequester(paneFr.getValue(p))) { pane = p }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            LazyColumn(
                Modifier.fillMaxSize().focusRestorer().focusGroup(),
                contentPadding = PaddingValues(start = 44.dp, top = 44.dp, end = 44.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                when (pane) {
                    Pane.ACCOUNT -> item(key = "acct") { AccountPane(onSignOut = {
                        scope.launch {
                            Account.signOut()
                            // A signed-out TV forgets its 18+ choice and PIN (the way back for a forgotten PIN).
                            Settings.updateAdultConsent(false); TvPrefs.clearPin(ctx); TvPrefs.midnightUnlocked = false
                            onSignedOut()
                        }
                    }) }
                    Pane.PLAYBACK -> {
                        item(key = "q") { Options("Streaming quality", listOf("Auto", "High", "Medium", "Low"), Settings.streamQuality) { Settings.updateStreamQuality(it) } }
                        item(key = "a") { Options("Preferred audio", listOf("Original", "English", "Hindi", "Bengali", "Tamil", "Telugu"), Settings.preferredAudio) { Settings.updatePreferredAudio(it) } }
                        item(key = "n") { Options("Play the next episode automatically", listOf("On", "Off"), if (Settings.autoplayNext) "On" else "Off") { Settings.updateAutoplayNext(it == "On") } }
                        item(key = "t") {
                            var tunneling by remember { mutableStateOf(TvPrefs.tunneling(ctx)) }
                            Options(
                                "Tunneled playback", listOf("On", "Off"), if (tunneling) "On" else "Off",
                                note = "Smoother 4K on good boxes. Turn it off if picture and sound drift apart.",
                            ) { tunneling = it == "On"; TvPrefs.setTunneling(ctx, tunneling) }
                        }
                    }
                    Pane.SUBTITLES -> {
                        item(key = "sl") {
                            // The player stores the track's own language ("en", "eng", "English"…); show it on
                            // the chip it means (lab 2026-10-01: after picking English in the player, no chip
                            // was lit here).
                            val subOptions = listOf("Off", "English", "Bengali", "Hindi", "Arabic")
                            val cur = Settings.subtitleLanguage
                            val lit = subOptions.firstOrNull { it.equals(cur, true) }
                                ?: subOptions.drop(1).firstOrNull { cur != "Off" && dev.sourovstore.moviehouse.ui.player.langBase(it) == dev.sourovstore.moviehouse.ui.player.langBase(cur) }
                                ?: cur
                            Options("Subtitle language", subOptions, lit) { Settings.updateSubtitleLanguage(it) }
                        }
                        item(key = "ss") { Options("Subtitle size", listOf("Small", "Medium", "Large"), Settings.subtitleSize) { Settings.updateSubtitleSize(it) } }
                    }
                    Pane.PARENTAL -> {
                        item(key = "fam") {
                            Options(
                                "Family Mode", listOf("On", "Off"), if (Settings.familyMode) "On" else "Off",
                                note = "Hides 18+ titles and titles nobody has rated, everywhere in the app.",
                            ) { Settings.updateFamilyMode(it == "On") }
                        }
                        item(key = "adult") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Midnight (18+)", style = MaterialTheme.typography.titleMedium)
                                val on = Settings.adultOnHome() && TvPrefs.hasPin(ctx)
                                Text(
                                    when {
                                        Settings.familyMode -> "Turn Family Mode off first. While it is on, 18+ stays hidden."
                                        on -> "On. Midnight is in Categories and asks for your PIN once each time the app starts."
                                        else -> "Off. Turning it on asks you to confirm your age and set a 4-digit PIN for this TV."
                                    },
                                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 560.dp),
                                )
                                if (!Settings.familyMode) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusGroup()) {
                                    if (!on) MhButton("Turn on", TvIcons.Lock) { step = AdultStep.AGE }
                                    else {
                                        MhButton("Change PIN") { step = AdultStep.ASK_CHANGE }
                                        MhButton("Turn off") { step = AdultStep.ASK_OFF }
                                    }
                                }
                            }
                        }
                    }
                    Pane.ABOUT -> item(key = "about") { AboutPane(onWhatsNew) }
                }
            }
        }
    }

    // ---- the 18+ steps, each a full-screen overlay so nothing behind can take focus ----------
    when (step) {
        AdultStep.NONE -> Unit
        AdultStep.AGE -> AgeConfirm(onYes = { step = AdultStep.PIN1 }, onNo = { step = AdultStep.NONE })
        AdultStep.PIN1 -> PinPad("Set a PIN", "Choose 4 digits. You will need them to open Midnight on this TV.", onDone = { firstPin = it; step = AdultStep.PIN2; null }, onCancel = { step = AdultStep.NONE })
        AdultStep.PIN2 -> PinPad("Enter the PIN again", "The same 4 digits, to be sure.", onDone = {
            if (it != firstPin) "The two PINs are different. Try again."
            else {
                TvPrefs.setPin(ctx, it); Settings.updateAdultConsent(true, ageConfirmed = true); TvPrefs.midnightUnlocked = false
                step = AdultStep.NONE; null
            }
        }, onCancel = { step = AdultStep.NONE })
        AdultStep.ASK_OFF -> PinPad("Enter your PIN", "To turn Midnight off.", onDone = {
            if (!TvPrefs.pinMatches(ctx, it)) "Wrong PIN."
            else { Settings.updateAdultConsent(false); TvPrefs.clearPin(ctx); TvPrefs.midnightUnlocked = false; step = AdultStep.NONE; null }
        }, onCancel = { step = AdultStep.NONE })
        AdultStep.ASK_CHANGE -> PinPad("Enter your current PIN", "Then choose a new one.", onDone = {
            if (!TvPrefs.pinMatches(ctx, it)) "Wrong PIN." else { step = AdultStep.CHANGE_NEW; null }
        }, onCancel = { step = AdultStep.NONE })
        AdultStep.CHANGE_NEW -> PinPad("New PIN", "Choose 4 new digits.", onDone = { firstPin = it; step = AdultStep.PIN2; null }, onCancel = { step = AdultStep.NONE })
    }
    androidx.activity.compose.BackHandler(enabled = step != AdultStep.NONE) { step = AdultStep.NONE }
    LaunchedEffect(step == AdultStep.NONE) { if (step == AdultStep.NONE) paneFr.getValue(pane).focusSoon() }
}

@Composable
private fun PaneItem(p: Pane, selected: Boolean, modifier: Modifier, onFocus: () -> Unit) {
    Surface(
        onClick = onFocus,
        modifier = modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color(0x1AFFFFFF) else Color.Transparent,
            contentColor = if (selected) Color.White else Mh.TextSecondary,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(p.icon, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text(p.label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun AccountPane(onSignOut: () -> Unit) {
    var confirmOut by remember { mutableStateOf(false) }
    val cancelFr = remember { FocusRequester() }
    val outFr = remember { FocusRequester() }
    // The pressed button leaves the screen when the row swaps, so focus is put back by hand
    // both ways: onto Cancel when the question opens, and back onto "Sign out of this TV"
    // after Cancel. Without the second half focus fell out to the menu (seen on the CI build).
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(confirmOut) {
        if (confirmOut) { asked = true; cancelFr.focusSoon() }
        else if (asked) outFr.focusSoon()
    }
    // BACK while the question is open answers it with Cancel, like the Cancel button.
    androidx.activity.compose.BackHandler(enabled = confirmOut) { confirmOut = false }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val email = Account.email.orEmpty()
            Box(Modifier.size(56.dp).background(Mh.Red, CircleShape), contentAlignment = Alignment.Center) {
                Text(email.take(1).uppercase().ifBlank { "M" }, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(email.ifBlank { "Signed in" }, style = MaterialTheme.typography.titleLarge)
                Account.entitlement?.let {
                    Text("Plan: " + it.plan.replaceFirstChar { c -> c.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Your list and watch history are the same on your phone and this TV.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusGroup()) {
            if (!confirmOut) MhButton("Sign out of this TV", modifier = Modifier.focusRequester(outFr)) { confirmOut = true }
            else {
                MhButton("Yes, sign out", primary = true) { onSignOut() }
                MhButton("Cancel", modifier = Modifier.focusRequester(cancelFr)) { confirmOut = false }
            }
        }
    }
}

@Composable
private fun AboutPane(onWhatsNew: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    Column(Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(dev.sourovstore.moviehouse.tv.R.drawable.mh_glyph), "MovieHouse",
                modifier = Modifier.height(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("MovieHouse TV ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
                Text("Build ${BuildConfig.VERSION_CODE} \u00b7 core ${AppIdentity.apiVersionName}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("This TV: " + MemoryProfile.current.describe(), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusGroup()) {
            MhButton("Check for update") {
                scope.launch {
                    val r = TvUpdater.check()
                    note = when {
                        r != null && TvUpdater.updateAvailable() -> "Version ${r.versionName} is available. Installing\u2026".also { TvUpdater.downloadAndInstall(ctx) }
                        else -> "You have the latest version."
                    }
                }
            }
            MhButton("What's new", TvIcons.Sparkle) { onWhatsNew() }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        TvUpdater.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.height(6.dp))
        Text("Typeface: Inter, SIL Open Font License 1.1.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AgeConfirm(onYes: () -> Unit, onNo: () -> Unit) {
    val noFr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF00B0C0F)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).background(Color(0x22E50914), CircleShape), contentAlignment = Alignment.Center) {
                Icon(TvIcons.Moon, null, tint = Mh.Red, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("Are you 18 or older?", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "Midnight holds adult material. It is shown only to adults who ask for it, and only after a PIN on this TV.",
                style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusGroup()) {
                MhButton("Yes, I am 18 or older") { onYes() }
                MhButton("No", primary = true, modifier = Modifier.focusRequester(noFr)) { onNo() }
            }
        }
    }
    LaunchedEffect(Unit) { noFr.focusSoon() }
}

@Composable
private fun Options(title: String, values: List<String>, current: String, note: String? = null, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 560.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.focusRestorer().focusGroup()) {
            items(values, key = { it }) { v -> Chip(v, v.equals(current, true)) { onPick(v) } }
        }
    }
}
