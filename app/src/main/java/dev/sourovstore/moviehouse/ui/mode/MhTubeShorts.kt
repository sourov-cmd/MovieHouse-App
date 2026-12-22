package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ModeComment
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause

import android.app.Activity
import android.content.Intent
import android.view.SurfaceView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.download.TubeDecoderCheck
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeLikeStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeCaptionTrack
import dev.sourovstore.moviehouse.data.TubeSponsorBlock
import dev.sourovstore.moviehouse.data.TubeSponsorSegment
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeStream
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.common.PauseWhenAway
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — SHORTS TAB (owner, 2026-12-10 — queue step 5, sixth screen)
 * =============================================================================
 * The vertical reel, on the step-4 client. There is no Shorts browse feed
 * to call: Flow's own probe (ExploreDestinations.kt, 2026-09-18) found
 * FEshorts HTTP 400 on every innertube client. The reel therefore runs on
 * YouTube's own anonymous reel chain, `reel/reel_watch_sequence`
 * ([TubeClient.shortsSequence], 2026-12-11): the seedless first page and
 * then page after page as the finger nears the end, so the reel no
 * longer ends where a feed does. A chain entry names its short and
 * carries its poster only — the player call fills in title and channel
 * when the short opens, as it already did for a shelf short. The home
 * feed's Shorts shelf (the [TubeClient] walkers unwrap
 * `reelShelfRenderer` and the newer `shortsLockupViewModel` out of the
 * home grid) stands as the fallback it always was: if the chain does
 * not answer at all, the reel seeds and pages from the shelf exactly as
 * before, and only when both are exhausted does it end on the plain
 * page that says so. A failed chain page is not the end — the next
 * swipe asks again.
 *
 * Each page is its own small ExoPlayer (the watch page's pattern), built
 * for that short and released when the page goes; only the page on screen
 * plays, and a short loops until the finger moves on. A tap pauses and
 * resumes; the display stays awake while a short plays. The player call
 * fills in what the reel item does not carry — the channel name and id —
 * so the channel row under the title opens the channel screen.
 *
 * Leaving the app (2026-12-11): with the Tube's Background play switch
 * on, the short on screen registers with [TubeBackgroundPlay] — media
 * notification and lock-screen player naming that short — and its sound
 * keeps playing; swiping registers the new short's player over the old
 * one and the session rebinds to it. With the switch off, leaving pauses
 * the short and coming back resumes it only if it was playing, the watch
 * page's manners. No next/previous is offered: the reel's order is the
 * finger's, not a queue.
 *
 * Picture-in-picture (2026-12-11): the short on screen is also the
 * frontmost Tube player ([Pip.Frontmost.tube], the watch page's slot —
 * the two never show together), so Home while it plays shrinks the app
 * into the floating window at the short's own measured shape when the
 * Tube's PiP switch is on, the same rule MainActivity already applies
 * to the watch page. Only the current page registers: a neighbouring
 * page, the reel's end page, a paused short and a short that has not
 * reached its first frame never float. In the window the page draws
 * the picture alone (the shell hides its bars too) and the window's
 * three buttons act on this player, play/pause through the same
 * user-paused flag the tap uses so page and window never disagree.
 *
 * Like is LOCAL ([TubeLikeStore]): MH Tube signs into no YouTube account,
 * so there is no YouTube-side like to make, and neither the reel item nor
 * the player answer carries a like count to show. Save (2026-12-12) opens
 * the watch page's own [TubeSaveSheet] over the reel — the short goes into
 * the viewer's local playlists, the rail mark fills while it sits in any
 * of them, and the player answer's title/channel/poster are what get kept,
 * so a chain short never saves blank. Share sends the plain
 * shorts link out through the system share sheet. Comments (2026-12-11)
 * open the watch page's own comments plumbing in a sheet over the reel
 * ([TubeShortCommentsSheet]) — read-only, the short looping behind it;
 * no count stands on the rail, because the reel item does not carry one
 * and a watch-next call per short just to print it is not made.
 * More (2026-12-12) ends the rail in Flow's arrangement — Like,
 * Comments, Save, Share, More — and opens a sheet over the reel:
 * Not interested and Don't show this channel are LOCAL hides
 * ([TubeHiddenStore]; nothing is sent to YouTube, and the sheet says
 * so), Copy link puts the plain shorts link on the clipboard, and
 * View channel opens the channel screen where the answer names one.
 * A hidden short leaves the reel at once and fetched pages are
 * filtered before they join, so it does not come back; a short
 * opened on purpose from Home or Search still stands.
 *
 * Opening a Short from elsewhere (2026-12-11): a Short tapped in the
 * Home feed or in Search opens this reel at that video
 * ([TubeShortsMemory.requestOpen]) instead of the watch page — the
 * tapped short stands first (or at its place if the reel already
 * holds it), and swiping on continues into the reel's own chain.
 *
 * The fallback seeding pages the home feed — and when that feed came
 * from the Explore fallback ([TubeClient.homeFeed] on a network YouTube
 * serves an empty home to), its token is a browse continuation, so the
 * next pages come from [TubeClient.channelMore], like the Home tab. A
 * fallback feed carries no Shorts shelf (measured 2026-12-10: zero
 * shorts in all five fallback destinations), so on such a network the
 * fallback still ends empty — but the chain is asked first, and it is
 * not the home feed, so that network no longer decides the reel.
 */
@Composable
fun TubeShortsScreen(
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
) {
    TubeShortsMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    var shorts by remember { mutableStateOf(TubeShortsMemory.shorts) }
    var homeToken by remember { mutableStateOf(TubeShortsMemory.homeContinuation) }
    var homeFallback by remember { mutableStateOf(TubeShortsMemory.homeFallback) }
    var homeTried by remember { mutableStateOf(TubeShortsMemory.homeTried) }
    var chainToken by remember { mutableStateOf(TubeShortsMemory.chainContinuation) }
    var chainDone by remember { mutableStateOf(TubeShortsMemory.chainDone) }
    var loading by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(TubeShortsMemory.failed) }
    val scope = rememberCoroutineScope()

    fun save() {
        TubeShortsMemory.put(
            shorts, homeToken, failed = false, homeFallback,
            homeTried, chainToken, chainDone,
        )
    }

    /**
     * One reel-chain page, dropping repeats. False only when neither
     * identity answered; a page of repeats or ads alone is a real page
     * (true, nothing added) and the caller may ask for the next one.
     * A null token back is the chain ending, recorded as such — a
     * failed call records nothing, so the next swipe retries it.
     */
    suspend fun loadChainPage(): Boolean {
        if (chainDone) return true
        val page = TubeClient.shortsSequence(chainToken) ?: return false
        val have = shorts.map { it.videoId }.toSet()
        shorts = shorts + page.shorts.filter {
            it.videoId !in have && !TubeHiddenStore.isHidden(it) &&
                !TubeAiList.hidesChannel(it.channelId, it.channelName)
        }
        chainToken = page.continuation
        if (chainToken == null) chainDone = true
        save()
        return true
    }

    /** One home-feed page, keeping only its Shorts and dropping repeats. */
    suspend fun loadNextPage(): Boolean {
        val token = homeToken
        // A fallback feed's token is a browse continuation, not a home
        // one — it pages with channelMore, like the Home tab.
        val feed = if (token == null) TubeClient.homeFeed()
            else if (homeFallback) TubeClient.channelMore(token)
            else TubeClient.homeFeed(token)
        // A home call that does not answer is not "tried": the shelf
        // is asked again on the next swipe, and the end page never
        // stands on a failure.
        if (feed == null) return false
        homeTried = true
        if (token == null) homeFallback = feed.fallback
        val have = shorts.map { it.videoId }.toSet()
        val fresh = feed.items
            .filterIsInstance<TubeFeedItem.Video>()
            .map { it.video }
            .filter {
                it.isShort && it.videoId !in have &&
                    !TubeHiddenStore.isHidden(it) &&
                    !TubeAiList.hidesChannel(it.channelId, it.channelName)
            }
        shorts = shorts + fresh
        homeToken = feed.continuation
        save()
        return true
    }

    suspend fun loadFirst() {
        if (loading || shorts.isNotEmpty()) return
        loading = true
        // The chain first: its seedless page carries one entry and the
        // continuation of the rest, so page on (bounded) until the reel
        // has a screenful to swipe, the chain ends, or it stops
        // answering. Only then the home shelf, as before.
        var chainAttempts = 0
        while (shorts.size < 8 && !chainDone && chainAttempts < 3) {
            chainAttempts++
            if (!loadChainPage()) break
        }
        if (shorts.isEmpty()) {
            // The first home page does not always carry a Shorts shelf:
            // keep paging (bounded) until a short shows up or the feed
            // runs out, instead of showing an empty reel for a shelf
            // one page down. The loop starts with no token — the first
            // call is the plain home feed — and stops the moment the
            // feed's token runs out, so it never re-asks for it.
            var attempts = 0
            while (shorts.isEmpty() && attempts < 4) {
                attempts++
                if (!loadNextPage()) break
                if (homeToken == null) break
            }
        }
        if (shorts.isEmpty()) failed = true
        TubeShortsMemory.put(
            shorts, homeToken, failed, homeFallback,
            homeTried, chainToken, chainDone,
        )
        loading = false
    }

    suspend fun loadMore() {
        if (paging || loading) return
        if (chainDone && homeTried && homeToken == null) return
        paging = true
        val before = shorts.size
        // The chain carries the reel; the home shelf only stands behind
        // it. A chain page of repeats alone is not the end while the
        // chain still names a next page: ask on, bounded, then let the
        // pager wait for the next swipe. A chain that does not answer
        // at all falls back to one home page for this swipe and is
        // asked again on the next — failure is never recorded as the
        // end.
        if (!chainDone) {
            var attempts = 0
            var answered = true
            while (shorts.size == before && !chainDone && attempts < 3) {
                attempts++
                answered = loadChainPage()
                if (!answered) break
            }
            if (!answered && (!homeTried || homeToken != null)) loadNextPage()
            // The chain ended on a page that added nothing: the shelf
            // behind it gets its turn in the same swipe.
            if (answered && chainDone && shorts.size == before &&
                (!homeTried || homeToken != null)
            ) loadNextPage()
        } else if (!homeTried || homeToken != null) {
            loadNextPage()
            if (shorts.size == before && homeToken != null) loadNextPage()
        }
        paging = false
    }

    /**
     * A More-sheet hide lands here: the short (and, for a channel
     * hide, every held short already known to be that channel's)
     * leaves the reel at once, so the next short slides into its
     * place. A channel's other shorts mostly carry no channel id
     * until their own player answer arrives — those are caught when
     * they reach the screen (see the page). Hiding the last held
     * short asks the chain/shelf for more rather than stranding the
     * viewer on an empty reel while pages remain.
     */
    fun hideFromReel(videoId: String, channelId: String?) {
        shorts = shorts.filter {
            it.videoId != videoId &&
                (channelId.isNullOrBlank() || it.channelId != channelId)
        }
        save()
        if (shorts.size < 4) scope.launch { loadMore() }
    }

    LaunchedEffect(
        TubeSettingsStore.aiListBlock,
        TubeSettingsStore.aiListWarn,
    ) {
        if (TubeSettingsStore.aiListBlock ||
            TubeSettingsStore.aiListWarn
        ) {
            TubeAiList.refreshIfDue()
        }
    }

    LaunchedEffect(Unit) { loadFirst() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // The floating window grows out of the reel, not out of the
            // whole shell (see Pip.sourceRect); Pip crops this rectangle
            // to the window's own shape before handing it over.
            .onGloballyPositioned { coords ->
                val r = coords.boundsInWindow()
                Pip.sourceRect = android.graphics.Rect(
                    r.left.toInt(), r.top.toInt(),
                    r.right.toInt(), r.bottom.toInt(),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            loading -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
            failed -> TubeShortsError(onRetry = { scope.launch { failed = false; loadFirst() } })
            shorts.isEmpty() -> TubeShortsEmpty(
                hidden = TubeHiddenStore.hiddenVideoIds.isNotEmpty() ||
                    TubeHiddenStore.hiddenChannels.isNotEmpty(),
            )
            else -> {
                // One trailing page once the chain has ended AND the
                // home shelf behind it is exhausted, saying plainly
                // that the reel ends here. While either can still
                // answer there is no end page — the next swipe asks.
                val endPage = chainDone && homeTried && homeToken == null && !paging
                val pager = rememberPagerState(
                    initialPage = TubeShortsMemory.currentIndex
                        .coerceIn(0, (shorts.size - 1).coerceAtLeast(0)),
                    pageCount = { shorts.size + if (endPage) 1 else 0 },
                )
                LaunchedEffect(pager.currentPage, shorts.size) {
                    TubeShortsMemory.currentIndex = pager.currentPage
                    if (shorts.getOrNull(pager.currentPage)?.videoId !=
                        TubeShortsMemory.explicitOpenId
                    ) {
                        TubeShortsMemory.explicitOpenId = null
                    }
                    if (pager.currentPage >= shorts.size - 4) loadMore()
                }
                // The next short's player call, one page ahead, so the
                // swipe lands on a short that is ready to play.
                LaunchedEffect(pager.currentPage, shorts.size) {
                    val next = shorts.getOrNull(pager.currentPage + 1) ?: return@LaunchedEffect
                    if (TubeShortsMemory.playback(next.videoId) == null) {
                        scope.launch {
                            TubeShortsMemory.cachePlayback(
                                next.videoId,
                                TubeClient.player(next.videoId),
                            )
                        }
                    }
                }
                VerticalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    if (index < shorts.size) {
                        TubeShortPage(
                            video = shorts[index],
                            isCurrent = index == pager.currentPage,
                            onOpenChannel = onOpenChannel,
                            onOpenVideo = onOpenVideo,
                            onHide = ::hideFromReel,
                        )
                    } else {
                        TubeShortsEnd()
                    }
                }
                if (!Pip.active) {
                    Text(
                        text = "Shorts",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (paging && !Pip.active) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                            .size(20.dp),
                    )
                }
            }
        }
    }
}

