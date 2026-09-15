package dev.sourovstore.moviehouse.ui.clips

import android.content.Intent
import android.view.SurfaceView
import android.widget.Toast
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
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.DownloadRequest
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.ClipPrefs
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.common.IconBookmark
import dev.sourovstore.moviehouse.ui.common.IconDownload
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clips: the short vertical dramas, played the way the origin's own shorts player plays
 * them — and rebuilt on 2026-09-16 against what was actually measured that day.
 * =============================================================================
 * What the owner found wrong with the first version, each point now carried here:
 *
 *  - **The picture was stretched.** The old screen handed a full-screen SurfaceView to the
 *    player, so a 9:16 file was pulled to whatever the phone's screen was. The video now
 *    sits in a box with the file's own aspect ratio (from the player's own
 *    `onVideoSizeChanged`, with the clip's published width and height as the first guess),
 *    centred on black. Nothing is ever stretched or cropped.
 *  - **One title flooded the feed.** The old feed appended every episode of one subject
 *    before the next subject appeared. The feed is now one entry per title; the episodes
 *    live behind the episode selector, exactly as in the origin's player ("EP 10 / EP 70").
 *  - **No controls.** Now: tap to pause and resume, a seek bar, a speed menu, a quality
 *    menu built from the sizes this clip really publishes (`addressList` — measured
 *    2026-09-16, up to 1080p), the episode selector, an audio menu built from the origin's
 *    own `dubs` list, bookmark, download and share.
 *  - **The bottom bar covered the feed.** The feed now ends above the bar's space.
 *  - **Subtitles**: measured 2026-09-16 — the origin publishes no captions for shorts on
 *    any endpoint (their TV `mini-captions` answers empty, the mobile API has no such
 *    route, and `get-ext-captions` refuses subjects without a resource id). Their own
 *    shorts player shows no caption button either. So there is honestly nothing to offer,
 *    and no button pretends otherwise.
 *
 * The feed opens on the origin's own curated shorts lists (their banner, New Arrival and
 *  Most Popular — the ShortTV tab folded in, as agreed with the owner on 2026-09-16), then
 * walks the whole shorts catalogue. Ordering is [ClipTaste]: a shuffle for a viewer nothing
 * is known about, leaning towards the genres this viewer actually watches through. Nothing
 * is withheld; the taste only reorders.
 *
 * One ExoPlayer follows the current page — a player per page runs a phone out of decoders
 * within a dozen swipes.
 */
