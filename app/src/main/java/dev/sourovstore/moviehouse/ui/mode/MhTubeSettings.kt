package dev.sourovstore.moviehouse.ui.mode

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.widget.Toast
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.asComposePath
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.CrashTrap
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import dev.sourovstore.moviehouse.data.TubeDeepFlow
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeScrobble
import dev.sourovstore.moviehouse.widget.MhTubeDownloadsWidget
import dev.sourovstore.moviehouse.widget.MhTubeNowPlayingWidget
import dev.sourovstore.moviehouse.widget.MhTubePlaylistWidget
import dev.sourovstore.moviehouse.widget.MhTubeQuickWidget
import dev.sourovstore.moviehouse.widget.MhTubeRecentWidget
import dev.sourovstore.moviehouse.widget.MhTubeRecognizeWidget
import dev.sourovstore.moviehouse.widget.MhTubeRepeatWidget
import dev.sourovstore.moviehouse.widget.MhTubeTurntableWidget
import dev.sourovstore.moviehouse.widget.MhTubeWeekWidget
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeLikeStore
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubeReactionStore
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TUBE_CONTENT_LANGUAGE_FOLLOW_APP
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSponsorBlock
import dev.sourovstore.moviehouse.data.tubeContentLanguageLabel
import dev.sourovstore.moviehouse.data.tubeFilterContentLanguages
import dev.sourovstore.moviehouse.data.tubeFilterRegions
import dev.sourovstore.moviehouse.data.tubeRegionName
import dev.sourovstore.moviehouse.data.tubeSortedRegions
import dev.sourovstore.moviehouse.data.TubeTranslationServerType
import dev.sourovstore.moviehouse.data.tubeTranslationHost
import dev.sourovstore.moviehouse.data.TubeTopics
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeWatchedLine
import dev.sourovstore.moviehouse.download.TubeDownloadLocation
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — SETTINGS (owner, 2026-12-10 — queue step 5, settings screen;
 * sub-pages night queue 1, 2026-12-11)
 * =============================================================================
 * Flow's settings are a list of sections, each opening its own sub-page —
 * that arrangement is what this screen follows now, in our own code: an
 * index (Personalisation, Playback & quality, Appearance & navigation,
 * Content, History & privacy, Notifications, Sync, About MH Tube,
 * Crash report), and
 * one page per section. Back from a sub-page returns to the index; Back
 * on the index leaves Settings. Every control does something real in a
 * screen that already exists (see TubeSettingsStore): the video quality
 * picks the watch page's opening stream, the Shorts loop drives the reel,
 * the music audio picks the mini player's stream, the crossfade pick
 * overlaps the next song over the ending one there, the animated
 * artwork picks drive the full player's motion artwork, the history switch
 * gates the record calls, the notifications switch gates the noting of
 * new uploads, the Background play / Picture in picture / Lock screen
 * switches drive the watch page's media session, floating window and
 * lock player, the navigation picks shape the shell's bottom bar
 * (labels; Shorts and Music tabs shown or hidden — Home, Subscriptions
 * and Library always stay, Flow's rule), the Font & subtitles page
 * shapes the watch page's caption text (size, weight, dark band, with
 * a live preview), the Player appearance page shapes its controls
 * (how long they stay before fading, whether fullscreen turns the
 * phone landscape), and the content switches leave
 * Shorts / live / watched rows out of the Home feed. The Equalizer row
 * opens the equalizer page; the Sync row opens the sync page; Your
 * topics opens the topic picker.
 *
 * There is no theme picker: MH Tube wears the MovieHouse dark look, and
 * the Appearance page says so plainly instead of offering a dead row.
 * The clear actions ask once more before they wipe anything (a second
 * tap on the same row), and the counts beside them come from the
 * stores' own state, so they are what the Library tab shows.
 *
 * Player design untouched; app UI English-only, no emojis; our own code
 * only — Flow's sectioned arrangement only, nothing copied.
 */

/** One settings page: the index, or one section's sub-page. */
private enum class TubeSettingsPage(val title: String) {
    INDEX("Settings"),
    PLAYBACK("Playback & quality"),
    APPEARANCE("Appearance & navigation"),
    FONT("Font & subtitles"),
    PLAYER_APPEARANCE("Player appearance"),
    CONTENT("Content"),
    INTEGRATIONS("Integrations"),
    SCROBBLING("Scrobbling"),
    LANGUAGE_REGION("Language & region"),
    WIDGETS("Widgets"),
    DOWNLOADS("Downloads"),
    HISTORY("History & privacy"),
    NOTIFICATIONS("Notifications"),
    NETWORK("Network"),
    WELLBEING("Wellbeing"),
    SECURITY("Security"),
    BACKUP("Backup & restore"),
    ABOUT("About MH Tube"),
    CRASH("Crash report"),
}

private fun appLockDelayLabel(minutes: Int): String = when (minutes) {
    0 -> "Immediately"
    1 -> "After 1 minute"
    else -> "After $minutes minutes"
}

