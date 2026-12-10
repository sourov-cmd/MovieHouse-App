package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeLikeStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubeTopics
import dev.sourovstore.moviehouse.data.TubeReactionStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — SETTINGS (owner, 2026-12-10 — queue step 5, settings screen)
 * =============================================================================
 * Flow's SettingsHost is a divided list of sections — that arrangement is
 * what this page follows, in our own code: Playback, History & privacy,
 * Notifications, About, and the screens still to come. Every control here
 * does something real, in a screen that already exists (see
 * TubeSettingsStore): the video quality picks the watch page's opening
 * stream, the Shorts loop drives the reel, the music audio picks the mini
 * player's stream, the history switch gates the record calls, and the
 * notifications switch gates the noting of new uploads, and the
 * Background play / Picture in picture switches drive the watch page's
 * media session and floating window. The Equalizer row
 * opens the equalizer page, where the pick shapes the Tube players' sound,
 * and the Sync row opens the sync page, where the viewer copies the Tube
 * lists to another device.
 * The clear actions ask once more before they wipe anything (a second tap
 * on the same row), and the counts beside them come from the stores' own
 * state, so they are what the Library tab shows. The "coming later" lines
 * are plain text, not rows — a row would promise a page that does not exist yet.
 *
 * Player design untouched; app UI English-only, no emojis; our own code
 * only — Flow's sectioned arrangement only, nothing copied.
 */
@Composable
fun TubeSettingsScreen(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenTopics: () -> Unit = {},
) {
    // Which clear action is waiting for its second, confirming tap.
    var confirming by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .verticalScroll(rememberScrollState()),
    ) {
        // Top bar: back, then the page's name — the shell's own shape.
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(24.dp))
            }
            Text(
                text = "Settings",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        TubeSettingsSection("Personalisation")
        TubeSettingsNavRow(
            title = "Your topics",
            body = TubeTopics.inOrder(TubeOnboardingStore.topics)
                .joinToString(", ") { it.label }
                .ifBlank { "No topics picked — they sit as chips on your Home feed." },
            onTap = onOpenTopics,
        )

        TubeSettingsSection("Playback")
        TubeSettingsChoiceRow(
            title = "Video quality",
            body = "The quality a video opens with. Auto plays the best the video has.",
            options = TubeSettingsStore.QUALITIES,
            selected = TubeSettingsStore.preferredQuality,
            onPick = { TubeSettingsStore.setPreferredQuality(it) },
        )
        TubeSettingsSwitchRow(
            title = "Autoplay next video",
            body = "When a video ends, the first related video starts by itself.",
            checked = TubeSettingsStore.autoplayNext,
            onChange = { TubeSettingsStore.setAutoplayNext(it) },
        )
        TubeSettingsChoiceRow(
            title = "Playback speed",
            body = "The speed a video opens at. A pick on the watch page is kept here.",
            options = TubeSettingsStore.SPEEDS.map { TubeSettingsStore.speedLabel(it) },
            selected = TubeSettingsStore.speedLabel(TubeSettingsStore.playbackSpeed),
            onPick = { label ->
                TubeSettingsStore.SPEEDS
                    .firstOrNull { TubeSettingsStore.speedLabel(it) == label }
                    ?.let { TubeSettingsStore.setPlaybackSpeed(it) }
            },
        )
        TubeSettingsSwitchRow(
            title = "Background play",
            body = "Keep the sound going when you leave the app or lock the screen, " +
                "with play controls in your notifications.",
            checked = TubeSettingsStore.backgroundPlay,
            onChange = { on ->
                TubeSettingsStore.setBackgroundPlay(on)
                if (on) TubeBackgroundPlay.onPlaying(context)
                else TubeBackgroundPlay.onSwitchOff(context)
            },
        )
        TubeSettingsSwitchRow(
            title = "Picture in picture",
            body = "Pressing Home while a video plays shrinks it into a floating window.",
            checked = TubeSettingsStore.pictureInPicture,
            onChange = { TubeSettingsStore.setPictureInPicture(it) },
        )
        TubeSettingsSwitchRow(
            title = "Lock screen player",
            body = "Locking the phone while a video plays in the background " +
                "shows a whole-screen player over the lock screen. " +
                "Needs Background play on.",
            checked = TubeSettingsStore.lockScreenPlayer,
            onChange = { TubeSettingsStore.setLockScreenPlayer(it) },
        )
        TubeSettingsSwitchRow(
            title = "Loop Shorts",
            body = "Play each Short again until you swipe on.",
            checked = TubeSettingsStore.loopShorts,
            onChange = { TubeSettingsStore.setLoopShorts(it) },
        )
        TubeSettingsChoiceRow(
            title = "Music audio",
            body = "The audio the Music tab plays. Data saver takes the lightest stream.",
            options = TubeSettingsStore.AUDIO_OPTIONS,
            selected = TubeSettingsStore.musicAudio,
            onPick = { TubeSettingsStore.setMusicAudio(it) },
        )
        // Equalizer (queue step 5, equalizer screen): the phone's own
        // equalizer on the Tube players' sound — the row shows the pick
        // now playing, and opens the page. The probe is read once for
        // this visit; a phone offering no equalizer says so here.
        val eqProbe = remember { TubeEq.probe() }
        val eqSummary = when {
            eqProbe == null -> "Not available on this phone"
            TubeEqStore.preset == TubeEqStore.PRESET_CUSTOM -> "Custom"
            TubeEqStore.preset >= 0 ->
                eqProbe.presetNames.getOrElse(TubeEqStore.preset) { "Off" }
            else -> "Off"
        }
        TubeSettingsNavRow(
            title = "Equalizer",
            body = "The sound of videos, Shorts and music here — $eqSummary.",
            onTap = onOpenEqualizer,
        )

        TubeSettingsSection("History & privacy")
        TubeSettingsSwitchRow(
            title = "Save watch history",
            body = "Videos and songs you open appear in the Library tab.",
            checked = TubeSettingsStore.saveHistory,
            onChange = { TubeSettingsStore.setSaveHistory(it) },
        )
        TubeSettingsClearRow(
            title = "Clear watch history",
            countText = "${TubeHistoryStore.history.size} videos",
            confirming = confirming == "history",
            onTap = {
                if (confirming == "history") {
                    TubeHistoryStore.clear()
                    confirming = null
                } else {
                    confirming = "history"
                }
            },
        )
        TubeSettingsClearRow(
            title = "Clear liked Shorts",
            countText = "${TubeLikeStore.likedIds.size} Shorts",
            confirming = confirming == "likes",
            onTap = {
                if (confirming == "likes") {
                    TubeLikeStore.clear()
                    confirming = null
                } else {
                    confirming = "likes"
                }
            },
        )
        TubeSettingsClearRow(
            title = "Clear liked and disliked videos",
            countText = "${TubeReactionStore.reactions.size} videos",
            confirming = confirming == "reactions",
            onTap = {
                if (confirming == "reactions") {
                    TubeReactionStore.clear()
                    confirming = null
                } else {
                    confirming = "reactions"
                }
            },
        )
        TubeSettingsClearRow(
            title = "Unfollow all channels",
            countText = "${TubeFollowStore.followedIds.size} channels",
            confirming = confirming == "follows",
            onTap = {
                if (confirming == "follows") {
                    TubeFollowStore.clear()
                    confirming = null
                } else {
                    confirming = "follows"
                }
            },
        )
        TubeSettingsClearRow(
            title = "Clear recap stats",
            countText = "${TubeWatchStatsStore.sessions.size} sessions",
            confirming = confirming == "recap",
            onTap = {
                if (confirming == "recap") {
                    TubeWatchStatsStore.clear()
                    confirming = null
                } else {
                    confirming = "recap"
                }
            },
        )

        TubeSettingsSection("Notifications")
        TubeSettingsSwitchRow(
            title = "New upload notices",
            body = "New videos from channels you follow appear in Notifications, grouped by channel.",
            checked = TubeSettingsStore.notifyUploads,
            onChange = { TubeSettingsStore.setNotifyUploads(it) },
        )
        TubeSettingsClearRow(
            title = "Clear notifications",
            countText = "${TubeNotificationStore.notifications.size} notifications",
            confirming = confirming == "notifications",
            onTap = {
                if (confirming == "notifications") {
                    TubeNotificationStore.clear()
                    confirming = null
                } else {
                    confirming = "notifications"
                }
            },
        )

        TubeSettingsSection("Sync")
        TubeSettingsNavRow(
            title = "Sync",
            body = "Copy your follows, history, playlists, notes and more to another device.",
            onTap = onOpenSync,
        )

        TubeSettingsSection("About MH Tube")
        Text(
            text = "MH Tube browses YouTube as a visitor — it is not signed in to any " +
                "YouTube account. Follows, likes, history, playlists and watch-time " +
                "stats are kept on this device only.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Text(
            text = "These settings apply to MH Tube only. MovieHouse settings are unchanged.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        Spacer(Modifier.height(24.dp))
    }
}

