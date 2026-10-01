package dev.sourovstore.moviehouse.tv.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MbRegion
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.MemoryProfile
import kotlinx.coroutines.delay

/** One clip in the feed: the title it belongs to and the file that plays. */
class TvClip(val card: Card, val clip: MovieBoxMobile.Clip)

/** The feed survives opening a title and coming back (same idea as the phone's ClipsMemory). */
private object TvClipsMemory {
    var subjects: List<Card> = emptyList()
    var feed: List<TvClip> = emptyList()
    var page = 0
    var next = 0
    var more = true
    var at = 0
}

/**
 * Pure, tested: which file of a clip a TV plays. The best rung at or under [cap] lines
 * (720 on a weak box, 1080 otherwise); the clip's default file when it lists no rungs.
 */
fun clipUrlFor(clip: MovieBoxMobile.Clip, cap: Int): String {
    val fits = clip.variants
        .mapNotNull { v -> v.resolution.trim().toIntOrNull()?.let { it to v } }
        .filter { it.first <= cap }
        .maxByOrNull { it.first }
    return fits?.second?.url ?: clip.url
}

/**
 * CLIPS ON TV (v1.1, phone parity) — their short vertical episodes, one after another.
 * ======================================================================================
 * Same feed as the phone (MovieBoxClient.clipsShelf → one clip per title, the title's first
 * episode, ordered by ClipTaste with the viewer's own language first), adapted to a remote:
 *
 *   Up / Down    previous / next clip           OK          pause / play (the first button)
 *   Right        the buttons: full title, My List            end of a clip  the next one starts
 *
 * The picture keeps its own shape (a 9:16 clip stands in the middle of the screen, nothing
 * is stretched or cut) on a wash of its own colours. ONE player follows the current clip and
 * its buffer is sized by the box's memory, like the film player.
 */