@Composable
fun TubeSettingsScreen(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenTopics: () -> Unit = {},
) {
    // Which clear action is waiting for its second, confirming tap.
    var confirming by remember { mutableStateOf<String?>(null) }
    // Flow's Network Save stands in the page header, enabled
    // only while the draft differs and is valid.
    var networkCanSave by remember { mutableStateOf(false) }
    var networkSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val context = LocalContext.current
    // The download folder picker (Settings > Downloads), grant kept by
    // TubeDownloadLocation; already-finished downloads copy over.
    val downloadFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) TubeDownloadLocation.onPicked(context, uri)
    }
    // The open sub-page, kept across rotation like the shell's tab.
    var pageName by rememberSaveable { mutableStateOf(TubeSettingsPage.INDEX.name) }
    // The settings search words (Flow's pill over the index).
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    var deepFlowDurationOpen by rememberSaveable { mutableStateOf(false) }
    // Which Language & region picker stands open, if any.
    var languagePickerOpen by rememberSaveable { mutableStateOf(false) }
    var regionPickerOpen by rememberSaveable { mutableStateOf(false) }
    var translateWithOpen by rememberSaveable { mutableStateOf(false) }
    var translationServerOpen by rememberSaveable { mutableStateOf(false) }
    var translateToOpen by rememberSaveable { mutableStateOf(false) }
    var audioLanguagePickerOpen by rememberSaveable {
        mutableStateOf(false)
    }
    var sponsorCategoryPicker by rememberSaveable {
        mutableStateOf<String?>(null)
    }
    var sponsorColourPicker by rememberSaveable {
        mutableStateOf<String?>(null)
    }
    var sponsorSkipStylePicker by rememberSaveable {
        mutableStateOf(false)
    }
    var sponsorUserIdOpen by rememberSaveable {
        mutableStateOf(false)
    }
    var miniButtonsOpen by rememberSaveable { mutableStateOf(false) }
    var listenBrainzOpen by rememberSaveable { mutableStateOf(false) }
    var lastFmKeysOpen by rememberSaveable { mutableStateOf(false) }
    var lastFmSignInOpen by rememberSaveable { mutableStateOf(false) }
    var libreFmOpen by rememberSaveable { mutableStateOf(false) }
    var webhookOpen by rememberSaveable { mutableStateOf(false) }
    var aiReportNameOpen by rememberSaveable { mutableStateOf(false) }
    var aiSourceOpen by rememberSaveable { mutableStateOf(false) }
    var aiHiddenOpen by rememberSaveable { mutableStateOf(false) }
    var scrobbleSignOut by rememberSaveable { mutableStateOf("") }
    var aiListTick by rememberSaveable { mutableStateOf(0) }
    val page = TubeSettingsPage.entries.firstOrNull { it.name == pageName }
        ?: TubeSettingsPage.INDEX

    // Back from a sub-page returns to the index, never straight out of
    // Settings; on the index the screen's own Back (MainActivity) rules.
    BackHandler(enabled = page != TubeSettingsPage.INDEX) {
        pageName = if (page == TubeSettingsPage.SCROBBLING) {
            TubeSettingsPage.INTEGRATIONS.name
        } else {
            TubeSettingsPage.INDEX.name
        }
        confirming = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            // Settings stands alone (no shell top bar above it), so it
            // must clear the status bar itself - the 8dc65731 tour shot
            // showed the back arrow drawn over the clock.
            .statusBarsPadding()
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
            IconButton(onClick = {
                if (page == TubeSettingsPage.INDEX) {
                    onBack()
                } else if (page == TubeSettingsPage.SCROBBLING) {
                    pageName = TubeSettingsPage.INTEGRATIONS.name
                    confirming = null
                } else {
                    pageName = TubeSettingsPage.INDEX.name
                    confirming = null
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MhTextPrimary, modifier = Modifier.size(24.dp))
            }
            Text(
                text = page.title,
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            if (page == TubeSettingsPage.NETWORK) {
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { networkSave?.invoke() },
                    enabled = networkCanSave,
                ) {
                    Text("Save", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (page) {
            TubeSettingsPage.INDEX -> {
                // Flow's settings home: search pill, Your taste card,
                // then grouped card rows (own code, Flow measures).
                TubeSettingsSearchPill(
                    query = settingsQuery,
                    onQueryChange = { settingsQuery = it },
                )
                if (settingsQuery.isBlank()) {
                    TubeSettingsTasteCard(onTap = onOpenTopics)
                }
                TubeSettingsIndexGroup(
                    header = "MH Tube Engine",
                    query = settingsQuery,
                    footer = "Long-press the MH Tube logo or name on Home to switch Deep Flow",
                    rows = listOf(
                        TubeSettingsIndexRow("deep flow mode pause learning search history privacy") { shape ->
                            TubeSettingsCardSwitchRow(
                                title = "Deep Flow Mode",
                                body = TubeSettingsStore.deepFlowStatusLine()
                                    ?: "Pause learning and search history",
                                icon = Icons.Outlined.VisibilityOff,
                                shape = shape,
                                checked = TubeSettingsStore.deepFlowActive,
                                onChange = { TubeSettingsStore.setDeepFlow(it) },
                            )
                        },
                        TubeSettingsIndexRow("auto-disable after duration pause timer hours") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Auto-disable after",
                                body = TubeDeepFlow.durationLabel(
                                    TubeSettingsStore.deepFlowExpireHours,
                                ),
                                icon = Icons.Outlined.Timer,
                                shape = shape,
                                onTap = { deepFlowDurationOpen = true },
                            )
                        },
                        TubeSettingsIndexRow("save to watch history deep flow") { shape ->
                            TubeSettingsCardSwitchRow(
                                title = "Save to watch history",
                                body = "Keep watch history without teaching recommendations",
                                icon = Icons.Outlined.WorkHistory,
                                shape = shape,
                                checked = TubeSettingsStore.deepFlowSaveHistory,
                                onChange = { TubeSettingsStore.setDeepFlowSaveHistory(it) },
                            )
                        },
                        TubeSettingsIndexRow("scrobble during deep flow last.fm libre.fm listenbrainz") { shape ->
                            TubeSettingsCardSwitchRow(
                                title = "Scrobble during Deep Flow",
                                body = "Keep sending listens to Last.fm, Libre.fm and ListenBrainz",
                                icon = Icons.Outlined.CloudUpload,
                                shape = shape,
                                checked = TubeSettingsStore.deepFlowScrobble,
                                onChange = { TubeSettingsStore.setDeepFlowScrobble(it) },
                            )
                        },
                        TubeSettingsIndexRow("show on search deep flow switch recent searches") { shape ->
                            TubeSettingsCardSwitchRow(
                                title = "Show on search",
                                body = "A Deep Flow switch above recent searches",
                                icon = Icons.AutoMirrored.Outlined.ManageSearch,
                                shape = shape,
                                checked = TubeSettingsStore.deepFlowOnSearch,
                                onChange = { TubeSettingsStore.setDeepFlowOnSearch(it) },
                            )
                        },
                        TubeSettingsIndexRow("interests blocked topics you follow hide your topics") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Interests & blocked topics",
                                body = "Topics you follow and topics you hide",
                                icon = Icons.Outlined.FilterAlt,
                                shape = shape,
                                onTap = onOpenTopics,
                            )
                        },
                    ),
                )
                TubeSettingsIndexGroup(
                    header = "Look & feel",
                    query = settingsQuery,
                    rows = listOf(
                        TubeSettingsIndexRow("appearance navigation theme app icon layout navigation bar labels tabs") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Appearance & navigation",
                                body = "Theme, app icon, layout and navigation bar",
                                icon = Icons.Outlined.Palette,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.APPEARANCE.name },
                            )
                        },
                        TubeSettingsIndexRow("language region app language content language country translate") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Language & region",
                                body = "App language, content language and country",
                                icon = Icons.Outlined.Language,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.LANGUAGE_REGION.name },
                            )
                        },
                        TubeSettingsIndexRow("widgets home screen add widget launcher pin") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Widgets",
                                body = "Put MH Tube on your home screen",
                                icon = Icons.Outlined.Widgets,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.WIDGETS.name },
                            )
                        },
                        TubeSettingsIndexRow("font subtitles caption text size weight") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Font & subtitles",
                                body = "Subtitle text ${TubeSettingsStore.captionTextSize.lowercase()}, " +
                                    "${TubeSettingsStore.captionWeight.lowercase()} weight, " +
                                    "dark band ${if (TubeSettingsStore.captionBackground) "on" else "off"}.",
                                icon = Icons.Outlined.TextFields,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.FONT.name },
                            )
                        },
                        TubeSettingsIndexRow("player appearance controls hide fullscreen landscape buttons") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Player appearance",
                                body = "Controls hide after " +
                                    "${TubeSettingsStore.controlsAutoHide.lowercase()}, " +
                                    "fullscreen landscape " +
                                    "${if (TubeSettingsStore.fullscreenLandscape) "on" else "off"}.",
                                icon = Icons.Outlined.Tune,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.PLAYER_APPEARANCE.name },
                            )
                        },
                    ),
                )
                TubeSettingsIndexGroup(
                    header = "Watching",
                    query = settingsQuery,
                    rows = listOf(
                        TubeSettingsIndexRow("playback quality autoplay gestures captions player buttons equalizer speed background picture in picture") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Playback & quality",
                                body = "Autoplay, gestures, captions and player buttons",
                                icon = Icons.Outlined.PlayCircle,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.PLAYBACK.name },
                            )
                        },
                        TubeSettingsIndexRow("content home subscriptions shorts notes hide feed watched") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Content",
                                body = "Home, subscriptions, Shorts and notes",
                                icon = Icons.Outlined.ViewAgenda,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.CONTENT.name },
                            )
                        },
                        TubeSettingsIndexRow("integrations sponsorblock dearrow dislike scrobbling ai list last.fm listenbrainz") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Integrations",
                                body = "SponsorBlock, DeArrow, dislikes and more",
                                icon = Icons.Outlined.Extension,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.INTEGRATIONS.name },
                            )
                        },
                    ),
                )
                TubeSettingsIndexGroup(
                    header = "Your data",
                    query = settingsQuery,
                    rows = listOf(
                        TubeSettingsIndexRow("history privacy search history suggestions clear likes follows recap") { shape ->
                            TubeSettingsCardNavRow(
                                title = "History & privacy",
                                body = "Search history and suggestions",
                                icon = Icons.Outlined.History,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.HISTORY.name },
                            )
                        },
                        TubeSettingsIndexRow("downloads download locations defaults media cache folder") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Downloads",
                                body = "Download locations, defaults and media cache",
                                icon = Icons.Outlined.Download,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.DOWNLOADS.name },
                            )
                        },
                        TubeSettingsIndexRow("backup restore export import automatic schedule folder") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Backup & restore",
                                body = "Export, import and automatic backups",
                                icon = Icons.Outlined.CloudUpload,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.BACKUP.name },
                            )
                        },
                        TubeSettingsIndexRow("sync devices library history profile another device") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Sync",
                                body = "Keep library, history & profile in sync across your devices, end-to-end encrypted",
                                icon = Icons.Outlined.Devices,
                                shape = shape,
                                onTap = onOpenSync,
                            )
                        },
                    ),
                )
                TubeSettingsIndexGroup(
                    header = "System",
                    query = settingsQuery,
                    rows = listOf(
                        TubeSettingsIndexRow("notifications new upload notices control which notifications") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Notifications",
                                body = "Control which notifications MH Tube can send",
                                icon = Icons.Outlined.NotificationsNone,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.NOTIFICATIONS.name },
                            )
                        },
                        TubeSettingsIndexRow("network proxy socks http vpn connection stream client player client visionos web tv android vr buffering playback") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Network",
                                body = "Proxy for remote traffic",
                                icon = Icons.Outlined.Public,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.NETWORK.name },
                            )
                        },
                        TubeSettingsIndexRow("wellbeing screen time digital wellbeing sleep bedtime break watch time usage daily limit time limit") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Wellbeing",
                                body = "Watch time and break reminders",
                                icon = Icons.Outlined.Spa,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.WELLBEING.name },
                            )
                        },
                        TubeSettingsIndexRow("security app lock unlock fingerprint face pin hide recent apps") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Security",
                                body = "App lock",
                                icon = Icons.Outlined.Lock,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.SECURITY.name },
                            )
                        },
                    ),
                )
                TubeSettingsIndexGroup(
                    header = "About",
                    query = settingsQuery,
                    rows = listOf(
                        TubeSettingsIndexRow("about mh tube version licence links") { shape ->
                            TubeSettingsCardNavRow(
                                title = "About MH Tube",
                                body = "Version, licence and links",
                                icon = Icons.Outlined.Info,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.ABOUT.name },
                            )
                        },
                        TubeSettingsIndexRow("crash report diagnostics error logs") { shape ->
                            TubeSettingsCardNavRow(
                                title = "Crash report",
                                body = "View error logs and crash reports",
                                icon = Icons.Outlined.BugReport,
                                shape = shape,
                                onTap = { pageName = TubeSettingsPage.CRASH.name },
                            )
                        },
                    ),
                )
                if (deepFlowDurationOpen) {
                    AlertDialog(
                        onDismissRequest = { deepFlowDurationOpen = false },
                        containerColor = MhCard,
                        title = {
                            Text(
                                "Pause Duration",
                                color = MhTextPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    "How long should learning stay paused?",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                )
                                Spacer(Modifier.height(8.dp))
                                TubeDeepFlow.DURATIONS.forEach { hours ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                TubeSettingsStore.setDeepFlowExpireHours(hours)
                                                deepFlowDurationOpen = false
                                            }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            TubeDeepFlow.durationLabel(hours),
                                            color = MhTextPrimary,
                                            fontSize = 15.sp,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        if (hours == TubeSettingsStore.deepFlowExpireHours) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MhTubeAccent,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { deepFlowDurationOpen = false }) {
                                Text("Close", color = MhTubeAccent)
                            }
                        },
                    )
                }
            }

            TubeSettingsPage.PLAYBACK -> {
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
                TubeSettingsSection("Shorts player")
                TubeSettingsSwitchRow(
                    title = "Disable Shorts player",
                    body = "Play Shorts in the regular video player",
                    checked = TubeSettingsStore.effectiveDisableShortsPlayer,
                    onChange = { TubeSettingsStore.setDisableShortsPlayer(it) },
                    enabled = TubeSettingsStore.shortsContent,
                )
                TubeSettingsSwitchRow(
                    title = "Shorts player suggestion",
                    body = "Ask before opening videos under 2 minutes as Shorts",
                    checked = TubeSettingsStore.showShortsPlayerPrompt,
                    onChange = { TubeSettingsStore.setShowShortsPlayerPrompt(it) },
                    enabled = TubeSettingsStore.shortsContent &&
                        !TubeSettingsStore.effectiveDisableShortsPlayer,
                )
                TubeSettingsSection("Watch page")
                TubeSettingsSwitchRow(
                    title = "Show related videos",
                    body = "Display related videos below the video player.",
                    checked = TubeSettingsStore.showRelatedVideos,
                    onChange = { TubeSettingsStore.setShowRelatedVideos(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Show related collections",
                    body = "Display playlists, Mixes and the Shorts shelf " +
                        "among related videos.",
                    checked = TubeSettingsStore.showRelatedCollections,
                    onChange = { TubeSettingsStore.setShowRelatedCollections(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Related Video Card Style",
                    body = "Choose how related videos appear in the player panel. " +
                        "Compact is thumbnail and info side by side; " +
                        "Full Width is a large thumbnail with the title below.",
                    options = TubeSettingsStore.RELATED_CARD_OPTIONS,
                    selected = TubeSettingsStore.relatedCardStyle,
                    onPick = { TubeSettingsStore.setRelatedCardStyle(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Playback speed",
                    body = "The speed a video opens at. A pick on the watch page is kept here.",
                    options = TubeSettingsStore.speedOptions()
                        .map { TubeSettingsStore.speedLabel(it) },
                    selected = TubeSettingsStore.speedLabel(TubeSettingsStore.playbackSpeed),
                    onPick = { label ->
                        TubeSettingsStore.speedOptions()
                            .firstOrNull { TubeSettingsStore.speedLabel(it) == label }
                            ?.let { TubeSettingsStore.setPlaybackSpeed(it) }
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Remember Playback Speed",
                    body = "Apply the last used playback speed to videos",
                    checked = TubeSettingsStore.rememberPlaybackSpeed,
                    onChange = { TubeSettingsStore.setRememberPlaybackSpeed(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Play music at normal speed",
                    body = "Music videos start at 1x",
                    checked = TubeSettingsStore.musicAtNormalSpeed,
                    onChange = { TubeSettingsStore.setMusicAtNormalSpeed(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Remember speed per channel",
                    body = "Each channel starts at the speed you last chose",
                    checked = TubeSettingsStore.speedPerChannel,
                    onChange = { TubeSettingsStore.setSpeedPerChannel(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Custom Playback Speeds",
                    body = "Set your own speed presets for the player",
                    checked = TubeSettingsStore.customSpeedsEnabled,
                    onChange = { TubeSettingsStore.setCustomSpeedsEnabled(it) },
                )
                if (TubeSettingsStore.customSpeedsEnabled) {
                    TubeSpeedPresetEditor()
                }
                TubeSettingsSwitchRow(
                    title = "Speed Slider Mode",
                    body = "Use a continuous slider to set any playback speed",
                    checked = TubeSettingsStore.speedSliderEnabled,
                    onChange = { TubeSettingsStore.setSpeedSliderEnabled(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Long-press Playback Speed",
                    body = "Choose the temporary speed used while holding the player",
                    options = TubeSettingsStore.LONG_PRESS_SPEEDS
                        .map { TubeSettingsStore.longPressSpeedLabel(it) },
                    selected = TubeSettingsStore.longPressSpeedLabel(
                        TubeSettingsStore.longPressPlaybackSpeed,
                    ),
                    onPick = { label ->
                        TubeSettingsStore.LONG_PRESS_SPEEDS
                            .firstOrNull {
                                TubeSettingsStore.longPressSpeedLabel(it) == label
                            }
                            ?.let { TubeSettingsStore.setLongPressPlaybackSpeed(it) }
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
                    body = "Locking the phone while a video, song or Short plays in the background " +
                        "shows a whole-screen player over the lock screen. " +
                        "Needs Background play on.",
                    checked = TubeSettingsStore.lockScreenPlayer,
                    onChange = { TubeSettingsStore.setLockScreenPlayer(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Skip Silence",
                    body = "Skip parts with no audio",
                    checked = TubeSettingsStore.skipSilence,
                    onChange = { TubeSettingsStore.setSkipSilence(it) },
                )
                TubeSettingsNavRow(
                    title = "Preferred Audio Language",
                    body = (if (
                        TubeSettingsStore.preferredAudioLanguage ==
                            "original"
                    ) {
                        "Original (Native)"
                    } else {
                        tubeContentLanguageLabel(
                            TubeSettingsStore.preferredAudioLanguage,
                        )
                    }) + " \u2014 Your preferred audio language. " +
                        "The original is used when it's not available.",
                    onTap = { audioLanguagePickerOpen = true },
                )
                TubeSettingsSwitchRow(
                    title = "Loop Shorts",
                    body = "Play each Short again until you swipe on.",
                    checked = TubeSettingsStore.loopShorts,
                    onChange = { TubeSettingsStore.setLoopShorts(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Crossfade",
                    body = "When a song ends by itself, the next song fades in over it " +
                        "for this long. Off keeps the plain change between songs. " +
                        "Tapping Next still changes at once.",
                    options = TubeSettingsStore.CROSSFADE_OPTIONS,
                    selected = TubeSettingsStore.crossfade,
                    onPick = { TubeSettingsStore.setCrossfade(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Animated artwork",
                    body = "The full music player shows the album's motion artwork " +
                        "over the poster when it has one. Only the song's title, " +
                        "artist, album and length are sent to look it up.",
                    checked = TubeSettingsStore.animatedArtwork,
                    onChange = { TubeSettingsStore.setAnimatedArtwork(it) },
                )
                if (TubeSettingsStore.animatedArtwork) {
                    TubeSettingsChoiceRow(
                        title = "Artwork source",
                        body = "Apple Music's album loop, the song's Spotify Canvas, " +
                            "or the album loop with the Canvas behind it.",
                        options = TubeSettingsStore.ARTWORK_SOURCE_OPTIONS,
                        selected = TubeSettingsStore.artworkSource,
                        onPick = { TubeSettingsStore.setArtworkSource(it) },
                    )
                    if (TubeSettingsStore.artworkSource != TubeSettingsStore.ARTWORK_SOURCE_CANVAS) {
                        TubeSettingsChoiceRow(
                            title = "Artwork quality",
                            body = "How sharp an album loop may get. Auto sizes it " +
                                "to the player; a Canvas comes in one size.",
                            options = TubeSettingsStore.ARTWORK_QUALITY_OPTIONS,
                            selected = TubeSettingsStore.artworkQuality,
                            onPick = { TubeSettingsStore.setArtworkQuality(it) },
                        )
                    }
                    TubeSettingsSwitchRow(
                        title = "Artwork on Wi-Fi only",
                        body = "Keep motion artwork off mobile data, lookup and loop alike.",
                        checked = TubeSettingsStore.artworkWifiOnly,
                        onChange = { TubeSettingsStore.setArtworkWifiOnly(it) },
                    )
                }
                TubeSettingsChoiceRow(
                    title = "Music audio",
                    body = "The audio the Music tab plays. Data saver takes the lightest stream.",
                    options = TubeSettingsStore.AUDIO_OPTIONS,
                    selected = TubeSettingsStore.musicAudio,
                    onPick = { TubeSettingsStore.setMusicAudio(it) },
                )
                // Flow's Sound group: the equalizer, then Normalize
                // volume and Stable volume, in Flow's order and words.
                TubeSettingsSection("Sound")
                // Equalizer: the phone's own equalizer on the Tube
                // players' sound — the row shows the pick now playing,
                // and opens the page. The probe is read once for this
                // visit; a phone offering no equalizer says so here.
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
                TubeSettingsSwitchRow(
                    title = "Normalize volume",
                    body = "Turn loud videos down to the same level, like youtube.com",
                    checked = TubeSettingsStore.videoNormalizeVolume,
                    onChange = { TubeSettingsStore.setVideoNormalizeVolume(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Stable volume",
                    body = "Even out loud and quiet parts",
                    checked = TubeSettingsStore.stableVolume,
                    onChange = { TubeSettingsStore.setStableVolume(it) },
                )
                TubeSettingsSection("Music")
                TubeSettingsSwitchRow(
                    title = "Normalize volume",
                    body = "Level every track to the YouTube Music loudness target",
                    checked = TubeSettingsStore.musicNormalizeVolume,
                    onChange = { TubeSettingsStore.setMusicNormalizeVolume(it) },
                )
            }

            TubeSettingsPage.APPEARANCE -> {
                TubeSettingsChoiceRow(
                    title = "Bottom-bar labels",
                    body = "The names under the bottom-bar icons: always, only on " +
                        "the tab you are on, or never.",
                    options = TubeSettingsStore.NAV_LABEL_OPTIONS,
                    selected = TubeSettingsStore.navLabels,
                    onPick = { TubeSettingsStore.setNavLabels(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Show Shorts tab",
                    body = "The Shorts reel in the bottom bar. Hiding it leaves " +
                        "the reel itself untouched — it comes back with this switch.",
                    checked = TubeSettingsStore.effectiveShortsTab,
                    onChange = { TubeSettingsStore.setShowShortsTab(it) },
                    enabled = TubeSettingsStore.shortsContent,
                )
                TubeSettingsChoiceRow(
                    title = "Home view",
                    body = "How the Home feed stands: a grid of cards, " +
                        "or a list of thumbnail-left rows.",
                    options = TubeSettingsStore.HOME_VIEW_OPTIONS,
                    selected = TubeSettingsStore.homeViewMode,
                    onPick = { TubeSettingsStore.setHomeViewMode(it) },
                )
                if (TubeSettingsStore.homeViewMode ==
                    TubeSettingsStore.HOME_VIEW_GRID
                ) TubeSettingsChoiceRow(
                    title = "Feed columns",
                    body = "How many cards stand on a feed row. Auto " +
                        "follows the screen width — one column on a " +
                        "phone, more on a wider screen — or pin 1, 2 " +
                        "or 3 at any width.",
                    options = TubeSettingsStore.FEED_COLUMNS_OPTIONS,
                    selected = TubeSettingsStore.feedColumns,
                    onPick = { TubeSettingsStore.setFeedColumns(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Library previews",
                    body = "Show a row of items under each Library section",
                    checked = TubeSettingsStore.libraryPreviews,
                    onChange = { TubeSettingsStore.setLibraryPreviews(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Loading animation",
                    body = "How the grey placeholders move while a feed " +
                        "loads: a pulse, a subtler pulse, or a band of " +
                        "light sweeping across.",
                    options = TubeSettingsStore.LOADING_ANIMATION_OPTIONS,
                    selected = TubeSettingsStore.loadingAnimation,
                    onPick = { TubeSettingsStore.setLoadingAnimation(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Gradient loading placeholders",
                    body = "Tint the loading placeholders with a gradient " +
                        "instead of one flat tone.",
                    checked = TubeSettingsStore.skeletonGradient,
                    onChange = { TubeSettingsStore.setSkeletonGradient(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Show Music tab",
                    body = "YouTube Music in the bottom bar. Hiding it leaves " +
                        "your songs and history untouched.",
                    checked = TubeSettingsStore.showMusicTab,
                    onChange = { TubeSettingsStore.setShowMusicTab(it) },
                )
                Text(
                    text = "Home, Subscriptions and Library always stay in the " +
                        "bottom bar. MH Tube wears the MovieHouse dark look — " +
                        "there is no separate light theme.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }

            TubeSettingsPage.FONT -> {
                TubeSettingsChoiceRow(
                    title = "Subtitle text size",
                    body = "The size of subtitle text on the watch page. " +
                        "Medium is the size it has always had.",
                    options = TubeSettingsStore.CAPTION_SIZE_OPTIONS,
                    selected = TubeSettingsStore.captionTextSize,
                    onPick = { TubeSettingsStore.setCaptionTextSize(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Subtitle text weight",
                    body = "How heavy the subtitle text stands over the picture.",
                    options = TubeSettingsStore.CAPTION_WEIGHT_OPTIONS,
                    selected = TubeSettingsStore.captionWeight,
                    onPick = { TubeSettingsStore.setCaptionWeight(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Dark band behind subtitles",
                    body = "Subtitles sit on a dark band so they stay readable " +
                        "over a bright picture. Off leaves the text alone.",
                    checked = TubeSettingsStore.captionBackground,
                    onChange = { TubeSettingsStore.setCaptionBackground(it) },
                )
                // A live preview in the pick itself, at the small
                // player's standing size, so the choice is seen here.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Subtitles will look like this",
                        color = Color.White,
                        fontSize = (14f * TubeSettingsStore.captionFontScale()).sp,
                        fontWeight = when (TubeSettingsStore.captionWeight) {
                            TubeSettingsStore.CAPTION_WEIGHT_NORMAL -> FontWeight.Normal
                            TubeSettingsStore.CAPTION_WEIGHT_BOLD -> FontWeight.Bold
                            else -> FontWeight.Medium
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (TubeSettingsStore.captionBackground) {
                                    Color.Black.copy(alpha = 0.65f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            TubeSettingsPage.PLAYER_APPEARANCE -> {
                TubeSettingsChoiceRow(
                    title = "Hide controls after",
                    body = "While a video plays, how long the watch controls " +
                        "stay up before fading. A tap brings them back; " +
                        "paused, they always stay.",
                    options = TubeSettingsStore.CONTROLS_HIDE_OPTIONS,
                    selected = TubeSettingsStore.controlsAutoHide,
                    onPick = { TubeSettingsStore.setControlsAutoHide(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Shorts player UI",
                    body = "Default keeps the labels and Subscribe button. " +
                        "Simple drops the rail labels and makes Subscribe a " +
                        "small plus. Impressive hides the controls until " +
                        "you tap the middle of the Short.",
                    options = TubeSettingsStore.SHORTS_UI_OPTIONS,
                    selected = TubeSettingsStore.shortsUiMode,
                    onPick = { TubeSettingsStore.setShortsUiMode(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Ambient mode",
                    body = "In fullscreen, the bars beside the video glow " +
                        "with the video's own colours. The same switch " +
                        "stands in the player's gear panel.",
                    checked = TubeSettingsStore.ambientMode,
                    onChange = { TubeSettingsStore.setAmbientMode(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Grouped quality selector",
                    body = "One row per resolution, with codecs inside.",
                    checked = TubeSettingsStore.groupedQualitySelector,
                    onChange = {
                        TubeSettingsStore.setGroupedQualitySelector(it)
                    },
                )
                TubeSettingsChoiceRow(
                    title = "Side panel width",
                    body = "For comments, chat and chapters in fullscreen",
                    options = TubeSettingsStore.SIDE_PANEL_OPTIONS,
                    selected = TubeSettingsStore.sidePanelWidth,
                    onPick = { TubeSettingsStore.setSidePanelWidth(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Captions button in fullscreen",
                    body = "A captions button in the fullscreen top row; " +
                        "tapping it steps through the subtitle tracks. " +
                        "Off keeps subtitles in the gear panel only.",
                    checked = TubeSettingsStore.overlayCaptionsButton,
                    onChange = { TubeSettingsStore.setOverlayCaptionsButton(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Picture in picture button in fullscreen",
                    body = "The floating-window button in the fullscreen " +
                        "top row. The gear panel keeps its own row either way.",
                    checked = TubeSettingsStore.overlayPipButton,
                    onChange = { TubeSettingsStore.setOverlayPipButton(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Lock button in fullscreen",
                    body = "The lock button in the fullscreen top row, " +
                        "which hides every control until you unlock.",
                    checked = TubeSettingsStore.overlayLockButton,
                    onChange = { TubeSettingsStore.setOverlayLockButton(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Comments button in fullscreen",
                    body = "A comments button in the fullscreen foot row; " +
                        "it opens the comments in a panel beside the " +
                        "video while it keeps playing.",
                    checked = TubeSettingsStore.overlayCommentsButton,
                    onChange = { TubeSettingsStore.setOverlayCommentsButton(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Sleep timer button in music player",
                    body = "A sleep timer button in the music player. " +
                        "The timer is the same one the video player " +
                        "uses, so it keeps standing across both.",
                    checked = TubeSettingsStore.musicSleepTimerButton,
                    onChange = {
                        TubeSettingsStore.setMusicSleepTimerButton(it)
                    },
                )
                TubeSettingsNavRow(
                    title = "Music mini player buttons",
                    body = TubeSettingsStore.miniBarButtons
                        .joinToString(", ") { tubeMiniBarButtonLabel(it) }
                        .ifEmpty { "No buttons" },
                    onTap = { miniButtonsOpen = true },
                )
                if (miniButtonsOpen) {
                    TubeMiniButtonsDialog(
                        chosen = TubeSettingsStore.miniBarButtons,
                        onChange = {
                            TubeSettingsStore.setMiniBarButtons(it)
                        },
                        onDismiss = { miniButtonsOpen = false },
                    )
                }
                TubeSettingsChoiceRow(
                    title = "Bar progress",
                    body = "How the bar shows where the song is.",
                    options = TubeSettingsStore.MINI_PROGRESS_OPTIONS,
                    selected = TubeSettingsStore.miniBarProgress,
                    onPick = { TubeSettingsStore.setMiniBarProgress(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Tap the cover",
                    body = "What a tap on the music mini player's " +
                        "cover does.",
                    options = TubeSettingsStore.MINI_COVER_TAP_OPTIONS,
                    selected = TubeSettingsStore.miniCoverTap,
                    onPick = { TubeSettingsStore.setMiniCoverTap(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Long press",
                    body = "What holding the music mini player does.",
                    options = TubeSettingsStore.MINI_LONG_PRESS_OPTIONS,
                    selected = TubeSettingsStore.miniLongPress,
                    onPick = { TubeSettingsStore.setMiniLongPress(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Queue swipe left",
                    body = "What swiping a queue row towards the " +
                        "left does.",
                    options = TubeSettingsStore.QUEUE_SWIPE_OPTIONS,
                    selected = TubeSettingsStore.queueSwipeLeft,
                    onPick = { TubeSettingsStore.setQueueSwipeLeft(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Queue swipe right",
                    body = "What swiping a queue row towards the " +
                        "right does.",
                    options = TubeSettingsStore.QUEUE_SWIPE_OPTIONS,
                    selected = TubeSettingsStore.queueSwipeRight,
                    onPick = {
                        TubeSettingsStore.setQueueSwipeRight(it)
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Mini player skip controls",
                    body = "Skip back and forward 10 seconds along the foot " +
                        "of the small floating video window.",
                    checked = TubeSettingsStore.miniSkipControls,
                    onChange = { TubeSettingsStore.setMiniSkipControls(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Mini player next and previous",
                    body = "Previous and next buttons along the foot " +
                        "of the small floating video window. Next " +
                        "follows the playlist, or the related videos.",
                    checked = TubeSettingsStore.miniNextPrevControls,
                    onChange = { TubeSettingsStore.setMiniNextPrevControls(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Fullscreen turns landscape",
                    body = "Opening fullscreen turns the phone sideways. " +
                        "Off keeps the phone's own direction in fullscreen.",
                    checked = TubeSettingsStore.fullscreenLandscape,
                    onChange = { TubeSettingsStore.setFullscreenLandscape(it) },
                )
                Text(
                    text = "These shape the MH Tube players only. " +
                        "The MovieHouse player is unchanged.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }

            TubeSettingsPage.CONTENT -> {
                TubeSettingsSwitchRow(
                    title = "Open keyboard in Search",
                    body = "Opening Search raises the keyboard by itself, " +
                        "ready to type.",
                    checked = TubeSettingsStore.searchAutoKeyboard,
                    onChange = { TubeSettingsStore.setSearchAutoKeyboard(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Refresh Home on reselect",
                    body = "Tapping Home again while already at the " +
                        "top reloads the feed. Further down, the tap " +
                        "only scrolls back up.",
                    checked = TubeSettingsStore.refreshHomeOnReselect,
                    onChange = { TubeSettingsStore.setRefreshHomeOnReselect(it) },
                )
                TubeSettingsSection("Shorts")
                TubeSettingsSwitchRow(
                    title = "Show Shorts",
                    body = "Hide Shorts everywhere. Saved Shorts and " +
                        "history are kept.",
                    checked = TubeSettingsStore.shortsContent,
                    onChange = { TubeSettingsStore.setShortsContent(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Shorts tab on channels",
                    body = "Keep a channel's Shorts tab while Shorts " +
                        "are hidden.",
                    checked = TubeSettingsStore.effectiveChannelShortsTab,
                    onChange = {
                        TubeSettingsStore.setChannelShortsTabWhenHidden(it)
                    },
                    enabled = !TubeSettingsStore.shortsContent,
                )
                TubeSettingsSwitchRow(
                    title = "Shorts in search",
                    body = "Keep the Shorts chip in search while Shorts " +
                        "are hidden.",
                    checked = TubeSettingsStore.effectiveSearchShortsChip,
                    onChange = {
                        TubeSettingsStore.setSearchShortsWhenHidden(it)
                    },
                    enabled = !TubeSettingsStore.shortsContent,
                )
                TubeSettingsSwitchRow(
                    title = "Shorts in subscriptions",
                    body = "Shorts stand among the uploads in the " +
                        "Subscriptions tab.",
                    checked = TubeSettingsStore.effectiveSubscriptionShowShorts,
                    onChange = { TubeSettingsStore.setSubscriptionShowShorts(it) },
                    enabled = TubeSettingsStore.shortsContent,
                )
                TubeSettingsSection("Library shelves")
                TubeSettingsSwitchRow(
                    title = "History shelf",
                    body = "The History shelf in the Library tab.",
                    checked = TubeSettingsStore.showHistoryShelf,
                    onChange = { TubeSettingsStore.setShowHistoryShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Playlists shelf",
                    body = "The Playlists shelf in the Library tab.",
                    checked = TubeSettingsStore.showPlaylistsShelf,
                    onChange = { TubeSettingsStore.setShowPlaylistsShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Watch Later shelf",
                    body = "The Watch Later shelf in the Library tab.",
                    checked = TubeSettingsStore.showWatchLaterShelf,
                    onChange = { TubeSettingsStore.setShowWatchLaterShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Liked videos shelf",
                    body = "The Liked videos shelf in the Library tab.",
                    checked = TubeSettingsStore.showLikedVideosShelf,
                    onChange = { TubeSettingsStore.setShowLikedVideosShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Liked music shelf",
                    body = "The Liked music shelf in the Library tab.",
                    checked = TubeSettingsStore.showLikedMusicShelf,
                    onChange = { TubeSettingsStore.setShowLikedMusicShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Downloads shelf",
                    body = "The Downloads shelf in the Library tab. " +
                        "Downloads themselves keep going either way.",
                    checked = TubeSettingsStore.showDownloadsShelf,
                    onChange = { TubeSettingsStore.setShowDownloadsShelf(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Saved Shorts shelf",
                    body = "The Saved Shorts shelf in the Library tab.",
                    checked = TubeSettingsStore.effectiveSavedShortsShelf,
                    onChange = { TubeSettingsStore.setShowSavedShortsShelf(it) },
                    enabled = TubeSettingsStore.shortsContent,
                )
                TubeSettingsSection("Watch Later")
                TubeSettingsSwitchRow(
                    title = "Remove watched videos",
                    body = "Take videos out of Watch later once you finish them",
                    checked = TubeSettingsStore.removeWatchedFromWatchLater,
                    onChange = { TubeSettingsStore.setRemoveWatchedFromWatchLater(it) },
                )
                TubeSettingsSection("Watched")
                // Flow shows the watched line only while a watched
                // filter is on; the import switch always stands.
                if (TubeSettingsStore.hideWatchedInFeed ||
                    TubeSettingsStore.removeWatchedFromWatchLater
                ) {
                    TubeSettingsChoiceRow(
                        title = "Mark as watched when",
                        body = "How much of a video you need to watch " +
                            "before it counts as watched.",
                        options = TubeWatchedLine.OPTIONS,
                        selected = TubeSettingsStore.watchedThreshold,
                        onPick = { TubeSettingsStore.setWatchedThreshold(it) },
                    )
                }
                TubeSettingsSwitchRow(
                    title = "Count imported history as watched",
                    body = "Videos from a YouTube history import show as watched",
                    checked = TubeSettingsStore.countImportedAsWatched,
                    onChange = { TubeSettingsStore.setCountImportedAsWatched(it) },
                )
                TubeSettingsSection("Home feed")
                TubeSettingsSwitchRow(
                    title = "Hide Shorts in Home feed",
                    body = "Shorts rows are left out of the Home feed. " +
                        "The Shorts tab still shows the reel.",
                    checked = TubeSettingsStore.effectiveHideShortsInFeed,
                    onChange = { TubeSettingsStore.setHideShortsInFeed(it) },
                    enabled = TubeSettingsStore.shortsContent,
                )
                TubeSettingsSwitchRow(
                    title = "Hide live videos in Home feed",
                    body = "Live rows are left out of the Home feed. " +
                        "Tapping the Live chip still shows them.",
                    checked = TubeSettingsStore.hideLiveInFeed,
                    onChange = { TubeSettingsStore.setHideLiveInFeed(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Hide watched videos in Home feed",
                    body = "Videos in your watch history are left out of the " +
                        "Home feed. Tapping the Watched chip still shows them.",
                    checked = TubeSettingsStore.hideWatchedInFeed,
                    onChange = { TubeSettingsStore.setHideWatchedInFeed(it) },
                )
                Text(
                    text = "These filters shape the rows already loaded on " +
                        "Home — they do not ask YouTube for a different feed, " +
                        "and channel and playlist rows are never hidden.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }

            TubeSettingsPage.LANGUAGE_REGION -> {
                // Flow's Language & region page, our own code: the
                // language and country YouTube serves content for, and
                // titles in the video's own language. The app itself
                // stays English, so there is no app-language picker;
                // "Follow app language" therefore asks as English.
                TubeSettingsNavRow(
                    title = "Content language",
                    body = "${tubeContentLanguageLabel(TubeSettingsStore.contentLanguage)} — " +
                        "language of titles, trending and recommendations.",
                    onTap = { languagePickerOpen = true },
                )
                TubeSettingsNavRow(
                    title = "Content country",
                    body = "${tubeRegionName(TubeSettingsStore.trendingRegion)} — " +
                        "the country trending and recommendations are " +
                        "served for. The Categories globe picks the same.",
                    onTap = { regionPickerOpen = true },
                )
                TubeSettingsSwitchRow(
                    title = "Original titles",
                    body = "Show titles in the video's own language " +
                        "instead of the content language.",
                    checked = TubeSettingsStore.originalTitles,
                    onChange = { TubeSettingsStore.setOriginalTitles(it) },
                )
                // Flow's Translate group: the translator app, or the
                // viewer's own LibreTranslate / Lingva server translating
                // in place. There is no preset server.
                TubeSettingsSection("Translate")
                TubeSettingsNavRow(
                    title = "Translate with",
                    body = if (TubeSettingsStore.translationServerActive) {
                        "Your server — translates in place with a " +
                            "LibreTranslate or Lingva server you enter."
                    } else {
                        "Translator app — sends comments and " +
                            "descriptions to the translator app you have."
                    },
                    onTap = { translateWithOpen = true },
                )
                TubeSettingsNavRow(
                    title = "Translation server",
                    body = TubeSettingsStore.translationServerUrl?.let { url ->
                        "${TubeSettingsStore.translationServerType.label} " +
                            "\u00b7 ${tubeTranslationHost(url)}"
                    } ?: "Not set",
                    onTap = { translationServerOpen = true },
                )
                TubeSettingsNavRow(
                    title = "Translate to",
                    body = if (TubeSettingsStore.translationTarget.isBlank()) {
                        "Content language"
                    } else {
                        tubeContentLanguageLabel(
                            TubeSettingsStore.translationTarget,
                        )
                    },
                    enabled = TubeSettingsStore.translationServerActive,
                    onTap = { translateToOpen = true },
                )
                Text(
                    text = "A new language or country shapes the next " +
                        "load — Home, Search and Categories ask YouTube " +
                        "in it from then on.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }

            TubeSettingsPage.DOWNLOADS -> {
                // Flow's Downloads settings: where downloaded files are
                // saved. No folder picked means the app's own folder,
                // exactly as downloads have always worked; a picked
                // folder also receives every finished download as a
                // real file, and the ones already finished copy over
                // when it is picked.
                TubeSettingsNavRow(
                    title = "Video download location",
                    body = "${TubeDownloadLocation.label(context)} — " +
                        "tap to browse for a folder. Finished downloads " +
                        "are copied there as files; offline play keeps " +
                        "using the app's own copy.",
                    onTap = { downloadFolderPicker.launch(null) },
                )
                TubeSettingsChoiceRow(
                    title = "Download quality",
                    body = "Selected first when you download",
                    options = TubeSettingsStore.DOWNLOAD_QUALITIES,
                    selected = TubeSettingsStore.defaultDownloadQuality,
                    onPick = { TubeSettingsStore.setDefaultDownloadQuality(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Default Download Codec",
                    body = "Auto uses your last choice or the current " +
                        "video's codec",
                    options = TubeSettingsStore.DOWNLOAD_CODECS,
                    selected = TubeSettingsStore.defaultDownloadCodec,
                    onPick = { TubeSettingsStore.setDefaultDownloadCodec(it) },
                )
                TubeSettingsChoiceRow(
                    title = "Song download quality",
                    body = "Used for songs, albums and music playlists",
                    options = TubeSettingsStore.MUSIC_DOWNLOAD_QUALITIES,
                    selected = TubeSettingsStore.musicDownloadQuality,
                    onPick = { TubeSettingsStore.setMusicDownloadQuality(it) },
                )
                TubeSettingsSwitchRow(
                    title = "Storage summary",
                    body = "Show the space used and free at the " +
                        "top of Downloads",
                    checked = TubeSettingsStore.downloadsStorageCard,
                    onChange = {
                        TubeSettingsStore.setDownloadsStorageCard(it)
                    },
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "Tags for older downloads",
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = TubeDownloadLocation
                            .retagStatusLabel(context),
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (TubeSettingsStore.downloadLocationTree.isNotBlank()) {
                    TubeSettingsNavRow(
                        title = "Use the app's folder",
                        body = "Downloads stay inside the app again. " +
                            "Files already copied to the picked folder " +
                            "stay where they are.",
                        onTap = { TubeDownloadLocation.clear() },
                    )
                }
            }

            TubeSettingsPage.HISTORY -> {
                TubeSettingsSwitchRow(
                    title = "Save watch history",
                    body = "Videos and songs you open appear in the Library tab, " +
                        "and searches you submit appear as recent searches.",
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
                    title = "Clear recent searches",
                    countText = "${TubeRecentSearchStore.recent.size} searches",
                    confirming = confirming == "recent-searches",
                    onTap = {
                        if (confirming == "recent-searches") {
                            TubeRecentSearchStore.clear()
                            confirming = null
                        } else {
                            confirming = "recent-searches"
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
                    title = "Clear liked songs and saved collections",
                    countText = "${TubeMusicSaveStore.likedSongs.size} songs, " +
                        "${TubeMusicSaveStore.collections.size} saved",
                    confirming = confirming == "music-saves",
                    onTap = {
                        if (confirming == "music-saves") {
                            TubeMusicSaveStore.clearLiked()
                            TubeMusicSaveStore.clearCollections()
                            confirming = null
                        } else {
                            confirming = "music-saves"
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
                    title = "Forget hidden videos and channels",
                    countText = "${TubeHiddenStore.hiddenVideoIds.size} videos, " +
                        "${TubeHiddenStore.hiddenChannels.size} channels",
                    confirming = confirming == "hidden",
                    onTap = {
                        if (confirming == "hidden") {
                            TubeHiddenStore.clear()
                            confirming = null
                        } else {
                            confirming = "hidden"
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
            }

            TubeSettingsPage.NOTIFICATIONS -> {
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
            }

            TubeSettingsPage.NETWORK -> {
                TubeNetworkPage { canSave, save ->
                    networkCanSave = canSave
                    networkSave = save
                }
            }

            TubeSettingsPage.WELLBEING -> {
                TubeWellbeingPage()
            }

            TubeSettingsPage.BACKUP -> {
                TubeBackupPage()
            }

            TubeSettingsPage.SECURITY -> {
                // Flow's Security page: the app lock asks for the
                // phone's unlock to turn on or off and needs a screen
                // lock on the phone; one removed later can still be
                // turned off here. Lock after and Hide in recent apps
                // stand only while it is on.
                var deviceSecure by remember {
                    mutableStateOf(TubeAppLock.isDeviceSecure())
                }
                LaunchedEffect(page) {
                    deviceSecure = TubeAppLock.isDeviceSecure()
                }
                var requested by rememberSaveable {
                    mutableStateOf<Boolean?>(null)
                }
                val unlock = rememberTubeUnlock { succeeded ->
                    val wanted = requested
                    requested = null
                    if (succeeded && wanted != null) {
                        TubeSettingsStore.setAppLockEnabled(wanted)
                        TubeAppLock.onEnabledChanged(wanted)
                    }
                }
                val lockEnabled = TubeSettingsStore.appLockEnabled
                Column(Modifier.padding(horizontal = 16.dp)) {
                TubeSettingsCardSwitchRow(
                    title = "App lock",
                    body = if (deviceSecure) {
                        "Ask for your phone's unlock to open MH Tube"
                    } else {
                        "Set a screen lock on your phone first"
                    },
                    icon = Icons.Outlined.Lock,
                    // Flow's group shape: outer 16, inner 4.
                    shape = RoundedCornerShape(
                        topStart = 16.dp, topEnd = 16.dp,
                        bottomStart = if (lockEnabled) 4.dp else 16.dp,
                        bottomEnd = if (lockEnabled) 4.dp else 16.dp,
                    ),
                    checked = lockEnabled,
                    enabled = deviceSecure || lockEnabled,
                    onChange = { on ->
                        if (!on && !deviceSecure) {
                            TubeSettingsStore.setAppLockEnabled(false)
                            TubeAppLock.onEnabledChanged(false)
                        } else {
                            requested = on
                            unlock()
                        }
                    },
                )
                }
                if (lockEnabled) {
                    TubeSettingsChoiceRow(
                        title = "Lock after",
                        body = "How long MH Tube can be off the screen " +
                            "before it asks again",
                        options = TubeSettingsStore.APP_LOCK_DELAYS.map {
                            appLockDelayLabel(it)
                        },
                        selected = appLockDelayLabel(
                            TubeSettingsStore.appLockDelayMinutes,
                        ),
                        onPick = { picked ->
                            TubeSettingsStore.APP_LOCK_DELAYS
                                .firstOrNull { appLockDelayLabel(it) == picked }
                                ?.let {
                                    TubeSettingsStore.setAppLockDelayMinutes(it)
                                }
                        },
                    )
                    TubeSettingsSwitchRow(
                        title = "Hide in recent apps",
                        body = if (Build.VERSION.SDK_INT < 33) {
                            "Shows a blank preview in recent apps and " +
                                "blocks screenshots"
                        } else {
                            "Shows a blank preview in recent apps"
                        },
                        checked = TubeSettingsStore.appLockHideInRecents,
                        onChange = {
                            TubeSettingsStore.setAppLockHideInRecents(it)
                        },
                    )
                }
                Text(
                    "Music, the media controls and picture-in-picture " +
                        "keep working while MH Tube is locked.",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(
                        start = 32.dp, end = 16.dp, top = 6.dp,
                    ),
                )
            }

            TubeSettingsPage.WIDGETS -> {
                // Flow's Widgets page: every widget one tap from the
                // launcher's own add dialog, a plain line when the
                // launcher cannot pin for apps.
                val widgetManager = AppWidgetManager.getInstance(context)
                val canPin = Build.VERSION.SDK_INT >= 26 &&
                    widgetManager.isRequestPinAppWidgetSupported
                if (!canPin) {
                    Text(
                        text = "Your launcher can't add widgets for apps. " +
                            "Long-press your home screen to add one.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(
                            horizontal = 16.dp, vertical = 8.dp,
                        ),
                    )
                }
                TubeSettingsSection("Add to home screen")
                listOf(
                    "MH Tube quick actions" to MhTubeQuickWidget::class.java,
                    "MH Tube continue watching" to MhTubeRecentWidget::class.java,
                    "Recognize music" to MhTubeRecognizeWidget::class.java,
                    "MH Tube your week" to MhTubeWeekWidget::class.java,
                    "MH Tube downloads" to MhTubeDownloadsWidget::class.java,
                    "MH Tube on repeat" to MhTubeRepeatWidget::class.java,
                    "MH Tube now playing" to MhTubeNowPlayingWidget::class.java,
                    "MH Tube playlist" to MhTubePlaylistWidget::class.java,
                    "MH Tube turntable" to MhTubeTurntableWidget::class.java,
                ).forEach { (label, receiver) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canPin) {
                                val requested = Build.VERSION.SDK_INT >= 26 &&
                                    widgetManager.requestPinAppWidget(
                                        ComponentName(context, receiver), null, null,
                                    )
                                if (!requested) {
                                    Toast.makeText(
                                        context,
                                        "Your launcher can't add widgets for apps. " +
                                            "Long-press your home screen to add one.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = MhTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            text = label,
                            color = if (canPin) MhTextPrimary else MhTextSecondary,
                            fontSize = 16.sp,
                        )
                    }
                }
                Text(
                    text = "Tap one to place it, or long-press your home screen.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(
                        start = 16.dp, end = 16.dp, top = 8.dp,
                    ),
                )
            }

            TubeSettingsPage.INTEGRATIONS -> {
                // Flow's Integrations page: each outside service
                // its own group, dependents standing disabled
                // until their switch is on (own code).
                TubeSettingsSection("SponsorBlock")
                TubeSettingsSwitchRow(
                    title = "SponsorBlock",
                    body = "Skip sponsored segments",
                    checked = TubeSettingsStore.sponsorBlockEnabled,
                    onChange = {
                        TubeSettingsStore.setSponsorBlockEnabled(it)
                    },
                )
                    TubeSettingsSwitchRow(
                        title = "Show skip message",
                        body = "Shows a message when a segment is skipped",
                        checked =
                            TubeSettingsStore.sponsorBlockSkipNotice,
                        onChange = {
                            TubeSettingsStore.setSponsorBlockSkipNotice(it)
                        },
                        enabled = TubeSettingsStore.sponsorBlockEnabled,
                    )
                    TubeSettingsNavRow(
                        title = "Skip button style",
                        body = TubeSponsorBlock
                            .skipButtonStyleLabel(
                                TubeSettingsStore
                                    .sponsorSkipButtonStyle,
                            ),
                        onTap = { sponsorSkipStylePicker = true },
                        enabled = TubeSettingsStore.sponsorBlockEnabled,
                    )
                    TubeSettingsSwitchRow(
                        title = "Contribute to SponsorBlock",
                        body = "Show a button in the player to " +
                            "submit new segments",
                        checked =
                            TubeSettingsStore.sponsorContribute,
                        onChange = {
                            TubeSettingsStore.setSponsorContribute(it)
                        },
                        enabled = TubeSettingsStore.sponsorBlockEnabled,
                    )
                    if (TubeSettingsStore.sponsorContribute) {
                        TubeSettingsNavRow(
                            title = "SponsorBlock User ID",
                            body = TubeSettingsStore.sponsorUserId
                                ?.let { it.take(8) + "\u2026" }
                                ?: "Tap to set or generate a user ID",
                            onTap = { sponsorUserIdOpen = true },
                            enabled = TubeSettingsStore.sponsorBlockEnabled,
                        )
                    }
                    if (TubeSettingsStore.sponsorBlockEnabled) {
                    Text(
                        text = "SponsorBlock Segment Actions",
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(
                            start = 16.dp, end = 16.dp,
                            top = 16.dp, bottom = 4.dp,
                        ),
                    )
                    TubeSponsorBlock.categories.forEach { category ->
                        val action =
                            TubeSettingsStore.sponsorCategoryActions[
                                category,
                            ] ?: TubeSponsorBlock.defaultAction(category)
                        TubeSettingsNavRow(
                            title = TubeSponsorBlock.label(category),
                            body = TubeSponsorBlock.actionLabel(
                                action, category,
                            ),
                            onTap = {
                                sponsorCategoryPicker = category
                            },
                            leading = {
                                // The category's seek-bar colour;
                                // tapping it picks another, as in
                                // Flow, without opening the action
                                // choice the row itself opens.
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Color(
                                                TubeSettingsStore
                                                    .sponsorCategoryColors[
                                                    category,
                                                ] ?: TubeSponsorBlock
                                                    .defaultColorArgb(
                                                        category,
                                                    ),
                                            ),
                                        )
                                        .border(
                                            1.dp, MhTextDim,
                                            CircleShape,
                                        )
                                        .clickable {
                                            sponsorColourPicker =
                                                category
                                        },
                                )
                            },
                        )
                    }
                }
                TubeSettingsSection("Scrobbling")
                TubeSettingsNavRow(
                    title = "Scrobbling",
                    body = "Last.fm, Libre.fm, ListenBrainz and webhooks",
                    onTap = { pageName = TubeSettingsPage.SCROBBLING.name },
                )
                TubeSettingsSection("DeArrow")
                TubeSettingsSwitchRow(
                    title = "DeArrow",
                    body = "Swap clickbait titles and thumbnails " +
                        "for community ones",
                    checked = TubeSettingsStore.deArrowEnabled,
                    onChange = {
                        TubeSettingsStore.setDeArrowEnabled(it)
                    },
                )
                    TubeSettingsSwitchRow(
                        title = "Use a video frame",
                        body = "When nothing is submitted, show " +
                            "a frame from the video",
                        checked =
                            TubeSettingsStore.deArrowRandomFrame ||
                                TubeSettingsStore
                                    .deArrowThumbnailsOnly,
                        onChange = {
                            TubeSettingsStore
                                .setDeArrowRandomFrame(it)
                        },
                        enabled = TubeSettingsStore.deArrowEnabled &&
                            !TubeSettingsStore.deArrowThumbnailsOnly,
                    )
                    TubeSettingsSwitchRow(
                        title = "DeArrow thumbnails only",
                        body = "Never show the uploader's thumbnail",
                        checked =
                            TubeSettingsStore.deArrowThumbnailsOnly,
                        onChange = {
                            TubeSettingsStore
                                .setDeArrowThumbnailsOnly(it)
                        },
                        enabled = TubeSettingsStore.deArrowEnabled,
                    )
                    TubeSettingsSwitchRow(
                        title = "Show DeArrow Badge",
                        body = "Display a badge on thumbnails " +
                            "corrected by DeArrow",
                        checked = TubeSettingsStore.deArrowBadge,
                        onChange = {
                            TubeSettingsStore.setDeArrowBadge(it)
                        },
                        enabled = TubeSettingsStore.deArrowEnabled,
                    )

                TubeSettingsSection("AI content")
                TubeSettingsSwitchRow(
                    title = "Hide AI channels",
                    body = "Uses the community list AiSList",
                    checked = TubeSettingsStore.aiListBlock,
                    onChange = {
                        TubeSettingsStore.setAiListBlock(it)
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Hide AI music",
                    body = "Songs and albums by AI artists",
                    checked = TubeSettingsStore.aiMusicBlock,
                    onChange = {
                        TubeSettingsStore.setAiMusicBlock(it)
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Label suspected AI channels",
                    body = "Marks their videos instead of " +
                        "hiding them",
                    checked = TubeSettingsStore.aiListWarn,
                    onChange = {
                        TubeSettingsStore.setAiListWarn(it)
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Report from the video menu",
                    body = "Adds Report AI channel to video " +
                        "menus and the video page",
                    checked = TubeSettingsStore.aiReportEnabled,
                    onChange = {
                        TubeSettingsStore.setAiReportEnabled(it)
                    },
                )
                TubeSettingsNavRow(
                    title = "Submitter name",
                    body = TubeSettingsStore.aiReportName
                        .ifBlank { "Not set" },
                    onTap = { aiReportNameOpen = true },
                    enabled = TubeSettingsStore.aiReportEnabled,
                )
                if (TubeSettingsStore.aiListBlock ||
                    TubeSettingsStore.aiListWarn ||
                    TubeSettingsStore.aiMusicBlock
                ) {
                TubeSettingsNavRow(
                    title = "List",
                    body = if (TubeAiList.channelCount == 0) {
                        "Not downloaded yet"
                    } else {
                        TubeAiList.channelCount.toString() +
                            " channels"
                    },
                    onTap = {},
                    enabled = false,
                )
                }
                if (TubeSettingsStore.aiListBlock ||
                    TubeSettingsStore.aiMusicBlock
                ) {
                    TubeSettingsNavRow(
                        title = "Hidden for you",
                        body = aiHiddenSummary(
                            aiListTick,
                            TubeSettingsStore.aiListBlock,
                            TubeSettingsStore.aiMusicBlock,
                        ),
                        onTap = { aiHiddenOpen = true },
                    )
                }
                TubeSettingsNavRow(
                    title = "List source",
                    body = if (aiListTick >= 0) {
                        TubeAiList.sourceLabel()
                    } else {
                        ""
                    },
                    onTap = { aiSourceOpen = true },
                )
                TubeSettingsNavRow(
                    title = "List by AiSList",
                    body = "CC BY-NC 4.0",
                    onTap = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://aisloplist.com"),
                                ),
                            )
                        }
                    },
                )
                if (TubeSettingsStore.aiMusicBlock) {
                TubeSettingsNavRow(
                    title = "Music list by Soul Over AI",
                    body = "CC BY 4.0, changed by Flow",
                    onTap = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://souloverai.com"),
                                ),
                            )
                        }
                    },
                )
                TubeSettingsNavRow(
                    title = "Music list by Spotify AI Blocker",
                    body = "MIT, \u00A9 CennoxX",
                    onTap = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/CennoxX/spotify-ai-blocker"),
                                ),
                            )
                        }
                    },
                )
                }
                TubeSettingsSection("Return YouTube Dislike")
                TubeSettingsSwitchRow(
                    title = "Return YouTube Dislike",
                    body = "Show dislike counts from " +
                        "Return YouTube Dislike",
                    checked = TubeSettingsStore.dislikesEnabled,
                    onChange = {
                        TubeSettingsStore.setDislikesEnabled(it)
                    },
                )            }

            TubeSettingsPage.SCROBBLING -> {
                // Flow's Scrobbling page: services first, then
                // webhooks, then the options (own code).
                TubeSettingsNavRow(
                    title = "ListenBrainz",
                    body = if (
                        TubeSettingsStore.listenBrainzToken.isBlank()
                    ) {
                        "Not signed in"
                    } else {
                        "Signed in"
                    },
                    onTap = {
                        if (TubeSettingsStore.listenBrainzToken
                                .isBlank()
                        ) {
                            listenBrainzOpen = true
                        } else {
                            scrobbleSignOut = "ListenBrainz"
                        }
                    },
                )
                TubeSettingsNavRow(
                    title = "Last.fm",
                    body = if (
                        TubeSettingsStore.lastFmApiKey.isBlank()
                    ) {
                        "Add your own API key below to sign in"
                    } else if (
                        TubeSettingsStore.lastFmSession.isBlank()
                    ) {
                        "Not signed in"
                    } else {
                        "Signed in"
                    },
                    onTap = {
                        if (TubeSettingsStore.lastFmSession
                                .isNotBlank()
                        ) {
                            scrobbleSignOut = "Last.fm"
                        } else if (TubeSettingsStore.lastFmApiKey
                                .isBlank()
                        ) {
                            lastFmKeysOpen = true
                        } else {
                            lastFmSignInOpen = true
                        }
                    },
                )
                TubeSettingsNavRow(
                    title = "Libre.fm",
                    body = if (
                        TubeSettingsStore.libreFmSession.isBlank()
                    ) {
                        "Not signed in"
                    } else {
                        "Signed in"
                    },
                    onTap = {
                        if (TubeSettingsStore.libreFmSession
                                .isBlank()
                        ) {
                            libreFmOpen = true
                        } else {
                            scrobbleSignOut = "Libre.fm"
                        }
                    },
                )
                TubeSettingsNavRow(
                    title = "Use your own API key",
                    body = "Changing it signs you out of Last.fm",
                    onTap = { lastFmKeysOpen = true },
                )
                TubeSettingsNavRow(
                    title = "Add webhook",
                    body = "Send listens to your own server or app",
                    onTap = {
                        if (TubeSettingsStore.scrobbleWebhook
                                .isBlank()
                        ) {
                            webhookOpen = true
                        } else {
                            scrobbleSignOut = "webhook"
                        }
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Show now playing",
                    body = "Services see the song while it plays",
                    checked = TubeSettingsStore.scrobbleNowPlaying,
                    onChange = {
                        TubeSettingsStore.setScrobbleNowPlaying(it)
                    },
                )
                TubeSettingsSwitchRow(
                    title = "Love liked songs",
                    body = "Likes show as loved tracks on " +
                        "Last.fm and Libre.fm",
                    checked = TubeSettingsStore.scrobbleSendLikes,
                    onChange = {
                        TubeSettingsStore.setScrobbleSendLikes(it)
                    },
                )            }

            TubeSettingsPage.ABOUT -> {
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
            }

            TubeSettingsPage.CRASH -> TubeCrashReportContent()
        }

        Spacer(Modifier.height(24.dp))
    }
    if (languagePickerOpen) {
        TubeContentLanguageDialog(
            selected = TubeSettingsStore.contentLanguage,
            onDismiss = { languagePickerOpen = false },
            onSelect = {
                TubeSettingsStore.setContentLanguage(it)
                languagePickerOpen = false
            },
        )
    }
    if (regionPickerOpen) {
        TubeSettingsRegionDialog(
            selected = TubeSettingsStore.trendingRegion,
            onDismiss = { regionPickerOpen = false },
            onSelect = {
                TubeSettingsStore.setTrendingRegion(it)
                regionPickerOpen = false
            },
        )
    }
    if (translateWithOpen) {
        AlertDialog(
            onDismissRequest = { translateWithOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Translate with",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column {
                    TubePickerRow(
                        label = "Translator app",
                        detail = "Sends comments and descriptions to " +
                            "the translator app you have",
                        checked = !TubeSettingsStore.translationServerActive,
                    ) {
                        TubeSettingsStore.setTranslateWithServer(false)
                        translateWithOpen = false
                    }
                    TubePickerRow(
                        label = "Your server",
                        detail = "Translates in place with a " +
                            "LibreTranslate or Lingva server you enter",
                        checked = TubeSettingsStore.translationServerActive,
                    ) {
                        translateWithOpen = false
                        if (TubeSettingsStore.translationServerUrl == null) {
                            translationServerOpen = true
                        } else {
                            TubeSettingsStore.setTranslateWithServer(true)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { translateWithOpen = false }) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (translationServerOpen) {
        TubeTranslationServerDialog(
            onDismiss = { translationServerOpen = false },
        )
    }
    sponsorCategoryPicker?.let { category ->
        val standing =
            TubeSettingsStore.sponsorCategoryActions[category]
                ?: TubeSponsorBlock.defaultAction(category)
        AlertDialog(
            onDismissRequest = { sponsorCategoryPicker = null },
            containerColor = MhCard,
            title = {
                Text(
                    TubeSponsorBlock.label(category),
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                ) {
                    TubeSponsorBlock.actionsFor(category)
                        .forEach { action ->
                            TubePickerRow(
                                label = TubeSponsorBlock.actionLabel(
                                    action, category,
                                ),
                                detail =
                                    TubeSponsorBlock.actionDetail(
                                        action, category,
                                    ),
                                checked = action == standing,
                            ) {
                                TubeSettingsStore
                                    .setSponsorCategoryAction(
                                        category, action,
                                    )
                                sponsorCategoryPicker = null
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { sponsorCategoryPicker = null },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (sponsorSkipStylePicker) {
        AlertDialog(
            onDismissRequest = { sponsorSkipStylePicker = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Skip button style",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column {
                    TubeSponsorBlock.skipButtonStyles
                        .forEach { style ->
                            TubePickerRow(
                                label = TubeSponsorBlock
                                    .skipButtonStyleLabel(style),
                                detail = TubeSponsorBlock
                                    .skipButtonStyleDetail(style),
                                checked = style ==
                                    TubeSettingsStore
                                        .sponsorSkipButtonStyle,
                            ) {
                                TubeSettingsStore
                                    .setSponsorSkipButtonStyle(style)
                                sponsorSkipStylePicker = false
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { sponsorSkipStylePicker = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    sponsorColourPicker?.let { category ->
        TubeSponsorColourDialog(
            category = category,
            onDismiss = { sponsorColourPicker = null },
        )
    }
    if (sponsorUserIdOpen) {
        var input by rememberSaveable {
            mutableStateOf(
                TubeSettingsStore.sponsorUserId.orEmpty(),
            )
        }
        AlertDialog(
            onDismissRequest = { sponsorUserIdOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "SponsorBlock User ID",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Enter your own ID or leave it blank to " +
                            "generate one. It links your segment " +
                            "submissions.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("User ID (UUID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        TubeSettingsStore.setSponsorUserId(input)
                        sponsorUserIdOpen = false
                    },
                ) {
                    Text("Save", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { sponsorUserIdOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (listenBrainzOpen) {
        var input by rememberSaveable {
            mutableStateOf(TubeSettingsStore.listenBrainzToken)
        }
        AlertDialog(
            onDismissRequest = { listenBrainzOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Sign in to ListenBrainz",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Copy it from " +
                            "listenbrainz.org/settings.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("User token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        TubeSettingsStore
                            .setListenBrainzToken(input)
                        listenBrainzOpen = false
                    },
                ) {
                    Text("Save", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { listenBrainzOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (lastFmKeysOpen) {
        var keyInput by rememberSaveable {
            mutableStateOf(TubeSettingsStore.lastFmApiKey)
        }
        var secretInput by rememberSaveable {
            mutableStateOf(TubeSettingsStore.lastFmSecret)
        }
        AlertDialog(
            onDismissRequest = { lastFmKeysOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Your Last.fm API key",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Create one for free at " +
                            "last.fm/api/account/create. " +
                            "Changing it signs you out of Last.fm.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text("Shared secret") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        TubeSettingsStore.setLastFmKeys(
                            keyInput, secretInput,
                        )
                        lastFmKeysOpen = false
                    },
                ) {
                    Text("Save", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { lastFmKeysOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (lastFmSignInOpen) {
        var userInput by rememberSaveable { mutableStateOf("") }
        var passwordInput by rememberSaveable {
            mutableStateOf("")
        }
        var signInFailed by rememberSaveable {
            mutableStateOf(false)
        }
        val scope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { lastFmSignInOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Sign in to Last.fm",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Your password is sent once and " +
                            "never stored.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (signInFailed) {
                        Text(
                            "Sign in failed",
                            color = MhRed,
                            fontSize = 14.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val session = TubeScrobble
                                .audioscrobblerSession(
                                    "https://ws.audioscrobbler" +
                                        ".com/2.0/",
                                    TubeSettingsStore.lastFmApiKey,
                                    TubeSettingsStore.lastFmSecret,
                                    userInput.trim(),
                                    passwordInput,
                                )
                            if (session.isNullOrBlank()) {
                                signInFailed = true
                            } else {
                                TubeSettingsStore
                                    .setLastFmSession(session)
                                lastFmSignInOpen = false
                            }
                        }
                    },
                ) {
                    Text("Sign in", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { lastFmSignInOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (libreFmOpen) {
        var userInput by rememberSaveable { mutableStateOf("") }
        var passwordInput by rememberSaveable {
            mutableStateOf("")
        }
        var signInFailed by rememberSaveable {
            mutableStateOf(false)
        }
        val scope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { libreFmOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Sign in to Libre.fm",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Your password is sent once and " +
                            "never stored.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (signInFailed) {
                        Text(
                            "Sign in failed",
                            color = MhRed,
                            fontSize = 14.sp,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val session = TubeScrobble
                                .libreFmSession(
                                    userInput.trim(),
                                    passwordInput,
                                )
                            if (session.isNullOrBlank()) {
                                signInFailed = true
                            } else {
                                TubeSettingsStore
                                    .setLibreFmSession(session)
                                libreFmOpen = false
                            }
                        }
                    },
                ) {
                    Text("Sign in", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { libreFmOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (webhookOpen) {
        var input by rememberSaveable {
            mutableStateOf(TubeSettingsStore.scrobbleWebhook)
        }
        AlertDialog(
            onDismissRequest = { webhookOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Webhook",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Each listen is posted as JSON in " +
                            "Web Scrobbler's webhook format. " +
                            "Addresses stay on this device.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "An http:// or https:// address",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        TubeSettingsStore.setScrobbleWebhook(input)
                        webhookOpen = false
                    },
                ) {
                    Text("Save", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { webhookOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (aiReportNameOpen) {
        var input by rememberSaveable {
            mutableStateOf(TubeSettingsStore.aiReportName)
        }
        AlertDialog(
            onDismissRequest = { aiReportNameOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Submitter name",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "AiSList shows this name next to your " +
                            "reports on its public leaderboard.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        TubeSettingsStore.setAiReportName(input)
                        aiReportNameOpen = false
                    },
                ) {
                    Text("Save", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { aiReportNameOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (scrobbleSignOut.isNotEmpty()) {
        val service = scrobbleSignOut
        AlertDialog(
            onDismissRequest = { scrobbleSignOut = "" },
            containerColor = MhCard,
            title = {
                Text(
                    if (service == "webhook") {
                        "Remove webhook?"
                    } else {
                        "Sign out of " + service + "?"
                    },
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    "Listens waiting to be sent are dropped.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (service) {
                            "ListenBrainz" -> {
                                TubeSettingsStore
                                    .setListenBrainzToken("")
                                TubeScrobble
                                    .dropTarget("listenbrainz")
                            }
                            "Last.fm" -> {
                                TubeSettingsStore
                                    .setLastFmSession("")
                                TubeScrobble.dropTarget("lastfm")
                            }
                            "Libre.fm" -> {
                                TubeSettingsStore
                                    .setLibreFmSession("")
                                TubeScrobble.dropTarget("libre")
                            }
                            else -> {
                                TubeSettingsStore
                                    .setScrobbleWebhook("")
                                TubeScrobble
                                    .dropTarget("webhook")
                            }
                        }
                        scrobbleSignOut = ""
                    },
                ) {
                    Text(
                        if (service == "webhook") {
                            "Remove"
                        } else {
                            "Sign out"
                        },
                        color = MhTextPrimary,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { scrobbleSignOut = "" },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (aiSourceOpen) {
        var urlInput by rememberSaveable {
            mutableStateOf(TubeAiList.sourceUrlInput)
        }
        var keyInput by rememberSaveable {
            mutableStateOf(TubeAiList.sourceKeyInput)
        }
        var invalid by rememberSaveable { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        fun saveSource(url: String, key: String) {
            if (TubeAiList.setSource(url, key)) {
                aiListTick++
                aiSourceOpen = false
                scope.launch {
                    TubeAiList.refresh()
                    TubeAiList.refreshMusic()
                    aiListTick++
                }
            } else {
                invalid = true
            }
        }
        AlertDialog(
            onDismissRequest = { aiSourceOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "List source",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Use another server that publishes " +
                            "the list, such as one you host. " +
                            "Leave the URL empty to use Flow's.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            invalid = false
                        },
                        label = { Text("Server URL") },
                        placeholder = { Text("https://") },
                        singleLine = true,
                        isError = invalid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = {
                            keyInput = it
                            invalid = false
                        },
                        label = {
                            Text("Public key (optional)")
                        },
                        supportingText = {
                            Text(
                                if (invalid) {
                                    "Enter an https URL and, " +
                                        "if given, a valid " +
                                        "Ed25519 public key"
                                } else {
                                    "Only needed when the " +
                                        "server signs the list " +
                                        "with its own key"
                                },
                            )
                        },
                        isError = invalid,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = { saveSource("", "") },
                    ) {
                        Text(
                            "Use Flow's",
                            color = MhTextPrimary,
                        )
                    }
                    TextButton(
                        onClick = {
                            saveSource(urlInput, keyInput)
                        },
                    ) {
                        Text("Save", color = MhTextPrimary)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { aiSourceOpen = false },
                ) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }
    if (aiHiddenOpen) {
        val channelsOn = TubeSettingsStore.aiListBlock
        val musicOn = TubeSettingsStore.aiMusicBlock
        val since = TubeAiList.hiddenSinceMs
        val channels = if (channelsOn) {
            TubeAiList.hiddenChannels.filter {
                it.id !in TubeAiList.allowedIds
            }
        } else {
            emptyList()
        }
        val artists = if (musicOn) {
            TubeAiList.hiddenArtists.filter {
                it.id !in TubeAiList.allowedIds
            }
        } else {
            emptyList()
        }
        AlertDialog(
            onDismissRequest = { aiHiddenOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Hidden for you",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    verticalArrangement =
                        Arrangement.spacedBy(8.dp),
                ) {
                    if (since == 0L) {
                        Text(
                            "Nothing hidden yet",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                    } else {
                        if (channelsOn) {
                            Text(
                                aiCountText(
                                    TubeAiList.hiddenChannels.size,
                                    "channel",
                                ),
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (musicOn) {
                            Text(
                                aiCountText(
                                    TubeAiList.hiddenArtists.size,
                                    "artist",
                                ),
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            "Counted since " +
                                aiShortDate(since),
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                        if (channels.isNotEmpty() ||
                            artists.isNotEmpty()
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp),
                            ) {
                                if (channels.isNotEmpty()) {
                                    item(key = "channel") {
                                        Text(
                                            "Channels",
                                            color = MhTubeAccent,
                                            fontSize = 14.sp,
                                            fontWeight =
                                                FontWeight.Bold,
                                            modifier = Modifier
                                                .padding(top = 8.dp),
                                        )
                                    }
                                    items(
                                        channels,
                                        key = {
                                            "channel:" + it.id
                                        },
                                    ) { entry ->
                                        AiHiddenRow(entry.name.ifBlank { entry.id }) {
                                            TubeAiList.allow(entry.id)
                                            aiListTick++
                                        }
                                    }
                                }
                                if (artists.isNotEmpty()) {
                                    item(key = "artist") {
                                        Text(
                                            "Artists",
                                            color = MhTubeAccent,
                                            fontSize = 14.sp,
                                            fontWeight =
                                                FontWeight.Bold,
                                            modifier = Modifier
                                                .padding(top = 8.dp),
                                        )
                                    }
                                    items(
                                        artists,
                                        key = {
                                            "artist:" + it.id
                                        },
                                    ) { entry ->
                                        AiHiddenRow(entry.name.ifBlank { entry.id }) {
                                            TubeAiList.allow(entry.id)
                                            aiListTick++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { aiHiddenOpen = false },
                ) {
                    Text("Close", color = MhTextPrimary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        TubeAiList.resetHidden()
                        aiListTick++
                    },
                    enabled = since != 0L,
                ) {
                    Text("Reset", color = MhTextPrimary)
                }
            },
        )
    }
    if (audioLanguagePickerOpen) {
        TubeContentLanguageDialog(
            selected = TubeSettingsStore.preferredAudioLanguage,
            title = "Audio Language",
            firstLabel = "Original (Native)",
            firstDetail = "Uses the video's native audio track",
            firstValue = "original",
            onDismiss = { audioLanguagePickerOpen = false },
            onSelect = {
                TubeSettingsStore.setPreferredAudioLanguage(it)
                audioLanguagePickerOpen = false
            },
        )
    }
    if (translateToOpen) {
        TubeContentLanguageDialog(
            selected = TubeSettingsStore.translationTarget,
            title = "Translate to",
            firstLabel = "Content language",
            firstValue = "",
            onDismiss = { translateToOpen = false },
            onSelect = {
                TubeSettingsStore.setTranslationTarget(it)
                translateToOpen = false
            },
        )
    }
}

/**
 * The viewer's own LibreTranslate or Lingva server (Flow's dialog).
 * An address text must not go to keeps the dialog open with the
 * reason, and nothing is saved.
 */
@Composable
private fun TubeTranslationServerDialog(onDismiss: () -> Unit) {
    var typeName by rememberSaveable {
        mutableStateOf(TubeSettingsStore.translationServerType.name)
    }
    val type = TubeTranslationServerType.entries
        .firstOrNull { it.name == typeName }
        ?: TubeTranslationServerType.LIBRETRANSLATE
    var url by rememberSaveable {
        mutableStateOf(TubeSettingsStore.translationServerUrl.orEmpty())
    }
    var apiKey by rememberSaveable {
        mutableStateOf(TubeSettingsStore.translationApiKey)
    }
    var invalid by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                "Translation server",
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                Text(
                    text = "MH Tube sends the text you translate to " +
                        "this server. MH Tube has no server of its own.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    TubeTranslationServerType.entries.forEach { option ->
                        Text(
                            text = option.label,
                            color = if (option == type) {
                                MhTubeAccent
                            } else {
                                MhTextPrimary
                            },
                            fontSize = 15.sp,
                            fontWeight = if (option == type) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { typeName = option.name }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        invalid = false
                    },
                    label = { Text("Server address") },
                    placeholder = { Text("https://translate.example.com") },
                    supportingText = {
                        Text(
                            if (invalid) {
                                "Use an https address, or http on " +
                                    "your local network"
                            } else {
                                "https, or http on your local network"
                            },
                        )
                    },
                    singleLine = true,
                    isError = invalid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == TubeTranslationServerType.LIBRETRANSLATE) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API key (optional)") },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input
                                .PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (TubeSettingsStore.saveTranslationServer(type, url, apiKey)) {
                    onDismiss()
                } else {
                    invalid = true
                }
            }) {
                Text("Save", color = MhTextPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/**
 * Flow's content-language picker: "Select content language", Follow
 * app language first, then every language YouTube localizes into by
 * its own name (English name beside it), searchable, the standing
 * choice checked, list capped at Flow's 260dp. Picking applies and
 * closes; Cancel is the only other way out.
 */
@Composable
private fun TubeContentLanguageDialog(
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    title: String = "Select content language",
    firstLabel: String = "Follow app language",
    firstDetail: String? = null,
    firstValue: String = TUBE_CONTENT_LANGUAGE_FOLLOW_APP,
) {
    var query by remember { mutableStateOf("") }
    val visible = remember(query) { tubeFilterContentLanguages(query) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                title,
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search", color = MhTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    if (query.isBlank()) {
                        item(key = "first:" + firstValue) {
                            TubePickerRow(
                                label = firstLabel,
                                detail = firstDetail,
                                checked = selected == firstValue,
                            ) { onSelect(firstValue) }
                        }
                    }
                    items(visible, key = { it.tag }) { option ->
                        TubePickerRow(
                            label = option.nativeName,
                            detail = option.englishName,
                            checked = option.tag == selected,
                        ) { onSelect(option.tag) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** Flow's region picker, as Categories shows it: "Select Region". */
@Composable
private fun TubeSettingsRegionDialog(
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val visible = remember(query) { tubeFilterRegions(query) }
    val all = remember { tubeSortedRegions() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            all.indexOfFirst { it.first == selected }.coerceAtLeast(0),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text("Select Region", color = MhTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search", color = MhTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(visible, key = { it.first }) { (code, name) ->
                        TubePickerRow(
                            label = name,
                            detail = null,
                            checked = code == selected,
                        ) { onSelect(code) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** One picker row: name, its other name beside it, check when standing. */
@Composable
private fun TubePickerRow(
    label: String,
    detail: String?,
    checked: Boolean,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = label, color = MhTextPrimary, fontSize = 15.sp)
            if (!detail.isNullOrBlank()) {
                Text(text = detail, color = MhTextSecondary, fontSize = 12.sp)
            }
        }
        if (checked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MhTubeAccent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** The Content row's one line on the index: what the feed leaves out. */
private fun contentSummary(): String {
    val hidden = buildList {
        if (TubeSettingsStore.effectiveHideShortsInFeed) add("Shorts")
        if (TubeSettingsStore.hideLiveInFeed) add("live videos")
        if (TubeSettingsStore.hideWatchedInFeed) add("watched videos")
    }
    return if (hidden.isEmpty()) {
        "What the Home feed leaves out — nothing hidden right now."
    } else {
        "Home feed hides ${hidden.joinToString(", ")}."
    }
}

/** A section's heading, in the shell's dim small style. */
/**
 * Flow's custom speed presets editor, in our own code: the saved
 * presets as removable chips under the Speed Presets words, the
 * empty line while none stand, and a field with an add button for
 * another; a speed outside 0.1 to 10.0 names its error under the
 * field and saves nothing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TubeSpeedPresetEditor() {
    val presets = TubeSettingsStore.customSpeedPresetList()
    var input by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    fun add() {
        val speed = TubeSettingsStore.parseSpeedInput(input)
        if (speed == null) {
            invalid = true
        } else {
            TubeSettingsStore.addCustomSpeedPreset(speed)
            input = ""
            invalid = false
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Speed Presets",
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (presets.isEmpty()) {
            Text(
                text = "No presets added. Add one below.",
                color = MhTextSecondary,
                fontSize = 14.sp,
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { speed ->
                    InputChip(
                        selected = false,
                        onClick = {
                            TubeSettingsStore.removeCustomSpeedPreset(speed)
                        },
                        label = {
                            Text(TubeSettingsStore.speedLabel(speed))
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remove",
                                modifier = Modifier.size(
                                    InputChipDefaults.IconSize,
                                ),
                            )
                        },
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    invalid = false
                },
                placeholder = { Text("e.g. 1.35") },
                isError = invalid,
                supportingText = if (invalid) {
                    { Text("Enter a valid speed between 0.1 and 10.0") }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { add() }),
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(
                onClick = { add() },
                enabled = input.isNotBlank(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add preset")
            }
        }
    }
}

/** One index row: its search words, and the card row in its group shape. */
private class TubeSettingsIndexRow(
    val keywords: String,
    val content: @Composable (Shape) -> Unit,
)

/** Flow's segmented group shape: outer rows carry the big corners. */
private fun tubeSettingsGroupShape(index: Int, count: Int): Shape {
    val outer = 16.dp
    val inner = 4.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

/**
 * One settings-home group like Flow's: red header, card rows with a
 * small gap, an optional footnote. Rows the search words leave out
 * take the header with them when none are left.
 */
@Composable
private fun TubeSettingsIndexGroup(
    header: String,
    query: String,
    rows: List<TubeSettingsIndexRow>,
    footer: String? = null,
) {
    val words = query.trim().lowercase()
    val shown = if (words.isBlank()) {
        rows
    } else {
        rows.filter { row ->
            words.split(" ").all { it.isBlank() || it in row.keywords }
        }
    }
    if (shown.isEmpty()) return
    Text(
        text = header,
        color = MhTubeAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 32.dp, end = 16.dp, top = 26.dp, bottom = 4.dp),
    )
    Column(
        Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        shown.forEachIndexed { index, row ->
            row.content(tubeSettingsGroupShape(index, shown.size))
        }
    }
    if (footer != null && words.isBlank()) {
        Text(
            text = footer,
            color = MhTextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(start = 32.dp, end = 16.dp, top = 6.dp),
        )
    }
}

/** A card row that opens a page: icon, title, one line, chevron. */
@Composable
private fun TubeSettingsCardNavRow(
    title: String,
    body: String,
    icon: ImageVector,
    shape: Shape,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MhCard)
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            )
            Text(
                text = body,
                color = MhTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** A card row whose whole width toggles its switch, like Flow's. */
@Composable
private fun TubeSettingsCardSwitchRow(
    title: String,
    body: String,
    icon: ImageVector,
    shape: Shape,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MhCard)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier
                .size(22.dp)
                .alpha(if (enabled) 1f else 0.4f),
        )
        Spacer(Modifier.width(16.dp))
        Column(
            Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.4f),
        ) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            )
            Text(
                text = body,
                color = MhTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MhTubeAccent,
                checkedThumbColor = Color.White,
            ),
            thumbContent = {
                Icon(
                    imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

/** Flow's search pill over the settings index, filtering its rows. */
@Composable
private fun TubeSettingsSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MhCard)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "Search settings...",
                    color = MhTextSecondary,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                ),
                cursorBrush = SolidColor(MhTubeAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = MhTextSecondary,
                )
            }
        }
    }
}

/**
 * The Your taste card, Flow's shape: emblem, red label, a title and
 * one honest line. MH Tube has no persona engine, so the card says
 * what the viewer picked and opens the topics picker.
 */
@Composable
private fun TubeSettingsTasteCard(onTap: () -> Unit) {
    val topics = TubeTopics.inOrder(TubeOnboardingStore.topics)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MhCard)
            .clickable { onTap() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(tasteEmblemShape())
                .background(MhTubeAccent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Spa,
                contentDescription = null,
                tint = MhTubeAccent,
                modifier = Modifier.size(28.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = "Your taste",
                color = MhTubeAccent,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (topics.isEmpty()) {
                    "The Initiate"
                } else {
                    topics.take(2).joinToString(" & ") { it.label }
                },
                color = MhTextPrimary,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (topics.isEmpty()) {
                    "Just getting started. Your profile is still forming."
                } else {
                    "Picked topics sit as chips on your Home feed."
                },
                color = MhTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MhTextSecondary,
        )
    }
}

/** Flow's persona emblem wears Material's 9-sided cookie shape; built
 *  with the graphics-shapes library at the same published cookie
 *  measures as the Library Recap badge, normalised to the unit square. */
private val tasteCookiePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(
        numVerticesPerRadius = 9,
        innerRadius = 0.8f,
        rounding = CornerRounding(radius = 0.5f, smoothing = 1f),
    ).normalized()
}

private fun tasteEmblemShape() = GenericShape { size, _ ->
    val path = tasteCookiePolygon.toPath()
    path.transform(
        android.graphics.Matrix().apply { setScale(size.width, size.height) },
    )
    addPath(path.asComposePath())
}

@Composable
private fun TubeSettingsSection(title: String) {
    Text(
        text = title,
        color = MhTubeAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(
            start = 32.dp, end = 16.dp, top = 26.dp, bottom = 4.dp,
        ),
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
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) MhTextPrimary else MhTextSecondary,
                fontSize = 16.sp,
            )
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
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MhTubeAccent,
                checkedThumbColor = Color.White,
            ),
            thumbContent = {
                Icon(
                    imageVector = if (checked) {
                        Icons.Rounded.Check
                    } else {
                        Icons.Rounded.Close
                    },
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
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
 * current value at the end — an index row opening a sub-page, or a row
 * opening another screen (Equalizer, Sync, Your topics).
 */
/** Flow's name for one music mini-bar button. */
private fun tubeMiniBarButtonLabel(button: String): String =
    when (button) {
        "PREVIOUS" -> "Previous"
        "PLAY_PAUSE" -> "Play/Pause"
        "NEXT" -> "Next"
        "LIKE" -> "Like"
        "ADD_TO_PLAYLIST" -> "Add to playlist"
        "SHUFFLE" -> "Shuffle"
        "REPEAT" -> "Repeat"
        "QUEUE" -> "Queue"
        "LYRICS" -> "Lyrics"
        "SLEEP_TIMER" -> "Sleep timer"
        "BACK_10" -> "Back 10 seconds"
        "FORWARD_10" -> "Forward 10 seconds"
        "CLOSE" -> "Close"
        else -> button
    }

private fun tubeMiniBarButtonIcon(button: String) =
    when (button) {
        "PREVIOUS" -> Icons.Rounded.SkipPrevious
        "NEXT" -> Icons.Rounded.SkipNext
        "LIKE" -> Icons.Rounded.FavoriteBorder
        "ADD_TO_PLAYLIST" -> Icons.AutoMirrored.Rounded.PlaylistAdd
        "SHUFFLE" -> Icons.Rounded.Shuffle
        "REPEAT" -> Icons.Rounded.Repeat
        "QUEUE" -> Icons.AutoMirrored.Rounded.QueueMusic
        "LYRICS" -> Icons.Rounded.Lyrics
        "SLEEP_TIMER" -> Icons.Rounded.Bedtime
        "BACK_10" -> Icons.Rounded.Replay10
        "FORWARD_10" -> Icons.Rounded.Forward10
        "CLOSE" -> Icons.Rounded.Close
        else -> Icons.Rounded.Pause
    }

/**
 * The music mini player's buttons, as Flow stands the sheet: a
 * preview bar at the top, the ones in use dragged into order by
 * their handle, the rest switched on below, up to three. Measures
 * are Flow's (preview 64dp tall, 32dp corner, 44dp cover, 40dp
 * button circles, rows 12dp corner with 12/10 padding, 2dp gaps,
 * 12dp spacer, header 16dp sides and 6dp below, divider at 0.2);
 * colours are the brand's. Own code.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeMiniButtonsDialog(
    chosen: List<String>,
    onChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // Filled at once, as Flow does, so rows do not sit above the
    // one the list anchors on.
    val order = remember {
        mutableStateListOf<String>().apply { addAll(chosen) }
    }
    LaunchedEffect(chosen) {
        if (order.toList() != chosen) {
            order.clear()
            order.addAll(chosen)
        }
    }
    val listState = rememberLazyListState()
    val reorderState =
        rememberReorderableLazyListState(
            listState,
        ) { from, to ->
            val fromIndex = order.indexOfFirst {
                "on:$it" == from.key
            }
            val toIndex = order.indexOfFirst { "on:$it" == to.key }
            if (fromIndex >= 0 && toIndex >= 0) {
                order.add(toIndex, order.removeAt(fromIndex))
                haptics.performHapticFeedback(
                    HapticFeedbackType.SegmentFrequentTick,
                )
            }
        }
    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (!reorderState.isAnyItemDragging &&
            order.toList() != chosen
        ) {
            onChange(order.toList())
        }
    }
    val unused = TubeSettingsStore.MINI_BAR_BUTTONS
        .filter { it !in order }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
        ),
        containerColor = MhCard,
    ) {
        // Flow's sheet header: title, subtitle, close, divider.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Buttons",
                    color = MhTextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Up to three, in the order you set; " +
                        "wide screens add Previous",
                    color = MhTextSecondary,
                    fontSize = 11.sp,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = MhTextPrimary,
                )
            }
        }
        HorizontalDivider(
            color = MhTextSecondary.copy(alpha = 0.2f),
        )
        // The bar as it will look.
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(MhBg)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MhTubeAccent),
            )
            Box(Modifier.weight(1f)) {
                if (order.isEmpty()) {
                    Text(
                        "No buttons",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
            order.forEach { button ->
                val filled = button == "PLAY_PAUSE"
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MhTubeAccent else MhBg,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tubeMiniBarButtonIcon(button),
                        contentDescription =
                            tubeMiniBarButtonLabel(button),
                        tint = if (filled) {
                            Color.White
                        } else {
                            MhTextSecondary
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = WindowInsets.navigationBars
                    .asPaddingValues()
                    .calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(order.toList(), key = { "on:$it" }) { button ->
                ReorderableItem(
                    reorderState,
                    key = "on:$button",
                ) {
                    TubeMiniButtonRow(
                        button = button,
                        checked = true,
                        enabled = true,
                        onCheckedChange = {
                            onChange(order.toList() - button)
                        },
                        handle = Modifier.draggableHandle(),
                    )
                }
            }
            item(key = "spacer") { Spacer(Modifier.height(12.dp)) }
            items(unused, key = { "off:$it" }) { button ->
                TubeMiniButtonRow(
                    button = button,
                    checked = false,
                    enabled = order.size <
                        TubeSettingsStore.MAX_MINI_BAR_BUTTONS,
                    onCheckedChange = {
                        onChange(order.toList() + button)
                    },
                    handle = null,
                )
            }
        }
    }
}

/** One row of the mini-bar buttons sheet, Flow's row measures. */
@Composable
private fun TubeMiniButtonRow(
    button: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    handle: Modifier?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MhBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (handle != null) {
            Icon(
                Icons.Rounded.DragIndicator,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = handle,
            )
        }
        Icon(
            tubeMiniBarButtonIcon(button),
            contentDescription = null,
            tint = MhTextSecondary,
        )
        Text(
            tubeMiniBarButtonLabel(button),
            color = if (enabled || checked) {
                MhTextPrimary
            } else {
                MhTextSecondary
            },
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        // Flow's switch: check on the thumb when on, cross when off.
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            thumbContent = {
                Icon(
                    if (checked) {
                        Icons.Rounded.Check
                    } else {
                        Icons.Rounded.Close
                    },
                    contentDescription = null,
                    modifier = Modifier.size(
                        SwitchDefaults.IconSize,
                    ),
                )
            },
        )
    }
}

@Composable
private fun TubeSettingsNavRow(
    title: String,
    body: String,
    onTap: () -> Unit,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onTap() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) MhTextPrimary else MhTextSecondary,
                fontSize = 16.sp,
            )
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

/**
 * Picking a SponsorBlock category colour, as Flow stands it: the
 * preset circles, a custom colour by hex or hue/saturation/
 * brightness, and Reset to default. Own code.
 */
@Composable
private fun TubeSponsorColourDialog(
    category: String,
    onDismiss: () -> Unit,
) {
    val current = TubeSettingsStore.sponsorCategoryColors[category]
    var pickingCustom by rememberSaveable(category) {
        mutableStateOf(false)
    }
    if (pickingCustom) {
        TubeCustomColourDialog(
            title = TubeSponsorBlock.label(category),
            initialArgb = current
                ?: TubeSponsorBlock.defaultColorArgb(category),
            onDismiss = { pickingCustom = false },
            onApply = { argb ->
                TubeSettingsStore.setSponsorCategoryColor(
                    category, argb,
                )
                onDismiss()
            },
        )
        return
    }
    val custom = current?.takeIf {
        it !in TubeSponsorBlock.colorPresets
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                "Segment Highlight Color",
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TubeSponsorBlock.colorPresets.forEach { preset ->
                        val colour = Color(preset)
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    TubeSettingsStore
                                        .setSponsorCategoryColor(
                                            category, preset,
                                        )
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colour)
                                    .border(
                                        1.dp, MhTextDim, CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (preset == current) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = if (
                                            colour.luminance() > 0.5f
                                        ) {
                                            Color.Black
                                        } else {
                                            Color.White
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { pickingCustom = true }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (custom != null) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(custom))
                                .border(1.dp, MhTextDim, CircleShape),
                        )
                    } else {
                        Icon(
                            Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MhTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (custom != null) {
                            "Custom color: " +
                                "#%06X".format(custom and 0xFFFFFF)
                        } else {
                            "Custom color"
                        },
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    TubeSettingsStore.setSponsorCategoryColor(
                        category, null,
                    )
                    onDismiss()
                },
            ) {
                Text("Reset to default", color = MhTextPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** A colour dialled in by hex, hue, saturation and brightness. */
@Composable
private fun TubeCustomColourDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also {
            android.graphics.Color.colorToHSV(initialArgb, it)
        }
    }
    var hue by remember(initialArgb) {
        mutableFloatStateOf(initialHsv[0])
    }
    var saturation by remember(initialArgb) {
        mutableFloatStateOf(initialHsv[1])
    }
    var brightness by remember(initialArgb) {
        mutableFloatStateOf(initialHsv[2])
    }
    val argb = android.graphics.Color.HSVToColor(
        floatArrayOf(
            hue.coerceIn(0f, 360f),
            saturation.coerceIn(0f, 1f),
            brightness.coerceIn(0f, 1f),
        ),
    )
    var hexInput by remember(initialArgb) {
        mutableStateOf("#%06X".format(initialArgb and 0xFFFFFF))
    }
    val hexValid = tubeParseHexColour(hexInput) != null
    fun syncHex() {
        hexInput = "#%06X".format(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    hue.coerceIn(0f, 360f),
                    saturation.coerceIn(0f, 1f),
                    brightness.coerceIn(0f, 1f),
                ),
            ) and 0xFFFFFF,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                title,
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val preview = Color(argb)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(preview)
                        .border(
                            1.dp, MhTextDim, RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "#%06X".format(argb and 0xFFFFFF),
                        color = if (preview.luminance() > 0.5f) {
                            Color.Black
                        } else {
                            Color.White
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val kept = raw.filter {
                            it == '#' || it in '0'..'9' ||
                                it in 'a'..'f' || it in 'A'..'F'
                        }.take(9)
                        hexInput = kept
                        tubeParseHexColour(kept)?.let { parsed ->
                            val hsv = FloatArray(3).also {
                                android.graphics.Color
                                    .colorToHSV(parsed, it)
                            }
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                        }
                    },
                    label = { Text("Hex colour") },
                    supportingText = {
                        Text("Hex format: #RRGGBB")
                    },
                    isError = !hexValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Hue", color = MhTextSecondary, fontSize = 12.sp,
                )
                Slider(
                    value = hue,
                    onValueChange = { hue = it; syncHex() },
                    valueRange = 0f..360f,
                )
                Text(
                    "Saturation",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                )
                Slider(
                    value = saturation,
                    onValueChange = { saturation = it; syncHex() },
                    valueRange = 0f..1f,
                )
                Text(
                    "Brightness",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                )
                Slider(
                    value = brightness,
                    onValueChange = { brightness = it; syncHex() },
                    valueRange = 0f..1f,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(argb) },
                enabled = hexValid,
            ) {
                Text("Apply", color = MhTextPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** #RRGGBB (or #AARRGGBB read opaque) to an ARGB int, else null. */
/** One hidden channel/artist row with its way back (Flow). */
@Composable
private fun AiHiddenRow(name: String, onShow: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            color = MhTextPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onShow) {
            Text("Show", color = MhTextPrimary)
        }
    }
}

private fun aiCountText(count: Int, noun: String): String =
    java.text.NumberFormat.getIntegerInstance().format(count) +
        " " + noun + if (count == 1) "" else "s"

/** "38 channels and 12 artists since 29 Nov" (Flow's row). */
private fun aiHiddenSummary(
    tick: Int,
    channelsOn: Boolean,
    musicOn: Boolean,
): String {
    if (tick < 0) return ""
    val since = TubeAiList.hiddenSinceMs
    if (since == 0L) return "Nothing hidden yet"
    val channels = TubeAiList.hiddenChannels.size
    val artists = TubeAiList.hiddenArtists.size
    val withChannels = channelsOn && (channels > 0 || !musicOn)
    val withArtists = musicOn && (artists > 0 || !withChannels)
    val date = aiShortDate(since)
    return when {
        withChannels && withArtists ->
            aiCountText(channels, "channel") + " and " +
                aiCountText(artists, "artist") +
                " since " + date
        withChannels ->
            aiCountText(channels, "channel") + " since " + date
        else ->
            aiCountText(artists, "artist") + " since " + date
    }
}

/** Day and month, with the year only when it is not this year. */
private fun aiShortDate(epochMs: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val date = java.time.Instant.ofEpochMilli(epochMs)
        .atZone(zone).toLocalDate()
    val pattern = if (
        date.year == java.time.LocalDate.now(zone).year
    ) {
        "d MMM"
    } else {
        "d MMM yyyy"
    }
    return date.format(
        java.time.format.DateTimeFormatter.ofPattern(
            pattern, java.util.Locale.getDefault(),
        ),
    )
}

private fun tubeParseHexColour(input: String): Int? {
    val body = input.trim().removePrefix("#")
    val full = when (body.length) {
        6 -> "FF" + body
        8 -> body
        else -> return null
    }
    val value = full.toLongOrNull(16) ?: return null
    return (value or 0xFF000000L).toInt()
}

