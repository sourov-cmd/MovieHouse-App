package dev.sourovstore.moviehouse.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.update.Updater
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * Settings. Family Mode is off until the user turns it on, which is the owner's rule.
 * When it is on, the switch is enforced in two places: the gateway stops sending adult
 * titles at all, and anything that still reaches the UI is blurred, locked and unplayable.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun SettingsScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onWhatsNew: () -> Unit = {},
    onSetPassword: () -> Unit = {},
    onUpdate: () -> Unit = {},
) {
    LazyColumn(Modifier.fillMaxSize().background(MhBg)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
                Text("Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        item { Section("Viewing restrictions") }
        item {
            FamilyModeCard(Settings.familyMode) { Settings.updateFamilyMode(it) }
        }
        item {
            // 18+ on the home page: the second and third of the three locks.
            // ----------------------------------------------------------------------
            // The owner's requirement is that these categories reach the home page like
            // any other, and that nobody is shown them without having asked
            // ("হুট করে 18+ গুলো দেখালে কেমন হয়ে যায়"). Family Mode is the outer lock and
            // is deliberately above this row on the screen; this switch is the account's
            // own answer, off for everyone until it is turned on here, and the first time
            // it is touched it asks for an age confirmation that is stored once.
            //
            // With Family Mode on, the row is disabled rather than hidden, so the reason
            // it cannot be used is visible instead of mysterious.
            var asking by remember { mutableStateOf(false) }
            AdultOnHomeRow(
                value = Settings.adultConsent,
                blockedByFamilyMode = Settings.familyModeEffective,
                onChange = { want ->
                    if (!want) Settings.updateAdultConsent(false)
                    else if (Settings.adultAgeConfirmed) Settings.updateAdultConsent(true)
                    else asking = true
                },
            )
            if (asking) {
                AgeConfirmDialog(
                    onConfirm = { Settings.updateAdultConsent(true, ageConfirmed = true); asking = false },
                    onCancel = { asking = false },
                )
            }
        }

        item { Section("Playback") }
        item { Toggle("Autoplay next episode", "Play the next episode automatically.", Settings.autoplayNext) { Settings.updateAutoplayNext(it) } }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Toggle("Background play", "Keep the sound going when you leave the app or lock the screen, with play controls in your notifications.", Settings.background) {
                Settings.updateBackground(it)
                dev.sourovstore.moviehouse.ui.player.BackgroundPlay.onSwitch(ctx, it)
            }
        }
        item { Toggle("Picture in picture", "Shrink the player into a floating window.", Settings.pip) { Settings.updatePip(it) } }
        item {
            Choice(
                "Streaming quality", Settings.streamQuality,
                // "Match my screen" is the battery/data saver that used to be what Auto
                // silently did to everyone. Auto now means the best the line can carry.
                listOf("Auto", "Data saver", "Match my screen", "High", "Highest available"),
            ) { Settings.updateStreamQuality(it) }
        }
        item {
            Choice(
                "Preferred audio", Settings.preferredAudio,
                listOf("Original", "English", "Hindi", "Bengali", "Tamil", "Telugu", "Malayalam", "Kannada", "Urdu"),
            ) { Settings.updatePreferredAudio(it) }
        }
        item {
            Toggle(
                "Fill the screen",
                "Remove black bars that are part of the file. Picture is never cut off.",
                Settings.fillScreen,
            ) { Settings.updateFillScreen(it) }
        }

        item { Section("Player gestures") }
        item { Toggle("Gestures", "Double tap to skip, hold for speed, slide for volume and brightness.", Settings.gesturesEnabled) { Settings.updateGesturesEnabled(it) } }
        item {
            Choice("Double tap skips", "${Settings.doubleTapSeconds} seconds", listOf("5 seconds", "10 seconds", "15 seconds", "30 seconds")) {
                Settings.updateDoubleTapSeconds(it.filter { c -> c.isDigit() }.toIntOrNull() ?: 10)
            }
        }
        item { Choice("Hold to speed up", Settings.holdSpeed, listOf("1.5x", "2x", "3x")) { Settings.updateHoldSpeed(it) } }

        item { Section("Subtitles") }
        item { Choice("Subtitle language", Settings.subtitleLanguage, listOf("Off", "English", "Bengali", "Hindi", "Tamil", "Telugu")) { Settings.updateSubtitleLanguage(it) } }
        item { Choice("Subtitle size", Settings.subtitleSize, listOf("Small", "Medium", "Large")) { Settings.updateSubtitleSize(it) } }

        item { Section("Downloads") }
        // এই স্যুইচটা এখন সত্যিই কাজ করে: ডাউনলোড ইঞ্জিনকে সঙ্গে সঙ্গে বলে দেওয়া হয়,
        // তাই মোবাইল ডেটায় ট্রান্সফার নিজে থেকেই থেমে যায় আর ওয়াই-ফাইতে আবার চলে।
        item {
            Toggle("Wi-Fi only", "Never use mobile data for downloads.", Settings.wifiOnlyDownloads) {
                Settings.updateWifiOnlyDownloads(it)
                runCatching { Downloads.applySettings() }
            }
        }
        item { Toggle("Delete finished downloads", "A download you watch to the end is removed to free the space.", Settings.deleteWatched) { Settings.updateDeleteWatched(it) } }

        item { Section("Data") }
        item { Toggle("Wi-Fi only streaming", "Don't start a film on mobile data. Downloads still play.", Settings.wifiOnlyStreaming) { Settings.updateWifiOnlyStreaming(it) } }
        item { Toggle("Data saver", "Play at 480p at most on mobile data.", Settings.dataSaver) { Settings.updateDataSaver(it) } }
        item {
            // What builds up quietly — poster images and fetched captions — cleared on
            // request. Downloads are the viewer's own films and are deliberately NOT
            // touched here; they have their own screen with their own delete.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var cleared by remember { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth()
                    .clickable(enabled = !cleared) {
                        runCatching {
                            val loader = coil3.SingletonImageLoader.get(ctx)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                        runCatching {
                            java.io.File(ctx.cacheDir, "subs").deleteRecursively()
                        }
                        cleared = true
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                Text(
                    if (cleared) "Cache cleared" else "Clear cache",
                    color = if (cleared) MhGreen else Color.White, fontSize = 15.sp,
                )
                Text(
                    "Free the space used by images and subtitles. Downloads are not touched.",
                    color = MhTextSecondary, fontSize = 12.sp,
                )
            }
        }

        item { Section("Notifications") }
        item { Toggle("New episodes", "Tell me when a series in My List gets a new episode.", Settings.notifyNewEpisodes) { Settings.updateNotifyNewEpisodes(it) } }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Toggle("Recommendations", "Popular movies and series in your notifications, refreshed a few times a day.", Settings.notifyRecommendations) {
                Settings.updateNotifyRecommendations(it)
                dev.sourovstore.moviehouse.notify.PromoNotice.onSwitch(ctx, it)
            }
        }

        // পাসওয়ার্ড এখন আসল অ্যাকাউন্ট পাসওয়ার্ড (সার্ভারে হ্যাশ করা), ফোনের কোনো
        // স্থানীয় তালা নয় — তাই নতুন ফোনেও একই পাসওয়ার্ডে ঢোকা যায়।
        item { Section("Sign-in") }
        item {
            Nav(
                "Change your password",
                "Used every time you sign in — on this phone or a new one.",
            ) { onSetPassword() }
        }

        item { Section("Privacy") }
        item { Toggle("Keep watch history", "Kept with your account, so your other phones can continue where you stopped.", Settings.keepHistory) { Settings.updateKeepHistory(it) } }

        item { Section("Support") }
        item {
            Nav(
                "What's new",
                "What changed in this version, and how to reach us on Telegram or Facebook.",
            ) { onWhatsNew() }
        }
        // A viewer who tapped "Later" — or who simply wants to check — must have a way back
        // to the update without waiting for a prompt. It only appears when there really is a
        // newer version, and it installs from inside the app as it always has.
        if (Updater.updateAvailable()) {
            item {
                Nav(
                    "Update to " + (Updater.latest?.versionName ?: ""),
                    "A newer version of MovieHouse is ready. It installs from inside the app.",
                ) { onUpdate() }
            }
        }

        item { Section("About") }
        // ভার্সনটা BuildConfig থেকেই আসে। আগে এখানে "0.1.0" লেখা বসানো ছিল, তাই
        // সেটিংস আসল ভার্সনের চেয়ে ভুল কথা বলত।
        item { Info("Version", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")") }
        item { Info("Powered by", "SourovStore") }
        item { Spacer(Modifier.height(bottomInset + 40.dp)) }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(),
        color = MhTextDim,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun FamilyModeCard(on: Boolean, onChange: (Boolean) -> Unit) {
    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) Color(0xFF16220F) else MhCard)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconLock(20.dp, if (on) MhGreen else Color.White)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Family Mode", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (on) "On. Adult titles are hidden, blurred and cannot be played."
                    else "Off. Everything in the catalogue is visible.",
                    color = if (on) MhGreen else MhTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Switch(
                checked = on,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MhGreen,
                    uncheckedThumbColor = Color(0xFF8C8C8C),
                    uncheckedTrackColor = Color(0xFF2A2A2A)
                )
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "When it is on, the server stops sending anything rated R, NC-17, TV-MA or 18+, " +
                "and any such title reached another way stays blurred and locked.",
            color = MhTextDim,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
internal fun Toggle(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(sub, color = MhTextDim, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = value,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MhRed,
                uncheckedThumbColor = Color(0xFF8C8C8C),
                uncheckedTrackColor = Color(0xFF2A2A2A)
            )
        )
    }
}

