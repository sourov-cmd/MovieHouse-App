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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import dev.sourovstore.moviehouse.tv.ui.Mh
import dev.sourovstore.moviehouse.tv.ui.MhButton
import dev.sourovstore.moviehouse.tv.ui.PlayRequest
import dev.sourovstore.moviehouse.tv.ui.Spinner
import dev.sourovstore.moviehouse.tv.ui.TvIcons
import dev.sourovstore.moviehouse.ui.player.rungLabel
import dev.sourovstore.moviehouse.tv.ui.focusSoon
import kotlinx.coroutines.delay

private enum class Menu { NONE, QUALITY, AUDIO, SUBTITLES }

/**
 * THE TV PLAYER — remote first.
 *
 *  Controls hidden:  OK = pause/play (and show controls) · Left/Right = -10 s / +10 s (held:
 *                    faster) · Up/Down = show controls · Back = leave.
 *  Controls shown:   normal focus moves between the seek bar and the buttons; they hide
 *                    after 5 s without a key. Back hides them first.
 *  Media keys (play, pause, fast-forward, rewind, next) work everywhere.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(request: PlayRequest, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val pb = remember(request) { TvPlayback(ctx.applicationContext, request) }
    DisposableEffect(pb) {
        pb.start()
        onDispose { pb.release() }
    }
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(Menu.NONE) }
    var lastKeyAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var upNextDismissed by remember(pb.season, pb.episode) { mutableStateOf(false) }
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

    val next = pb.nextEpisode()
    val remaining = pb.durationMs - pb.positionMs
    val showUpNext = next != null && !upNextDismissed && pb.durationMs > 120_000 &&
        (pb.phase == TvPlayback.Phase.ENDED || (remaining in 1..15_000 && pb.phase == TvPlayback.Phase.PLAYING))
    LaunchedEffect(pb.phase) {
        if (pb.phase == TvPlayback.Phase.ENDED) {
            if (next != null && Settings.autoplayNext && !upNextDismissed) { delay(5_000); if (!upNextDismissed) pb.playEpisode(next.first, next.second) }
            else if (next == null) { delay(1_500); onExit() }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus)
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
                    AKey.KEYCODE_MEDIA_FAST_FORWARD -> { pb.seekBy(step(repeat)); true }
                    AKey.KEYCODE_MEDIA_REWIND -> { pb.seekBy(-step(repeat)); true }
                    AKey.KEYCODE_MEDIA_NEXT -> { next?.let { pb.playEpisode(it.first, it.second) }; true }
                    AKey.KEYCODE_BACK, AKey.KEYCODE_ESCAPE -> when {
                        menu != Menu.NONE -> { menu = Menu.NONE; true }
                        controls && pb.phase == TvPlayback.Phase.PLAYING -> { controls = false; true }
                        else -> { onExit(); true }
                    }
                    else -> if (!controls && menu == Menu.NONE) when (code) {
                        AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                            if (showUpNext) false else { pb.playPause(); controls = true; true }
                        }
                        AKey.KEYCODE_DPAD_LEFT -> { pb.seekBy(-step(repeat)); true }
                        AKey.KEYCODE_DPAD_RIGHT -> { pb.seekBy(step(repeat)); true }
                        AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_DOWN -> { if (showUpNext) false else { controls = true; true } }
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
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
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
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.player = null },
        )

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

        AnimatedVisibility(controls && pb.phase != TvPlayback.Phase.FAILED, enter = fadeIn(), exit = fadeOut()) {
            Controls(pb, request, next, playFocus, menuFocus, onMenu = { menu = it }, onNext = { n -> pb.playEpisode(n.first, n.second) })
        }
        if (!controls && pb.phase != TvPlayback.Phase.FAILED && (pb.phase == TvPlayback.Phase.PAUSED)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 56.dp, vertical = 28.dp)) {
                SeekLine(pb.positionMs, pb.bufferedMs, pb.durationMs, focused = false)
            }
        }
        if (showUpNext && next != null && menu == Menu.NONE) {
            UpNextCard(next, Modifier.align(Alignment.BottomEnd).padding(48.dp),
                onPlay = { pb.playEpisode(next.first, next.second) },
                onDismiss = { upNextDismissed = true })
        }
        if (menu != Menu.NONE) {
            SideMenu(pb, menu, Modifier.align(Alignment.CenterEnd)) { menu = Menu.NONE; controls = true }
        }
    }
    LaunchedEffect(Unit) { rootFocus.focusSoon() }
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
    onMenu: (Menu) -> Unit,
    onNext: (Pair<Int, Int>) -> Unit,
) {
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
                RoundButton(if (playing) TvIcons.Pause else TvIcons.Play, Modifier.focusRequester(playFocus)) { pb.playPause() }
                TextButton("-10s") { pb.seekBy(-10_000) }
                TextButton("+10s") { pb.seekBy(10_000) }
                if (next != null) TextButton("Next episode") { onNext(next) }
                Spacer(Modifier.weight(1f))
                val audioLabel = pb.currentEdition() ?: pb.audios.firstOrNull { it.selected }?.label?.substringBefore(" ·") ?: "Audio"
                if (pb.audios.size > 1 || pb.editions().size > 1) TextButton("Audio: $audioLabel", Modifier.focusRequester(menuFocus.getValue(Menu.AUDIO))) { onMenu(Menu.AUDIO) }
                if (pb.captions.isNotEmpty()) TextButton(
                    pb.captions.getOrNull(pb.captionOn)?.let { "Subtitles: " + it.label.ifBlank { it.language } } ?: "Subtitles",
                    Modifier.focusRequester(menuFocus.getValue(Menu.SUBTITLES)),
                ) { onMenu(Menu.SUBTITLES) }
                TextButton(if (pb.heightCap > 0) "Quality: ${rungLabel(pb.heightCap)}" else if (pb.playingHeight > 0) "Auto (${rungLabel(pb.playingHeight)})" else "Quality", Modifier.focusRequester(menuFocus.getValue(Menu.QUALITY))) { onMenu(Menu.QUALITY) }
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
    ) { Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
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

@Composable
private fun SideMenu(pb: TvPlayback, menu: Menu, modifier: Modifier, onClose: () -> Unit) {
    data class Row_(val label: String, val on: Boolean, val act: () -> Unit)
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
        }
        Menu.NONE -> emptyList()
    }
    val first = remember(menu) { FocusRequester() }
    Column(
        modifier.fillMaxHeight().width(360.dp).background(Color(0xF0141519)).padding(vertical = 32.dp, horizontal = 20.dp),
    ) {
        Text(
            when (menu) { Menu.QUALITY -> "Quality"; Menu.AUDIO -> "Audio"; Menu.SUBTITLES -> "Subtitles"; else -> "" },
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(rows) { i, r ->
                Surface(
                    onClick = { r.act(); onClose() },
                    modifier = Modifier.fillMaxWidth().then(if (r.on || (i == 0 && rows.none { it.on })) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (r.on) Color(0x33E50914) else Color.Transparent, contentColor = Color.White,
                        focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                    ),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (r.on) Icon(TvIcons.Check, null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
    LaunchedEffect(menu) { first.focusSoon() }
}

private fun fmt(ms: Long): String {
    val s = (ms.coerceAtLeast(0) / 1000).toInt()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