@OptIn(UnstableApi::class)
@Composable
fun ClipsScreen(onOpen: (Card) -> Unit) {
    val ctx = LocalContext.current
    var subjects by remember { mutableStateOf(TvClipsMemory.subjects) }
    var feed by remember { mutableStateOf(TvClipsMemory.feed) }
    var at by remember { mutableIntStateOf(TvClipsMemory.at) }
    var working by remember { mutableStateOf(feed.isEmpty()) }
    var failed by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val mem = MemoryProfile.current
    val cap = if (mem.tier == MemoryProfile.Tier.LOW) 720 else 1080

    val player = remember {
        ExoPlayer.Builder(ctx)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(8_000, 20_000, 1_500, 2_500)
                    .setTargetBufferBytes(minOf(mem.videoBufferBytes, 24 shl 20))
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            )
            .build()
    }

    suspend fun loadSubjects(): Boolean {
        if (!TvClipsMemory.more) return false
        val next = TvClipsMemory.page + 1
        val got = runCatching { MovieBoxClient.clipsShelf(next) }.getOrNull() ?: return false
        val made = MovieBoxCards.cards(got.hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        val mine = MbRegion.languageCode()
        val ordered = if (mine.isBlank()) ClipTaste.order(made) else {
            val (ours, rest) = made.partition { MbRegion.language(it.mbLang) == mine }
            ClipTaste.order(ours) + ClipTaste.order(rest)
        }
        subjects = subjects + ordered
        TvClipsMemory.page = next
        TvClipsMemory.more = got.hasMore
        return true
    }

    /** One clip per title, the title's first episode — the phone's rule (owner, 2026-09-16). */
    suspend fun fill(target: Int) {
        var rounds = 0
        while (feed.size < target && rounds < 12) {
            rounds++
            if (TvClipsMemory.next >= subjects.size && !loadSubjects()) return
            if (TvClipsMemory.next >= subjects.size) return
            val card = subjects[TvClipsMemory.next]
            TvClipsMemory.next++
            val id = card.mbId ?: continue
            val clips = runCatching { MovieBoxClient.clipsOf(id) }.getOrNull().orEmpty()
            val first = clips.firstOrNull() ?: continue
            feed = feed + TvClip(card, first)
        }
    }

    var retries by remember { mutableIntStateOf(0) }
    LaunchedEffect(Settings.familyMode, retries) {
        if (feed.isEmpty()) {
            working = true
            fill(6)
            working = false
            failed = feed.isEmpty()
        }
    }
    LaunchedEffect(at, feed.size) {
        TvClipsMemory.subjects = subjects; TvClipsMemory.feed = feed; TvClipsMemory.at = at
        if (feed.isNotEmpty() && at >= feed.size - 3) fill(feed.size + 6)
    }

    val current = feed.getOrNull(at)
    LaunchedEffect(current?.clip?.miniId) {
        val item = current ?: return@LaunchedEffect
        runCatching {
            player.setMediaItem(MediaItem.fromUri(clipUrlFor(item.clip, cap)))
            player.prepare()
            player.playWhenReady = true
            paused = false
        }
        // What the viewer watches leans the feed their way (the phone's ClipTaste).
        delay(8_000)
        if (feed.getOrNull(at)?.clip?.miniId == item.clip.miniId) runCatching { ClipTaste.watched(item.card.mbGenres) }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED && at < feed.size - 1) at++
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { paused = !isPlaying && player.playWhenReady.not() }
            // A file that will not open is not a black page: the dead clip leaves the feed.
            override fun onPlayerError(error: PlaybackException) {
                val i = at
                if (feed.getOrNull(i) != null) feed = feed.filterIndexed { k, _ -> k != i }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(player) {
        while (true) {
            val d = player.duration
            progress = if (d > 0) (player.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            delay(400)
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player.release() }
    }

    val playFr = remember { FocusRequester() }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionDown, Key.ChannelDown -> { if (at < feed.size - 1) at++; true }
                    Key.DirectionUp, Key.ChannelUp -> { if (at > 0) at--; true }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        if (player.isPlaying) player.pause() else player.play(); paused = !player.isPlaying; true
                    }
                    else -> false
                }
            },
    ) {
        if (current == null) {
            if (working) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
            else if (failed) CenterMessage("No clips came back this time. Check the connection and try again.") {
                MhButton("Try again", primary = true) { TvClipsMemory.more = true; failed = false; feed = emptyList(); retries++ }
            }
            return@Box
        }
        AmbientWash(current.card.blur, Modifier.fillMaxSize(), alpha = 0.55f)
        Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        val ar = if (current.clip.width > 0 && current.clip.height > 0) current.clip.width.toFloat() / current.clip.height else 9f / 16f
        // Three columns, so the title and the buttons never sit on the picture (lab v1.1: a
        // centred clip with the panel pinned to the right edge overlapped the video).
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // Left: where you are and how to move.
            Column(Modifier.weight(1f).padding(start = 40.dp, end = 20.dp)) {
                Text("Clips", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text("${at + 1} of ${feed.size}${if (TvClipsMemory.more) "+" else ""}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(22.dp))
                Hint(TvIcons.ChevronUp, "Previous clip", at > 0)
                Spacer(Modifier.height(8.dp))
                Hint(TvIcons.ChevronDown, "Next clip", at < feed.size - 1)
            }
            Box(
                Modifier.padding(vertical = 18.dp).fillMaxHeight().widthIn(max = 420.dp)
                    .aspectRatio(ar, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(14.dp)).background(Color.Black),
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
                            this.player = player
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.player = null },
                )
                if (buffering) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner(32.dp) }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                    Box(Modifier.fillMaxWidth(progress).height(3.dp).background(Mh.Red))
                }
            }
            // Right: the title, and what you can do with it.
            Column(Modifier.weight(1f).padding(start = 24.dp, end = 32.dp)) {
                Text(
                    MovieBoxCards.plainTitle(current.card.title), style = MaterialTheme.typography.titleLarge,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                val ep = current.clip.ep
                Text(
                    listOfNotNull(if (ep > 0) "Episode $ep" else null, current.card.mbGenres.take(2).joinToString(" / ").ifBlank { null }).joinToString("  \u00b7  "),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.focusGroup()) {
                    HeroButton(null, if (paused) TvIcons.Play else TvIcons.Pause, solid = true, modifier = Modifier.focusRequester(playFr)) {
                        if (player.isPlaying) player.pause() else player.play()
                        paused = !player.isPlaying
                    }
                    HeroButton("Full title", TvIcons.Info, solid = false) { player.pause(); onOpen(current.card) }
                    var inList by remember(current.card.mbId) { mutableStateOf(MyList.contains(current.card)) }
                    HeroButton(null, if (inList) TvIcons.Tick else TvIcons.Plus, solid = false) { inList = MyList.toggle(current.card) }
                }
            }
        }
    }
    LaunchedEffect(current != null) { if (current != null) playFr.focusSoon() }
}

@Composable
private fun Hint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, enabled: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(Color(0x26FFFFFF), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (enabled) Color.White else Mh.TextDim, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = if (enabled) Mh.TextSecondary else Mh.TextDim)
    }
}