@OptIn(UnstableApi::class)
@Composable
fun ClipsScreen(topInset: Dp, bottomInset: Dp, onOpen: (Card) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // The floating bottom bar's space: the feed ends above it, never under it.
    val barSpace = bottomInset + 78.dp

    var subjects by remember { mutableStateOf<List<Card>>(emptyList()) }
    var curatedDone by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val haveKeys = remember { mutableSetOf<String>() }

    // Per-title state, keyed on the *playing* subject id (a dub is its own subject).
    val eps = remember { mutableStateMapOf<String, EpState>() }
    // The viewer's place and choices, keyed on the feed card's own subject id.
    val curEp = remember { mutableStateMapOf<String, Int>() }
    val edition = remember { mutableStateMapOf<String, MovieBoxMobile.Dub>() }
    val dubsOf = remember { mutableStateMapOf<String, List<MovieBoxMobile.Dub>>() }
    val titleOf = remember { mutableStateMapOf<String, String>() }
    val detailOf = remember { mutableStateMapOf<String, MovieBoxMobile.Detail>() }
    val savedBump = remember { mutableStateMapOf<String, Boolean>() }
    var rev by remember { mutableIntStateOf(0) }

    var qualityH by remember { mutableIntStateOf(ClipPrefs.qualityH) }
    var speed by remember { mutableFloatStateOf(ClipPrefs.speed) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }

    var ratio by remember { mutableFloatStateOf(9f / 16f) }
    var paused by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    // What is on the player right now, so an effect knows a quality change from a new clip.
    var lastPiece by remember { mutableStateOf("") }
    var lastUri by remember { mutableStateOf("") }
    // A position carried across an audio-edition switch, so the scene continues dubbed.
    var carryMs by remember { mutableLongStateOf(-1L) }

    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
        }
    }
    DisposableEffect(Unit) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(v: VideoSize) {
                if (v.width > 0 && v.height > 0) {
                    ratio = v.width * (if (v.pixelWidthHeightRatio > 0f) v.pixelWidthHeightRatio else 1f) / v.height
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }

    /** The next stretch of the feed: their curated lists first, then the catalogue. */
    suspend fun loadMore() {
        if (loading || !more) return
        loading = true
        val hits = if (!curatedDone) {
            curatedDone = true
            runCatching { MovieBoxClient.clipsCurated() }.getOrElse { emptyList() }
        } else {
            val next = page + 1
            val got = runCatching { MovieBoxClient.clipsShelf(next) }.getOrNull()
            if (got == null) {
                failed = subjects.isEmpty(); loading = false; return
            }
            page = next
            more = got.hasMore
            got.hits
        }
        val made = MovieBoxCards.cards(hits, haveKeys, false, MovieBoxCards.EXTRAS)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) && !it.mbId.isNullOrBlank() }
        haveKeys.addAll(made.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) })
        subjects = subjects + ClipTaste.order(made)
        loading = false
        // The curated lists are one screenful; go straight on to the catalogue behind them.
        if (subjects.size < 8 && more) loadMore()
    }

    /** One subject's episodes around [ep], fetched once and kept. */
    suspend fun ensureEps(sid: String, ep: Int) {
        val st = eps.getOrPut(sid) { EpState() }
        val pageNo = (ep - 1) / PER_PAGE + 1
        if (pageNo in st.pages || st.loading) return
        st.loading = true
        val got = runCatching { MovieBoxClient.clipsOf(sid, pageNo, PER_PAGE) }.getOrNull()
        st.loading = false
        if (got != null && got.clips.isNotEmpty()) {
            st.pages.add(pageNo)
            if (got.total > st.total) st.total = got.total
            for (c in got.clips) st.clips[c.ep] = c
            rev++
        }
    }

    LaunchedEffect(Settings.familyMode) { if (subjects.isEmpty()) loadMore() }

    if (subjects.isEmpty()) {
        Box(Modifier.fillMaxSize().background(MhBlack), Alignment.Center) {
            if (failed) Text("Clips are not available right now.", color = Color.White, fontSize = 13.sp)
            else CircularProgressIndicator(color = MhRed)
        }
        return
    }

    val pager = rememberPagerState(pageCount = { subjects.size })
    LaunchedEffect(pager.currentPage, subjects.size) {
        if (pager.currentPage >= subjects.size - 4) loadMore()
    }
    // A new page always plays: the pause belonged to the clip that was paused.
    LaunchedEffect(pager.currentPage) { paused = false; player.playWhenReady = true }

    // What should be playing right now, derived from the page and the viewer's choices.
    val baseCard = subjects.getOrNull(pager.currentPage)
    val baseSid = baseCard?.mbId.orEmpty()
    val activeDub = edition[baseSid]
    val activeSid = activeDub?.subjectId ?: baseSid
    val ep = curEp[baseSid] ?: 0
    val playKey = "${pager.currentPage}|$activeSid|$ep|$qualityH"

    LaunchedEffect(playKey, rev) {
        val sid = activeSid
        if (sid.isBlank()) return@LaunchedEffect
        ensureEps(sid, if (ep > 0) ep else 1)
        val st = eps[sid] ?: return@LaunchedEffect
        val wantEp = if (ep > 0) ep else (st.clips.keys.minOrNull() ?: return@LaunchedEffect)
        val clip = st.clips[wantEp] ?: st.clips[st.clips.keys.minOrNull()] ?: return@LaunchedEffect
        if (clip.srcs.isNotEmpty()) {
            val s = pick(clip.srcs, qualityH)
            ratio = if (s.width > 0 && s.height > 0) s.width.toFloat() / s.height else ratio
        }
        val uri = urlFor(clip, qualityH)
        // A quality change mid-clip carries the position over; a new clip starts at 0.
        val samePiece = lastPiece == "$sid|${clip.ep}"
        val keep = when {
            samePiece -> player.currentPosition
            carryMs >= 0 -> carryMs.also { carryMs = -1L }
            else -> 0L
        }
        lastPiece = "$sid|${clip.ep}"
        if (lastUri != uri) {
            lastUri = uri
            runCatching {
                player.setMediaItem(MediaItem.fromUri(uri), keep)
                player.prepare()
                player.setPlaybackSpeed(speed)
                player.playWhenReady = !paused
            }
        }
        // Fetch this title's editions and detail once, off the playing path.
        if (baseSid.isNotBlank() && baseSid !in dubsOf) {
            scope.launch {
                dubsOf[baseSid] = runCatching { MovieBoxClient.dubsOf(baseSid) }.getOrElse { emptyList() }
            }
        }
        if (sid.isNotBlank() && sid !in detailOf) {
            scope.launch {
                runCatching { MovieBoxClient.detailOf(sid) }.getOrNull()?.let { detailOf[sid] = it }
            }
        }
        // Warm the next title so the swipe lands on a ready page.
        subjects.getOrNull(pager.currentPage + 1)?.mbId?.let { nxt ->
            scope.launch { runCatching { ensureEps(nxt, 1) } }
        }
    }

    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }

    // The clock under the seek bar.
    LaunchedEffect(playKey) {
        while (true) {
            if (!seeking) {
                posMs = player.currentPosition.coerceAtLeast(0)
                durMs = player.duration.coerceAtLeast(0)
            }
            delay(250)
        }
    }

    /*
     * What teaches the taste is watching, not appearing: a clip counts once the viewer has
     * stayed with it for most of its length. Flicking past must not count, which is why
     * this is a delay on the page rather than a line next to setMediaItem.
     */
    LaunchedEffect(playKey) {
        val genres = baseCard?.mbGenres ?: return@LaunchedEffect
        val st = eps[activeSid]
        val seconds = st?.clips?.get(if (ep > 0) ep else 1)?.seconds ?: 13
        delay((seconds * 600L).coerceIn(4000L, 45000L))
        ClipTaste.watched(genres)
    }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        VerticalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().padding(bottom = barSpace),
        ) { index ->
            val card = subjects[index]
            val sid = card.mbId.orEmpty()
            val playingSid = if (index == pager.currentPage) activeSid else sid
            val st = eps[playingSid]
            val shownEp = if (index == pager.currentPage && ep > 0) ep
            else st?.clips?.keys?.minOrNull() ?: 1
            val clip = st?.clips?.get(shownEp)
            val current = index == pager.currentPage

            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (current) {
                    // The file's own shape, centred — never stretched, never cropped.
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .aspectRatio(ratio.coerceIn(0.2f, 5f), matchHeightConstraintsFirst = ratio < 1f)
                    ) {
                        AndroidView(
                            factory = { c -> SurfaceView(c) },
                            update = { sv -> player.setVideoSurfaceView(sv) },
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    // Tap: pause / resume, like every shorts player.
                    Box(
                        Modifier.matchParentSize().clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            paused = !paused
                            player.playWhenReady = !paused
                        }
                    )
                    if (paused) {
                        Box(
                            Modifier.align(Alignment.Center).size(64.dp)
                                .background(Color(0x66000000), CircleShape),
                            Alignment.Center,
                        ) { IconPlay(30.dp, Color.White) }
                    }
                } else {
                    val cover = clip?.cover ?: card.posterHi ?: card.poster
                    if (cover != null) {
                        AsyncImage(
                            model = cover, contentDescription = card.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }

                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(0.66f to Color.Transparent, 1f to Color(0xB3000000))
                    )
                )

                if (current) {
                    ClipOverlay(
                        card = card,
                        title = titleOf[activeSid] ?: card.title,
                        ep = shownEp,
                        total = st?.total ?: 0,
                        saved = savedBump[sid] ?: ClipPrefs.isSaved(sid),
                        savedCount = detailOf[activeSid]?.wantToSee ?: 0,
                        speed = speed,
                        quality = eps[activeSid]?.clips?.get(shownEp)?.let { c ->
                            if (c.srcs.isEmpty()) null else pick(c.srcs, qualityH).height
                        },
                        hasAudio = (dubsOf[sid]?.size ?: 0) > 1,
                        posMs = posMs, durMs = durMs,
                        onSeek = { f -> seeking = true; posMs = (durMs * f).toLong() },
                        onSeekDone = { player.seekTo(posMs); seeking = false },
                        onOpen = { onOpen(card) },
                        onEpisodes = { sheet = Sheet.EPISODES },
                        onSpeed = { sheet = Sheet.SPEED },
                        onQuality = { sheet = Sheet.QUALITY },
                        onAudio = { sheet = Sheet.AUDIO },
                        onSave = {
                            savedBump[sid] = ClipPrefs.toggleSaved(sid)
                        },
                        onDownload = {
                            val c = eps[activeSid]?.clips?.get(shownEp)
                            if (c != null) {
                                val ok = downloadClip(ctx, titleOf[activeSid] ?: card.title, card, c, qualityH)
                                Toast.makeText(
                                    ctx,
                                    if (ok) "Added to Downloads" else "Could not start this download",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onShare = {
                            val t = MovieBoxCards.plainTitle(titleOf[activeSid] ?: card.title)
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$t (EP $shownEp) - watching on MovieHouse")
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share"))
                        },
                    )
                }
            }
        }

        // Small section label, so the viewer knows where they are.
        Text(
            "Clips", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = topInset + 10.dp),
        )

        val sheetCard = baseCard
        if (sheet != Sheet.NONE && sheetCard != null) {
            val st = eps[activeSid]
            SheetHost(
                sheet = sheet,
                barSpace = barSpace,
                onClose = { sheet = Sheet.NONE },
                episodes = st?.total ?: 0,
                currentEp = if (ep > 0) ep else st?.clips?.keys?.minOrNull() ?: 1,
                onPickEp = { n -> curEp[baseSid] = n; sheet = Sheet.NONE },
                speeds = SPEEDS, speed = speed,
                onPickSpeed = { s -> speed = s; ClipPrefs.updateSpeed(s); sheet = Sheet.NONE },
                qualities = st?.clips?.get(if (ep > 0) ep else 1)?.srcs?.map { it.height }?.distinct()?.sortedDescending()
                    ?: emptyList(),
                quality = qualityH,
                onPickQuality = { h -> qualityH = h; ClipPrefs.updateQuality(h); sheet = Sheet.NONE },
                dubs = dubsOf[baseSid].orEmpty(),
                activeDub = activeDub,
                onPickDub = { d ->
                    scope.launch {
                        carryMs = player.currentPosition
                        edition[baseSid] = d
                        titleOf[d.subjectId] = runCatching { MovieBoxClient.detailOf(d.subjectId) }
                            .getOrNull()?.title ?: (MovieBoxCards.plainTitle(sheetCard.title) + " [" + d.name + "]")
                        sheet = Sheet.NONE
                    }
                },
            )
        }
    }
}

