package dev.sourovstore.moviehouse.ui.mode
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.filled.Home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Icon

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.TubeWidgetDestination
import dev.sourovstore.moviehouse.widget.TubeWidgetNav
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE SHELL (owner, 2026-12-10 — queue step 3)
 * =============================================================================
 * The mode's own home scaffold: its own top bar (logo mark + "MH Tube", categories,
 * search, notifications, settings, mode switch) and its own bottom navigation in Flow's arrangement — Home,
 * Shorts, Music, Subscriptions (labelled "Subs", as Flow labels it), Library, in that order (Flow:
 * visibleFlowTabs, default order 0–4; Subscriptions and Library cannot be
 * hidden there). Settings can hide the Shorts and Music tabs and choose
 * whether labels always show, show on the picked tab only, or never show;
 * Home, Subscriptions and Library always stay, and every default is the
 * full bar with labels this shell always had. Search is NOT a bar tab: like Flow, it is a page over the
 * tab it was opened from, reached from the top bar, and tapping any bar tab
 * closes it again.
 *
 * Deliberately NOT the MovieHouse floating pill: Flow's bar is a full-width
 * Material 3 NavigationBar, and the design note says entering MH Tube must
 * feel like opening a separate app — so the shell uses that bar, in the
 * Tube's own blue accent, on the shared dark page.
 *
 * Every tab is a real screen now: the innertube client (queue step 4)
 * fills Home, Search, the Shorts reel, the Subscriptions tab and the
 * Music home (step 5); the Library tab reads the local history and like
 * stores (step 5). The empty-state branches of [TubeTab.emptyTitle] /
 * [emptyBody] below are now unused — every tab shows its own states —
 * and stay only so the wording is not lost while those states settle.
 *
 * Back inside the shell never leaves the mode by accident: it closes Search,
 * then returns to the Home tab, and only on the Home tab does it step out to
 * the mode picker (MainActivity's [onSwitchMode]). The picked tab (stored as
 * its ordinal, a plain Int the saver handles for sure) and the open Search
 * page survive rotation via rememberSaveable.
 *
 * Player design untouched; app UI English-only, no emojis; our own code only —
 * Flow's arrangement was measured from their repo, nothing copied from it.
 *
 * In the floating window (Shorts PiP, 2026-12-11) the shell draws no
 * bars at all: the window is the short's picture alone, and a top bar
 * and bottom bar shrunk into two inches would cover it. The tab under
 * the window is untouched, so expanding returns to the same reel.
 */
enum class TubeTab { HOME, SHORTS, MUSIC, SUBSCRIPTIONS, LIBRARY }

private fun TubeTab.label(): String = when (this) {
    TubeTab.HOME -> "Home"
    TubeTab.SHORTS -> "Shorts"
    TubeTab.MUSIC -> "Music"
    // Flow's bar says "Subs", not "Subscriptions" (paired screenshot,
    // 2026-12-11). The full name stays where there is room for it: the
    // screen-reader description below and the Settings prose.
    TubeTab.SUBSCRIPTIONS -> "Subs"
    TubeTab.LIBRARY -> "Library"
}

/** What a screen reader calls the tab — the full name, never the short label. */
private fun TubeTab.description(): String = when (this) {
    TubeTab.SUBSCRIPTIONS -> "Subscriptions"
    else -> label()
}

private fun TubeTab.emptyTitle(): String = when (this) {
    TubeTab.HOME -> "Your feed is not here yet"
    TubeTab.SHORTS -> "No Shorts yet"
    TubeTab.MUSIC -> "No music yet"
    TubeTab.SUBSCRIPTIONS -> "No subscriptions yet"
    TubeTab.LIBRARY -> "Your library is empty"
}

private fun TubeTab.emptyBody(): String = when (this) {
    TubeTab.HOME -> "The home feed loads once the video feed connects in the next build step."
    TubeTab.SHORTS -> "Short vertical videos will live here once the video feed connects."
    TubeTab.MUSIC -> "Songs, artists and albums will live here once the music feed connects."
    TubeTab.SUBSCRIPTIONS -> "Channels you follow will appear here once the video feed signs in."
    TubeTab.LIBRARY -> "History, playlists and downloads will live here once the video feed connects."
}


