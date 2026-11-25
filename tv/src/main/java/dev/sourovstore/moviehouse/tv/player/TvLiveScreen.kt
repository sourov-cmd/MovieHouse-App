package dev.sourovstore.moviehouse.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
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
        TvLivePlayback(ctx.applicationContext, route.channels, route.at, route.startServer, route.vod)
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
    var lastKeyAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val rootReq = remember { FocusRequester() }
    val currentRowReq = remember { FocusRequester() }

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
        if (!listOpen) controls = false
    }

    BackHandler(enabled = true) {
        if (listOpen) listOpen = false else onExit()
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
                when (ev.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { pb.toggle(); poke(); true }
                    Key.DirectionUp -> { pb.next(); poke(); true }
                    Key.DirectionDown -> { pb.prev(); poke(); true }
                    Key.DirectionLeft -> { pb.seekBy(-10_000); poke(); true }
                    Key.DirectionRight -> { pb.seekBy(10_000); poke(); true }
                    Key.Menu -> { listOpen = true; poke(); true }
                    Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> { pb.toggle(); poke(); true }
                    else -> { poke(); false }
                }
            },
    ) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    useController = false
                    keepScreenOn = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update = { it.player = pb.player },
            modifier = Modifier.fillMaxSize(),
        )

        // The spinner belongs to the wait BEFORE the first frame. A live stream
        // re-enters BUFFERING whenever it tops up its buffer while the picture is
        // already moving — gating on the phase alone kept the red arc on screen
        // over playing video (owner's walk, 2026-11-25).
        if ((pb.phase == TvLivePlayback.Phase.RESOLVING || pb.phase == TvLivePlayback.Phase.BUFFERING) && !pb.firstFrame) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(56.dp) }
        }

        if (pb.phase == TvLivePlayback.Phase.FAILED) {
            CenterMessage(pb.message.ifBlank { "This channel is not answering. Press MENU for channels." })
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
                        androidx.tv.material3.Icon(TvIcons.Play, null, Modifier.size(44.dp))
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
                // The state you can SEE: a real play/pause button face in a
                // round badge, the film player's icons, mirroring the phase.
                Box(
                    Modifier.size(46.dp).background(Color.White.copy(alpha = 0.16f), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.tv.material3.Icon(
                        if (pb.phase == TvLivePlayback.Phase.PAUSED) TvIcons.Play else TvIcons.Pause,
                        null, Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                Text(
                    pb.channel?.name ?: "",
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (pb.phase == TvLivePlayback.Phase.PAUSED) "Paused" else "Playing",
                        color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                    if (pb.durationMs > 0) {
                        Spacer(Modifier.width(14.dp))
                        Text(
                            liveClock(pb.positionMs) + " / " + liveClock(pb.durationMs),
                            color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    // Behind the live edge the bar says so, with the way back:
                    // the phone's Go Live, here as a pill + a dial row.
                    if (!route.vod && pb.durationMs > 0 && pb.durationMs - pb.positionMs > 10_000) {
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
                    Spacer(Modifier.weight(1f))
                    Text(
                        "OK Play/Pause · Up/Down Channel · MENU Channels" + if (route.vod || pb.durationMs > 0) " · Left/Right Seek" else "",
                        color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (pb.durationMs > 0) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp))) {
                        Box(
                            Modifier.fillMaxWidth((pb.positionMs.toFloat() / pb.durationMs).coerceIn(0f, 1f))
                                .height(4.dp).background(Mh.Red, RoundedCornerShape(2.dp)),
                        )
                    }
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
                    Text("Channels", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!route.vod && pb.durationMs > 0 && pb.durationMs - pb.positionMs > 10_000) {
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
                        itemsIndexed(pb.channels, key = { i, c -> i.toString() + c.name }) { i, c ->
                            val current = i == pb.channelIdx
                            Surface(
                                onClick = { pb.pick(i); listOpen = false },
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
                                    Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (c.tag.isNotBlank()) {
                                        Spacer(Modifier.width(10.dp))
                                        Text(c.tag, color = Mh.Red, fontWeight = FontWeight.Black, fontSize = 12.sp)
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