/** One short, full-screen: its own player, its overlay, its rail. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TubeShortPage(
    video: TubeVideo,
    isCurrent: Boolean,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
    onHide: (videoId: String, channelId: String?) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var playback by remember(video.videoId) {
        mutableStateOf(TubeShortsMemory.playback(video.videoId))
    }
    var loading by remember(video.videoId) { mutableStateOf(playback == null) }
    var failed by remember(video.videoId) { mutableStateOf(false) }
    // Identities whose stream already refused to open for
    // this short: the ladder is walked to its end, demoting
    // each refused client, never stopping after one (Flow
    // walks on the same way; Retry by hand resets this).
    var refusedIdentities by remember(video.videoId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var attemptedIdentities by remember(video.videoId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    // Direct URLs refused and this short escalated to a
    // SABR session (Watch's forced escalation): the session
    // is re-asked from the web clients when the direct
    // answer carries none. Its pipes are append-only, so
    // a seek or a loop restart rebuilds it at the place
    // named here, counted by the restart counter.
    var sabrEscalated by remember(video.videoId) {
        mutableStateOf(false)
    }
    var sabrStartMs by remember(video.videoId) {
        mutableLongStateOf(0L)
    }
    var sabrRestart by remember(video.videoId) {
        mutableIntStateOf(0)
    }
    val isCurrentRef = rememberUpdatedState(isCurrent)
    // A state holder, not only a delegate: the floating window's
    // play/pause button writes this same flag (see the PiP block below).
    val userPausedState = remember(video.videoId) { mutableStateOf(false) }
    var userPaused by userPausedState
    // The short's own shape for the floating window, measured off the
    // player; 9:16 until the first frame says otherwise.
    val aspectState = remember(video.videoId) { mutableFloatStateOf(9f / 16f) }
    // True once a frame has really played: nothing floats before that.
    val startedState = remember(video.videoId) { mutableStateOf(false) }
    // The comments sheet over this page. Declared with the page's other
    // state, before the picture-only return below, so floating into the
    // window hides the sheet without losing that it was open.
    var commentsOpen by remember(video.videoId) { mutableStateOf(false) }
    // One paged settings sheet (Flow): main, quality, speed and
    // captions swap inside the same sheet behind its header.
    var sheetPage by remember(video.videoId) {
        mutableStateOf<String?>(null)
    }
    var downloadOpen by remember(video.videoId) { mutableStateOf(false) }
    // The metadata column's measured size: captions rest on it
    // (Flow), clear of the action rail.
    var metadataSize by remember(video.videoId) {
        mutableStateOf(IntSize.Zero)
    }
    // Captions for this reel (Flow): the language last picked for a
    // Short comes back by itself; off stays off. The pick rides in
    // the media source, exactly as on the watch page.
    var captionTrack by remember(video.videoId) {
        mutableStateOf<TubeCaptionTrack?>(null)
    }
    var cueText by remember(video.videoId) { mutableStateOf("") }
    // Flow's centre feedback: a 72dp play/pause disc for 600ms on a tap,
    // a big thumb bursting on a double tap that likes, a 2x pill while a
    // long press holds the speed up.
    var indicatorVisible by remember(video.videoId) { mutableStateOf(false) }
    var indicatorPlaying by remember(video.videoId) { mutableStateOf(false) }
    var likeBurst by remember(video.videoId) { mutableStateOf(false) }
    var boosting by remember(video.videoId) { mutableStateOf(false) }
    // Impressive mode (Flow): the chrome stays hidden until a centre
    // tap, then hides again after two seconds.
    var showOnDemandControls by remember(video.videoId) {
        mutableStateOf(false)
    }
    val shortsUiMode = TubeSettingsStore.shortsUiMode
    val simpleMode = shortsUiMode == TubeSettingsStore.SHORTS_UI_SIMPLE
    val impressiveMode =
        shortsUiMode == TubeSettingsStore.SHORTS_UI_IMPRESSIVE
    val controlsVisible = !impressiveMode || showOnDemandControls
    LaunchedEffect(isCurrent, impressiveMode, video.videoId) {
        if (!isCurrent || !impressiveMode) showOnDemandControls = false
    }
    LaunchedEffect(showOnDemandControls, impressiveMode) {
        if (impressiveMode && showOnDemandControls) {
            delay(2_000)
            showOnDemandControls = false
        }
    }
    // The reel's speed is the remembered Shorts speed (Flow keeps
    // it apart from the watch page's), not a fresh Normal per Short.
    var speed by remember(video.videoId) {
        mutableFloatStateOf(TubeSettingsStore.shortsPlaybackSpeed)
    }
    var positionMs by remember(video.videoId) { mutableLongStateOf(0L) }
    var durationMs by remember(video.videoId) { mutableLongStateOf(0L) }
    var seekFraction by remember(video.videoId) { mutableStateOf<Float?>(null) }
    var qualityHeight by remember(video.videoId) { mutableStateOf<Int?>(null) }
    // The picked form's printed quality, HDR named; null while Auto
    // opened it, when only the height is honestly known.
    var qualityPickedLabel by remember(video.videoId) {
        mutableStateOf<String?>(null)
    }
    // The picked form itself, so the quality list can check it; null
    // while Auto opened the reel (the list then checks the tallest
    // offered form, the one Auto is honestly nearest).
    var qualityPickedItag by remember(video.videoId) {
        mutableStateOf<Int?>(null)
    }
    // The rail counts (Flow): Like and Comments carry YouTube's printed
    // counts once the reel overlay answers; until then the plain words.
    var overlay by remember(video.videoId) {
        mutableStateOf<dev.sourovstore.moviehouse.data.TubeShortsOverlay?>(null)
    }
    LaunchedEffect(isCurrent, video.videoId) {
        if (isCurrent && overlay == null) {
            overlay = TubeClient.shortsOverlay(video.videoId)
        }
    }
    LaunchedEffect(indicatorVisible) {
        if (indicatorVisible) {
            delay(600)
            indicatorVisible = false
        }
    }
    LaunchedEffect(likeBurst) {
        if (likeBurst) {
            delay(800)
            likeBurst = false
        }
    }


    suspend fun loadPlayback(
        skip: Set<String> = emptySet(),
        forceSabr: Boolean = false,
    ) {
        loading = true
        failed = false
        // A fresh answer has shown no frame yet (Retry included):
        // nothing floats until this load reaches ready.
        startedState.value = false
        val got = TubeClient.player(
            video.videoId, skipIdentities = skip,
            forceSabr = forceSabr,
        )
        if (got != null) {
            playback = got
            // A forced SABR answer carries a session bound
            // to this mint; caching it would hand a later
            // visit a stale token instead of a fresh ask.
            if (!forceSabr) {
                TubeShortsMemory.cachePlayback(video.videoId, got)
            }
        } else {
            failed = true
        }
        loading = false
    }

    LaunchedEffect(video.videoId) {
        if (playback == null) loadPlayback()
    }
    LaunchedEffect(playback) {
        val choice = TubeSettingsStore.shortsCaptionChoice
        captionTrack = if (choice.isBlank() || choice == "off") {
            null
        } else {
            playback?.captions?.firstOrNull {
                it.languageCode.equals(choice, ignoreCase = true) ||
                    it.languageCode.startsWith("$choice-", ignoreCase = true)
            }
        }
    }

    // A channel hidden from the More sheet: this short's row usually
    // carried no channel id, so the hide could not drop it from the
    // reel ahead of time. The moment its player answer names a
    // hidden channel and it is the short on screen, it leaves the
    // reel the same way — the viewer never has to swipe past a
    // channel they already said not to show. The one exception is a
    // short opened on purpose from Home or Search: that tap is the
    // viewer's later word, so it stands while it is the short they
    // opened (TubeShortsMemory.explicitOpenId, forgotten once the
    // finger moves off it).
    LaunchedEffect(isCurrent, playback?.channelId) {
        val channelId = playback?.channelId
        if (isCurrent && video.videoId != TubeShortsMemory.explicitOpenId &&
            (TubeHiddenStore.isChannelHidden(channelId) ||
                TubeAiList.hidesChannel(
                    channelId,
                    playback?.channelName?.takeIf { it.isNotBlank() }
                        ?: video.channelName,
                ))
        ) {
            onHide(video.videoId, channelId)
        }
    }

    // This short's own player: built for this video, released when the page
    // goes. A short loops until the finger moves on — unless the viewer
    // switched the loop off in the Tube's settings, in which case it stops
    // at the end. The effect below keeps the mode in step if the setting
    // changes while this page is alive.
    val player = remember(video.videoId) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = if (TubeSettingsStore.loopShorts) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
        }
    }
    LaunchedEffect(TubeSettingsStore.loopShorts) {
        player.repeatMode = if (TubeSettingsStore.loopShorts) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }
    // The picked speed shapes this page's player from the first frame;
    // a long press still holds 2x and lets go back to this speed.
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf(false) }
    // Flow's reel poster stands until the first frame renders
    // for this short; a walled short keeps its poster (and the
    // rail backing shows over the picture, not on black).
    var firstFrame by remember(video.videoId) {
        mutableStateOf(false)
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) { isPlaying = v }
            override fun onRenderedFirstFrame() { firstFrame = true }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    startedState.value = true
                    playError = false
                    // The equalizer (queue step 5, equalizer screen): the
                    // session is real now, so the picked shape can ride
                    // on it — a no-op when shaping is off, or when this
                    // page's player already carries an effect.
                    TubeEq.attach(player)
                }
            }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") {
                    it.text?.toString().orEmpty()
                }.trim()
            }
            override fun onPlayerError(error: PlaybackException) {
                playError = true
                buffering = false
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspectState.floatValue = videoSize.width.toFloat() *
                        videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // The page is gone, so its session goes with it (identity-
            // checked inside: the short swiped to keeps its session).
            TubeBackgroundPlay.unregister(context, player)
            TubeEq.detach(player)
            dev.sourovstore.moviehouse.data.TubeSabrStream
                .stopActiveIf(video.videoId)
            player.release()
        }
    }

    // Normalize volume rides the reel too (Flow's pool does the
    // same): the sound copy's loudness turns the player down.
    LaunchedEffect(
        playback,
        TubeSettingsStore.videoNormalizeVolume,
        TubeSettingsStore.stableVolume,
        TubeSettingsStore.preferredAudioLanguage,
    ) {
        val pb = playback
        player.volume = if (pb == null ||
            !TubeSettingsStore.videoNormalizeVolume
        ) {
            1f
        } else {
            pb.loudnessVolume(
                pb.bestAudioFor(
                    TubeSettingsStore.stableVolume,
                    preferredLanguage =
                        TubeSettingsStore.preferredAudioLanguage,
                ),
            )
        }
    }
    // A new answer starts the player; leaving the page, or a tap, pauses it.
    LaunchedEffect(
        playback, captionTrack, TubeSettingsStore.stableVolume,
        TubeSettingsStore.preferredAudioLanguage,
        sabrEscalated, sabrRestart,
    ) {
        val pb = playback ?: return@LaunchedEffect
        val at = if (sabrEscalated) {
            sabrStartMs
        } else if (player.playbackState == Player.STATE_IDLE) {
            null
        } else {
            player.currentPosition
        }
        cueText = ""
        val source = tubeMediaSource(
            pb, null, captionTrack, context,
            useSabr = sabrEscalated,
            sabrStartMs = sabrStartMs,
            onSabrError = { message ->
                TubeDiagnostics.record(
                    "sabr fatal short=${video.videoId} $message",
                )
                // A session stopped because the next short
                // started its own is not this short failing.
                if (isCurrentRef.value) {
                    scope.launch { playError = true }
                }
            },
        ) ?: run {
            playError = true
            return@LaunchedEffect
        }
        playError = false
        if (at != null && at > 0) {
            player.setMediaSource(source, at)
        } else {
            player.setMediaSource(source)
        }
        player.prepare()
        player.playWhenReady = isCurrent && !userPaused
    }
    LaunchedEffect(isCurrent, userPaused) {
        player.playWhenReady = isCurrent && !userPaused && playback != null
    }
    // The stream refused to open: demote the identity that
    // served it and re-ask, walking the ladder to its end
    // instead of leaving the error card on a client YouTube
    // is walling (Flow's demotion). An identity already
    // attempted is never re-asked, so an expired URL's
    // same-ladder re-ask cannot loop.
    LaunchedEffect(playError, isCurrent) {
        if (playError && isCurrent && !sabrEscalated) {
            sabrEscalated = true
            sabrStartMs = player.currentPosition.coerceAtLeast(0)
            TubeDiagnostics.record(
                "sabr escalate short=${video.videoId} " +
                    "inPlace=${playback?.hasSabrSession == true}",
            )
            if (playback?.hasSabrSession == true) {
                playError = false
            } else {
                loadPlayback(forceSabr = true)
            }
            return@LaunchedEffect
        }
        val servedBy = playback?.sourceIdentity
        if (playError && servedBy != null &&
            servedBy !in attemptedIdentities
        ) {
            attemptedIdentities =
                attemptedIdentities + servedBy
            val skipServed = TubeClient.reportStreamRefused(
                servedBy,
                playback?.muxedStreams?.firstOrNull()?.url
                    ?: playback?.videoStreams
                        ?.firstOrNull()?.url,
            )
            if (skipServed) {
                refusedIdentities =
                    refusedIdentities + servedBy
            }
            loadPlayback(skip = refusedIdentities)
        }
    }
    // A seek inside a SABR session rebuilds it at the new
    // place (the pipes are append-only); a direct stream
    // seeks in place, as before.
    fun seekShort(targetMs: Long) {
        if (sabrEscalated) {
            sabrStartMs = targetMs.coerceAtLeast(0)
            sabrRestart++
        } else {
            player.seekTo(targetMs)
        }
        positionMs = targetMs.coerceAtLeast(0)
    }
    // Skip Silence rides the reel (Flow: ExoPlayer's own switch).
    LaunchedEffect(TubeSettingsStore.skipSilence) {
        player.skipSilenceEnabled = TubeSettingsStore.skipSilence
    }
    // SponsorBlock rides the reel (Flow): segments that skip by
    // themselves jump the playhead past their end, with the same
    // notice the watch page shows.
    var sponsorSegments by remember(video.videoId) {
        mutableStateOf<List<TubeSponsorSegment>>(emptyList())
    }
    val sponsorHandled = remember(video.videoId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    LaunchedEffect(
        video.videoId, TubeSettingsStore.sponsorBlockEnabled,
    ) {
        sponsorSegments = if (TubeSettingsStore.sponsorBlockEnabled) {
            TubeSponsorBlock.segments(video.videoId)
        } else {
            emptyList()
        }
    }
    LaunchedEffect(isCurrent) {
        while (isCurrent) {
            positionMs = player.currentPosition
            durationMs = player.duration
            if (sabrEscalated) {
                dev.sourovstore.moviehouse.data.TubeSabrStream
                    .active?.takeIf { it.videoId == video.videoId }
                    ?.updatePlayhead(positionMs)
                // The loop restart cannot seek inside the
                // append-only pipes: the session is rebuilt
                // from the top instead.
                if (TubeSettingsStore.loopShorts && !userPaused &&
                    player.playbackState == Player.STATE_ENDED
                ) {
                    sabrStartMs = 0L
                    sabrRestart++
                }
            }
            if (TubeSettingsStore.sponsorBlockEnabled &&
                sponsorSegments.isNotEmpty()
            ) {
                val atSeconds = player.currentPosition / 1000f
                val hit = sponsorSegments.firstOrNull { seg ->
                    seg.uuid !in sponsorHandled.value &&
                        TubeSponsorBlock.skipsAutomatically(
                            seg,
                            TubeSettingsStore.sponsorCategoryActions,
                            emptySet(),
                        ) &&
                        atSeconds >= seg.startSeconds &&
                        atSeconds < seg.endSeconds
                }
                if (hit != null) {
                    sponsorHandled.value += hit.uuid
                    seekShort((hit.endSeconds * 1000).toLong())
                    if (TubeSettingsStore.sponsorBlockSkipNotice) {
                        android.widget.Toast.makeText(
                            context,
                            "Skipped " +
                                TubeSponsorBlock.label(hit.category),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            delay(250)
        }
    }

    // Background play (2026-12-11): only the short on screen registers,
    // and only once its player answer is in, so the session never names
    // a short that is not the one that would be heard. Swiping on does
    // not unregister this page: the next short registers its own player
    // over this one and the session rebinds to it, so the notification
    // never flickers down and up per swipe. (On the reel's end page the
    // last short stays in the notification, paused, until the tab is
    // left and its page goes.) With the switch off nothing here starts
    // a service; PauseWhenAway then pauses on leaving the app (a
    // neighbouring page is never playing, so it never resumes).
    LaunchedEffect(isCurrent, playback, isPlaying) {
        val pb = playback
        if (isCurrent && pb != null) {
            TubeBackgroundPlay.register(
                context, player,
                TubeBackgroundPlay.NowPlaying(
                    videoId = video.videoId,
                    title = pb.title.ifBlank { video.title },
                    channelName = pb.channelName,
                    posterUrl = pb.thumbnailUrl ?: video.thumbnailUrl,
                    isShort = true,
                ),
            )
            if (isPlaying) TubeBackgroundPlay.onPlaying(context)
        }
    }
    // Picture-in-picture (2026-12-11): only the short on screen is the
    // frontmost Tube player, so Home floats this one and no other.
    // Registering over the previous short on a swipe is safe the same
    // way the media session is: the old page's dispose clears the slot
    // only while it still holds its own controls. A short that ended
    // with the loop off, or one carrying a player error, does not ask
    // for a window; a rebuffering one still does (wantsToPlay).
    DisposableEffect(player, isCurrent) {
        if (!isCurrent) {
            onDispose { }
        } else {
            val controls = object : Pip.Frontmost.Controls {
                override val playing: Boolean get() = player.isPlaying
                override val aspect: Float get() = aspectState.floatValue
                override val started: Boolean get() = startedState.value
                override val wantsToPlay: Boolean
                    get() = (player.isPlaying || player.playWhenReady) &&
                        player.playbackState != Player.STATE_ENDED &&
                        player.playerError == null
                override fun playPause() {
                    if (player.isPlaying || player.playWhenReady) {
                        userPausedState.value = true
                        player.pause()
                    } else {
                        userPausedState.value = false
                        // An ended short (loop off) starts again from
                        // the top; play() alone would sit on the end.
                        if (player.playbackState == Player.STATE_ENDED) {
                            seekShort(0L)
                        }
                        player.play()
                    }
                }
                override fun nudge(ms: Long) {
                    runCatching {
                        val d = player.duration
                        val to = (player.currentPosition + ms).coerceAtLeast(0L)
                        seekShort(
                            if (d > 1_000L) to.coerceAtMost(d - 1_000L) else 0L
                        )
                    }
                }
            }
            Pip.Frontmost.tube = controls
            onDispose {
                if (Pip.Frontmost.tube === controls) Pip.Frontmost.tube = null
            }
        }
    }
    // Keep the floating window's middle button honest, and its shape
    // in step if the measured size arrives after the window opened.
    LaunchedEffect(isCurrent, isPlaying, aspectState.floatValue) {
        if (isCurrent && Pip.active) Pip.update(aspectState.floatValue, isPlaying)
    }
    // With Background play off, leaving the app pauses the short — the
    // floating window is not leaving, it is still on screen (the watch
    // page's rule). Closing the window is leaving, and pauses then.
    PauseWhenAway(
        player,
        keepPlaying = { TubeSettingsStore.backgroundPlay || Pip.active },
    )

    // In the floating window this page draws the picture and nothing
    // else — no rail, no title, no tap layer; the platform's own three
    // buttons are the controls there. The shell hides its bars for the
    // same window, so the picture is the whole of it. Fitted, not
    // cropped: a short taller than the window's tallest shape keeps
    // its whole picture with bars instead of losing its edges.
    if (isCurrent && Pip.activeFor(context as? Activity)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx -> SurfaceView(ctx) },
                update = { sv ->
                    player.setVideoSurfaceView(sv)
                    player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    sv.keepScreenOn = isPlaying
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Flow's reel gestures: tap pauses/resumes with the centre
            // disc, double tap likes with the thumb burst, long press
            // holds 2x until the finger lifts.
            .pointerInput(
                video.videoId, loading, failed, playError, playback,
                impressiveMode, showOnDemandControls,
            ) {
                detectTapGestures(
                    onTap = { offset ->
                        if (impressiveMode && !showOnDemandControls &&
                            offset.x in (size.width * 0.25f)..(size.width * 0.75f) &&
                            offset.y in (size.height * 0.25f)..(size.height * 0.75f)
                        ) {
                            showOnDemandControls = true
                        } else if (!loading && !failed && !playError) {
                            if (isPlaying || player.playWhenReady) {
                                userPaused = true
                                indicatorPlaying = false
                            } else {
                                userPaused = false
                                player.play()
                                indicatorPlaying = true
                            }
                            indicatorVisible = true
                        }
                    },
                    onDoubleTap = {
                        if (!TubeLikeStore.isLiked(video.videoId)) {
                            TubeLikeStore.toggle(
                                video.videoId,
                                playback?.title?.takeIf { it.isNotBlank() }
                                    ?: video.title,
                                playback?.thumbnailUrl ?: video.thumbnailUrl,
                            )
                            likeBurst = true
                        }
                    },
                    onLongPress = { offset ->
                        if (impressiveMode &&
                            offset.x in (size.width * 0.25f)..(size.width * 0.75f) &&
                            offset.y in (size.height * 0.25f)..(size.height * 0.75f)
                        ) {
                            if (isCurrent) commentsOpen = true
                        } else if (
                            TubeSettingsStore.longPressPlaybackSpeed > 0f
                        ) {
                            boosting = true
                            player.setPlaybackSpeed(
                                TubeSettingsStore.longPressPlaybackSpeed,
                            )
                        }
                    },
                    onPress = {
                        try {
                            awaitRelease()
                        } finally {
                            if (boosting) {
                                boosting = false
                                player.setPlaybackSpeed(speed)
                            }
                        }
                    },
                )
            },
    ) {
        if (isCurrent) {
            AndroidView(
                factory = { ctx -> SurfaceView(ctx) },
                update = { sv ->
                    player.setVideoSurfaceView(sv)
                    player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    sv.keepScreenOn = isPlaying
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (!video.thumbnailUrl.isNullOrBlank()) {
            // The page beside the one on screen: its poster, not a player.
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (isCurrent && !firstFrame) {
            // The reel poster, Flow's rule: the short's own
            // portrait poster when it carries one, else the
            // oar2 portrait frame for the id. It covers the
            // black surface until the first frame renders and
            // stands on a refused short instead of black.
            val poster = (playback?.thumbnailUrl
                ?: video.thumbnailUrl)
                ?.takeIf { it.contains("oar") }
                ?: "https://i.ytimg.com/vi/" +
                    video.videoId + "/oar2.jpg"
            AsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (buffering && !playError && isCurrent) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp),
            )
        }
        if (playError || failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            ) {
                Text(
                    text = "This Short could not be played",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        refusedIdentities = emptySet()
                        attemptedIdentities = emptySet()
                        sabrEscalated = false
                        scope.launch { loadPlayback() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (indicatorVisible && isCurrent && !loading && !failed && !playError) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (indicatorPlaying) {
                        Icons.Rounded.PlayArrow
                    } else {
                        Icons.Rounded.Pause
                    },
                    contentDescription = if (indicatorPlaying) "Play" else "Pause",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        if (likeBurst && isCurrent) {
            Icon(
                Icons.Filled.ThumbUp,
                contentDescription = "Liked",
                tint = MhTubeAccent,
                modifier = Modifier.align(Alignment.Center).size(120.dp),
            )
        }
        if (boosting && isCurrent) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 80.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = TubeSettingsStore.speedLabel(
                        TubeSettingsStore.longPressPlaybackSpeed,
                    ).replace("\u00d7", "x"),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (captionTrack != null && cueText.isNotBlank() && isCurrent &&
            controlsVisible
        ) {
            // Flow: captions rest on the channel/title rows, 8dp
            // above them, in a column 16dp plus the metadata width
            // wide, 16dp in from each side, in the video player's
            // caption style. Before the rows are measured they stand
            // 34dp + 8dp above the bottom, full width.
            val density = LocalDensity.current
            val metaWidth = with(density) { metadataSize.width.toDp() }
            val metaHeight = with(density) { metadataSize.height.toDp() }
            Text(
                text = cueText,
                color = Color(TubeSettingsStore.subtitleTextColor),
                fontSize = (TubeSettingsStore.subtitleFontSize *
                    TubeSettingsStore.captionFontScale()).sp,
                fontWeight = if (TubeSettingsStore.subtitleBold) {
                    FontWeight.Bold
                } else when (TubeSettingsStore.captionWeight) {
                    TubeSettingsStore.CAPTION_WEIGHT_NORMAL ->
                        FontWeight.Normal
                    TubeSettingsStore.CAPTION_WEIGHT_BOLD ->
                        FontWeight.Bold
                    else -> FontWeight.Medium
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(
                        if (metadataSize != IntSize.Zero) {
                            Modifier.width(16.dp + metaWidth)
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    )
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 34.dp + metaHeight + 8.dp,
                    )
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (TubeSettingsStore.captionBackground) {
                            Color(
                                TubeSettingsStore.subtitleBackgroundColor,
                            ).copy(
                                alpha = TubeSettingsStore
                                    .subtitleBackgroundAlpha,
                            )
                        } else {
                            Color.Transparent
                        },
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        // The overlay, Flow's arrangement: channel row, title and views
        // bottom-left; the pill-button rail bottom-right ending in the
        // spinning channel disc; the seek line on the very bottom edge.
        // Controls sit 34dp above the bottom (Flow's offset), clear of
        // the seek line's 28dp touch strip.
        if (controlsVisible) Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 34.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .onSizeChanged { metadataSize = it }
                    .padding(end = 16.dp),
            ) {
                val pb = playback
                val channelId = pb?.channelId?.takeIf { it.isNotBlank() }
                    ?: video.channelId?.takeIf { it.isNotBlank() }
                    ?: overlay?.channelId
                val channelName = pb?.channelName?.takeIf { it.isNotBlank() }
                    ?: video.channelName.takeIf { it.isNotBlank() }
                    ?: overlay?.channelName
                if (channelName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MhCard)
                                .clickable(enabled = !channelId.isNullOrBlank()) {
                                    if (!channelId.isNullOrBlank()) {
                                        onOpenChannel(channelId, channelName)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val avatar = overlay?.channelAvatarUrl ?: video.channelAvatarUrl
                            if (!avatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = channelName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = channelName.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = channelName,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable(enabled = !channelId.isNullOrBlank()) {
                                    if (!channelId.isNullOrBlank()) {
                                        onOpenChannel(channelId, channelName)
                                    }
                                },
                        )
                        if (!channelId.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            if (simpleMode) {
                                TubeShortSubscribeToggle(channelId, channelName)
                            } else {
                                TubeSubscribeControl(channelId, channelName)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    // Original titles (Flow): the reel title follows the
                    // switch too, not only the cards that led here.
                    text = rememberTubeDisplayTitle(
                        video.videoId,
                        (pb?.title?.takeIf { it.isNotBlank() }
                            ?: video.title.takeIf { it.isNotBlank() }
                            ?: overlay?.title ?: "Short"),
                    ),
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val views = video.viewCountText
                if (!views.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = views,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // The linked full video and the sound pill (Flow): the
                // chip opens the video the reel links to; the pill names
                // the sound the reel uses.
                overlay?.linkedVideoId?.let { linkedId ->
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable {
                                onOpenVideo(
                                    linkedId,
                                    overlay?.linkedVideoTitle.orEmpty(),
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = overlay?.linkedVideoTitle
                                ?: "Related video",
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                overlay?.soundTitle?.let { sound ->
                    // Flow's sound pill: the equaliser bars and the
                    // title, no pill background, 6dp between.
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TubeShortSoundWaveform(
                            animate = isCurrent && isPlaying,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = sound,
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val liked = TubeLikeStore.isLiked(video.videoId)
                TubeShortRailAction(
                    icon = if (liked) Icons.Filled.ThumbUp
                        else Icons.Outlined.ThumbUp,
                    label = overlay?.likeCountText
                        ?: if (simpleMode) "" else "Like",
                    tint = if (liked) MhTubeAccent else Color.White,
                ) {
                    TubeLikeStore.toggle(
                        video.videoId,
                        playback?.title?.takeIf { it.isNotBlank() } ?: video.title,
                        playback?.thumbnailUrl ?: video.thumbnailUrl,
                    )
                }
                TubeShortRailAction(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = overlay?.commentCountText
                        ?: if (simpleMode) "" else "Comments",
                ) {
                    if (isCurrent) commentsOpen = true
                }
                val saved = TubePlaylistStore.contains(
                    TubePlaylistStore.SAVED_SHORTS_ID, video.videoId,
                )
                TubeShortRailAction(
                    icon = if (saved) Icons.Filled.Bookmark
                        else Icons.Outlined.BookmarkBorder,
                    label = if (simpleMode) "" else "Save",
                    tint = if (saved) MhTubeAccent else Color.White,
                ) {
                    // Flow toggles Saved Shorts at once; the toast
                    // stands only in Simple mode, whose rail has
                    // no label to change.
                    if (isCurrent) {
                        if (saved) {
                            TubePlaylistStore.remove(
                                TubePlaylistStore.SAVED_SHORTS_ID,
                                video.videoId,
                            )
                        } else {
                            TubePlaylistStore.add(
                                TubePlaylistStore.SAVED_SHORTS_ID,
                                video.copy(
                                    title = playback?.title
                                        ?.takeIf { it.isNotBlank() }
                                        ?: video.title,
                                    channelName = playback?.channelName
                                        ?.takeIf { it.isNotBlank() }
                                        ?: video.channelName,
                                    channelId = playback?.channelId
                                        ?: video.channelId,
                                    thumbnailUrl =
                                        playback?.thumbnailUrl
                                            ?: video.thumbnailUrl,
                                    isShort = true,
                                ),
                            )
                        }
                        if (simpleMode) {
                            android.widget.Toast.makeText(
                                context,
                                if (saved) {
                                    "Short unsaved"
                                } else {
                                    "Short saved"
                                },
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
                TubeShortRailAction(
                    icon = Icons.Outlined.Share,
                    label = if (simpleMode) "" else "Share",
                ) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "https://www.youtube.com/shorts/${video.videoId}",
                        )
                    }
                    context.startActivity(
                        Intent.createChooser(share, "Share short"),
                    )
                }
                TubeShortRailAction(
                    icon = Icons.Rounded.MoreVert,
                    label = if (simpleMode) "" else "More Options",
                ) {
                    if (isCurrent) sheetPage = "main"
                }
                TubeShortDisc(
                    avatarUrl = video.channelAvatarUrl,
                    channelName = playback?.channelName
                        ?.takeIf { it.isNotBlank() } ?: video.channelName,
                    spinning = isCurrent && isPlaying,
                )
            }
        }
        if (durationMs > 0 && isCurrent) {
            val fraction = seekFraction
                ?: (positionMs.toFloat() / durationMs.toFloat())
                    .coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(video.videoId, durationMs) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width).coerceIn(0f, 1f)
                            seekShort((f * durationMs).toLong())
                        }
                    }
                    .pointerInput(video.videoId, durationMs) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                seekFraction?.let { f ->
                                    seekShort((f * durationMs).toLong())
                                }
                                seekFraction = null
                            },
                            onDragCancel = { seekFraction = null },
                        ) { change, _ ->
                            seekFraction =
                                (change.position.x / size.width)
                                    .coerceIn(0f, 1f)
                        }
                    },
                contentAlignment = Alignment.BottomStart,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.3f)),
                )
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(MhTubeAccent),
                )
            }
        }
    }
    if (commentsOpen && isCurrent) {
        TubeShortCommentsSheet(
            videoId = video.videoId,
            onDismiss = { commentsOpen = false },
            onOpenChannel = onOpenChannel,
        )
    }
    // Flow's paged settings sheet: one sheet, its pages swap in
    // place; Back from a page returns to the main page.
    BackHandler(enabled = sheetPage != null && sheetPage != "main") {
        sheetPage = "main"
    }
    if (sheetPage != null && isCurrent) {
        TubeShortPagedSheet(onDismiss = { sheetPage = null }) {
            when (sheetPage) {
                "quality" -> playback?.let { pb ->
                    TubeShortQualitySheet(
                        streams = pb.muxedStreams
                            .filter { TubeDecoderCheck.offers(it) }
                            .ifEmpty { pb.muxedStreams },
                        pickedItag = qualityPickedItag,
                        onDismiss = { sheetPage = null },
                        onBack = { sheetPage = "main" },
                        onPick = { stream ->
                            sheetPage = null
                            qualityHeight = stream.height
                            qualityPickedLabel = stream.qualityOptionLabel
                            qualityPickedItag = stream.itag
                            val at = player.currentPosition
                            if (sabrEscalated) sabrStartMs = at
                            tubeMediaSource(
                                pb, stream, captionTrack,
                                useSabr = sabrEscalated,
                                sabrStartMs = at,
                                onSabrError = { message ->
                                    TubeDiagnostics.record(
                                        "sabr fatal short=" +
                                            "${video.videoId} $message",
                                    )
                                    if (isCurrentRef.value) {
                                        scope.launch {
                                            playError = true
                                        }
                                    }
                                },
                            )?.let { source ->
                                player.setMediaSource(source, at)
                                player.prepare()
                                player.playWhenReady =
                                    isCurrent && !userPaused
                            }
                        },
                    )
                }
                "speed" -> TubeShortSpeedSheet(
                    speed = speed,
                    onDismiss = { sheetPage = null },
                    onBack = { sheetPage = "main" },
                    onPick = { picked ->
                        sheetPage = null
                        speed = picked
                        TubeSettingsStore.setShortsPlaybackSpeed(picked)
                    },
                    onSpeedLive = { picked ->
                        speed = picked
                        TubeSettingsStore.setShortsPlaybackSpeed(picked)
                    },
                )
                "captions" -> TubeShortCaptionsSheet(
                    tracks = playback?.captions.orEmpty(),
                    selected = captionTrack,
                    onDismiss = { sheetPage = null },
                    onBack = { sheetPage = "main" },
                    onPick = { track ->
                        sheetPage = null
                        captionTrack = track
                        TubeSettingsStore.setShortsCaptionChoice(
                            track?.languageCode?.ifBlank { "" } ?: "off",
                        )
                    },
                )
                else -> TubeShortMoreSheet(
                    video = video,
                    channelId = playback?.channelId ?: video.channelId,
                    channelName = playback?.channelName
                        ?.takeIf { it.isNotBlank() }
                        ?: video.channelName.takeIf { it.isNotBlank() },
                    onDismiss = { sheetPage = null },
                    onNotInterested = {
                        sheetPage = null
                        TubeHiddenStore.hideVideo(video.videoId)
                        onHide(video.videoId, null)
                    },
                    onHideChannel = { channelId, channelName ->
                        sheetPage = null
                        TubeHiddenStore.hideChannel(channelId, channelName)
                        onHide(video.videoId, channelId)
                    },
                    onOpenChannel = onOpenChannel,
                    onDownload = if (playback != null) {
                        {
                            sheetPage = null
                            downloadOpen = true
                        }
                    } else {
                        null
                    },
                    captionLabel = when {
                        playback == null -> null
                        playback!!.captions.isEmpty() ->
                            "This Short has no captions"
                        else -> captionTrack?.pickerLabel ?: "Off"
                    },
                    onCaptions = { sheetPage = "captions" },
                    speedLabel = TubeSettingsStore.shortsSpeedLabel(speed),
                    onSpeed = { sheetPage = "speed" },
                    qualityLabel = qualityPickedLabel ?: (qualityHeight
                        ?: playback?.muxedStreams?.maxOfOrNull { it.height })
                        ?.let { "${it}p" },
                    onQuality = { sheetPage = "quality" },
                )
            }
        }
    }
    if (downloadOpen && isCurrent) {
        playback?.let { pb ->
            TubeDownloadSheet(
                playback = pb,
                playingCodecMime = player.videoFormat?.sampleMimeType,
                onDismiss = { downloadOpen = false },
            )
        }
    }
}

/**
 * One rail action, Flow's shape: a 44dp dark pill with a 24dp mark and
 * its name under it. The label is the action's name — the reel carries
 * no like or comment count to print instead (Flow falls back the same
 * way when its counts are missing).
 */
