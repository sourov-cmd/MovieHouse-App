package dev.sourovstore.moviehouse.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.tv.ui.CenterMessage
import dev.sourovstore.moviehouse.tv.ui.Mh
import dev.sourovstore.moviehouse.tv.ui.Route
import dev.sourovstore.moviehouse.tv.ui.Spinner
import dev.sourovstore.moviehouse.tv.ui.TvGlitch
import dev.sourovstore.moviehouse.tv.ui.TvIcons
import kotlinx.coroutines.delay

/**
 * THE LIVE PLAYER ON TV (owner, 2026-11-25).
 * -----------------------------------------------------------------------------------------
 * Fullscreen only — a TV has no small player and no floating window, which is the
 * whole design: the picture, a control bar that hides itself while the match plays,
 * and the channel dial a MENU press away. OK pauses/plays, Up/Down zap through the
 * dial, Left/Right step a recording by ten seconds (a broadcast has nothing to seek).
 * Home pauses the sound, the film player's rule since 1.2.2.
 */
@Composable
fun TvLiveScreen(route: Route.LivePlay, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val pb = remember(route) {
        TvLivePlayback(ctx.applicationContext, route.channels, route.at, route.startServer, route.vod, route.sports)
    }
    DisposableEffect(pb) {
        pb.start()
        onDispose { pb.release() }
    }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(pb, owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) pb.pause()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    var controls by remember { mutableStateOf(true) }
    var listOpen by remember { mutableStateOf(false) }
    // Picture fit (the phone Live player's resize glyph): 0 fit, 1 fill,
    // 2 zoom — applied to the PlayerView below.
    var fitMode by remember { mutableStateOf(0) }
    var viewRef by remember { mutableStateOf<PlayerView?>(null) }
    // True while one of the bar's icon buttons holds the remote's focus:
    // OK then belongs to that button, not to the root's play/pause.
    var barButtonFocused by remember { mutableStateOf(false) }
    // Same, for the channel chips under the top bar.
    var chipFocused by remember { mutableStateOf(false) }
    var lastKeyAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val rootReq = remember { FocusRequester() }
    val currentRowReq = remember { FocusRequester() }
    val playBtnReq = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { rootReq.requestFocus() } }
    LaunchedEffect(listOpen) {
        if (listOpen) runCatching { currentRowReq.requestFocus() }
        else runCatching { rootReq.requestFocus() }
    }
    // The hide timer hangs off the last poke ALONE. Keying it to the playback
    // phase (the first version) meant every rebuffer on a slow stream restarted
    // the five seconds, so on a flaky connection the bar never left the screen
    // (walk v5: still up 27 s after the last key). Any key brings it back.
    LaunchedEffect(controls, lastKeyAt, listOpen) {
        if (!controls || listOpen) return@LaunchedEffect
        delay(5_000)
        if (!listOpen) {
            controls = false
            // The bar is gone: hand the remote back to the root, so the
            // next key is a transport key again, not a navigation key.
            if (barButtonFocused || chipFocused) runCatching { rootReq.requestFocus() }
        }
    }

    BackHandler(enabled = true) {
        when {
            listOpen -> listOpen = false
            barButtonFocused || chipFocused -> runCatching { rootReq.requestFocus() }
            else -> onExit()
        }
    }

    fun poke() {
        controls = true
        lastKeyAt = System.currentTimeMillis()
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootReq)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (listOpen) {
                    // BACK closes the dial HERE. With a dial row focused, the
                    // row swallows KEYCODE_BACK before the activity's back
                    // dispatcher ever sees it, so the BackHandler below never
                    // fired and the dial stayed open (walk v6, CHECK3).
                    if (ev.key == Key.Back) { listOpen = false; return@onPreviewKeyEvent true }
                    return@onPreviewKeyEvent false
                }
                // EVERY key is activity: the controls come back, and the
                // five seconds run from THIS press — while the viewer
                // keeps working the controls, they never hide (owner,
                // 2026-11-26).
                val wasVisible = controls
                poke()
                // While the remote is working the bar (a button or a
                // channel chip holds focus), the arrows MOVE it; they
                // stop being transport keys until BACK — or the hide
                // timer — hands focus back to the root.
                val inBar = barButtonFocused || chipFocused
                when (ev.key) {
                    Key.Back -> if (inBar) {
                        runCatching { rootReq.requestFocus() }; true
                    } else {
                        false
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (inBar) return@onPreviewKeyEvent false
                        if (pb.phase == TvLivePlayback.Phase.FAILED) pb.retry() else pb.toggle()
                        true
                    }
                    Key.DirectionUp -> if (inBar) false else {
                        if (route.sports) {
                            val n = (pb.channel?.servers?.size ?: 1).coerceAtLeast(1)
                            pb.pickServer((pb.serverIdx + 1) % n)
                        } else {
                            pb.next()
                        }
                        true
                    }
                    Key.DirectionDown -> when {
                        inBar -> false
                        // Controls already up: Down steps INTO the bar,
                        // onto Play/Pause; the chips sit one more Up
                        // above it. Controls down: Down is a channel
                        // step, as always.
                        wasVisible -> { runCatching { playBtnReq.requestFocus() }; true }
                        else -> {
                            if (route.sports) {
                                val n = (pb.channel?.servers?.size ?: 1).coerceAtLeast(1)
                                pb.pickServer((pb.serverIdx - 1 + n) % n)
                            } else {
                                pb.prev()
                            }
                            true
                        }
                    }
                    // Holding Left/Right keeps stepping, and the step
                    // GROWS the longer the hold (the film player's own
                    // step rule) — a held remote key repeats on its own.
                    Key.DirectionLeft -> if (inBar) false else { pb.seekBy(-liveStep(ev.nativeKeyEvent.repeatCount)); true }
                    Key.DirectionRight -> if (inBar) false else { pb.seekBy(liveStep(ev.nativeKeyEvent.repeatCount)); true }
                    Key.Menu -> { listOpen = true; true }
                    Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> { pb.toggle(); true }
                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    keepScreenOn = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    viewRef = this
                }
            },
            update = { it.player = pb.player },
            modifier = Modifier.fillMaxSize(),
        )
        LaunchedEffect(fitMode) {
            viewRef?.resizeMode = when (fitMode) {
                1 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                2 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        }

        // The spinner belongs to the wait BEFORE the first frame. A live stream
        // re-enters BUFFERING whenever it tops up its buffer while the picture is
        // already moving — gating on the phase alone kept the red arc on screen
        // over playing video (owner's walk, 2026-11-25).
        if ((pb.phase == TvLivePlayback.Phase.RESOLVING || pb.phase == TvLivePlayback.Phase.BUFFERING) && !pb.firstFrame) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(56.dp) }
        }

        if (pb.phase == TvLivePlayback.Phase.FAILED) {
            // The phone's rule (owner, 2026-11-23): a channel that could
            // not play gets the GLITCH screen, not plain text — Retry is
            // the viewer's call (OK), Channels sits beside it (MENU).
            TvGlitch(
                Modifier.fillMaxSize(),
                title = "COULD NOT PLAY",
                sub = pb.message.ifBlank { "these channels could not play" },
                hint = "Your connection may be slow, or the channels are down right now. Press OK to retry.",
                secondaryLabel = "Channels",
                onSecondary = { listOpen = true },
                autoRetry = false,
                onRetry = { pb.retry() },
            )
        }

        if (controls && pb.phase != TvLivePlayback.Phase.FAILED) {
            // Paused gets the universal sign: a big play button in the middle
            // of the picture, readable from across the room. The live bar was
            // text-only and the owner asked where the buttons were
            // (2026-11-25) — the film player's own Play/Pause icons now
            // appear here too.
            if (pb.phase == TvLivePlayback.Phase.PAUSED) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(84.dp).background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiveIconPlay(44.dp)
                    }
                }
            }
            // Top: what you are watching — on a scrim, so the words never fight
            // the channel's own graphics underneath (owner's no-overlap rule).
            Box(
                Modifier.align(Alignment.TopStart).fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
                        ),
                    ),
            ) {
            Row(
                Modifier.fillMaxWidth().padding(40.dp, 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    route.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.background(if (route.vod) Mh.Surface else Mh.Red, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(if (route.vod) "REPLAY" else "LIVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
            }
            // The channel chips ride under the top bar, exactly as
            // on the phone's fullscreen player — a SPORTS row: a
            // match's channels are its servers. A Live TV channel's
            // own list never rides the picture (owner, 2026-11-26;
            // the phone's rule since 2026-11-23).
            if (controls && route.sports && (pb.channel?.servers?.size ?: 0) > 1) {
                LazyRow(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(top = 96.dp),
                    contentPadding = PaddingValues(horizontal = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pb.channel?.servers ?: emptyList(), key = { i, s -> i.toString() + s.name }) { i, s ->
                        LiveChip(s.name, i == pb.serverIdx, { pb.pickServer(i) }, { chipFocused = it })
                    }
                }
            }
            // Bottom: the channel, the clock for a recording, and the remote's map —
            // on the matching bottom scrim, clear of the channel's own ticker.
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                        ),
                    ),
            ) {
            Row(Modifier.fillMaxWidth().padding(40.dp, 30.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                Text(
                    // A match's bar names the channel being watched (the
                    // picked server); a TV channel names itself.
                    if (route.sports) {
                        pb.channel?.servers?.getOrNull(pb.serverIdx)?.name ?: pb.channel?.name ?: ""
                    } else {
                        pb.channel?.name ?: ""
                    },
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (pb.phase == TvLivePlayback.Phase.PAUSED) "Paused" else "Playing",
                        color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                    if (pb.durationMs > 0 && (route.sports || route.vod)) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            liveClock(pb.positionMs) + " / " + liveClock(pb.durationMs),
                            color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    // Behind the live edge the bar says so, with the way back:
                    // the phone's Go Live, here as a pill + a dial row.
                    // Sports only — a Live TV channel is never "behind".
                    if (route.sports && !route.vod && pb.durationMs > 0 && pb.durationMs - pb.positionMs > 10_000) {
                        Spacer(Modifier.width(14.dp))
                        Box(
                            Modifier.background(Mh.Red, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text("GO LIVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "-" + liveClock(pb.durationMs - pb.positionMs) + " · MENU → Go Live",
                            color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (!route.sports || route.vod || pb.durationMs - pb.positionMs <= 10_000) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (route.sports || route.vod) {
                                "OK Play/Pause · Up/Down Channel · Left/Right Seek · MENU Menu"
                            } else {
                                "OK Play/Pause · Up/Down Channel · MENU Menu"
                            },
                            color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                // The icon row — the PHONE Live player's own (owner,
                // 2026-11-26): its white glyphs in its order — picture
                // fit at the left, the transport cluster in the middle
                // (Prev, Rew, Play/Pause, Next, Ffwd), the settings gear
                // at the right. PiP and Fullscreen are the phone's own
                // and stay off TV (platform, not a gap). The gear opens
                // the Menu panel (Quality / Audio / Channels / Go Live).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveBarButton(46.dp, { fitMode = (fitMode + 1) % 3; poke() }, { barButtonFocused = it }) { LiveIconResize(26.dp) }
                    Spacer(Modifier.weight(1f))
                    LiveBarButton(
                        46.dp,
                        {
                            val n = (pb.channel?.servers?.size ?: 1).coerceAtLeast(1)
                            if (route.sports) pb.pickServer((pb.serverIdx - 1 + n) % n) else pb.prev()
                            poke()
                        },
                        { barButtonFocused = it },
                        enabled = if (route.sports) (pb.channel?.servers?.size ?: 0) > 1 else pb.channels.size > 1,
                    ) {
                        val many = if (route.sports) (pb.channel?.servers?.size ?: 0) > 1 else pb.channels.size > 1
                        LiveIconPrev(26.dp, if (many) Color.White else Color.White.copy(alpha = 0.35f))
                    }
                    Spacer(Modifier.width(10.dp))
                    LiveBarButton(46.dp, { pb.seekBy(-10_000); poke() }, { barButtonFocused = it }, enabled = pb.canSeekBack) {
                        LiveIconRew(26.dp, if (pb.canSeekBack) Color.White else Color.White.copy(alpha = 0.35f))
                    }
                    Spacer(Modifier.width(10.dp))
                    LiveBarButton(
                        56.dp,
                        { if (pb.phase == TvLivePlayback.Phase.FAILED) pb.retry() else pb.toggle(); poke() },
                        { barButtonFocused = it },
                        Modifier.focusRequester(playBtnReq),
                    ) {
                        if (pb.phase == TvLivePlayback.Phase.PAUSED) LiveIconPlay(32.dp) else LiveIconPause(32.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    LiveBarButton(
                        46.dp,
                        {
                            val n = (pb.channel?.servers?.size ?: 1).coerceAtLeast(1)
                            if (route.sports) pb.pickServer((pb.serverIdx + 1) % n) else pb.next()
                            poke()
                        },
                        { barButtonFocused = it },
                        enabled = if (route.sports) (pb.channel?.servers?.size ?: 0) > 1 else pb.channels.size > 1,
                    ) {
                        val many = if (route.sports) (pb.channel?.servers?.size ?: 0) > 1 else pb.channels.size > 1
                        LiveIconNext(26.dp, if (many) Color.White else Color.White.copy(alpha = 0.35f))
                    }
                    Spacer(Modifier.width(10.dp))
                    LiveBarButton(46.dp, { pb.seekBy(10_000); poke() }, { barButtonFocused = it }, enabled = pb.canSeekForward) {
                        LiveIconFfwd(26.dp, if (pb.canSeekForward) Color.White else Color.White.copy(alpha = 0.35f))
                    }
                    Spacer(Modifier.weight(1f))
                    LiveBarButton(46.dp, { listOpen = true; poke() }, { barButtonFocused = it }) { LiveIconSettings(26.dp) }
                }
                Spacer(Modifier.height(10.dp))
                // The progress line — the PHONE Live player's own
                // (owner, 2026-11-22, in its code): a WHITE line with a
                // round white knob, the Live word at its left (or how
                // far behind, in grey) and the clock at its right. On a
                // stream with no window the knob sits pinned at the end,
                // the phone's own rule for Live TV.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val behindMs = if (route.sports && !route.vod && pb.durationMs > 0) pb.durationMs - pb.positionMs else 0L
                    when {
                        route.vod -> Text(
                            "Replay", color = Mh.TextSecondary, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium, softWrap = false,
                        )
                        behindMs > 1_000 -> Text(
                            "-" + liveClock(behindMs), color = Color(0xFFBEBEBE), fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium, softWrap = false,
                        )
                        else -> Text(
                            "Live", color = Mh.Red, fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.bodyMedium, softWrap = false,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    BoxWithConstraints(Modifier.weight(1f).height(20.dp)) {
                        // A Live TV channel is never behind: its knob
                        // sits at the live edge, always (owner,
                        // 2026-11-26; the phone's own rule).
                        val frac = if (!route.sports && !route.vod) {
                            1f
                        } else if (pb.durationMs > 0) {
                            (pb.positionMs.toFloat() / pb.durationMs).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                        Box(
                            Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp)
                                .clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f)),
                        ) {
                            Box(Modifier.fillMaxWidth(frac).height(4.dp).background(Color.White))
                        }
                        Box(
                            Modifier.align(Alignment.CenterStart)
                                .offset(x = (maxWidth * frac - 7.dp).coerceIn(0.dp, (maxWidth - 13.dp).coerceAtLeast(0.dp)))
                                .size(13.dp).clip(CircleShape).background(Color.White),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            !route.sports && !route.vod -> liveClock(pb.elapsedMs)
                            pb.durationMs > 0 -> liveClock(pb.durationMs)
                            else -> liveClock(pb.positionMs)
                        },
                        color = Color(0xFFBEBEBE), fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium, softWrap = false,
                    )
                }
                }
            }
            }
        }

        // The dial: every channel of this event or source, the current one marked.
        if (listOpen) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))) {
                Column(
                    Modifier.align(Alignment.CenterEnd).width(430.dp).fillMaxHeight()
                        .background(Mh.Page).padding(24.dp),
                ) {
                    Text("Menu", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (route.sports && !route.vod && pb.durationMs > 0 && pb.durationMs - pb.positionMs > 10_000) {
                            item {
                                Surface(
                                    onClick = { pb.goLive(); listOpen = false },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = Mh.Red,
                                        focusedContainerColor = Color.White,
                                        focusedContentColor = Color.Black,
                                    ),
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("GO LIVE", fontWeight = FontWeight.Black, style = MaterialTheme.typography.bodyLarge)
                                        Spacer(Modifier.width(10.dp))
                                        Text("back to the live edge", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                        if (pb.qualityHeights.isNotEmpty()) {
                            item { SectionLabel("Quality") }
                            item {
                                MenuRow(
                                    label = "Auto",
                                    note = if (pb.playingHeight > 0) "${pb.playingHeight}p now" else "",
                                    selected = pb.heightCap == 0,
                                    onClick = { pb.setQuality(0); listOpen = false },
                                )
                            }
                            items(pb.qualityHeights, key = { "q$it" }) { h ->
                                MenuRow(
                                    label = "${h}p",
                                    note = "",
                                    selected = pb.heightCap == h,
                                    onClick = { pb.setQuality(h); listOpen = false },
                                )
                            }
                        }
                        if (pb.audios.size > 1) {
                            item { SectionLabel("Audio") }
                            itemsIndexed(pb.audios, key = { i, a -> "a$i" }) { _, a ->
                                MenuRow(
                                    label = a.label,
                                    note = "",
                                    selected = a.selected,
                                    onClick = { pb.setAudio(a); listOpen = false },
                                )
                            }
                        }
                        item { SectionLabel("Channels") }
                        // A match's channels are its servers; a TV
                        // player's are the source's channels.
                        val entries = if (route.sports) {
                            (pb.channel?.servers ?: emptyList()).mapIndexed { i, s -> Triple(s.name, s.tag, i) }
                        } else {
                            pb.channels.mapIndexed { i, c -> Triple(c.name, c.tag, i) }
                        }
                        itemsIndexed(entries, key = { i, e -> i.toString() + e.first }) { i, e ->
                            val current = if (route.sports) i == pb.serverIdx else i == pb.channelIdx
                            Surface(
                                onClick = { if (route.sports) pb.pickServer(i) else pb.pick(i); listOpen = false },
                                modifier = if (current) Modifier.focusRequester(currentRowReq) else Modifier,
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (current) Mh.Red.copy(alpha = 0.25f) else Mh.Surface,
                                    focusedContainerColor = Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text((i + 1).toString(), color = Mh.TextDim, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(Modifier.width(14.dp))
                                    Text(e.first, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (e.second.isNotBlank()) {
                                        Spacer(Modifier.width(10.dp))
                                        Text(e.second, color = Mh.Red, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One icon button of the Live bar: the phone Live player's white
 *  glyph on nothing — focus alone draws the soft disc TV needs to
 *  show where the remote is. */
@Composable
private fun LiveBarButton(
    box: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyph: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.22f),
        ),
        modifier = modifier.size(box).onFocusChanged { onFocus(it.isFocused) },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { glyph() }
    }
}

/** One channel chip of the top row: the phone full screen's chip —
 *  the playing channel in red, the focused one in white. */
@Composable
private fun LiveChip(
    name: String,
    current: Boolean,
    onClick: () -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (current) Mh.Red else Color(0xCC22252B),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        modifier = Modifier.onFocusChanged { onFocus(it.isFocused) },
    ) {
        Text(
            name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/** The seek step for a remote key: 10 s, growing the longer the key
 *  is held (its repeat count), capped at 60 s — the film player's
 *  own step rule, so a held button cuts through a long window. */
private fun liveStep(repeat: Int): Long = (10_000L * (1 + repeat / 6)).coerceAtMost(60_000L)

/** A section label inside the player's Menu panel. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text, color = Mh.TextDim, style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
    )
}

/** One pickable row in the Menu panel (Quality / Audio), the channel
 *  rows' own shape, with a tick on the pick that is in force. */
@Composable
private fun MenuRow(label: String, note: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Surface,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (note.isNotBlank()) {
                Text(note, color = Mh.TextDim, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(10.dp))
            }
            if (selected) androidx.tv.material3.Icon(TvIcons.Check, null, Modifier.size(20.dp))
        }
    }
}
