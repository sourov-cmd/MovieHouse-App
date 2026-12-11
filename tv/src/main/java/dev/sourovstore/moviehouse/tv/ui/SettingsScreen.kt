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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.ProfileKind
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.BuildConfig
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.TvPrefs
import dev.sourovstore.moviehouse.tv.TvUpdater
import kotlinx.coroutines.launch

private enum class Pane(val label: String, val icon: ImageVector) {
    ACCOUNT("Account", TvIcons.Person),
    /** Who is watching (owner, 2026-12-10; TV parity): TvProfiles.kt. */
    PROFILES("Profiles", TvIcons.Person),
    PLAYBACK("Playback", TvIcons.Play),
    SUBTITLES("Subtitles", TvIcons.Captions),
    PARENTAL("Parental controls", TvIcons.Lock),
    /** MovieHouse on the phone and the screens still being built (owner, 2026-10-03; AboutPanes). */
    SCREENS("Other screens", TvIcons.Screens),
    /** Privacy Policy, Terms, Copyright and every channel, readable from the sofa (AboutPanes). */
    LEGAL("Privacy & terms", TvIcons.Shield),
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
    // The daily-limit overlay's Switch profile button lands here, on the
    // Profiles pane itself (TvProfilesDoor), not on Account.
    var pane by remember {
        mutableStateOf(if (TvProfilesDoor.openProfiles) Pane.PROFILES else Pane.ACCOUNT)
    }
    LaunchedEffect(Unit) { TvProfilesDoor.openProfiles = false }
    var step by remember { mutableStateOf(AdultStep.NONE) }
    var firstPin by remember { mutableStateOf("") }
    val paneFr = remember { Pane.entries.associateWith { FocusRequester() } }
    // A choice with more than two values opens a picker on the right (v1.2): the v1.1 row of
    // buttons ran off the screen ("Preferred audio": Telugu cut in half, the rest unreachable
    // by sight). On/off settings are switches.
    var picker by remember { mutableStateOf<PickerSpec?>(null) }
    val rowFr = remember { HashMap<String, FocusRequester>() }
    fun fr(key: String) = rowFr.getOrPut(key) { FocusRequester() }
    var reopenRow by remember { mutableStateOf<String?>(null) }
    /**
     * SIGN OUT ASKS IN A POP-UP (owner, 2026-10-04): "বর্তমানেরটা বুঝার কোনো উপায়েই থাকে না ফলে
     * ইউজাররা মনে করবে এটা মনে হয় কাজ করেই না". Until 1.2.2 the button quietly swapped itself for
     * "Yes, sign out / Cancel" in the same row — nothing moved on the screen and viewers thought
     * the button was dead. Now the question is a dialog over a dimmed screen, like the phone app,
     * with Cancel focused first and Back meaning Cancel (TvSignOutDialog).
     */
    var askOut by remember { mutableStateOf(false) }
    /** A legal page open full screen over the settings (LegalReader); Back closes it. */
    var reader by remember { mutableStateOf<dev.sourovstore.moviehouse.data.SiteDocs.Page?>(null) }
    LaunchedEffect(picker, reopenRow) {
        if (picker == null) reopenRow?.let { k -> fr(k).focusSoon(); reopenRow = null }
    }
    fun pick(key: String, title: String, values: List<String>, current: String, onPick: (String) -> Unit) {
        picker = PickerSpec(key, title, values, current, onPick)
    }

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
            // Profiles renders its own list (its PIN pad is a full-screen overlay,
            // which cannot live inside a lazy item).
            if (pane == Pane.PROFILES) TvProfilesPane(onEntered = { profile ->
                // Back on Main: bring the account list/history over at once, like
                // sign-in does. Other profiles are local; the core sync refuses them.
                if (profile.kind == ProfileKind.MAIN) scope.launch {
                    runCatching { HistorySync.sync() }
                    runCatching { MyList.sync() }
                }
            }) else LazyColumn(
                Modifier.fillMaxSize().focusRestorer().focusGroup(),
                contentPadding = PaddingValues(start = 44.dp, top = 44.dp, end = 56.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (pane) {
                    Pane.ACCOUNT -> item(key = "acct") { AccountPane(Modifier.focusRequester(fr("signout")), onSignOut = { askOut = true }) }
                    Pane.PLAYBACK -> {
                        item(key = "q") {
                            ChoiceRow("Streaming quality", Settings.streamQuality, "Auto picks the best your connection can hold.", Modifier.focusRequester(fr("q"))) {
                                pick("q", "Streaming quality", listOf("Auto", "High", "Medium", "Low"), Settings.streamQuality) { Settings.updateStreamQuality(it) }
                            }
                        }
                        item(key = "a") {
                            ChoiceRow("Preferred audio", Settings.preferredAudio, "Used when a title has more than one language.", Modifier.focusRequester(fr("a"))) {
                                pick("a", "Preferred audio", listOf("Original", "English", "Hindi", "Bengali", "Tamil", "Telugu"), Settings.preferredAudio) { Settings.updatePreferredAudio(it) }
                            }
                        }
                        item(key = "pic") {
                            var pic by remember { mutableStateOf(TvPrefs.picture(ctx)) }
                            ChoiceRow("Picture", pic, "Fit shows the whole picture. Fill and Stretch fill the screen.", Modifier.focusRequester(fr("pic"))) {
                                pick("pic", "Picture", TvPrefs.PICTURES, pic) { pic = it; TvPrefs.setPicture(ctx, it) }
                            }
                        }
                        item(key = "n") {
                            ToggleRow("Play the next episode automatically", Settings.autoplayNext, null, Modifier.focusRequester(fr("n"))) { Settings.updateAutoplayNext(!Settings.autoplayNext) }
                        }
                        item(key = "t") {
                            var tunneling by remember { mutableStateOf(TvPrefs.tunneling(ctx)) }
                            ToggleRow(
                                "Tunneled playback", tunneling,
                                "Smoother 4K on good boxes. Turn it off if picture and sound drift apart.",
                                Modifier.focusRequester(fr("t")),
                            ) { tunneling = !tunneling; TvPrefs.setTunneling(ctx, tunneling) }
                        }
                    }
                    Pane.SUBTITLES -> {
                        item(key = "sl") {
                            // The player stores the track's own language ("en", "eng", "English"…); show it on
                            // the value it means (lab 2026-10-01: after picking English in the player, no chip
                            // was lit here).
                            val subOptions = listOf("Off", "English", "Bengali", "Hindi", "Arabic")
                            val cur = Settings.subtitleLanguage
                            val lit = subOptions.firstOrNull { it.equals(cur, true) }
                                ?: subOptions.drop(1).firstOrNull { cur != "Off" && dev.sourovstore.moviehouse.ui.player.langBase(it) == dev.sourovstore.moviehouse.ui.player.langBase(cur) }
                                ?: cur
                            ChoiceRow("Subtitle language", lit, "Turned on by itself when a title has it.", Modifier.focusRequester(fr("sl"))) {
                                pick("sl", "Subtitle language", subOptions, lit) { Settings.updateSubtitleLanguage(it) }
                            }
                        }
                        item(key = "ss") {
                            ChoiceRow("Subtitle size", Settings.subtitleSize, null, Modifier.focusRequester(fr("ss"))) {
                                pick("ss", "Subtitle size", listOf("Smallest", "Small", "Medium", "Large", "Largest"), Settings.subtitleSize) { Settings.updateSubtitleSize(it) }
                            }
                        }
                    }
                    Pane.PARENTAL -> {
                        item(key = "fam") {
                            ToggleRow(
                                "Family Mode", Settings.familyMode,
                                "Hides 18+ titles and titles nobody has rated, everywhere in the app.",
                                Modifier.focusRequester(fr("fam")),
                            ) { Settings.updateFamilyMode(!Settings.familyMode) }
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
                    Pane.PROFILES -> Unit // rendered above, outside the lazy list
                    Pane.SCREENS -> item(key = "screens") { ScreensPane() }
                    Pane.LEGAL -> item(key = "legal") { LegalPane(onRead = { reader = it }) }
                    Pane.ABOUT -> item(key = "about") { AboutPane(onWhatsNew) }
                }
            }
        }
    }

    picker?.let { p ->
        PickerPanel(p, onPick = { v -> p.onPick(v); reopenRow = p.key; picker = null }, onClose = { reopenRow = p.key; picker = null })
        androidx.activity.compose.BackHandler { reopenRow = p.key; picker = null }
    }
    if (askOut) {
        TvSignOutDialog(
            email = Account.email,
            onCancel = { askOut = false; reopenRow = "signout" },
            onConfirm = {
                askOut = false
                scope.launch {
                    Account.signOut()
                    // A signed-out TV forgets its 18+ choice and PIN (the way back for a forgotten PIN).
                    Settings.updateAdultConsent(false); TvPrefs.clearPin(ctx); TvPrefs.midnightUnlocked = false
                    onSignedOut()
                }
            },
        )
        androidx.activity.compose.BackHandler { askOut = false; reopenRow = "signout" }
    }
    reader?.let { page ->
        LegalReader(page) { reader = null }
        // Back from the page: focus returns to the pane list, not to nowhere.
        androidx.compose.runtime.DisposableEffect(page) { onDispose { scope.launch { paneFr.getValue(pane).focusSoon() } } }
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
    LaunchedEffect(step == AdultStep.NONE) { if (step == AdultStep.NONE && reopenRow == null) paneFr.getValue(pane).focusSoon() }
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
private fun AccountPane(outModifier: Modifier, onSignOut: () -> Unit) {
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
        // The question itself is a dialog (TvSignOutDialog) — see SettingsScreen.askOut.
        MhButton("Sign out of this TV", modifier = outModifier) { onSignOut() }
    }
}

/**
 * "Sign out of this TV?" over a dimmed screen. Cancel has focus first, so an accidental OK
 * changes nothing; Left/Right move between the two buttons; Back is Cancel. Focus cannot leave
 * the card while it is open.
 */
@Composable
private fun TvSignOutDialog(email: String?, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val cancelFr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(560.dp).background(Color(0xFF1C1D22), RoundedCornerShape(18.dp))
                .padding(horizontal = 32.dp, vertical = 28.dp)
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup(),
        ) {
            Text("Sign out of this TV?", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(
                (if (!email.isNullOrBlank()) "You are signed in as $email. " else "") +
                    "Your list and watch history stay in your account. Midnight (18+) and its PIN are turned off on this TV. " +
                    "To come back, sign in again with your phone or your e-mail and password.",
                style = MaterialTheme.typography.bodyMedium, color = Mh.TextSecondary,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.End)) {
                MhButton("Cancel", modifier = Modifier.focusRequester(cancelFr)) { onCancel() }
                MhButton("Sign out", primary = true) { onConfirm() }
            }
        }
    }
    LaunchedEffect(Unit) { cancelFr.focusSoon() }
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

private class PickerSpec(val key: String, val title: String, val values: List<String>, val current: String, val onPick: (String) -> Unit)

/** One setting as one wide row: its name and note on the left, its value and an arrow on the right. */
@Composable
private fun ChoiceRow(title: String, value: String, note: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SettingSurface(modifier, onClick) { focused ->
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = if (focused) Color(0xFF3A3B40) else Mh.TextSecondary)
        }
        Spacer(Modifier.width(16.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (focused) Color.Black else Mh.TextSecondary)
        Spacer(Modifier.width(8.dp))
        Icon(TvIcons.ChevronRight, null, modifier = Modifier.size(18.dp))
    }
}

