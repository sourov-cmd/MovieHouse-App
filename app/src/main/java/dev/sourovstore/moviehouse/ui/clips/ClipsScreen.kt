package dev.sourovstore.moviehouse.ui.clips

import android.content.Intent
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.DownloadRequest
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.common.IconDownload
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.player.AudioLabels
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clips: the short vertical films, as their own full player.
 * =============================================================================
 * The owner asked for this with a screenshot of Netflix's own Clips tab, and then, on
 * 2026-09-16, held it against the original short-video player feature by feature. What
 * that player really offers was measured live the same day, against his own examples:
 *
 *  - `video.addressList` carries every rung the clip is published in — Delivery King
 *    EP1: 1080/720/480/360 — and the old feed read only the single default file, so
 *    there was no quality choice at all;
 *  - a dubbed short is its own subject, named in `dubs` (Where is Home [Kannada] lists
 *    `Original Audio` and `Bengali dub → 1011335773633364112`), so an audio switch is a
 *    jump to the sibling subject's same episode;
 *  - each feed row carries its own share `link`.
 *
 * So this screen is a player, not just a feed: tap to pause, a draggable progress line,
 * quality, audio, speed, share, download, an episode picker — and the picture held to its
 * own measured shape, never stretched (the old raw SurfaceView let a 1:1 short fill a
 * 9:16 screen, which is the owner's "ভিডিও লাম্বাটে করে দেওয়া হয়েছে").
 *
 * Ordering is [ClipTaste]: a shuffle for a viewer nothing is known about, then the genres
 * they actually watch through come first. One ExoPlayer follows the current page —
 * a player per page runs a phone out of decoders within a dozen swipes.
 */
@OptIn(UnstableApi::class)
@Composable
fun ClipsScreen(
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    /** True while the feed is playing untouched, so the shell can clear the bottom bar. */
    onImmersive: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var subjects by remember { mutableStateOf<List<Card>>(emptyList()) }
    var feed by remember { mutableStateOf<List<ClipItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var nextSubject by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    // The viewer's picks, per feed item where it matters and once for the session where
    // it does not: quality and speed hold across clips (the way the original does it),
    // the audio edition belongs to the subject it was picked on.
    var qualityPick by remember { mutableStateOf<String?>(null) }  // "720" or null = best
    var speed by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(ClipSheet.NONE) }
    val dubsCache = remember { mutableStateMapOf<String, List<MovieBoxMobile.Dub>>() }
    // Captions, per episode of a subject, asked only when the sheet is opened. The chosen
    // track belongs to the clip on screen; a swipe starts the next clip without captions.
    val capsCache = remember { mutableStateMapOf<String, List<SubtitleTrack>>() }
    var subChoice by remember { mutableStateOf<SubtitleTrack?>(null) }
    var subUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var cueText by remember { mutableStateOf("") }

    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
        }
    }
    DisposableEffect(Unit) { onDispose { player.release(); onImmersive(false) } }
    DisposableEffect(player) {
        // The picture is drawn on a plain SurfaceView, which renders no text, so the
        // player's cues are read out and drawn by hand — same approach as the big player.
        val l = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() }.trim()
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    /** Their next page of shorts, ordered for this viewer, adult titles routed away. */
    suspend fun loadSubjects() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.clipsShelf(next) }.getOrNull()
        if (got == null) {
            failed = feed.isEmpty()
        } else {
            val made = MovieBoxCards.cards(
                got.hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
            ).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            subjects = subjects + ClipTaste.order(made)
            page = next
            more = got.hasMore
        }
        loading = false
    }

    /** Fill the feed from the next subject that has playable shorts. */
    suspend fun fillFeed() {
        var guard = 0
        while (feed.size < 40 && guard < 6) {
            guard++
            if (nextSubject >= subjects.size) {
                loadSubjects()
                if (nextSubject >= subjects.size) return
            }
            val card = subjects[nextSubject]
            nextSubject++
            val id = card.mbId ?: continue
            val clips = runCatching { MovieBoxClient.clipsOf(id) }.getOrNull().orEmpty()
            if (clips.isEmpty()) continue
            feed = feed + clips.map { ClipItem(card, it) }
        }
    }

    LaunchedEffect(Settings.familyMode) {
        if (feed.isEmpty()) {
            loadSubjects()
            fillFeed()
        }
    }

    if (feed.isEmpty()) {
        Box(Modifier.fillMaxSize().background(MhBlack), Alignment.Center) {
            if (failed) {
                Text("Clips are not available right now.", color = Color.White, fontSize = 13.sp)
            } else {
                CircularProgressIndicator(color = MhRed)
            }
        }
        return
    }

    val pager = rememberPagerState(pageCount = { feed.size })
    LaunchedEffect(pager.currentPage, feed.size) {
        if (pager.currentPage >= feed.size - 4) fillFeed()
    }

    // What is on this page, and which file of it the picks select.
    val current = feed.getOrNull(pager.currentPage)
    val chosenUrl = current?.let { pickUrl(it.clip, qualityPick) }

    // The player follows the page and the picked file. Position survives a quality
    // switch on the same clip; a new clip starts at the top.
    var lastMini by remember { mutableStateOf("") }
    LaunchedEffect(chosenUrl, subUri) {
        val item = current ?: return@LaunchedEffect
        val url = chosenUrl ?: return@LaunchedEffect
        val keep = if (item.clip.miniId == lastMini) player.currentPosition else 0L
        lastMini = item.clip.miniId
        runCatching {
            val mi = MediaItem.Builder().setUri(url).apply {
                val u = subUri
                if (u != null) setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(u)
                            .setMimeType(MimeTypes.TEXT_VTT)
                            .setLanguage(subChoice?.language?.takeIf { it.isNotBlank() })
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                )
            }.build()
            player.setMediaItem(mi)
            player.prepare()
            if (keep > 0) player.seekTo(keep)
            player.playWhenReady = true
            paused = false
        }
    }
    LaunchedEffect(pager.currentPage) {
        paused = false
        sheet = ClipSheet.NONE
        subChoice = null
        subUri = null
        cueText = ""
        // The editions of this subject, asked once. The menu appears only when they exist.
        val id = current?.clip?.subjectId
        if (id != null && id !in dubsCache) {
            dubsCache[id] = runCatching { MovieBoxClient.dubsOf(id) }.getOrNull().orEmpty()
        }
    }
    LaunchedEffect(speed, chosenUrl) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(paused) {
        player.playWhenReady = !paused
        onImmersive(!paused && sheet == ClipSheet.NONE)
    }
    LaunchedEffect(sheet) { onImmersive(!paused && sheet == ClipSheet.NONE) }
    LaunchedEffect(sheet, pager.currentPage) {
        if (sheet != ClipSheet.SUBS) return@LaunchedEffect
        val c = current?.clip ?: return@LaunchedEffect
        val key = c.subjectId + ":" + c.se + ":" + c.ep
        if (key !in capsCache) {
            capsCache[key] = runCatching { MovieBoxClient.clipCaptions(c.subjectId, c.se, c.ep) }
                .getOrNull().orEmpty()
        }
    }

    // The progress line: read while playing, written by a drag.
    var progress by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    LaunchedEffect(chosenUrl) {
        while (true) {
            if (!scrubbing) {
                val d = player.duration
                progress = if (d > 0) player.currentPosition.toFloat() / d else 0f
            }
            delay(250)
        }
    }

    /*
     * What teaches the taste is watching, not appearing: a clip counts only once the
     * viewer stayed for most of it (60% of its own stated length, capped sanely).
     */
    LaunchedEffect(pager.currentPage, feed.size) {
        val item = feed.getOrNull(pager.currentPage) ?: return@LaunchedEffect
        val seconds = if (item.clip.seconds > 0) item.clip.seconds else 13
        delay((seconds * 600L).coerceIn(4000L, 45000L))
        ClipTaste.watched(item.card.mbGenres)
    }

    VerticalPager(state = pager, modifier = Modifier.fillMaxSize().background(Color.Black)) { index ->
        val item = feed[index]
        Box(Modifier.fillMaxSize()) {
            // The picture in its own measured shape, centred — never stretched. The feed
            // states each file's width and height; a portrait short fills the phone on
            // its own, a square or landscape one gets bars instead of losing its shape.
            val w = item.clip.width
            val h = item.clip.height
            val frame = if (w > 0 && h > 0) {
                Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(w.toFloat() / h)
            } else {
                Modifier.matchParentSize()
            }
            if (index == pager.currentPage) {
                AndroidView(
                    factory = { c -> SurfaceView(c) },
                    update = { sv ->
                        player.setVideoSurfaceView(sv)
                        player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    },
                    modifier = frame,
                )
            } else if (item.clip.cover != null) {
                AsyncImage(
                    model = item.clip.cover,
                    contentDescription = item.card.title,
                    contentScale = ContentScale.Fit,
                    modifier = frame,
                )
            }
            // Tap anywhere: pause and resume, like every short-video player.
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { paused = !paused }
            )
            if (paused && index == pager.currentPage) {
                Box(
                    Modifier.align(Alignment.Center).size(64.dp)
                        .background(Color(0x66000000), CircleShape),
                    Alignment.Center,
                ) { IconPlay(size = 30.dp, tint = Color.White) }
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.70f to Color.Transparent, 1f to Color(0xCC000000))
                )
            )

            // The right-hand rail: the player's own controls, top to bottom.
            if (index == pager.currentPage) {
                val dubs = dubsCache[item.clip.subjectId].orEmpty()
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = bottomInset + 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val best = item.clip.variants.firstOrNull()
                    if (item.clip.variants.size > 1 || best != null) {
                        RailButton(railQualityLabel(item.clip, qualityPick)) { sheet = ClipSheet.QUALITY }
                    }
                    if (dubs.size > 1) {
                        RailButton("Audio") { sheet = ClipSheet.AUDIO }
                    }
                    RailButton(if (speed == 1f) "Speed" else speedName(speed)) { sheet = ClipSheet.SPEED }
                    RailButton(subChoice?.let { subName(it) } ?: "Subs") { sheet = ClipSheet.SUBS }
                    if (item.clip.link != null) {
                        RailIcon({ IconShare(size = 20.dp) }) {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, item.clip.link)
                            }
                            runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
                        }
                    }
                    RailIcon({ IconDownload(size = 20.dp) }) {
                        val v = pickVariant(item.clip, qualityPick)
                        val url = v?.url ?: item.clip.url
                        val meta = DownloadMeta(
                            title = MovieBoxCards.plainTitle(item.card.title),
                            poster = item.clip.cover ?: item.card.poster,
                            type = "clip",
                            mbId = item.clip.subjectId,
                            season = item.clip.se,
                            episode = item.clip.ep,
                            chosenHeight = v?.resolution?.toIntOrNull() ?: 0,
                            estimatedBytes = v?.bytes ?: 0L,
                            durationSec = item.clip.seconds,
                            createdAt = System.currentTimeMillis(),
                        )
                        val request = DownloadRequest.Builder("clip:" + item.clip.miniId, android.net.Uri.parse(url))
                            .setMimeType("video/mp4")
                            .setData(meta.toBytes())
                            .setCustomCacheKey("clip:" + item.clip.miniId)
                            .build()
                        runCatching { Downloads.add(ctx, request) }
                    }
                    RailButton("EP " + item.clip.ep) { sheet = ClipSheet.EPISODES }
                }
            }

            if (index == pager.currentPage && cueText.isNotEmpty()) {
                Text(
                    cueText,
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = bottomInset + 148.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Column(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 76.dp, bottom = bottomInset + 40.dp)
            ) {
                Text(
                    MovieBoxCards.plainTitle(item.card.title),
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (item.clip.ep > 0) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Episode " + item.clip.ep,
                        color = Color(0xFFBDBDBD), fontSize = 11.sp, maxLines = 1,
                    )
                }
                Spacer(Modifier.height(9.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { onOpen(item.card) }
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                ) {
                    Text("Watch all", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // The progress line, draggable, on the current page only.
            if (index == pager.currentPage) {
                Slider(
                    value = progress.coerceIn(0f, 1f),
                    onValueChange = { v -> scrubbing = true; progress = v },
                    onValueChangeFinished = {
                        val d = player.duration
                        if (d > 0) player.seekTo((progress * d).toLong())
                        scrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MhRed,
                        inactiveTrackColor = Color(0x40FFFFFF),
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = bottomInset.coerceAtLeast(2.dp)),
                )
            }
            Spacer(Modifier.height(topInset))
        }
    }

    // The sheets, over everything.
    val item = current
    if (sheet != ClipSheet.NONE && item != null) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { sheet = ClipSheet.NONE }
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color(0xF2141414))
                    .padding(16.dp)
                    .padding(bottom = bottomInset)
            ) {
                when (sheet) {
                    ClipSheet.QUALITY -> {
                        SheetHeading("Quality")
                        val rungs = item.clip.variants
                        if (rungs.isEmpty()) {
                            Text("This clip is published in one file only.", color = MhTextSecondary, fontSize = 12.sp)
                        }
                        rungs.forEach { v ->
                            SheetLine(
                                v.resolution + "P" + (if (v.bytes > 0) "  ·  " + mb(v.bytes) else ""),
                                selected = pickVariant(item.clip, qualityPick)?.url == v.url,
                            ) { qualityPick = v.resolution; sheet = ClipSheet.NONE }
                        }
                    }
                    ClipSheet.AUDIO -> {
                        SheetHeading("Audio")
                        val dubs = dubsCache[item.clip.subjectId].orEmpty()
                        dubs.forEach { d ->
                            SheetLine(
                                AudioLabels.display(AudioLabels.code(d.name.removeSuffix(" dub")) ?: "")
                                    .takeIf { d.name.endsWith(" dub") && !d.original } ?: d.name,
                                selected = d.subjectId == item.clip.subjectId,
                            ) {
                                sheet = ClipSheet.NONE
                                if (d.subjectId != item.clip.subjectId) {
                                    scope.launch {
                                        switchEdition(item, d, pager.currentPage, feed) { feed = it }
                                    }
                                }
                            }
                        }
                        Text(
                            "Languages are this title's own editions; switching keeps your place.",
                            color = MhTextSecondary, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    ClipSheet.SUBS -> {
                        SheetHeading("Subtitles")
                        val key = item.clip.subjectId + ":" + item.clip.se + ":" + item.clip.ep
                        val caps = capsCache[key]
                        when {
                            caps == null ->
                                Text("Looking\u2026", color = MhTextSecondary, fontSize = 12.sp)
                            caps.isEmpty() ->
                                Text("This clip has no subtitles.", color = MhTextSecondary, fontSize = 12.sp)
                            else -> {
                                SheetLine("Off", selected = subChoice == null) {
                                    subChoice = null; subUri = null; cueText = ""; sheet = ClipSheet.NONE
                                }
                                caps.forEach { t ->
                                    SheetLine(subName(t), selected = subChoice == t) {
                                        sheet = ClipSheet.NONE
                                        scope.launch {
                                            val u = runCatching { SubtitleCache.ensure(ctx, t) }.getOrNull()
                                            if (u != null) { subChoice = t; subUri = u }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ClipSheet.SPEED -> {
                        SheetHeading("Speed")
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            SheetLine(speedName(s), selected = speed == s) {
                                speed = s; sheet = ClipSheet.NONE
                            }
                        }
                    }
                    ClipSheet.EPISODES -> {
                        SheetHeading("Episodes")
                        EpisodePicker(item, pager.currentPage, feed,
                            onFeed = { feed = it },
                            onJump = { scope.launch { pager.scrollToPage(it) } },
                            onClose = { sheet = ClipSheet.NONE })
                    }
                    ClipSheet.NONE -> {}
                }
            }
        }
    }
}

// ------------------------------------------------------------------ helpers

private enum class ClipSheet { NONE, QUALITY, AUDIO, SPEED, SUBS, EPISODES }

/** What a caption track is called on the sheet and on the rail. */
private fun subName(t: SubtitleTrack): String =
    t.label.ifBlank { t.language.ifBlank { "Subtitles" } }

/** One page of the feed: the short it belongs to, and the file that plays. */
private class ClipItem(val card: Card, val clip: MovieBoxMobile.Clip)

/** The viewer's rung if this clip has it, else the best the clip is published in. */
private fun pickVariant(clip: MovieBoxMobile.Clip, pick: String?): MovieBoxMobile.ClipVariant? {
    if (clip.variants.isEmpty()) return null
    if (pick != null) clip.variants.firstOrNull { it.resolution == pick }?.let { return it }
    return clip.variants.first()
}

private fun pickUrl(clip: MovieBoxMobile.Clip, pick: String?): String =
    pickVariant(clip, pick)?.url ?: clip.url

private fun railQualityLabel(clip: MovieBoxMobile.Clip, pick: String?): String {
    val v = pickVariant(clip, pick)
    return if (v != null && v.resolution.isNotBlank()) v.resolution + "P" else "Auto"
}

private fun speedName(s: Float): String =
    (if (s == s.toLong().toFloat()) s.toLong().toString() else s.toString()) + "x"

private fun mb(bytes: Long): String {
    val m = bytes / 1_048_576.0
    return if (m >= 100) "${m.toInt()} MB" else String.format("%.1f MB", m)
}

/**
 * Swap this page (and this subject's neighbouring pages) to another language edition:
 * the sibling subject's same episodes, fetched fresh. The viewer's place in the feed
 * stays; a sibling that turns out to hold nothing changes nothing.
 */
private suspend fun switchEdition(
    item: ClipItem,
    dub: MovieBoxMobile.Dub,
    at: Int,
    feed: List<ClipItem>,
    onFeed: (List<ClipItem>) -> Unit,
) {
    val page = ((item.clip.ep - 1).coerceAtLeast(0) / 10) + 1
    val got = runCatching { MovieBoxClient.clipsOf(dub.subjectId, page) }.getOrNull().orEmpty()
    if (got.isEmpty()) return
    val byEp = got.associateBy { it.ep }
    val out = feed.toMutableList()
    for (i in out.indices) {
        val it = out[i]
        if (it.clip.subjectId == item.clip.subjectId) {
            val swap = byEp[it.clip.ep] ?: continue
            out[i] = ClipItem(it.card, swap)
        }
    }
    // The tapped page must switch even when the sibling numbers its episodes differently.
    if (out.getOrNull(at)?.clip?.subjectId == item.clip.subjectId && byEp[item.clip.ep] == null && got.isNotEmpty()) {
        out[at] = ClipItem(item.card, got.first())
    }
    onFeed(out)
}

@Composable
private fun RailButton(label: String, onTap: () -> Unit) {
    Box(
        Modifier.padding(vertical = 7.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0x59000000))
            .clickable(onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RailIcon(icon: @Composable () -> Unit, onTap: () -> Unit) {
    Box(
        Modifier.padding(vertical = 7.dp).size(38.dp)
            .background(Color(0x59000000), CircleShape)
            .clickable(onClick = onTap),
        Alignment.Center,
    ) { icon() }
}

@Composable
private fun SheetHeading(text: String) {
    Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun SheetLine(label: String, selected: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick = onTap)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (selected) MhRed else Color.White, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * Every episode of the current short, paged the way their endpoint pages, jumping the
 * feed to the one tapped. Episodes this feed already holds are jumped to in place;
 * others are fetched and appended right after the current page.
 */
@Composable
private fun EpisodePicker(
    item: ClipItem,
    at: Int,
    feed: List<ClipItem>,
    onFeed: (List<ClipItem>) -> Unit,
    onJump: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var eps by remember(item.clip.subjectId) { mutableStateOf<List<MovieBoxMobile.Clip>>(emptyList()) }
    var loaded by remember(item.clip.subjectId) { mutableStateOf(false) }
    LaunchedEffect(item.clip.subjectId) {
        val all = mutableListOf<MovieBoxMobile.Clip>()
        var p = 1
        while (p <= 20) {
            val got = runCatching { MovieBoxClient.clipsOf(item.clip.subjectId, p) }.getOrNull().orEmpty()
            if (got.isEmpty()) break
            all.addAll(got)
            if (got.size < 10) break
            p++
        }
        eps = all.distinctBy { it.ep }.sortedBy { it.ep }
        loaded = true
    }
    if (!loaded) {
        CircularProgressIndicator(color = MhRed, modifier = Modifier.padding(12.dp))
        return
    }
    LazyColumn(Modifier.heightIn(max = 320.dp)) {
        items(eps.size) { i ->
            val c = eps[i]
            SheetLine("Episode " + c.ep, selected = c.ep == item.clip.ep) {
                onClose()
                val inFeed = feed.indexOfFirst {
                    it.clip.subjectId == item.clip.subjectId && it.clip.ep == c.ep
                }
                if (inFeed >= 0) {
                    onJump(inFeed)
                } else {
                    val out = feed.toMutableList()
                    out.add(at + 1, ClipItem(item.card, c))
                    onFeed(out)
                    scope.launch { onJump(at + 1) }
                }
            }
        }
    }
}
