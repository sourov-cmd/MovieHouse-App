package dev.sourovstore.moviehouse.ui.player

import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

/**
 * Playback inside the detail page's artwork, the way Netflix starts a title in place
 * rather than throwing you straight into a full screen. The picture is fitted, never
 * cropped. The expand control hands the same position over to the full player.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlinePlayer(
    type: String,
    id: Int,
    season: Int?,
    episode: Int?,
    /** The extra catalogue's own id, when this title came from there; keys the resume. */
    mbId: String? = null,
    /**
     * The title as our own catalogue names it, so the origin library can be asked for a
     * title this player was handed by id alone. Blank means do not ask by name — never
     * guess, because a guessed name is how another film's video arrives.
     */
    titleHint: String = "",
    /** This episode's runtime in minutes, used only to refuse an answer of the wrong length. */
    episodeRuntimeMin: Int? = null,
    onExpand: (positionMs: Long) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // Coming back from the full screen player, the measured list, the running server and
    // the exact position are already in hand, so this starts playing with no search and
    // no loading at all.
    val handoff = remember(type, id, season, episode) { Handoff.matches(type, id, season, episode) }
    var sources by remember {
        mutableStateOf(
            if (handoff) Handoff.sources else PlayCache.get(type, id, season, episode)?.sources ?: emptyList()
        )
    }
    var chosen by remember {
        mutableStateOf(
            if (handoff) Handoff.sources.firstOrNull { it.url == Handoff.chosenUrl } ?: bestOf(Handoff.sources) else null
        )
    }
    var status by remember { mutableStateOf(if (handoff) "" else "Finding the best server") }
    var seekTarget by remember { mutableLongStateOf(if (handoff) Handoff.positionMs else -1L) }
    var attempt by remember { mutableIntStateOf(0) }
    var containerAttempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setRenderersFactory(
                // Match the full player: a 4K FebBox file is HEVC (often HDR10/Dolby Vision)
                // with E-AC3/DTS audio, and when a handset lacks the exact hardware decoder
                // the inline player used to sit in STATE_BUFFERING forever ("loads but never
                // plays"). Decoder fallback lets Media3 walk to the next decoder, including a
                // software one where the device ships it, instead of giving up. It costs the
                // 1080p/DASH sources nothing because they never trigger a fallback.
                androidx.media3.exoplayer.DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(true)
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    // The ceiling only. 120 s of 1080p held ahead is tens of megabytes of
                    // memory and of someone's data, and a page like this is often left after
                    // a minute. 60 s is still above ExoPlayer's own default of 50 s, so a
                    // network dip is absorbed exactly as before, and the two numbers that
                    // decide how fast playback STARTS are untouched.
                    .setBufferDurationsMs(20_000, 60_000, 1_500, 4_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build().apply { playWhenReady = true }
    }

    DisposableEffect(Unit) {
        onDispose {
            Settings.saveProgress(type, id, season, episode, player.currentPosition, player.duration, mbId)
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        // A MovieBox-only title is unknown to the gateway by definition, so the calls
        // below can only 404. They used to run anyway, and their round trips were pure
        // dead time before MovieBox was even asked. Skip straight to MovieBox.
        // The origin library, asked for every title and every episode, at the same time as
        // the gateway — see the same change in PlayerScreen for why: it used to be asked
        // only for cards that came out of its own catalogue, which left every episode
        // after the first of every TMDB series with the gateway as its only chance.
        val mbEntry = MbRegistry.get(id)
        val mbOnly = mbEntry != null
        val epRuntime = episodeRuntimeMin
        val mbJob = async {
            runCatching {
                val mb = mbEntry
                if (mb != null) MovieBoxClient.resolve(
                    type, mb.title, mb.year, season, episode, startIndex = 1,
                    knownSubjectId = mb.subjectId, knownDetailPath = mb.detailPath,
                    expectMin = epRuntime,
                ) else if (titleHint.isNotBlank()) {
                    var facts = TitleFacts.get(type, id)
                    if (facts == null && id > 0) {
                        runCatching { Api.title(type, id) }.getOrNull()?.let { d ->
                            TitleFacts.put(type, id, d.year, d.runtime, d.originalTitle)
                            facts = TitleFacts.get(type, id)
                        }
                    }
                    MovieBoxClient.resolve(
                        type, titleHint, facts?.year, season, episode, startIndex = 900,
                        expectMin = epRuntime ?: facts?.runtimeMin,
                        originalTitle = facts?.originalTitle,
                    )
                } else emptyList()
            }.getOrNull().orEmpty()
        }
        if (chosen == null && sources.any { it.ok == true }) { chosen = bestOf(sources); status = "" }
        if (chosen == null && !mbOnly) {
            runCatching { Api.play(type, id, season, episode) }
                .onSuccess {
                    if (it.sources.isNotEmpty()) {
                        sources = it.sources
                        if (it.sources.any { s2 -> s2.ok == true }) { chosen = bestOf(it.sources); status = "" }
                    }
                }
                .onFailure { }
        }
        if (!mbOnly) runCatching { Api.play(type, id, season, episode, full = true) }
            .onSuccess { full ->
                if (full.sources.isNotEmpty()) {
                    PlayCache.put(type, id, season, episode, full)
                    sources = full.sources
                    val best = bestOf(full.sources)
                    if (best != null && (chosen == null || (!ready && best.url != chosen?.url))) {
                        chosen = best; attempt = 0; containerAttempt = 0; status = ""
                    }
                }
                // The failure report waits until the origin has answered too — see below.
            }
        val mbFound = runCatching { mbJob.await() }.getOrNull().orEmpty()
        if (mbFound.isNotEmpty()) {
            val merged = (mbFound + sources).distinctBy { it.url }
            val ordered = runCatching { SourceRace.order(merged, want = SourceRace.wantedEdition(titleHint)) }.getOrNull() ?: merged
            PlayCache.put(type, id, season, episode, PlayResponse(sources = ordered))
            sources = ordered
            val pick = bestOf(ordered)
                ?: ordered.firstOrNull { s -> s.ok != false }
                ?: ordered.firstOrNull { s -> s.usable }
            if (pick != null && (chosen == null || (!ready && pick.url != chosen?.url))) {
                chosen = pick; failed = false; status = ""
                attempt = 0; containerAttempt = 0
            } else if (chosen != null) { failed = false; status = "" }
        }
        if (chosen == null) {
            failed = true
            status = if (mbOnly) "Could not reach MovieHouse" else "No server has this yet"
        }
    }

    /*
     * One step up after the start, never a step down, never a different edition.
     * -------------------------------------------------------------------------
     * The start pins the fastest proven source (SourceRace.order), which is what makes the
     * tap instant — and it can be a 480p file while a 1080p of the same edition sits right
     * behind it, proven and reachable. The owner's rule (2026-09-15): never leave a viewer
     * on a lower picture when a higher one of the same edition is reachable. So once the
     * picture is up and has had a few seconds to settle, the best taller proven source of
     * the same edition takes over at the same position. Once per title: a second swap
     * would mean the list changed under us, and failover already handles that.
     */
    var upgraded by remember { mutableStateOf(false) }
    LaunchedEffect(ready, sources) {
        if (!ready || upgraded) return@LaunchedEffect
        val cur = chosen ?: return@LaunchedEffect
        delay(4000)
        if (!ready || chosen?.url != cur.url) return@LaunchedEffect
        val better = sources.filter {
            it.url != cur.url && !it.brokenUpstream && it.ok == true &&
                it.label == cur.label && (it.height ?: 0) > (cur.height ?: 0)
        }.sortedWith(compareBy({ SourceRace.shapeRank(it) }, { -(it.height ?: 0) })).firstOrNull()
        if (better != null) {
            upgraded = true
            chosen = better; attempt = 0; containerAttempt = 0
        }
    }

    LaunchedEffect(chosen?.url, attempt, containerAttempt) {
        val s = chosen ?: return@LaunchedEffect
        val http = httpFactory(s.headers)
        // Same rule as the full player: say what the container is instead of leaving
        // Media3 to guess it from a URL that carries no file extension.
        val ladder = containerLadder(s.type, s.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val item = MediaItem.Builder().setUri(s.url).apply { if (mime != null) setMimeType(mime) }.build()
        val keep = player.currentPosition
        player.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(item))
        player.prepare()
        val resume = when {
            seekTarget >= 0 -> seekTarget
            keep > 3000 -> keep
            else -> Settings.loadProgress(type, id, season, episode, mbId)
        }
        if (resume > 3000) player.seekTo(resume)
        seekTarget = -1L
        status = ""
        player.play()
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                ready = state == Player.STATE_READY
                if (state == Player.STATE_READY) duration = player.duration.coerceAtLeast(0)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                val playable = sources.filter { it.ok != false }
                val at = playable.indexOfFirst { it.url == chosen?.url }
                val ladder = containerLadder(chosen?.type, chosen?.mime)
                when {
                    isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size -> containerAttempt += 1
                    attempt == 0 -> attempt = 1
                    at >= 0 && at + 1 < playable.size -> { chosen = playable[at + 1]; attempt = 0; containerAttempt = 0 }
                    else -> failed = true
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    LaunchedEffect(Unit) {
        while (true) { position = player.currentPosition; delay(800) }
    }

    // Fail over on a silent stall, not only on a thrown error. A 4K FebBox file whose audio
    // the device cannot decode (E-AC3/DTS) never raises onPlayerError: it simply sits in
    // STATE_BUFFERING with playWhenReady true and no error at all, which is exactly the
    // "4K loads but never plays" the full player already guards against but the inline one
    // did not. Give the source its own grace window (short for hostile-audio 4K, long for a
    // REMUX), then advance to the next playable source carrying the position across. This
    // touches nothing that is already playing: a source that reaches STATE_READY resets the
    // counter and is left completely alone.
    LaunchedEffect(chosen?.url) {
        var stalledFor = 0
        val grace = chosen?.stallGraceSec ?: 9
        while (true) {
            delay(1000)
            val stuck = !ready && playing && !failed && chosen != null
            stalledFor = if (stuck) stalledFor + 1 else 0
            if (stalledFor < grace) continue
            stalledFor = 0
            val playable = sources.filter { it.ok != false }
            val at = playable.indexOfFirst { it.url == chosen?.url }
            if (at >= 0 && at + 1 < playable.size) {
                seekTarget = player.currentPosition
                chosen = playable[at + 1]; attempt = 0; containerAttempt = 0
            }
        }
    }

    LaunchedEffect(controls, playing) { if (controls && playing) { delay(3000); controls = false } }

    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            .clickable { controls = !controls }
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also {
                    player.setVideoSurfaceView(it)
                    player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // The small player says what it is doing too, instead of sitting on a black box.
        if (!ready && !failed) {
            Column(Modifier.matchParentSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MhRed, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(status, color = Color.White, fontSize = 11.sp)
                }
            }
        }
        if (failed) {
            Box(Modifier.matchParentSize().padding(horizontal = 24.dp), Alignment.Center) {
                Text(
                    "We tried every server and none of them would play this. Please tell us at support@sourovstore.dev",
                    color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center
                )
            }
        }

        if (controls) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.28f))) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Round { Handoff.clear(); onClose() } // close
                    Round(expand = true) {
                        Handoff.put(type, id, season, episode, player.currentPosition, sources, chosen?.url)
                        onExpand(player.currentPosition)
                    }
                }
                Box(
                    Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { if (playing) player.pause() else player.play() },
                    contentAlignment = Alignment.Center
                ) { if (playing) IconPause(20.dp) else IconPlay(20.dp, Color.White) }

                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fmtShort(position), color = Color.White, fontSize = 10.sp)
                    Spacer(Modifier.width(8.dp))
                    // Draggable, because scrubbing is the one control this small player
                    // genuinely needs.
                    Box(
                        Modifier.weight(1f).height(22.dp)
                            .pointerInput(duration) {
                                if (duration <= 0) return@pointerInput
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                    player.seekTo((f * duration).toLong())
                                }
                            }
                            .pointerInput(duration) {
                                if (duration <= 0) return@pointerInput
                                detectTapGestures { o ->
                                    val f = (o.x / size.width).coerceIn(0f, 1f)
                                    player.seekTo((f * duration).toLong())
                                }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f)))
                        val f = if (duration > 0) position.toFloat() / duration else 0f
                        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(3.dp).clip(RoundedCornerShape(2.dp)).background(MhRed))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (muted) "Unmute" else "Mute",
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.clickable { muted = !muted; player.volume = if (muted) 0f else 1f }
                    )
                }
            }
        }
    }
}

@Composable
private fun Round(expand: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { if (expand) IconExpand(16.dp) else IconClose(14.dp, Color.White) }
}

private fun fmtShort(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return String.format("%d:%02d", t / 60, t % 60)
}