/** How many episodes one page of the origin's shorts endpoint carries. */
private const val PER_PAGE = 20
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private enum class Sheet { NONE, EPISODES, SPEED, QUALITY, AUDIO }

/** One title's fetched episodes: by number, plus the origin's own total. */
private class EpState {
    val clips = mutableMapOf<Int, MovieBoxMobile.Clip>()
    val pages = mutableSetOf<Int>()
    var total = 0
    var loading = false
}

/** The published size closest to the preference: the exact one, else the best below it. */
private fun pick(srcs: List<MovieBoxMobile.ClipSrc>, prefH: Int): MovieBoxMobile.ClipSrc {
    srcs.firstOrNull { it.height == prefH }?.let { return it }
    return srcs.lastOrNull { it.height < prefH } ?: srcs.first()
}

private fun urlFor(clip: MovieBoxMobile.Clip, prefH: Int): String =
    if (clip.srcs.isEmpty()) clip.url else pick(clip.srcs, prefH).url

/** The clip as a plain progressive download, filed the same way a film is. */
private fun downloadClip(
    ctx: android.content.Context, title: String, card: Card, clip: MovieBoxMobile.Clip, prefH: Int,
): Boolean = runCatching {
    val src = if (clip.srcs.isEmpty()) null else pick(clip.srcs, prefH)
    val url = src?.url ?: clip.url
    val plain = MovieBoxCards.plainTitle(title)
    val id = "clip:${clip.subjectId}:${clip.ep}:${src?.height ?: 0}"
    val meta = DownloadMeta(
        title = "$plain - EP ${clip.ep}",
        poster = clip.cover ?: card.poster,
        type = "movie",
        tmdbId = card.id,
        mbId = clip.subjectId,
        episodeTitle = "EP ${clip.ep}",
        sourceId = clip.miniId,
        provider = "origin",
        sourceType = "mp4",
        chosenHeight = src?.height ?: 0,
        estimatedBytes = src?.bytes ?: 0,
        durationSec = clip.seconds,
        createdAt = System.currentTimeMillis(),
    )
    val request = DownloadRequest.Builder(id, android.net.Uri.parse(url))
        .setMimeType("video/mp4")
        .setData(meta.toBytes())
        .setCustomCacheKey(id)
        .build()
    Downloads.add(ctx, request)
    true
}.getOrDefault(false)

