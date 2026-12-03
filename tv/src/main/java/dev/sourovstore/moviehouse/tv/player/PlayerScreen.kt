package dev.sourovstore.moviehouse.tv.player

import android.view.KeyEvent as AKey
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.IntroSkip
import dev.sourovstore.moviehouse.data.Lib
import dev.sourovstore.moviehouse.data.LocalSubs
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleColors
import dev.sourovstore.moviehouse.data.SubtitleDelays
import dev.sourovstore.moviehouse.data.SubtitlePicks
import dev.sourovstore.moviehouse.ui.player.NightWashArgb
import dev.sourovstore.moviehouse.tv.ui.Mh
import dev.sourovstore.moviehouse.tv.ui.MhButton
import dev.sourovstore.moviehouse.tv.ui.PlayRequest
import dev.sourovstore.moviehouse.tv.ui.Spinner
import dev.sourovstore.moviehouse.tv.ui.TvIcons
import dev.sourovstore.moviehouse.ui.player.rungLabel
import dev.sourovstore.moviehouse.tv.ui.focusSoon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class Menu { NONE, QUALITY, AUDIO, SUBTITLES, STYLE, PICTURE, SPEED, MORE }

/**
 * THE TV PLAYER — remote first.
 *
 *  Controls hidden:  OK = pause/play (and show controls) · Left/Right = -10 s / +10 s (held:
 *                    faster), with the seek bar and the time shown while you move ·
 *                    Up/Down = show controls · Back = leave.
 *  Controls shown:   normal focus moves between the seek bar and the buttons; they hide
 *                    after 5 s without a key. Back hides them first.
 *  Media keys (play, pause, fast-forward, rewind, next) work everywhere.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(request: PlayRequest, onExit: () -> Unit, onOpenTitle: (Card) -> Unit = {}) {
    val ctx = LocalContext.current
    val pb = remember(request) { TvPlayback(ctx.applicationContext, request) }
    DisposableEffect(pb) {
        pb.start()
        onDispose { pb.release() }
    }
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(Menu.NONE) }
    /*
     * HOME STOPS THE SOUND (owner, 2026-10-04): "TV এর Home দিয়ে বের হয়ে গেলে … সাউন্ড শোনাই
     * যাচ্ছে". Until 1.2.2 nothing here listened to the activity: the launcher came up and the film
     * kept playing underneath, sound and all (reproduced on the lab TV: launcher in front, the
     * app's AudioTrack still started). ON_STOP now pauses and saves the position; coming back
     * finds the film paused with the controls up, like the phone app (WatchActivity.onStop).
     */
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(pb, owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { pb.pause(); controls = true }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var lastKeyAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var upNextDismissed by remember(pb.season, pb.episode) { mutableStateOf(false) }
    // Seeking with the controls hidden (v1.2, owner 2026-10-01: "কতটুকু কাটলাম তা দেখায় না"):
    // the bar, the time and how far this run of presses moved stay up for a moment after the
    // last press, like every big player.
    var seekFlashAt by remember { mutableLongStateOf(0L) }
    var seekRun by remember { mutableLongStateOf(0L) }
    LaunchedEffect(seekFlashAt) {
        if (seekFlashAt == 0L) return@LaunchedEffect
        delay(1_800)
        seekFlashAt = 0L; seekRun = 0L
    }
    fun flashSeek(by: Long) { pb.seekBy(by); seekRun += by; seekFlashAt = System.currentTimeMillis() }
    // Subtitle timing (design round, 2026-12-02): the TV reads the same store the phone
    // writes — SubtitleDelays, keyed per episode — so a shift found on either screen is
    // the same shift on the other, and it survives leaving the film.
    val delayKey = remember(pb.season, pb.episode) {
        SubtitlePicks.key(request.card.type, request.card.id, pb.season, pb.episode)
    }
    var subDelayMs by remember(delayKey) { mutableLongStateOf(SubtitleDelays.get(ctx, delayKey)) }
    LaunchedEffect(subDelayMs) { SubtitleDelays.put(ctx, delayKey, subDelayMs) }
    var delayCues by remember { mutableStateOf<List<LocalSubs.TimedCue>>(emptyList()) }
    var delayCuesFor by remember { mutableIntStateOf(-1) }
    LaunchedEffect(pb.captionOn, subDelayMs) {
        if (subDelayMs == 0L || pb.captionOn < 0) { delayCues = emptyList(); delayCuesFor = -1; return@LaunchedEffect }
        val track = pb.captions.getOrNull(pb.captionOn) ?: return@LaunchedEffect
        val uri = runCatching { SubtitleCache.ensure(ctx, track) }.getOrNull() ?: return@LaunchedEffect
        val text = withContext(Dispatchers.IO) {
            runCatching { java.io.File(uri.path ?: "").readText() }.getOrNull()
        } ?: return@LaunchedEffect
        delayCues = runCatching { LocalSubs.parseVtt(text) }.getOrDefault(emptyList())
        delayCuesFor = pb.captionOn
    }
    var delayActive by remember { mutableStateOf(false) }
    LaunchedEffect(subDelayMs, delayCuesFor, pb.captionOn, delayCues) {
        delayActive = subDelayMs != 0L && delayCuesFor == pb.captionOn && pb.captionOn >= 0 && delayCues.isNotEmpty()
    }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }
    // While a shift is set, the caption file's own cues are drawn at (position - shift) —
    // the phone's mechanism exactly, from the same parser. With no shift, the player's
    // own cue feed below runs untouched, as it always has.
    LaunchedEffect(delayActive) {
        if (!delayActive) return@LaunchedEffect
        try {
            while (true) {
                val showing = LocalSubs.textAt(delayCues, pb.positionMs - subDelayMs)
                playerView?.subtitleView?.setCues(
                    if (showing.isBlank()) emptyList()
                    else dev.sourovstore.moviehouse.ui.player.CueClean.cues(
                        listOf(androidx.media3.common.text.Cue.Builder().setText(showing).build())
                    )
                )
                delay(100)
            }
        } finally {
            playerView?.subtitleView?.setCues(emptyList())
        }
    }
    var picture by remember { mutableStateOf(dev.sourovstore.moviehouse.tv.TvPrefs.picture(ctx)) }
    var rootOnly by remember { mutableStateOf(false) }
    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    // Closing a side menu puts focus back on the button that opened it.
    val menuFocus = remember { Menu.entries.associateWith { FocusRequester() } }
    var lastMenu by remember { mutableStateOf(Menu.NONE) }
    LaunchedEffect(menu) {
        if (menu != Menu.NONE) { lastMenu = menu; return@LaunchedEffect }
        if (lastMenu == Menu.NONE) return@LaunchedEffect
        controls = true
        if (!menuFocus.getValue(lastMenu).focusSoon(30)) playFocus.focusSoon()
        lastMenu = Menu.NONE
    }

    // Auto-hide.
    LaunchedEffect(controls, lastKeyAt, menu, pb.phase) {
        if (!controls || menu != Menu.NONE || pb.phase != TvPlayback.Phase.PLAYING) return@LaunchedEffect
        delay(5_000)
        controls = false
        rootFocus.focusSoon()
    }
    LaunchedEffect(controls) { if (controls) playFocus.focusSoon() else rootFocus.focusSoon() }

    // Sleep timer (design round, 2026-12-02): the TV's player screen is the only TV
    // screen, so the state lives here (the phone shares it through its host because
    // two phone screens share one player). A deadline pauses; "at the end" is spent
    // by the ENDED effect below instead of advancing or leaving.
    var sleepDeadline by remember { mutableLongStateOf(0L) }
    var sleepMins by remember { mutableIntStateOf(0) }
    var sleepAtEnd by remember { mutableStateOf(false) }
    LaunchedEffect(sleepDeadline) {
        if (sleepDeadline <= 0L) return@LaunchedEffect
        val wait = sleepDeadline - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        if (sleepDeadline > 0L) { sleepDeadline = 0L; sleepMins = 0; pb.pause() }
    }

    // Skip Intro (design round, 2026-12-02): the same core rules and the same learned
    // store ("intro_skip") the phone keeps, so an opening learned on either screen is
    // known on the other. A press arms the learner exactly as on the phone.
    var introDone by remember(pb.season, pb.episode) { mutableStateOf(false) }
    var introTapAt by remember(pb.season, pb.episode) { mutableLongStateOf(-1L) }
    var introLandedAt by remember(pb.season, pb.episode) { mutableLongStateOf(-1L) }
    val introKey = remember(request) { IntroSkip.showKey(request.card.type, request.card.id, request.card.mbId) }
    val learnedIntroMs = remember(introKey, pb.season, pb.episode) {
        ctx.getSharedPreferences("intro_skip", android.content.Context.MODE_PRIVATE).getLong(introKey, 0L)
    }
    LaunchedEffect(introTapAt) {
        val tap = introTapAt
        val landed = introLandedAt
        if (tap < 0 || landed < 0) return@LaunchedEffect
        val learner = IntroSkip.IntroLearner(tap, landed)
        val until = System.currentTimeMillis() + IntroSkip.LEARN_FOR_MS
        while (System.currentTimeMillis() < until) {
            delay(1000)
            val len = learner.sample(pb.player.currentPosition, pb.player.playbackParameters.speed)
            if (len != null) {
                ctx.getSharedPreferences("intro_skip", android.content.Context.MODE_PRIVATE)
                    .edit().putLong(introKey, len).apply()
                break
            }
        }
    }

    // A short pill naming the pick just made in a menu (design round): the TV's own
    // message pill language, so a Quality or Sound change is confirmed on the picture
    // itself after the menu closes.
    var pickFlash by remember { mutableStateOf("") }
    var pickFlashAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pickFlashAt) {
        if (pickFlashAt <= 0L) return@LaunchedEffect
        delay(1_600)
        pickFlash = ""
    }

    // The end panel (design round, 2026-12-02): when a film or episode runs out and
    // nothing auto-advances, the screen now STAYS — Watch again and More Like This,
    // the phone's end card in the TV's focus idiom — instead of leaving after a
    // second and a half as it used to. Its list is fetched only at the end, with
    // the phone's three-tier fetch, so a film still playing costs nothing.
    var endMore by remember(pb.season, pb.episode) { mutableStateOf<List<Card>>(emptyList()) }
    var sleptAtEnd by remember(pb.season, pb.episode) { mutableStateOf(false) }
    val endedNow = pb.phase == TvPlayback.Phase.ENDED
    LaunchedEffect(endedNow) {
        if (!endedNow || endMore.isNotEmpty()) return@LaunchedEffect
        val d = runCatching { Api.title(request.card.type, request.card.id) }.getOrNull()
        var list = ((d?.recommendations ?: emptyList()) + (d?.similar ?: emptyList())).distinctBy { it.id }
        if (list.isEmpty() && Lib.isLib(request.card.id)) {
            list = runCatching { Api.libMore(request.card.id) }.getOrNull().orEmpty()
        }
        // (mbId is a public property from core's Card, so the compiler will not smart-cast
        // request.card.mbId after the null check — capture it in a local first.)
        val mbId = request.card.mbId
        if (list.isEmpty() && !mbId.isNullOrBlank() && d != null) {
            val hits = runCatching {
                MovieBoxClient.moreLikeThis(
                    subjectId = mbId, type = request.card.type, genres = d.genres,
                    country = d.countries.firstOrNull(), title = request.card.title,
                )
            }.getOrNull().orEmpty()
            if (hits.isNotEmpty()) {
                list = MovieBoxCards.cards(hits, emptySet(), false, collapseEditions = true)
            }
        }
        endMore = list
            .filter { it.id != request.card.id && !Settings.hidden(it.adult, it.mature, it.unrated) }
            .take(12)
    }

    val next = pb.nextEpisode()
    val remaining = pb.durationMs - pb.positionMs
    val showUpNext = next != null && !upNextDismissed && !sleepAtEnd && pb.durationMs > 120_000 &&
        (pb.phase == TvPlayback.Phase.ENDED || (remaining in 1..10_000 && pb.phase == TvPlayback.Phase.PLAYING))
    val showEndPanel = endedNow && !sleptAtEnd &&
        !(next != null && Settings.autoplayNext && !upNextDismissed)
    LaunchedEffect(pb.phase) {
        if (pb.phase == TvPlayback.Phase.ENDED) {
            if (sleepAtEnd) { sleepAtEnd = false; sleptAtEnd = true }
            else if (next != null && Settings.autoplayNext && !upNextDismissed) { delay(5_000); if (!upNextDismissed) pb.playEpisode(next.first, next.second) }
        }
    }

    /*
     * BACK ON ANDROID 16 (lab, 2026-10-08): with targetSdk 36 the system's predictive back is on
     * by default, so BACK no longer arrives as a key event — the onPreviewKeyEvent branch below
     * never ran and the system finished the whole activity (the app closed from the Quality
     * menu). Worse, on that Android the key is delivered AND the callback invoked for one press,
     * so the key branch below no longer touches BACK at all: every Back comes through here,
     * on every Android (without predictive back the activity's dispatcher calls it).
     */
    androidx.activity.compose.BackHandler(enabled = true) {
        when {
            menu != Menu.NONE -> menu = Menu.NONE
            controls && pb.phase == TvPlayback.Phase.PLAYING -> controls = false
            else -> onExit()
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus)
            .onFocusChanged { rootOnly = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastKeyAt = System.currentTimeMillis()
                val code = ev.nativeKeyEvent.keyCode
                val repeat = ev.nativeKeyEvent.repeatCount
                when (code) {
                    AKey.KEYCODE_MEDIA_PLAY_PAUSE -> { pb.playPause(); controls = true; true }
                    AKey.KEYCODE_MEDIA_PLAY -> { pb.player.play(); true }
                    AKey.KEYCODE_MEDIA_PAUSE -> { pb.player.pause(); controls = true; true }
                    AKey.KEYCODE_MEDIA_FAST_FORWARD -> { if (controls) pb.seekBy(step(repeat)) else flashSeek(step(repeat)); true }
                    AKey.KEYCODE_MEDIA_REWIND -> { if (controls) pb.seekBy(-step(repeat)) else flashSeek(-step(repeat)); true }
                    AKey.KEYCODE_MEDIA_NEXT -> { next?.let { pb.playEpisode(it.first, it.second) }; true }
                    // BACK is left to the BackHandler above. On Android 16 (targetSdk 36) the system
                    // delivers the key AND invokes the back callback 1 ms later (lab logcat, 2026-10-08);
                    // handling it here too closed the menu and then exited the player in one press.
                    AKey.KEYCODE_BACK -> false
                    AKey.KEYCODE_ESCAPE -> when {
                        menu != Menu.NONE -> { menu = Menu.NONE; true }
                        controls && pb.phase == TvPlayback.Phase.PLAYING -> { controls = false; true }
                        else -> { onExit(); true }
                    }
                    else -> if (!controls && menu == Menu.NONE) when (code) {
                        AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                            if (showUpNext) false else { pb.playPause(); controls = true; true }
                        }
                        AKey.KEYCODE_DPAD_LEFT -> { flashSeek(-step(repeat)); true }
                        AKey.KEYCODE_DPAD_RIGHT -> { flashSeek(step(repeat)); true }
                        AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_DOWN -> { if (showUpNext) false else { controls = true; true } }
                        else -> false
                    } else if (controls && menu == Menu.NONE && rootOnly) when (code) {
                        // The controls are up but nothing in them holds focus (it can be left on
                        // the page itself for a frame while they appear): any arrow or OK puts it
                        // on Play instead of being lost (v1.1 lab: "panel shown, nothing works").
                        AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER,
                        AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_DOWN ->
                            { runCatching { playFocus.requestFocus() }; true }
                        else -> false
                    } else false
                }
            }
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    keepScreenOn = true
                    resizeMode = resizeOf(picture)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    subtitleView?.apply {
                        setStyle(CaptionStyleCompat(
                            android.graphics.Color.WHITE, android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK, null,
                        ))
                        setFractionalTextSize(when (Settings.subtitleSize) {
                            "Small" -> 0.045f; "Large" -> 0.07f; else -> 0.056f
                        })
                        setBottomPaddingFraction(0.06f)
                    }
                    player = pb.player
                    playerView = this
                    // PlayerView draws every cue it is given; the uploader's caption adverts are taken
                    // out after it (listeners run in the order they were added, so this one has the last word).
                    val clean = object : androidx.media3.common.Player.Listener {
                        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                            // A timing shift draws from the caption file itself (above);
                            // while it is active it has the last word, not this feed.
                            if (delayActive) return
                            subtitleView?.setCues(dev.sourovstore.moviehouse.ui.player.CueClean.cues(cueGroup.cues))
                        }
                    }
                    pb.player.addListener(clean)
                    tag = clean
                }
            },
            modifier = Modifier.fillMaxSize(),
            // Subtitles move up above the controls (and the seek bar) while those are on screen,
            // as on the big apps; they sat behind the buttons (lab TV, 2026-10-02).
            update = {
                it.resizeMode = resizeOf(picture)
                // The viewer's caption look reaches the TV too (owner design round,
                // 2026-12-02): the same Settings the phone's Appearance page writes —
                // colour, background box, bold, size — applied to the player's own
                // caption view on every recomposition, so a change made on either
                // screen is the same change on the other.
                it.subtitleView?.apply {
                    val (r, g, b) = SubtitleColors.rgbOf(Settings.subtitleColor)
                    val (br, bgc, bb) = SubtitleColors.rgbOf(Settings.subtitleBgColor)
                    val win = if (Settings.subtitleWindowColor == "None") android.graphics.Color.TRANSPARENT else {
                        val (wr, wg, wb) = SubtitleColors.rgbOf(Settings.subtitleWindowColor)
                        android.graphics.Color.argb(Settings.subtitleWindowOpacity * 255 / 100, wr, wg, wb)
                    }
                    setStyle(CaptionStyleCompat(
                        android.graphics.Color.argb(Settings.subtitleTextOpacity * 255 / 100, r, g, b),
                        if (Settings.subtitleBg) android.graphics.Color.argb(Settings.subtitleBgOpacity * 255 / 100, br, bgc, bb)
                        else android.graphics.Color.TRANSPARENT,
                        win, CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                        android.graphics.Color.BLACK,
                        if (Settings.subtitleBold) android.graphics.Typeface.DEFAULT_BOLD else null,
                    ))
                    setFractionalTextSize(when (Settings.subtitleSize) {
                        "Small" -> 0.045f; "Large" -> 0.07f; else -> 0.056f
                    })
                }
                // Moved, not padded: WebVTT cues carry their own line and ignore the padding.
                val lift = if (controls) 0.16f else if (seekFlashAt > 0L || pb.phase == TvPlayback.Phase.PAUSED) 0.12f else 0f
                it.subtitleView?.let { sv -> sv.translationY = -it.height * lift }
            },
            onRelease = {
                (it.tag as? androidx.media3.common.Player.Listener)?.let { l -> pb.player.removeListener(l) }
                it.player = null
                playerView = null
            },
        )

        // Night Mode (design round): the shared warm wash over the picture, under the
        // controls and captions — the same Settings switch the phone flips. (The ARGB
        // value lives in core; the TV turns it into a Color here.)
        if (Settings.nightMode) Box(Modifier.fillMaxSize().background(Color(NightWashArgb)))

        if (pb.phase == TvPlayback.Phase.RESOLVING || pb.phase == TvPlayback.Phase.BUFFERING) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(56.dp) }
        }
        if (pb.phase == TvPlayback.Phase.FAILED) {
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(pb.message, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val f = remember { FocusRequester() }
                        MhButton("Try again", primary = true, modifier = Modifier.focusRequester(f)) { pb.retry() }
                        MhButton("Back") { onExit() }
                        LaunchedEffect(Unit) { f.focusSoon() }
                    }
                }
            }
        } else if (pb.message.isNotBlank()) {
            Text(
                pb.message, style = MaterialTheme.typography.bodyMedium, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
                    .background(Color(0xAA000000), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        // Behind an open menu the controls stay composed (their focus requesters must survive
        // for the way back) but are not drawn: their two dark gradients plus the menu were
        // most of what covered the picture (owner, 2026-10-08).
        AnimatedVisibility(controls && pb.phase != TvPlayback.Phase.FAILED, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.graphicsLayer { alpha = if (menu == Menu.NONE) 1f else 0f }) {
            Controls(
                pb, request, next, playFocus, menuFocus, picture,
                interactive = menu == Menu.NONE,
                onMenu = { menu = it }, onNext = { n -> pb.playEpisode(n.first, n.second) },
            )
        }
        val seeking = seekFlashAt > 0L
        if (!controls && pb.phase != TvPlayback.Phase.FAILED && (seeking || pb.phase == TvPlayback.Phase.PAUSED)) {
            SeekOverlay(pb, if (seeking) seekRun else 0L, Modifier.align(Alignment.BottomCenter))
        }
        if (showUpNext && next != null && menu == Menu.NONE && !showEndPanel) {
            UpNextCard(next, Modifier.align(Alignment.BottomEnd).padding(48.dp),
                onPlay = { pb.playEpisode(next.first, next.second) },
                onDismiss = { upNextDismissed = true })
        }
        if (showEndPanel && menu == Menu.NONE) {
            EndPanel(
                more = endMore,
                hasNext = next != null,
                onWatchAgain = { pb.player.seekTo(0); pb.player.play() },
                onNext = { next?.let { n -> pb.playEpisode(n.first, n.second) } },
                onOpen = onOpenTitle,
                modifier = Modifier.align(Alignment.BottomEnd).padding(48.dp),
            )
        }
        if (pickFlash.isNotBlank() && menu == Menu.NONE) {
            Box(Modifier.fillMaxSize().padding(bottom = 120.dp), contentAlignment = Alignment.BottomCenter) {
                Text(
                    pickFlash, style = MaterialTheme.typography.titleSmall, color = Color.White,
                    modifier = Modifier.background(Color(0xAA000000), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        if (IntroSkip.offer(request.card.type, pb.positionMs, pb.durationMs, introDone, learnedIntroMs) &&
            menu == Menu.NONE && !showUpNext
        ) {
            SkipIntroButton(Modifier.align(Alignment.BottomEnd).padding(48.dp)) {
                val prefs = ctx.getSharedPreferences("intro_skip", android.content.Context.MODE_PRIVATE)
                val to = IntroSkip.target(request.card.type, pb.player.currentPosition, prefs.getLong(introKey, 0L), pb.player.duration)
                introTapAt = pb.player.currentPosition
                introLandedAt = to
                introDone = true
                pb.player.seekTo(to)
            }
        }
        if (menu != Menu.NONE) {
            /*
             * SEE-THROUGH, LIKE THE PHONE (owner, 2026-10-08: "TV App এও কি Android App এর মতো
             * করে … Quality, Subtitle ইত্যাদি এগুলোর Background গুলো Transparent করা যায় না
             * বর্তমানেতো পর্দা ঢেকে যাচ্ছে")
             * -----------------------------------------------------------------------------
             * v1.2 laid a 40% black scrim over the whole picture and a 95%-opaque slab on the
             * right. Now: no scrim at all, and the panel is the phone's half-dark gradient, so
             * the film reads through it. The page behind still can not take focus while a menu
             * is open — that is done by `interactive` on the controls and the menu's own focus
             * fences, not by the scrim.
             */
            SideMenu(
                pb, menu, picture, Modifier.align(Alignment.CenterEnd),
                onPicture = { m -> picture = m; dev.sourovstore.moviehouse.tv.TvPrefs.setPicture(ctx, m) },
                subDelayMs = subDelayMs,
                onDelay = { v -> subDelayMs = v.coerceIn(-30_000L, 30_000L) },
                sleepMins = sleepMins,
                sleepAtEnd = sleepAtEnd,
                onSleep = { v ->
                    when {
                        v == 0 -> { sleepDeadline = 0L; sleepMins = 0; sleepAtEnd = false }
                        v == -1 -> { sleepDeadline = 0L; sleepMins = 0; sleepAtEnd = true }
                        else -> { sleepMins = v; sleepAtEnd = false; sleepDeadline = System.currentTimeMillis() + v * 60_000L }
                    }
                },
                onPick = { label -> pickFlash = label; pickFlashAt = System.currentTimeMillis() },
            ) { menu = Menu.NONE; controls = true }
        }
    }
    // v1.1 asked the page itself for focus here, AFTER the effect above had put it on Play:
    // the page won, and the controls opened with nothing focused. Focus now goes to Play when
    // the controls are up and to the page only when they are hidden (the effect above).
}

/** The three picture modes: Fit (whole picture), Fill (zoomed to the screen), Stretch. */
@OptIn(UnstableApi::class)
private fun resizeOf(mode: String): Int = when (mode) {
    "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    "Stretch" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

/** Bar + time while seeking with the controls hidden (and while paused). */
@Composable
private fun SeekOverlay(pb: TvPlayback, run: Long, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 56.dp, vertical = 28.dp)) {
            if (run != 0L) {
                Text(
                    (if (run > 0) "+" else "-") + fmt(kotlin.math.abs(run)),
                    style = MaterialTheme.typography.titleMedium, color = Color.White,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
            SeekLine(pb.positionMs, pb.bufferedMs, pb.durationMs, focused = true)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(fmt(pb.positionMs), style = MaterialTheme.typography.titleSmall, color = Color.White)
                Spacer(Modifier.weight(1f))
                Text(if (pb.durationMs > 0) "-" + fmt(pb.durationMs - pb.positionMs) else "", style = MaterialTheme.typography.titleSmall, color = Mh.TextSecondary)
            }
        }
    }
}

/** Held keys seek further: 10 s, then 20, 30, up to 60 s per step. */
private fun step(repeat: Int): Long = (10_000L * (1 + repeat / 6)).coerceAtMost(60_000L)

@Composable
private fun Controls(
    pb: TvPlayback,
    request: PlayRequest,
    next: Pair<Int, Int>?,
    playFocus: FocusRequester,
    menuFocus: Map<Menu, FocusRequester>,
    picture: String,
    interactive: Boolean,
    onMenu: (Menu) -> Unit,
    onNext: (Pair<Int, Int>) -> Unit,
) {
    // Nothing here can take focus while a side menu is open.
    val gate = Modifier.focusProperties { canFocus = interactive }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(240.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))))
        Column(Modifier.padding(start = 56.dp, top = 36.dp)) {
            Text(MovieBoxCards.plainTitle(request.card.title), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (pb.season != null) Text("Season ${pb.season} · Episode ${pb.episode}", style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 56.dp, vertical = 28.dp)) {
            var seekFocused by remember { mutableStateOf(false) }
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .onFocusChanged { seekFocused = it.isFocused }
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.nativeKeyEvent.keyCode) {
                            AKey.KEYCODE_DPAD_LEFT -> { pb.seekBy(-step(ev.nativeKeyEvent.repeatCount)); true }
                            AKey.KEYCODE_DPAD_RIGHT -> { pb.seekBy(step(ev.nativeKeyEvent.repeatCount)); true }
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER -> { pb.playPause(); true }
                            else -> false
                        }
                    }
                    .then(gate)
                    .focusable(),
                contentAlignment = Alignment.Center,
            ) { SeekLine(pb.positionMs, pb.bufferedMs, pb.durationMs, seekFocused) }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(fmt(pb.positionMs), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                Text(if (pb.durationMs > 0) "-" + fmt(pb.durationMs - pb.positionMs) else "", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val playing = pb.phase == TvPlayback.Phase.PLAYING || pb.phase == TvPlayback.Phase.BUFFERING
                RoundButton(if (playing) TvIcons.Pause else TvIcons.Play, Modifier.focusRequester(playFocus).then(gate)) { pb.playPause() }
                TextButton("-10s", gate) { pb.seekBy(-10_000) }
                TextButton("+10s", gate) { pb.seekBy(10_000) }
                if (next != null) TextButton("Next episode", gate) { onNext(next) }
                Spacer(Modifier.weight(1f))
                val audioLabel = pb.currentEdition() ?: pb.audios.firstOrNull { it.selected }?.label?.substringBefore(" ·") ?: "Audio"
                if (pb.audios.size > 1 || pb.editions().size > 1) TextButton("Audio: $audioLabel", Modifier.focusRequester(menuFocus.getValue(Menu.AUDIO)).then(gate)) { onMenu(Menu.AUDIO) }
                if (pb.captions.isNotEmpty()) TextButton(
                    pb.captions.getOrNull(pb.captionOn)?.let { "Subtitles: " + shortTrack(it.label, it.language) } ?: "Subtitles",
                    Modifier.focusRequester(menuFocus.getValue(Menu.SUBTITLES)).then(gate),
                ) { onMenu(Menu.SUBTITLES) }
                if (pb.captions.isNotEmpty()) TextButton(
                    "Style",
                    Modifier.focusRequester(menuFocus.getValue(Menu.STYLE)).then(gate),
                ) { onMenu(Menu.STYLE) }
                TextButton(if (pb.heightCap > 0) "Quality: ${rungLabel(pb.heightCap)}" else if (pb.playingHeight > 0) "Auto (${rungLabel(pb.playingHeight)})" else "Quality", Modifier.focusRequester(menuFocus.getValue(Menu.QUALITY)).then(gate)) { onMenu(Menu.QUALITY) }
                TextButton("Picture: $picture", Modifier.focusRequester(menuFocus.getValue(Menu.PICTURE)).then(gate)) { onMenu(Menu.PICTURE) }
                TextButton("Speed: ${speedLabel(pb.speed)}", Modifier.focusRequester(menuFocus.getValue(Menu.SPEED)).then(gate)) { onMenu(Menu.SPEED) }
                TextButton("More", Modifier.focusRequester(menuFocus.getValue(Menu.MORE)).then(gate)) { onMenu(Menu.MORE) }
            }
        }
    }
}