@Composable
private fun Choice(title: String, value: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = MhTextSecondary, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            IconChevron(16.dp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(MhSurface)) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(o, color = if (o == value) MhRed else Color.White, fontSize = 14.sp) },
                    onClick = { onPick(o); open = false }
                )
            }
        }
    }
}

@Composable
private fun Info(title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = MhTextSecondary, fontSize = 13.sp)
    }
}

/** ট্যাপ করলে আরেকটা পাতায় নিয়ে যায় — ডান দিকে chevron, তাই বোঝা যায় এটা লিংক। */
@Composable
private fun Nav(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = MhTextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        IconChevron(16.dp)
    }
}

/**
 * The 18+ home-page switch.
 *
 * Drawn like any other toggle, and greyed out with its reason stated while Family Mode
 * holds it shut, because a control that silently does nothing is worse than one that says
 * why it cannot be used.
 */
@Composable
private fun AdultOnHomeRow(value: Boolean, blockedByFamilyMode: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = !blockedByFamilyMode) { onChange(!value) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Show 18+ categories on Home",
                color = if (blockedByFamilyMode) MhTextDim else Color.White,
                fontSize = 14.sp,
            )
            Text(
                if (blockedByFamilyMode) "Family Mode is on, so these stay hidden everywhere."
                else "Off by default. Turned on, adult categories appear on the home page as well as in Categories.",
                color = MhTextDim, fontSize = 11.sp, lineHeight = 15.sp,
            )
        }
        Switch(
            checked = value && !blockedByFamilyMode,
            enabled = !blockedByFamilyMode,
            onCheckedChange = { if (!blockedByFamilyMode) onChange(it) },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MhRed,
                uncheckedThumbColor = Color(0xFF8C8C8C),
                uncheckedTrackColor = Color(0xFF2A2A2A)
            )
        )
    }
}

/** Asked once, the first time the switch above is turned on, and never again. */
@Composable
private fun AgeConfirmDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Color(0xFF141414),
        title = { Text("Confirm your age", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "These categories contain adult material. Turn this on only if you are 18 or older " +
                    "and want it shown on your home page. You can turn it off again at any time.",
                color = MhTextDim, fontSize = 13.sp, lineHeight = 19.sp,
            )
        },
        confirmButton = {
            Text(
                "I am 18 or older",
                color = MhRed, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onConfirm() }.padding(12.dp),
            )
        },
        dismissButton = {
            Text(
                "Cancel", color = MhTextDim, fontSize = 14.sp,
                modifier = Modifier.clickable { onCancel() }.padding(12.dp),
            )
        },
    )
}