/** A section's heading, in the shell's dim small style. */
@Composable
private fun TubeSettingsSection(title: String) {
    Text(
        text = title,
        color = MhTextDim,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

/**
 * One setting with a row of choices: the title and one honest line above,
 * the options below it as tappable rows with a check on the picked one.
 */
@Composable
private fun TubeSettingsChoiceRow(
    title: String,
    body: String,
    options: List<String>,
    selected: String,
    onPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 16.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        Text(
            text = body,
            color = MhTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp),
        )
        options.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(option) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = option,
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.weight(1f))
                if (option == selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MhTubeAccent, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** One setting with a switch: title and one honest line, the switch at the end. */
@Composable
private fun TubeSettingsSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
            Text(
                text = body,
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MhTubeAccent,
                checkedThumbColor = Color.White,
            ),
        )
    }
}

/**
 * One clear action: the title, the count of what it would wipe, and — after
 * the first tap — "Tap again" instead of the count, so nothing is wiped by
 * a single stray tap.
 */
@Composable
private fun TubeSettingsClearRow(
    title: String,
    countText: String,
    confirming: Boolean,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
        Spacer(Modifier.weight(1f))
        Text(
            text = if (confirming) "Tap again to clear" else countText,
            color = if (confirming) MhTubeAccent else MhTextSecondary,
            fontSize = 14.sp,
        )
    }
}

/**
 * One row that opens another page: the title and one honest line, the
 * current value at the end. The Equalizer row is the only one so far.
 */
@Composable
private fun TubeSettingsNavRow(
    title: String,
    body: String,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
            Text(
                text = body,
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(text = ">", color = MhTextDim, fontSize = 18.sp)
    }
}