/** The bell with its unread count, as the root bars carry it. */
@Composable
internal fun TubeNotificationsButton(onClick: () -> Unit) {
    Box {
        IconButton(onClick = onClick) {
            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
        }
        val unread = TubeNotificationStore.unreadCount
        if (unread > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .clip(CircleShape)
                    .background(MhRed)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unread > 9) "9+" else unread.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The viewer's avatar ending a root bar; its menu carries the doors
 * Flow does not need here — Categories and the way back to
 * MovieHouse.
 */
@Composable
internal fun TubeProfileAvatar(
    onOpenCategories: () -> Unit,
    onSwitchMode: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFF7A1620))
                .clickable { menuOpen = true }
                .semantics { contentDescription = "Profile menu" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "M",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.background(MhSurface),
        ) {
            DropdownMenuItem(
                text = { Text("Categories", color = MhTextPrimary, fontSize = 14.sp) },
                onClick = {
                    menuOpen = false
                    onOpenCategories()
                },
            )
            DropdownMenuItem(
                text = { Text("Switch to MovieHouse", color = MhTextPrimary, fontSize = 14.sp) },
                onClick = {
                    menuOpen = false
                    onSwitchMode()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MhTubeShellScreen(
    topInset: Dp,
    onSwitchMode: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
    onExpandMini: (videoId: String, title: String, positionMs: Long,
        playedSeconds: Long) -> Unit = { id, title, _, _ -> onOpenVideo(id, title) },
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
    onOpenPost: (postId: String) -> Unit = {},
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenRecognition: () -> Unit = {},
    onOpenMusicMoods: () -> Unit = {},
    onOpenMusicSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
) {
    // The tab as an ordinal: a plain Int the saver handles for sure.
    var tabIndex by rememberSaveable { mutableIntStateOf(TubeTab.HOME.ordinal) }
    val tab = TubeTab.entries[tabIndex]
    // Tapping the tab already showing is a reselect (Flow's rule): the
    // tick tells that tab's screen to go back to its top (and refresh
    // where Flow refreshes). Search is a page here, not a tab, so it
    // has no reselect.
    var reselectTick by remember { mutableIntStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    // A music link opened the Music tab even when the viewer hid it
    // in Settings: the tab stands while they are on it, and leaving
    // it hands the bar back to their own shape.
    var musicLinkOpen by rememberSaveable { mutableStateOf(false) }
    // The same for the watch page's Shorts-player suggestion.
    var shortsLinkOpen by rememberSaveable { mutableStateOf(false) }

    // The bar the viewer shaped in Settings: Shorts and Music can be
    // hidden, Home/Subscriptions/Library cannot (Flow's rule). A tab
    // hidden while it was showing falls back to Home, never to a dead end.
    val visibleTabs = TubeTab.entries.filter { entry ->
        when (entry) {
            TubeTab.SHORTS -> TubeSettingsStore.effectiveShortsTab || shortsLinkOpen
            TubeTab.MUSIC -> TubeSettingsStore.showMusicTab || musicLinkOpen
            else -> true
        }
    }
    LaunchedEffect(visibleTabs) {
        if (tab !in visibleTabs) tabIndex = TubeTab.HOME.ordinal
    }

    // The watch page's Shorts-player suggestion was accepted: stand
    // on the reel at that video (TubeShortsMemory.requestOpen has
    // already placed it), tab hidden or not.
    // A description hashtag asked for a search (Flow's openSearch):
    // stand on Search; the page itself runs the words.
    LaunchedEffect(TubeSearchMemory.pendingQuery) {
        if (TubeSearchMemory.pendingQuery != null) searchOpen = true
    }

    LaunchedEffect(TubeShortsMemory.pendingTabOpen) {
        if (!TubeShortsMemory.pendingTabOpen) return@LaunchedEffect
        TubeShortsMemory.pendingTabOpen = false
        searchOpen = false
        shortsLinkOpen = true
        tabIndex = TubeTab.SHORTS.ordinal
    }

    // A home-screen widget tap asked for a tab (or Search): apply it once and
    // clear it, whether the shell was already showing or the tap brought it
    // forward (see widget/MhTubeWidgets).
    LaunchedEffect(TubeWidgetNav.shellRequest) {
        val want = TubeWidgetNav.shellRequest ?: return@LaunchedEffect
        TubeWidgetNav.shellRequest = null
        when (want) {
            TubeWidgetDestination.SEARCH -> searchOpen = true
            // A widget tap for a tab the viewer hid lands on Home — the
            // hidden tab is never rendered (see visibleTabs above).
            TubeWidgetDestination.SHORTS -> {
                searchOpen = false
                tabIndex = if (TubeSettingsStore.effectiveShortsTab) {
                    TubeTab.SHORTS.ordinal
                } else {
                    TubeTab.HOME.ordinal
                }
            }
            TubeWidgetDestination.MUSIC -> {
                searchOpen = false
                tabIndex = if (TubeSettingsStore.showMusicTab) {
                    TubeTab.MUSIC.ordinal
                } else {
                    TubeTab.HOME.ordinal
                }
            }
            TubeWidgetDestination.SUBSCRIPTIONS -> {
                searchOpen = false; tabIndex = TubeTab.SUBSCRIPTIONS.ordinal
            }
            TubeWidgetDestination.LIBRARY -> { searchOpen = false; tabIndex = TubeTab.LIBRARY.ordinal }
            else -> { searchOpen = false; tabIndex = TubeTab.HOME.ordinal }
        }
    }

    // A Short tapped in Home or Search opens the reel at that video
    // (2026-12-11), not the watch page; every other video opens the
    // watch page as before. When the viewer hid the Shorts tab in
    // Settings the tap keeps the watch page — hiding Shorts is their
    // choice and a feed row must not override it. Subscriptions and
    // Library rows are unchanged: this door is Home/Search only.
    val shellContext = LocalContext.current
    fun openVideoClosingMini(videoId: String, title: String) {
        TubeVideoMiniSession.close(shellContext)
        onOpenVideo(videoId, title)
    }

    fun openHomeOrSearchVideo(video: TubeVideo) {
        if (
            video.isShort && TubeSettingsStore.effectiveShortsTab &&
            !TubeSettingsStore.effectiveDisableShortsPlayer
        ) {
            TubeShortsMemory.requestOpen(video)
            searchOpen = false
            tabIndex = TubeTab.SHORTS.ordinal
        } else {
            openVideoClosingMini(video.videoId, video.title)
        }
    }

    // Back closes Search, then returns to Home, and only on Home steps out of
    // the mode to the picker — the shell's own handler wins over MainActivity's
    // global one while the shell is showing.
    BackHandler {
        when {
            searchOpen -> searchOpen = false
            tab != TubeTab.HOME -> tabIndex = TubeTab.HOME.ordinal
            else -> onSwitchMode()
        }
    }

    // This activity is the floating window (a Short floated on Home):
    // no bars in there, the picture is the whole window.
    val inPip = Pip.activeFor(LocalContext.current as? Activity)
    var profileMenuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top bar: the mode's own identity, then search and the way out.
        // (Mode switching moves into the profile in queue step 6; until then
        // this button is the only way back to MovieHouse besides Back.)
        // Search carries its own top bar (Flow's SearchTopBar); the
        // shell identity bar stands aside while it is open - the
        // 8dc65731 tour shot showed both bars stacked. Shorts is the
        // same in Flow: only the "Shorts" title rests on the reel
        // (ShortsTopBar), no app bar above it. Music carries its own
        // header with its own search mark, so the shell bar only
        // duplicated it (b54a9b19 tour photos).
        if (!inPip && !searchOpen && tab != TubeTab.SHORTS && tab != TubeTab.MUSIC) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = topInset)
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Flow's root bars: Home carries the logo and
                // wordmark, Subscriptions and Library carry their
                // own title (titleLarge bold in Flow).
                if (tab != TubeTab.HOME) {
                    Text(
                        text = if (tab == TubeTab.SUBSCRIPTIONS) {
                            "Subscriptions"
                        } else {
                            "Library"
                        },
                        color = MhTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                // Flow's hint in Settings: long-press the logo or
                // name on Home to switch Deep Flow.
                if (tab == TubeTab.HOME) Row(
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            val next = !TubeSettingsStore.deepFlowActive
                            TubeSettingsStore.setDeepFlow(next)
                            android.widget.Toast.makeText(
                                shellContext,
                                if (next) "Deep Flow on" else "Deep Flow off",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(30.dp)) { MhTubeLogoMark(modifier = Modifier.fillMaxSize()) }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "MH Tube",
                        color = MhTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (tab == TubeTab.SUBSCRIPTIONS) {
                    // Flow's view toggle: full-width cards, or
                    // thumbnail-left rows (rows are the default).
                    IconButton(onClick = {
                        TubeSettingsStore.setSubsFullWidthView(
                            !TubeSettingsStore.subsFullWidthView,
                        )
                    }) {
                        Icon(
                            imageVector = if (
                                TubeSettingsStore.subsFullWidthView
                            ) {
                                Icons.Rounded.ViewList
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = "Toggle view mode",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                if (tab != TubeTab.LIBRARY) {
                    IconButton(onClick = { searchOpen = true }) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
                    }
                }
                // The bell opens Notifications (queue step 5, fifteenth screen):
                // new uploads from the followed channels, grouped by channel.
                // Its number is the unread count from the notifications store —
                // it clears when that screen finishes a refresh, so it is only
                // ever the uploads found since the viewer last looked.
                Box {
                    IconButton(onClick = onOpenNotifications) {
                        Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
                    }
                    val unread = TubeNotificationStore.unreadCount
                    if (unread > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                                .clip(CircleShape)
                                .background(MhRed)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unread > 9) "9+" else unread.toString(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                // The gear opens the mode's own settings (queue step 5,
                // settings screen); the switch steps out to the picker.
                // The crowded Subscriptions bar drops the gear and its
                // avatar menu holds Settings instead (Flow's rule).
                if (tab != TubeTab.SUBSCRIPTIONS) {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
                    }
                }
                // Flow's arrangement ends the bar with the viewer's avatar;
                // ours carries the two doors Flow does not need here —
                // Categories and the way back to MovieHouse.
                Box {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF7A1620))
                            .clickable { profileMenuOpen = true }
                            .semantics { contentDescription = "Profile menu" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "M",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    DropdownMenu(
                        expanded = profileMenuOpen,
                        onDismissRequest = { profileMenuOpen = false },
                        modifier = Modifier.background(MhSurface),
                    ) {
                        if (tab == TubeTab.SUBSCRIPTIONS) {
                            DropdownMenuItem(
                                text = { Text("Settings", color = MhTextPrimary, fontSize = 14.sp) },
                                onClick = {
                                    profileMenuOpen = false
                                    onOpenSettings()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Categories", color = MhTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                profileMenuOpen = false
                                onOpenCategories()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Switch to MovieHouse", color = MhTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                profileMenuOpen = false
                                onSwitchMode()
                            },
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (searchOpen) {
                // Search is a page over the current tab (step 5, third screen);
                // a tap on a video row opens the watch page (a Short opens
                // the reel at that video), a tap on a channel row opens the
                // channel screen (fourth screen), Back closes it.
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    TubeSearchScreen(
                        onOpenVideo = { video -> openHomeOrSearchVideo(video) },
                        onOpenChannel = { channel -> onOpenChannel(channel.channelId, channel.name) },
                        onOpenPlaylist = { playlist -> onOpenPlaylist(playlist.playlistId, playlist.title) },
                        onOpenPost = onOpenPost,
                        onOpenMusicArtist = { id, name -> onOpenMusicArtist(id, name) },
                        onOpenMusicAlbum = { id, title -> onOpenMusicAlbum(id, title) },
                        onOpenMusicSong = { videoId, playlistId ->
                            TubeMusicMemory.pendingSong = videoId to playlistId
                            musicLinkOpen = true
                            searchOpen = false
                            tabIndex = TubeTab.MUSIC.ordinal
                        },
                        onOpenLocalPlaylist = { id, name ->
                            searchOpen = false
                            onOpenLocalPlaylist(id, name)
                        },
                        onOpenLikedMusic = {
                            TubeMusicMemory.pendingLikedMusic = true
                            musicLinkOpen = true
                            searchOpen = false
                            tabIndex = TubeTab.MUSIC.ordinal
                        },
                        onBack = { searchOpen = false },
                    )
                }
            } else if (tab == TubeTab.HOME) {
                // The Home tab renders its real feed (step 5, first screen);
                // a tap on a video row opens the watch page (second screen;
                // a Short opens the reel at that video), a tap on a channel
                // row opens the channel screen (fourth).
                TubeHomeFeed(
                    reselectTick = reselectTick,
                    onOpenVideo = { video -> openHomeOrSearchVideo(video) },
                    onOpenChannel = { channel -> onOpenChannel(channel.channelId, channel.name) },
                    onOpenPlaylist = { playlist -> onOpenPlaylist(playlist.playlistId, playlist.title) },
                )
            } else if (tab == TubeTab.SHORTS) {
                // The Shorts tab renders its real reel (step 5, sixth
                // screen); a tap on the channel name opens the channel
                // screen.
                TubeShortsScreen(
                    onOpenChannel = { channelId, name -> onOpenChannel(channelId, name) },
                    onOpenVideo = { videoId, title -> onOpenVideo(videoId, title) },
                )
            } else if (tab == TubeTab.MUSIC) {
                // The Music tab renders its real home (step 5, tenth
                // screen): YouTube Music shelves as WEB_REMIX, songs
                // playing audio-only in the mini player bar. An artist or
                // album name in a song row opens that page (eleventh
                // screen). No tab shows an empty state any more.
                TubeMusicScreen(
                    reselectTick = reselectTick,
                    onOpenArtist = { id, name -> onOpenMusicArtist(id, name) },
                    onOpenAlbum = { id, title -> onOpenMusicAlbum(id, title) },
                    onOpenRecognition = onOpenRecognition,
                    onOpenMoods = onOpenMusicMoods,
                    onOpenNotifications = onOpenNotifications,
                    onOpenSettings = onOpenSettings,
                    onOpenCategories = onOpenCategories,
                    onSwitchMode = onSwitchMode,
                    onOpenPlaylist = { id, title -> onOpenPlaylist(id, title) },
                    onOpenSeeAll = onOpenMusicSeeAll,
                    onOpenVideo = { videoId, title ->
                        openVideoClosingMini(videoId, title)
                    },
                )
            } else if (tab == TubeTab.SUBSCRIPTIONS) {
                // The Subscriptions tab renders its real feed (step 5,
                // seventh screen): the followed channels and their latest
                // videos. A video tap opens the watch page; a channel tap
                // opens the channel screen.
                TubeSubscriptionsScreen(
                    reselectTick = reselectTick,
                    onOpenVideo = { video ->
                        openVideoClosingMini(video.videoId, video.title)
                    },
                    onOpenChannel = { channel -> onOpenChannel(channel.channelId, channel.name) },
                    onOpenPost = onOpenPost,
                    onOpenPlaylist = { id, title -> onOpenPlaylist(id, title) },
                )
            } else if (tab == TubeTab.LIBRARY) {
                // The Library tab renders its real screen (step 5, eighth
                // screen): watch history, liked Shorts, the viewer's own
                // local playlists (playlist screen), notes (notes screen),
                // recap (recap screen), and an honest empty state for
                // downloads. A video tap opens the watch page; a playlist
                // tap opens the local list's detail screen; a notes tap
                // opens the Notes screen; a recap tap opens the Recap screen.
                TubeLibraryScreen(
                    reselectTick = reselectTick,
                    onOpenVideo = { video ->
                        openVideoClosingMini(video.videoId, video.title)
                    },
                    onOpenLocalPlaylist = { id, name -> onOpenLocalPlaylist(id, name) },
                    onOpenNotes = onOpenNotes,
                    onOpenSettings = onOpenSettings,
                    onOpenRecap = onOpenRecap,
                    onOpenMusicArtist = { id, name -> onOpenMusicArtist(id, name) },
                    onOpenMusicAlbum = { id, title -> onOpenMusicAlbum(id, title) },
                    onOpenPlaylist = { id, title -> onOpenPlaylist(id, title) },
                )
            } else {
                TubeEmptyState(
                    icon = { tint -> TubeTabIcon(tab, tint, selected = false, size = 48.dp) },
                    title = tab.emptyTitle(),
                    body = tab.emptyBody(),
                )
            }
            // The collapsed video floats over the tabs (Flow's mini
            // player); a tap opens its watch page at the place reached.
            val miniSession = TubeVideoMiniSession.session
            if (miniSession != null && !inPip) {
                TubeVideoMiniPlayer(
                    session = miniSession,
                    onExpand = onExpandMini,
                )
            }
        }

        // Flow's arrangement: a full-width bar; labels follow the viewer's
        // Settings pick (always by default, as this bar always was). The bar
        // pads itself above the system navigation bar (NavigationBar's own
        // window insets), so no manual bottom inset is added here.
        if (!inPip && !searchOpen) {
            NavigationBar(containerColor = MhBg) {
                visibleTabs.forEach { entry ->
                    val selected = !searchOpen && tab == entry
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (!searchOpen && tab == entry) {
                                reselectTick++
                            } else {
                                searchOpen = false
                                if (entry != TubeTab.MUSIC) musicLinkOpen = false
                                if (entry != TubeTab.SHORTS) shortsLinkOpen = false
                                tabIndex = entry.ordinal
                            }
                        },
                        icon = {
                            TubeTabIcon(entry, if (selected) Color.White else MhTextSecondary, selected, 24.dp)
                        },
                        label = if (TubeSettingsStore.navLabels ==
                            TubeSettingsStore.NAV_LABELS_NEVER
                        ) {
                            null
                        } else {
                            {
                                Text(
                                    text = entry.label(),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                )
                            }
                        },
                        alwaysShowLabel = TubeSettingsStore.navLabels ==
                            TubeSettingsStore.NAV_LABELS_ALWAYS,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            unselectedIconColor = MhTextSecondary,
                            unselectedTextColor = MhTextSecondary,
                            indicatorColor = Color(0xFF3A3A3A),
                        ),
                    )
                }
            }
        }
    }
}

/** One centred empty state: the tab's own icon, a plain title, one honest line. */
@Composable
private fun TubeEmptyState(
    icon: @Composable (Color) -> Unit,
    title: String,
    body: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        icon(MhTextDim)
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The tab's icon: Material icons, Shorts carrying its own glyph as Flow's does. */
@Composable
private fun TubeTabIcon(tab: TubeTab, tint: Color, selected: Boolean, size: Dp) {
    if (tab == TubeTab.SHORTS) {
        // Flow's Shorts tab is the one non-Material glyph in its bar;
        // ours is our own drawn portrait frame with a play mark.
        TubeIconShorts(size = size, tint = tint, filled = selected)
        return
    }
    val icon = when (tab) {
        TubeTab.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        TubeTab.SHORTS -> error("Shorts glyph drawn above")
        TubeTab.MUSIC -> if (selected) Icons.Filled.MusicNote else Icons.Outlined.MusicNote
        TubeTab.SUBSCRIPTIONS -> if (selected) Icons.Filled.Subscriptions else Icons.Outlined.Subscriptions
        TubeTab.LIBRARY -> if (selected) Icons.Filled.VideoLibrary else Icons.Outlined.VideoLibrary
    }
    Icon(icon, contentDescription = tab.description(), tint = tint, modifier = Modifier.size(size))
}

/**
 * The Tube's own drawn icons, in the same Canvas style as ui.common.MhIcons —
 * our own drawings, not Flow's drawable files.
 */
@Composable
private fun TubeIconShorts(size: Dp, tint: Color, filled: Boolean, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        val rect = Size(w * 0.56f, w * 0.9f)
        val topLeft = Offset(w * 0.22f, w * 0.05f)
        if (filled) {
            drawRoundRect(tint, topLeft, rect, CornerRadius(w * 0.10f, w * 0.10f))
        } else {
            drawRoundRect(tint, topLeft, rect, CornerRadius(w * 0.10f, w * 0.10f), style = Stroke(t))
        }
        val cx = w / 2f
        val cy = w / 2f
        val r = w * 0.13f
        val path = Path().apply {
            moveTo(cx - r * 0.6f, cy - r)
            lineTo(cx - r * 0.6f, cy + r)
            lineTo(cx + r, cy)
            close()
        }
        drawPath(path, if (filled) MhBg else tint)
    }

@Composable
private fun TubeIconSubscriptions(size: Dp, tint: Color, filled: Boolean, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // The stack behind: a card peeking out at the top.
        drawRoundRect(
            tint,
            Offset(w * 0.20f, w * 0.10f),
            Size(w * 0.60f, w * 0.52f),
            CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(t),
        )
        // The front card, carrying the play mark.
        val frontTop = Offset(w * 0.12f, w * 0.36f)
        val frontSize = Size(w * 0.68f, w * 0.52f)
        if (filled) {
            drawRoundRect(tint, frontTop, frontSize, CornerRadius(w * 0.08f, w * 0.08f))
        } else {
            drawRoundRect(tint, frontTop, frontSize, CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(t))
        }
        val cx = w * 0.46f
        val cy = w * 0.62f
        val r = w * 0.12f
        val path = Path().apply {
            moveTo(cx - r * 0.6f, cy - r)
            lineTo(cx - r * 0.6f, cy + r)
            lineTo(cx + r, cy)
            close()
        }
        drawPath(path, if (filled) MhBg else tint)
    }

@Composable
private fun TubeIconLibrary(size: Dp, tint: Color, filled: Boolean, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // Shelves: one frame, two shelf lines, one item standing on each shelf.
        // Filled: the frame fills and the items cut out of it in the page colour.
        if (filled) {
            drawRoundRect(
                tint,
                Offset(w * 0.08f, w * 0.08f),
                Size(w * 0.84f, w * 0.84f),
                CornerRadius(w * 0.08f, w * 0.08f),
            )
        } else {
            drawRoundRect(
                tint,
                Offset(w * 0.08f, w * 0.08f),
                Size(w * 0.84f, w * 0.84f),
                CornerRadius(w * 0.08f, w * 0.08f),
                style = Stroke(t),
            )
        }
        val lineTint = if (filled) MhBg else tint
        drawLine(lineTint, Offset(w * 0.08f, w * 0.40f), Offset(w * 0.92f, w * 0.40f), t, StrokeCap.Round)
        drawLine(lineTint, Offset(w * 0.08f, w * 0.68f), Offset(w * 0.92f, w * 0.68f), t, StrokeCap.Round)
        val item = if (filled) MhBg else tint
        drawRoundRect(item, Offset(w * 0.20f, w * 0.18f), Size(w * 0.14f, w * 0.22f), CornerRadius(w * 0.03f, w * 0.03f))
        drawRoundRect(item, Offset(w * 0.42f, w * 0.48f), Size(w * 0.14f, w * 0.20f), CornerRadius(w * 0.03f, w * 0.03f))
        drawCircle(item, radius = w * 0.07f, center = Offset(w * 0.72f, w * 0.80f))
    }

@Composable
private fun TubeIconCategories(size: Dp, tint: Color, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // A 2x2 grid of rounded squares: the Explore destinations.
        val cell = w * 0.36f
        val gap = w * 0.08f
        val r = w * 0.08f
        listOf(
            Offset(gap, gap),
            Offset(gap + cell + gap, gap),
            Offset(gap, gap + cell + gap),
            Offset(gap + cell + gap, gap + cell + gap),
        ).forEach { topLeft ->
            drawRoundRect(tint, topLeft, Size(cell, cell), CornerRadius(r, r), style = Stroke(t))
        }
    }

@Composable
private fun TubeIconSwitch(size: Dp, tint: Color, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // Two arrows passing each other: right on top, left below — mode switch.
        drawLine(tint, Offset(w * 0.14f, w * 0.32f), Offset(w * 0.78f, w * 0.32f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.62f, w * 0.20f), Offset(w * 0.80f, w * 0.32f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.62f, w * 0.44f), Offset(w * 0.80f, w * 0.32f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, w * 0.68f), Offset(w * 0.86f, w * 0.68f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.20f, w * 0.68f), Offset(w * 0.38f, w * 0.56f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.20f, w * 0.68f), Offset(w * 0.38f, w * 0.80f), t, StrokeCap.Round)
    }
