package dev.sourovstore.moviehouse.ui.clips

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay

/**
 * Clips: the short vertical films, as their own section.
 * =============================================================================
 * The owner asked for this with a screenshot of Netflix's own Clips tab: a full-screen
 * vertical feed you flick through, playing by itself, and "Rendomly ... তবে ইউজার ঠিক
 * যেগুলো দেখতে পচ্ছন্দ করে সেই অনুযায়ী দেখাবে YouTube, Facebook, Tiktok ইত্যাদির মতো".
 *
 * Where the clips come from, and why this needs no resolve race: their shorts catalogue is
 * an ordinary slice of their library (subjectType 7, which pages like any other), and the
 * episodes of one short come back from their shorts endpoint with a signed file URL, a
 * cover and a duration already in them (measured 2026-09-15). So one page of the feed is
 * one call, and playback starts on the first frame that arrives rather than after a race
 * between servers.
 *
 * Ordering is [ClipTaste]: a shuffle for a viewer nothing is known about, and after that
 * the genres they actually watch through come first. Nothing is ever withheld — the taste
 * only reorders.
 *
 * One player, not one per page: a feed that builds an ExoPlayer for every clip runs a phone
 * out of decoders within a dozen swipes. The single player follows the page the viewer is
 * on, and the pages around it show their cover until they are the current one.
 */
@OptIn(UnstableApi::class)
@Composable
fun ClipsScreen(topInset: Dp, bottomInset: Dp, onOpen: (Card) -> Unit) {
    val ctx = LocalContext.current
    // One subject's shorts at a time, flattened into a single feed of playable clips.
    var subjects by remember { mutableStateOf<List<Card>>(emptyList()) }
    var feed by remember { mutableStateOf<List<ClipItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var nextSubject by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 1f
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    /** Their next page of shorts, ordered for this viewer, Family Mode applied. */
    suspend fun loadSubjects() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.clipsShelf(next) }.getOrNull()
        if (got == null) {
            failed = feed.isEmpty()
        } else {
            val made = MovieBoxCards.cards(
                got.hits, emptySet(), false, MovieBoxCards.EXTRAS,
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
    // The feed never ends while their catalogue has more: fill in well before the last page.
    LaunchedEffect(pager.currentPage, feed.size) {
        if (pager.currentPage >= feed.size - 4) fillFeed()
    }
    // The player follows the page.
    LaunchedEffect(pager.currentPage, feed.size) {
        val item = feed.getOrNull(pager.currentPage) ?: return@LaunchedEffect
        runCatching {
            player.setMediaItem(MediaItem.fromUri(item.clip.url))
            player.prepare()
            player.playWhenReady = true
        }
    }
    /*
     * What teaches the taste is watching, not appearing.
     *
     * A clip counts as liked only once the viewer has stayed with it for most of its
     * length — 60% of the duration their own row gives, or eight seconds when they give
     * none. Flicking past a clip in a second says the opposite and must not count, which is
     * why this is a delay on the page rather than a line next to setMediaItem.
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
            if (index == pager.currentPage) {
                AndroidView(
                    factory = { c -> SurfaceView(c) },
                    update = { sv ->
                        // Rebound on every recomposition of the current page, so a surface
                        // recreated by the pager is not left blank with audio playing.
                        player.setVideoSurfaceView(sv)
                        // Fitted, never cropped — the owner's rule that a video must not
                        // lose its edges to fill a screen. A short is portrait anyway, so
                        // on a phone this fills it without cutting.
                        player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    },
                    modifier = Modifier.matchParentSize(),
                )
            } else if (item.clip.cover != null) {
                AsyncImage(
                    model = item.clip.cover,
                    contentDescription = item.card.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.72f to Color.Transparent, 1f to Color(0xCC000000))
                )
            )
            Column(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 16.dp, bottom = bottomInset + 22.dp)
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
            Spacer(Modifier.height(topInset))
        }
    }
}

/** One page of the feed: the short it belongs to, and the file that plays. */
private class ClipItem(val card: Card, val clip: MovieBoxMobile.Clip)