@Composable
private fun TubeShortRailAction(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        if (label.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(
                    shadow = Shadow(color = Color.Black, blurRadius = 4f),
                ),
            )
        }
    }
}

/**
 * The channel's avatar as a 36dp record at the rail's foot, turning
 * while the short plays (Flow's sound disc, 4s a turn). A chain short
 * carries no avatar until its channel is known, so the initial stands
 * in the rim instead of a blank.
 */
@Composable
private fun TubeShortDisc(
    avatarUrl: String?,
    channelName: String,
    spinning: Boolean,
) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.56f))
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        val spin = if (spinning) {
            val transition = rememberInfiniteTransition(label = "short_disc")
            val rotation by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    tween(4_000, easing = LinearEasing),
                    RepeatMode.Restart,
                ),
                label = "short_disc_rotation",
            )
            Modifier.graphicsLayer { rotationZ = rotation }
        } else {
            Modifier
        }
        Box(
            Modifier.fillMaxSize().clip(CircleShape).then(spin),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = channelName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    Modifier.fillMaxSize().background(MhCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = channelName.take(1).uppercase()
                            .ifBlank { "S" },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/**
 * The rail's More sheet, over the looping short. Every row does what
 * it says on this phone: the two hides are local ([TubeHiddenStore])
 * and the sheet says plainly that nothing is sent to YouTube — MH
 * Tube has no YouTube account to send it from, so there is no Report
 * row pretending otherwise. Copy link stays open showing it copied,
 * so the tap has a visible answer; the hides and View channel close
 * the sheet as they act.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeShortMoreSheet(
    video: TubeVideo,
    channelId: String?,
    channelName: String?,
    onDismiss: () -> Unit,
    onNotInterested: () -> Unit,
    onHideChannel: (channelId: String, channelName: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onDownload: (() -> Unit)? = null,
    captionLabel: String? = null,
    onCaptions: () -> Unit = {},
    speedLabel: String = "Normal",
    onSpeed: () -> Unit = {},
    qualityLabel: String? = null,
    onQuality: () -> Unit = {},
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(video.videoId) { mutableStateOf(false) }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Text(
                    text = "More Options",
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            TubeShortMoreRow(
                icon = { tint ->
                    Icon(
                        Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                },
                title = "Not interested",
                body = "Hide this Short from the reel on this phone.",
                onTap = onNotInterested,
            )
            if (!channelId.isNullOrBlank()) {
                TubeShortMoreRow(
                    icon = { tint ->
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = "Don't show this channel",
                    body = if (channelName != null) {
                        "Hide Shorts from $channelName in the reel."
                    } else {
                        "Hide this channel's Shorts in the reel."
                    },
                    onTap = { onHideChannel(channelId, channelName ?: "") },
                )
                TubeShortMoreRow(
                    icon = { tint ->
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = "View channel",
                    body = channelName ?: "Open this Short's channel.",
                    onTap = {
                        onDismiss()
                        onOpenChannel(channelId, channelName ?: "")
                    },
                )
            }
            TubeShortMoreRow(
                icon = { tint ->
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                },
                title = if (copied) "Link copied" else "Copy link",
                body = "https://www.youtube.com/shorts/${video.videoId}",
                onTap = {
                    clipboard.setText(
                        AnnotatedString(
                            "https://www.youtube.com/shorts/${video.videoId}",
                        ),
                    )
                    copied = true
                },
            )
            if (onDownload != null) {
                TubeShortMoreRow(
                    icon = { tint ->
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = "Download",
                    body = "Save this Short on this phone.",
                    onTap = onDownload,
                )
            }
            if (qualityLabel != null) {
                TubeShortMoreRow(
                    icon = { tint ->
                        Icon(
                            Icons.Filled.HighQuality,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = "Quality",
                    body = qualityLabel,
                    onTap = onQuality,
                )
            }
            if (captionLabel != null) {
                TubeShortMoreRow(
                    icon = { tint ->
                        Icon(
                            Icons.Filled.ClosedCaption,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = "Captions",
                    body = captionLabel,
                    onTap = onCaptions,
                )
            }
            TubeShortMoreRow(
                icon = { tint ->
                    Icon(
                        Icons.Filled.Speed,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                },
                title = "Playback speed",
                body = speedLabel,
                onTap = onSpeed,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "These choices stay on this phone. MH Tube is not " +
                    "signed in to a YouTube account, so nothing is sent " +
                    "to YouTube. Hidden Shorts and channels can be " +
                    "forgotten in MH Tube settings.",
                color = MhTextSecondary,
                fontSize = 13.sp,
            )
        }
    
}

/** One More-sheet row: mark, title, one plain line under it. */
@Composable
private fun TubeShortMoreRow(
    icon: @Composable (Color) -> Unit,
    title: String,
    body: String,
    onTap: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(vertical = 12.dp),
    ) {
        icon(MhTextPrimary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                color = MhTextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The reel's last page, once the home feed is exhausted: plain words. */
@Composable
private fun TubeShortsEnd() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .background(MhBg)
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "No more Shorts to show",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "YouTube has no more Shorts to show right now.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The first load failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeShortsError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load Shorts",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Check your connection and try again.",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
        ) {
            Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The feed answered but brought no Shorts: plain words, no pretence. */
@Composable
private fun TubeShortsEmpty(hidden: Boolean = false) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No Shorts in the feed",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hidden) {
                "Everything YouTube sent is hidden on this phone. " +
                    "Hidden Shorts and channels can be forgotten in " +
                    "MH Tube settings."
            } else {
                "YouTube answered, but no Shorts came back to show."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * What the Shorts tab keeps across a tab switch or a trip out of the mode —
 * the same screen-level-memory shape as the Home feed, because this app has
 * no DI graph and one Shorts reel. The player answers and the comments
 * read are cached beside the reel so swiping back to a short does not ask
 * YouTube again.
 */
internal object TubeShortsMemory {
    var shorts: List<TubeVideo> = emptyList()
        private set
    var homeContinuation: String? = null
        private set
    /** True when the home feed being seeded came from the Explore fallback — its token pages with channelMore. */
    var homeFallback: Boolean = false
        private set
    /** True once the home shelf behind the chain has been asked at all. */
    var homeTried: Boolean = false
        private set
    /** The reel chain's next-page token; null before its first page and after its last. */
    var chainContinuation: String? = null
        private set
    /** True only when the chain itself answered with no next page — never on a failed call. */
    var chainDone: Boolean = false
        private set
    var failed: Boolean = false
        private set
    var currentIndex: Int = 0
    /** The short opened on purpose from Home/Search, while it stands. */
    var explicitOpenId: String? = null

    /**
     * The watch page's Shorts-player suggestion was accepted: the
     * shell stands on the Shorts tab when it next shows, even when
     * the viewer hid that tab (the music-link rule). The shell
     * consumes it once.
     */
    var pendingTabOpen by mutableStateOf(false)

    private val playbacks = mutableMapOf<String, TubePlayback>()
    private val commentsCache = mutableMapOf<String, TubeShortCommentsCache>()
    private var epoch: Int = -1

    /** A language/country switch drops the held reel and its answers. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        shorts = emptyList()
        homeContinuation = null
        homeFallback = false
        homeTried = false
        chainContinuation = null
        chainDone = false
        failed = false
        currentIndex = 0
        explicitOpenId = null
        playbacks.clear()
        commentsCache.clear()
    }

    /**
     * A Short tapped in Home or Search opens the reel at that video.
     * Already in the reel: only the place moves, nothing is duplicated
     * or reordered. Not in it yet: it stands at the front, ahead of
     * whatever the reel already holds, and the chain/home tokens are
     * untouched, so swiping on pages the reel exactly as before. A
     * remembered failure is cleared — the tapped short is here, so
     * the reel must not open on its error page. The shell only calls
     * this when the Shorts tab is showing; a hidden tab keeps the
     * watch page, so hiding Shorts is never overridden by a tap.
     */
    fun requestOpen(video: TubeVideo) {
        val at = shorts.indexOfFirst { it.videoId == video.videoId }
        if (at >= 0) {
            currentIndex = at
        } else {
            shorts = listOf(video) + shorts
            currentIndex = 0
        }
        failed = false
        explicitOpenId = video.videoId
    }

    fun playback(videoId: String): TubePlayback? = playbacks[videoId]

    fun cachePlayback(videoId: String, playback: TubePlayback?) {
        if (playback != null) playbacks[videoId] = playback
    }

    fun comments(videoId: String): TubeShortCommentsCache? = commentsCache[videoId]

    fun cacheComments(videoId: String, cache: TubeShortCommentsCache) {
        commentsCache[videoId] = cache
    }

    fun put(
        shorts: List<TubeVideo>,
        homeContinuation: String?,
        failed: Boolean,
        homeFallback: Boolean = false,
        homeTried: Boolean = false,
        chainContinuation: String? = null,
        chainDone: Boolean = false,
    ) {
        this.shorts = shorts
        this.homeContinuation = homeContinuation
        this.failed = failed
        this.homeFallback = homeFallback
        this.homeTried = homeTried
        this.chainContinuation = chainContinuation
        this.chainDone = chainDone
    }
}

/**
 * Flow's Shorts captions page as its own sheet: Off, then every track
 * the answer offers, a check on the one showing. A Short with none
 * says so in Flow's words. Picking closes the sheet and the choice is
 * remembered for the next reel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeShortCaptionsSheet(
    tracks: List<TubeCaptionTrack>,
    selected: TubeCaptionTrack?,
    onDismiss: () -> Unit,
    onBack: () -> Unit = onDismiss,
    onPick: (TubeCaptionTrack?) -> Unit,
) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = "Captions",
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (tracks.isEmpty()) {
                Text(
                    text = "This Short has no captions",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                TubeShortCaptionRow(
                    label = "Off",
                    picked = selected == null,
                    onTap = { onPick(null) },
                )
                tracks.forEach { track ->
                    TubeShortCaptionRow(
                        label = track.pickerLabel,
                        picked = track == selected,
                        onTap = { onPick(track) },
                    )
                }
            }
        }
    
}

@Composable
private fun TubeShortCaptionRow(label: String, picked: Boolean, onTap: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = MhTextPrimary,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        if (picked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected",
                tint = MhTubeAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Flow's Shorts Quality page as its own sheet: header with a back
 * arrow to the More sheet, the word Quality and a close mark; then
 * every offered form tallest first — plain checked rows, or, when
 * the grouped selector setting is on, one row per resolution with
 * codec chips inside (label 84dp, 12dp gap, picked row in the
 * accent). No Auto row, as in Flow's Shorts list; the form playing
 * carries the check. Picking reloads the reel at that form and
 * closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeShortQualitySheet(
    streams: List<TubeStream>,
    pickedItag: Int?,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onPick: (TubeStream) -> Unit,
) {
    val forms = streams
        .sortedWith(
            compareByDescending<TubeStream> { it.height }
                .thenBy { it.isHdr }
                .thenBy { it.codecRank }
                .thenByDescending { it.bitrate },
        )
        .distinctBy { Triple(it.qualityLabel, it.codecLabel, it.isHdr) }
    val checkedItag = pickedItag ?: forms.firstOrNull()?.itag
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = "Quality",
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (forms.isEmpty()) {
                Text(
                    text = "No other quality is offered for this Short.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else if (TubeSettingsStore.groupedQualitySelector) {
                forms.groupBy { it.height }.entries
                    .sortedByDescending { it.key }
                    .forEach { (_, group) ->
                        val rowPicked = group.any { it.itag == checkedItag }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = (group.first().qualityLabel
                                    ?: "${group.first().height}p")
                                    .replace(
                                        Regex("(?i)\\s*HDR\\s*$"), "",
                                    ),
                                color = if (rowPicked) {
                                    MhTubeAccent
                                } else {
                                    MhTextPrimary
                                },
                                fontSize = 15.sp,
                                fontWeight = if (rowPicked) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                maxLines = 1,
                                modifier = Modifier.width(84.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Row(
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                group.forEach { stream ->
                                    val picked = stream.itag == checkedItag
                                    Box(
                                        Modifier
                                            .padding(end = 8.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (picked) {
                                                    MhTubeAccent
                                                } else {
                                                    MhBg
                                                },
                                            )
                                            .clickable { onPick(stream) }
                                            .padding(
                                                horizontal = 12.dp,
                                                vertical = 6.dp,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stream.codecLabel +
                                                if (stream.isHdr) {
                                                    " HDR"
                                                } else {
                                                    ""
                                                },
                                            color = if (picked) {
                                                Color.White
                                            } else {
                                                MhTextPrimary
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = if (picked) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
            } else {
                forms.forEach { stream ->
                    TubeShortCaptionRow(
                        label = stream.qualityOptionLabel,
                        picked = stream.itag == checkedItag,
                        onTap = { onPick(stream) },
                    )
                }
            }
        }
    
}

/**
 * Flow's Shorts Playback speed page as its own sheet: header with a
 * back arrow to the More sheet, the words Playback speed and a close
 * mark; then Flow's speed list slowest first, Normal at 1, a check
 * on the speed playing. Picking applies it, remembers it for the
 * reel and closes the sheet, as Flow's row pick does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeShortSpeedSheet(
    speed: Float,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onPick: (Float) -> Unit,
    onSpeedLive: (Float) -> Unit = onPick,
) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = "Playback speed",
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            // Flow's picker: the slider while Speed Slider Mode is
            // on (dragging applies and the sheet stays), else the
            // checked list, own presets included, pick closes.
            if (TubeSettingsStore.speedSliderEnabled) {
                TubeSpeedSlider(speed = speed, onSpeed = onSpeedLive)
            } else {
                TubeSettingsStore.speedOptions().forEach { option ->
                    TubeShortCaptionRow(
                        label = TubeSettingsStore.shortsSpeedLabel(option),
                        picked = option == speed,
                        onTap = { onPick(option) },
                    )
                }
            }
        }
    
}

/**
 * Simple mode's subscribe control (Flow's measures): a 32dp square in a
 * 48dp touch area, a plus on the accent colour to subscribe and a tick
 * inside a white outline once subscribed, with the same toast the
 * button control gives.
 */
@Composable
private fun TubeShortSubscribeToggle(channelId: String, channelName: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val subscribed = TubeFollowStore.isFollowed(channelId)
    Box(
        Modifier
            .size(48.dp)
            .clickable {
                TubeFollowStore.toggle(channelId, channelName)
                android.widget.Toast.makeText(
                    context,
                    if (subscribed) {
                        "Unsubscribed from $channelName"
                    } else {
                        "Subscribed to $channelName"
                    },
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (subscribed) Color.Transparent else MhTubeAccent,
                )
                .then(
                    if (subscribed) {
                        Modifier.border(1.dp, Color.White, RoundedCornerShape(8.dp))
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (subscribed) Icons.Filled.Check else Icons.Filled.Add,
                contentDescription = if (subscribed) "Unsubscribe" else "Subscribe",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}



/** The one sheet the Shorts settings pages swap inside (Flow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeShortPagedSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
        ),
        containerColor = MhCard,
    ) {
        content()
    }
}

/**
 * The sound pill's equaliser bars (Flow's measures): four 2dp bars
 * 2dp apart, 4dp to 12dp tall, each on a 350ms cycle staggered by
 * 100ms, sampled on a slow tick; at rest they stand at Flow's fixed
 * fractions and no frame work runs.
 */
@Composable
private fun TubeShortSoundWaveform(animate: Boolean) {
    var tickMs by remember { mutableLongStateOf(0L) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { tickMs = (it - start) / 1_000_000L }
                delay(33L)
            }
        }
    }
    Canvas(Modifier.size(width = 14.dp, height = 12.dp)) {
        val resting = listOf(0.35f, 0.9f, 0.55f, 0.75f)
        for (index in 0 until 4) {
            val fraction = if (animate) {
                val phase = ((tickMs + index * 100L) % 700L).toFloat()
                val raw = if (phase < 350f) {
                    phase / 350f
                } else {
                    (700f - phase) / 350f
                }
                FastOutSlowInEasing.transform(raw)
            } else {
                resting[index]
            }
            val barHeight = (4f + 8f * fraction).dp.toPx()
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(
                    x = index * 4.dp.toPx(),
                    y = (size.height - barHeight) / 2f,
                ),
                size = Size(2.dp.toPx(), barHeight),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}