/** An on/off setting: the whole row is the switch. */
@Composable
private fun ToggleRow(title: String, on: Boolean, note: String?, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    SettingSurface(modifier, onToggle) { focused ->
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = if (focused) Color(0xFF3A3B40) else Mh.TextSecondary)
        }
        Spacer(Modifier.width(16.dp))
        Switch(on, focused)
    }
}

@Composable
private fun SettingSurface(modifier: Modifier, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.(Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().widthIn(max = 720.dp).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x0FFFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { content(focused) }
    }
}

/** A drawn switch: red track and the knob on the right when on. */
@Composable
private fun Switch(on: Boolean, focused: Boolean) {
    val track = when {
        on -> Mh.Red
        focused -> Color(0x33000000)
        else -> Color(0x33FFFFFF)
    }
    Box(Modifier.width(46.dp).height(26.dp).background(track, RoundedCornerShape(13.dp)).padding(3.dp)) {
        Box(
            Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(20.dp)
                .background(Color.White, CircleShape)
        )
    }
}

/** The values of one setting, on a panel at the right; the chosen one has a tick and takes focus. */
@Composable
private fun PickerPanel(p: PickerSpec, onPick: (String) -> Unit, onClose: () -> Unit) {
    val first = remember(p.key) { FocusRequester() }
    val sel = p.values.indexOfFirst { it.equals(p.current, true) }.coerceAtLeast(0)
    Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(400.dp).background(Color(0xFA16171B))
                .padding(horizontal = 22.dp, vertical = 40.dp)
                .onPreviewKeyEvent { ev ->
                    ev.type == KeyEventType.KeyDown && (ev.key == Key.DirectionLeft || ev.key == Key.DirectionRight)
                }
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(p.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 10.dp, bottom = 18.dp))
            p.values.forEachIndexed { i, v ->
                val on = v.equals(p.current, true)
                Surface(
                    onClick = { onPick(v) },
                    modifier = Modifier.fillMaxWidth().then(if (i == sel) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (on) Color(0x26E50914) else Color.Transparent, contentColor = Color.White,
                        focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(v, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (on) Icon(TvIcons.Check, null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
    LaunchedEffect(p.key) { first.focusSoon() }
}