@Composable
private fun SeekLine(pos: Long, buffered: Long, dur: Long, focused: Boolean) {
    val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val b = if (dur > 0) (buffered.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val h = if (focused) 8.dp else 4.dp
    Box(Modifier.fillMaxWidth().height(h).background(Color(0x55FFFFFF), RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxWidth(b).fillMaxHeight().background(Color(0x88FFFFFF), RoundedCornerShape(4.dp)))
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Mh.Red, RoundedCornerShape(4.dp)))
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.size(52.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(26.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x33FFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(28.dp)) } }
}

@Composable
private fun TextButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x26FFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) {
        Text(
            text, style = MaterialTheme.typography.titleSmall, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 300.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/**
 * Pure, tested: a short name for a subtitle on its button. Their files are often named like
 * "Hey.Sinamika.2022.720p.WEBRip.x264.AAC-[YTS.MX]", which made the focused button run over its
 * neighbours (lab TV, 2026-10-02): a plain short label stays, a file name becomes its language,
 * and with no language it is simply "On". The side menu still lists the full names.
 */
internal fun shortTrack(label: String, language: String): String {
    val l = label.trim()
    val fileLike = l.length > 20 || Regex("\\.\\w{2,5}").findAll(l).count() >= 2 ||
        Regex("\\d{3,4}p", RegexOption.IGNORE_CASE).containsMatchIn(l)
    if (l.isNotEmpty() && !fileLike) return l
    val lang = language.trim()
    if (lang.isEmpty() || lang.equals("und", true)) return "On"
    val name = java.util.Locale.forLanguageTag(lang).getDisplayLanguage(java.util.Locale.ENGLISH)
    if (!name.isNullOrBlank() && !name.equals(lang, true)) return name
    return if (lang.length <= 3) lang.uppercase() else lang.lowercase().replaceFirstChar { it.uppercase() }
}

@Composable
private fun UpNextCard(next: Pair<Int, Int>, modifier: Modifier, onPlay: () -> Unit, onDismiss: () -> Unit) {
    val f = remember { FocusRequester() }
    Column(
        modifier.width(320.dp).background(Color(0xE61A1B20), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Next episode", style = MaterialTheme.typography.bodyMedium)
        Text("Season ${next.first} · Episode ${next.second}", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MhButton("Play now", TvIcons.Next, primary = true, modifier = Modifier.focusRequester(f), onClick = onPlay)
            MhButton("Cancel", onClick = onDismiss)
        }
    }
    LaunchedEffect(Unit) { f.focusSoon() }
}

/**
 * The end panel: Watch again (+ Next episode when there is one) over a More Like
 * This row of posters, each opening that title's own page, as the phone's end card
 * does. It takes focus as it appears, like the UpNext card.
 */
@Composable
private fun EndPanel(
    more: List<Card>, hasNext: Boolean,
    onWatchAgain: () -> Unit, onNext: () -> Unit, onOpen: (Card) -> Unit,
    modifier: Modifier,
) {
    val f = remember { FocusRequester() }
    Column(
        modifier.background(Color(0xCC000000), RoundedCornerShape(16.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MhButton("Watch again", primary = true, modifier = Modifier.focusRequester(f), onClick = onWatchAgain)
            if (hasNext) MhButton("Next episode", TvIcons.Next, onClick = onNext)
        }
        if (more.isNotEmpty()) {
            Text("More like this", style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                more.forEach { c ->
                    Surface(
                        onClick = { onOpen(c) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Color.Transparent, contentColor = Color.White,
                            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                    ) {
                        Column(Modifier.width(92.dp).padding(4.dp)) {
                            AsyncImage(
                                c.poster, null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(84.dp, 126.dp).background(Color(0xFF1A1D24), RoundedCornerShape(6.dp)),
                            )
                            Text(
                                c.title, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { f.focusSoon() }
}

/** The Skip Intro button, in the UpNext card's focus idiom: it takes focus as it appears. */
@Composable
private fun SkipIntroButton(modifier: Modifier, onSkip: () -> Unit) {
    val f = remember { FocusRequester() }
    Surface(
        onClick = onSkip,
        modifier = modifier.focusRequester(f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.92f), contentColor = Color.Black,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            "Skip intro", style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
    LaunchedEffect(Unit) { f.focusSoon() }
}

@Composable
private fun SideMenu(pb: TvPlayback, menu: Menu, picture: String, modifier: Modifier, onPicture: (String) -> Unit, subDelayMs: Long, onDelay: (Long) -> Unit, sleepMins: Int, sleepAtEnd: Boolean, onSleep: (Int) -> Unit, onPick: (String) -> Unit, onClose: () -> Unit) {
    // stay = the row acts without closing the menu (the delay steppers: a shift is
    // found by nudging, hearing the result, and nudging again).
    data class Row_(val label: String, val on: Boolean, val note: String? = null, val stay: Boolean = false, val act: () -> Unit)
    val rows: List<Row_> = when (menu) {
        Menu.QUALITY -> buildList {
            add(Row_("Auto", pb.heightCap == 0) { pb.setQuality(0) })
            val heights = (pb.qualities.map { it.height } + pb.sources.flatMap { dev.sourovstore.moviehouse.ui.player.rungsOf(it) })
                .filter { it > 0 }.distinct().sortedDescending()
            heights.forEach { h -> add(Row_(rungLabel(h), pb.heightCap == h) { pb.setQuality(h) }) }
        }
        Menu.AUDIO -> buildList {
            val eds = pb.editions()
            if (eds.size > 1) eds.forEach { e -> add(Row_(e, pb.currentEdition() == e) { pb.setEdition(e) }) }
            if (pb.audios.size > 1) pb.audios.forEach { a -> add(Row_(a.label, a.selected) { pb.setAudio(a) }) }
        }
        Menu.SUBTITLES -> buildList {
            add(Row_("Off", pb.captionOn < 0) { pb.setCaption(-1) })
            pb.captions.forEachIndexed { i, t -> add(Row_(t.label.ifBlank { t.language }, pb.captionOn == i) { pb.setCaption(i) }) }
            if (pb.captionOn >= 0) {
                add(Row_("Delay: " + delayLabel(subDelayMs), subDelayMs != 0L, "Shift the words against the picture; kept for this episode", stay = true) {})
                add(Row_("Delay -0.5s", false, stay = true) { onDelay(subDelayMs - 500) })
                add(Row_("Delay +0.5s", false, stay = true) { onDelay(subDelayMs + 500) })
                if (subDelayMs != 0L) add(Row_("Reset delay", false, stay = true) { onDelay(0) })
            }
        }
        Menu.STYLE -> buildList {
            // The same Settings the phone's Appearance page writes; the player's own
            // caption view above re-reads them on every recomposition.
            add(Row_("Size: Small", Settings.subtitleSize == "Small") { Settings.updateSubtitleSize("Small") })
            add(Row_("Size: Medium", Settings.subtitleSize == "Medium") { Settings.updateSubtitleSize("Medium") })
            add(Row_("Size: Large", Settings.subtitleSize == "Large") { Settings.updateSubtitleSize("Large") })
            SubtitleColors.PRESETS.forEach { (name, _) ->
                add(Row_("Colour: $name", Settings.subtitleColor == name) { Settings.updateSubtitleColor(name) })
            }
            if (!SubtitleColors.isPreset(Settings.subtitleColor)) {
                add(Row_("Colour: Custom", true, "Mixed on your phone; the TV uses it as it is") {})
            }
            add(Row_("Background box: On", Settings.subtitleBg) { Settings.updateSubtitleBg(true) })
            add(Row_("Background box: Off", !Settings.subtitleBg) { Settings.updateSubtitleBg(false) })
            add(Row_("Bold: On", Settings.subtitleBold) { Settings.updateSubtitleBold(true) })
            add(Row_("Bold: Off", !Settings.subtitleBold) { Settings.updateSubtitleBold(false) })
        }
        Menu.PICTURE -> listOf(
            Row_("Fit", picture == "Fit", "The whole picture, black bars if the shapes differ") { onPicture("Fit") },
            Row_("Fill", picture == "Fill", "Fills the screen, trims the edges") { onPicture("Fill") },
            Row_("Stretch", picture == "Stretch", "Fills the screen, stretches the picture") { onPicture("Stretch") },
        )
        Menu.SPEED -> listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { s ->
            Row_(speedLabel(s), pb.speed == s) { pb.applySpeed(s) }
        }
        Menu.MORE -> buildList {
            add(Row_("Sleep: Off", sleepMins == 0 && !sleepAtEnd) { onSleep(0) })
            listOf(15, 30, 60).forEach { m -> add(Row_("Sleep: $m min", sleepMins == m) { onSleep(m) }) }
            add(Row_(if (pb.season != null) "Sleep: End of this episode" else "Sleep: End of this movie", sleepAtEnd) { onSleep(-1) })
            add(Row_("Night mode: On", Settings.nightMode, "A warm tint over the picture for dark rooms") { Settings.updateNightMode(true) })
            add(Row_("Night mode: Off", !Settings.nightMode) { Settings.updateNightMode(false) })
            val eqNames = pb.eqPresetNames()
            if (eqNames.isEmpty()) {
                add(Row_("Sound: As recorded", true, "This TV offers no sound presets") {})
            } else {
                add(Row_("Sound: As recorded", Settings.eqPreset < 0) { Settings.updateEqPreset(-1); pb.applyEq() })
                eqNames.forEachIndexed { i, name ->
                    add(Row_("Sound: $name", Settings.eqPreset == i) { Settings.updateEqPreset(i); pb.applyEq() })
                }
            }
        }
        Menu.NONE -> emptyList()
    }
    val first = remember(menu) { FocusRequester() }
    val firstIndex = rows.indexOfFirst { it.on }.coerceAtLeast(0)
    Column(
        modifier.fillMaxHeight().width(380.dp)
            .background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.30f),
                    0.12f to Color.Black.copy(alpha = 0.58f),
                    1f to Color.Black.copy(alpha = 0.66f),
                )
            )
            .padding(vertical = 32.dp, horizontal = 20.dp)
            // The menu keeps focus until it is closed: Left/Right do nothing here, and Up/Down
            // stop at its first and last row instead of leaving for the controls behind.
            .onPreviewKeyEvent { ev ->
                ev.type == KeyEventType.KeyDown &&
                    (ev.nativeKeyEvent.keyCode == AKey.KEYCODE_DPAD_LEFT || ev.nativeKeyEvent.keyCode == AKey.KEYCODE_DPAD_RIGHT)
            }
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        Text(
            when (menu) { Menu.QUALITY -> "Quality"; Menu.AUDIO -> "Audio"; Menu.SUBTITLES -> "Subtitles"; Menu.STYLE -> "Subtitle style"; Menu.PICTURE -> "Picture"; Menu.SPEED -> "Speed"; Menu.MORE -> "More"; else -> "" },
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
        )
        // A plain scrolling column, not a lazy list: every row exists, so the chosen one can
        // take focus even when it is far down a long subtitle list.
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, r ->
                Surface(
                    onClick = { r.act(); if (!r.stay) { onPick(r.label); onClose() } },
                    modifier = Modifier.fillMaxWidth().then(if (i == firstIndex) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (r.on) Color(0x33E50914) else Color.Transparent, contentColor = Color.White,
                        focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.note != null) Text(
                                r.note, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                color = androidx.tv.material3.LocalContentColor.current.copy(alpha = 0.72f),
                            )
                        }
                        if (r.on) Icon(TvIcons.Check, null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
    LaunchedEffect(menu) { first.focusSoon() }
}

/** "+1.5s" / "-2s" / "0s" for the subtitle delay rows; shifts move in half seconds. */
private fun delayLabel(ms: Long): String {
    if (ms == 0L) return "0s"
    val a = kotlin.math.abs(ms)
    val whole = a / 1000
    val t = if (a % 1000 == 0L) "$whole" else "$whole.5"
    return (if (ms < 0) "-" else "+") + t + "s"
}

private fun fmt(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** "1x" at normal speed, "0.5x" / "1.25x" / "2x" for the rest. */
private fun speedLabel(s: Float): String = if (s == 1f) "1x" else "${s}x"