/** Everything drawn over the playing clip. */
@Composable
private fun BoxScope.ClipOverlay(
    card: Card,
    title: String,
    ep: Int,
    total: Int,
    saved: Boolean,
    savedCount: Int,
    speed: Float,
    quality: Int?,
    hasAudio: Boolean,
    posMs: Long,
    durMs: Long,
    onSeek: (Float) -> Unit,
    onSeekDone: () -> Unit,
    onOpen: () -> Unit,
    onEpisodes: () -> Unit,
    onSpeed: () -> Unit,
    onQuality: () -> Unit,
    onAudio: () -> Unit,
    onSave: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
) {
    // The right-hand rail: save, download, share — the origin's own three.
    Column(
        Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RailButton(onSave) { IconBookmark(24.dp, if (saved) MhRed else Color.White, filled = saved) }
        if (savedCount > 0 || saved) {
            Text(
                compact(savedCount + if (saved) 1 else 0),
                color = Color.White, fontSize = 10.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        RailButton(onDownload) { IconDownload(24.dp, Color.White) }
        Spacer(Modifier.height(14.dp))
        RailButton(onShare) { IconShare(24.dp, Color.White) }
    }

    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        // The title block: poster, name, and the way into the full title page.
        Row(
            Modifier.padding(start = 14.dp, end = 68.dp).clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val cover = card.poster ?: card.posterHi
            if (cover != null) {
                AsyncImage(
                    model = cover, contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(34.dp, 46.dp).clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.width(9.dp))
            }
            Column {
                Text(
                    title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (total > 0) {
                    Text("EP $ep of $total", color = Color(0xFFBDBDBD), fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // The control pills: episodes, speed, quality, audio.
        Row(Modifier.padding(horizontal = 14.dp)) {
            if (total > 1) {
                Pill("EP $ep / $total", onEpisodes)
                Spacer(Modifier.width(8.dp))
            }
            Pill(trimSpeed(speed) + "x", onSpeed)
            if (quality != null) {
                Spacer(Modifier.width(8.dp))
                Pill("${quality}P", onQuality)
            }
            if (hasAudio) {
                Spacer(Modifier.width(8.dp))
                Pill("Audio", onAudio)
            }
        }
        // The seek bar, thin, at the very bottom of the feed.
        val f = if (durMs > 0) (posMs.toFloat() / durMs).coerceIn(0f, 1f) else 0f
        Slider(
            value = f,
            onValueChange = onSeek,
            onValueChangeFinished = onSeekDone,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MhRed,
                inactiveTrackColor = Color(0x4DFFFFFF),
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(24.dp),
        )
    }
}

@Composable
private fun RailButton(onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color(0x33000000))
            .clickable(onClick = onClick),
        Alignment.Center,
    ) { icon() }
}

@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(15.dp)).background(Color(0x40FFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 1234 -> "1.2K", the way every shorts player writes its counts. */
private fun compact(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000f).removeSuffix(".0M").let { if (it.endsWith("M")) it else it + "M" }
    n >= 1_000 -> String.format("%.1fK", n / 1_000f).removeSuffix(".0K").let { if (it.endsWith("K")) it else it + "K" }
    else -> n.toString()
}

private fun trimSpeed(s: Float): String =
    if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()

/** The bottom sheets: episodes, speed, quality, audio. One host, one scrim. */
@Composable
private fun BoxScope.SheetHost(
    sheet: Sheet,
    barSpace: Dp,
    onClose: () -> Unit,
    episodes: Int,
    currentEp: Int,
    onPickEp: (Int) -> Unit,
    speeds: List<Float>,
    speed: Float,
    onPickSpeed: (Float) -> Unit,
    qualities: List<Int>,
    quality: Int,
    onPickQuality: (Int) -> Unit,
    dubs: List<MovieBoxMobile.Dub>,
    activeDub: MovieBoxMobile.Dub?,
    onPickDub: (MovieBoxMobile.Dub) -> Unit,
) {
    // Scrim: a tap outside the panel closes it.
    Box(
        Modifier.matchParentSize().background(Color(0x66000000)).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = onClose,
        )
    )
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(bottom = barSpace)
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(Color(0xF2181818))
            .clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
            ) {}
            .padding(top = 14.dp, bottom = 10.dp)
    ) {
        val heading = when (sheet) {
            Sheet.EPISODES -> "Episodes"
            Sheet.SPEED -> "Playback speed"
            Sheet.QUALITY -> "Quality"
            Sheet.AUDIO -> "Audio"
            Sheet.NONE -> ""
        }
        Text(
            heading, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, bottom = 10.dp),
        )
        when (sheet) {
            Sheet.EPISODES -> {
                val rows = remember(episodes) { (1..episodes).chunked(5) }
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(rows.size) { rowIx ->
                    val row = rows[rowIx]
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        row.forEach { n ->
                            val here = n == currentEp
                            Box(
                                Modifier.weight(1f).padding(horizontal = 4.dp).height(40.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (here) MhRed else Color(0xFF2A2A2A))
                                    .clickable { onPickEp(n) },
                                Alignment.Center,
                            ) {
                                Text(
                                    "$n", color = Color.White, fontSize = 13.sp,
                                    fontWeight = if (here) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f).padding(horizontal = 4.dp)) }
                    }
                }
                }
            }
            Sheet.SPEED -> speeds.forEach { s ->
                SheetRow(trimSpeed(s) + "x", s == speed) { onPickSpeed(s) }
            }
            Sheet.QUALITY -> qualities.forEach { h ->
                SheetRow("${h}P", h == quality) { onPickQuality(h) }
            }
            Sheet.AUDIO -> dubs.forEach { d ->
                val here = if (activeDub == null) d.original else d.subjectId == activeDub.subjectId
                SheetRow(d.name, here) { onPickDub(d) }
            }
            Sheet.NONE -> {}
        }
    }
}

@Composable
private fun SheetRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = if (selected) MhRed else Color.White, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
