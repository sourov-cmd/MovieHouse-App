package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeCommunityPost
import dev.sourovstore.moviehouse.data.TubePostAttachment
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — COMMUNITY POST (owner, 2026-12-10 — queue step 5, fourteenth screen)
 * =============================================================================
 * One community post, and a channel's list of them, on the step-4 client:
 * the channel screen's Community tab ([TubeClient.communityPosts] — a
 * browse of the channel with the posts tab's own params, or the usual
 * posts params when the channel published none) and the single-post page
 * ([TubeClient.communityPost] — a /post/ link resolved to its
 * FEpost_detail params, then browsed). Flow's PostScreen is the
 * arrangement followed: the post as a card, then its comments — but the
 * comments are NOT here yet: they land with the watch page's comments
 * work, on the same plumbing, and the screen says so plainly instead of
 * pretending at them.
 *
 * A post is text plus one attachment: several photos (a single-image post
 * is a one-photo gallery), a poll (shown, never voted on — MH Tube signs
 * into no YouTube account), or a shared video / playlist, which opens its
 * own screen. The like count is a display string only, for the same
 * reason; the share button sends the plain /post/ link out through the
 * system share sheet, like the Shorts rail's share.
 *
 * The list is kept in [TubeCommunityMemory] so leaving the channel and
 * coming back does not reload it or lose the scroll place; a different
 * channel reloads. The single post screen keeps no memory — it is one
 * post, reloaded on open.
 */
@Composable
fun TubeCommunityList(
    channelId: String,
    channelName: String,
    avatarUrl: String?,
    postsParams: String?,
    onOpenPost: (postId: String) -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
) {
    TubeCommunityMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val restored = TubeCommunityMemory.channelId == channelId
    var posts by remember(channelId) { mutableStateOf(if (restored) TubeCommunityMemory.posts else emptyList()) }
    var continuation by remember(channelId) { mutableStateOf(if (restored) TubeCommunityMemory.continuation else null) }
    var loading by remember(channelId) { mutableStateOf(false) }
    var paging by remember(channelId) { mutableStateOf(false) }
    var failed by remember(channelId) { mutableStateOf(if (restored) TubeCommunityMemory.failed else false) }
    val scope = rememberCoroutineScope()

    suspend fun loadPosts() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.communityPosts(channelId, channelName, avatarUrl, postsParams)
        if (got != null) {
            posts = got.posts
            continuation = got.continuation
        } else {
            failed = true
        }
        TubeCommunityMemory.put(channelId, posts, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || posts.isEmpty()) return
        paging = true
        val page = TubeClient.communityPostsContinuation(token, channelName, avatarUrl)
        if (page != null) {
            // The next page can repeat the last post of the page before it;
            // drop posts already on screen by their id.
            val have = posts.map { it.id }.toSet()
            posts = posts + page.posts.filterNot { it.id in have }
            continuation = page.continuation
            TubeCommunityMemory.put(channelId, posts, continuation, failed = false)
        }
        paging = false
    }

    LaunchedEffect(channelId) {
        if (posts.isEmpty() && !failed) loadPosts()
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubeCommunityMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeCommunityMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeCommunityMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeCommunityMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger.
    LaunchedEffect(listState, posts.size) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (posts.isNotEmpty() && last >= posts.size - 4) loadMore()
        }
    }

    when {
        loading && posts.isEmpty() -> Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
        }
        failed && posts.isEmpty() -> Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            TubePostError(onRetry = { scope.launch { loadPosts() } })
        }
        posts.isEmpty() -> Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            TubePostEmpty("No community posts here", "This channel has not posted anything yet.")
        }
        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(posts, key = { it.id }) { post ->
                TubePostCard(
                    post = post,
                    onOpenPost = { onOpenPost(post.id) },
                    onOpenVideo = onOpenVideo,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenChannel = onOpenChannel,
                )
            }
            if (paging) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = MhTubeAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** One post opened on its own, from its /post/ link id. */
@Composable
fun TubePostScreen(
    postId: String,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
) {
    var post by remember(postId) { mutableStateOf<TubeCommunityPost?>(null) }
    var loading by remember(postId) { mutableStateOf(false) }
    var failed by remember(postId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun loadPost() {
        if (loading) return
        loading = true
        failed = false
        post = TubeClient.communityPost(postId)
        if (post == null) failed = true
        loading = false
    }

    LaunchedEffect(postId) {
        if (post == null && !failed) loadPost()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then "Post".
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = "Post",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        when {
            loading && post == null -> Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
            }
            failed && post == null -> Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TubePostError(onRetry = { scope.launch { loadPost() } })
            }
            post != null -> LazyColumn(Modifier.weight(1f)) {
                item {
                    TubePostCard(
                        post = post!!,
                        onOpenPost = null,
                        onOpenVideo = onOpenVideo,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenChannel = onOpenChannel,
                    )
                }
                // Comments are not here yet: they land with the watch
                // page's comments work, on the same plumbing.
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = "Comments",
                            color = MhTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Comments are not here yet — they arrive with the watch page's comments work.",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * One post as a card: author, text, attachment, counts, share. In a list
 * the whole card opens the single-post page ([onOpenPost]); on that page
 * itself it is null, so the card is not tappable there. The author name
 * opens the channel when the post carries its id; a shared video or
 * playlist opens its own screen.
 */
@Composable
fun TubePostCard(
    post: TubeCommunityPost,
    onOpenPost: (() -> Unit)?,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    // Flow's shelf variant: four lines of text, so every card in the
    // post carousel shares one height. The list card keeps full text.
    compact: Boolean = false,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onOpenPost != null) Modifier.clickable { onOpenPost() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Author: avatar, name, published time.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MhCard),
            ) {
                if (!post.authorAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = post.authorAvatarUrl,
                        contentDescription = post.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = post.authorName,
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(
                        post.authorChannelId?.let { authorId ->
                            Modifier.clickable { onOpenChannel(authorId, post.authorName) }
                        } ?: Modifier,
                    ),
                )
                if (post.publishedTimeText.isNotBlank()) {
                    Text(
                        text = post.publishedTimeText,
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
            }
        }

        if (post.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = post.text,
                color = MhTextPrimary,
                fontSize = 15.sp,
                maxLines = if (compact) 4 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when (val attachment = post.attachment) {
            is TubePostAttachment.Images -> {
                Spacer(Modifier.height(10.dp))
                if (attachment.urls.size == 1) {
                    AsyncImage(
                        model = attachment.urls[0],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    LazyRow {
                        items(attachment.urls) { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(240.dp)
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                }
            }
            is TubePostAttachment.Poll -> {
                Spacer(Modifier.height(10.dp))
                attachment.choices.forEach { choice ->
                    // A poll is shown, never voted on — no account to vote
                    // with. The bar is the share of votes YouTube gives.
                    val fraction = (choice.voteRatio ?: 0f).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MhCard),
                    ) {
                        if (fraction > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fraction)
                                    .height(36.dp)
                                    .background(MhTubeAccent.copy(alpha = 0.35f)),
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = choice.text,
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val voteText = choice.voteCountText
                            if (!voteText.isNullOrBlank()) {
                                Text(
                                    text = voteText,
                                    color = MhTextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                val totalVotes = attachment.totalVotesText
                if (!totalVotes.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = totalVotes,
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
            is TubePostAttachment.SharedVideo -> {
                Spacer(Modifier.height(10.dp))
                TubeVideoRow(attachment.video) {
                    onOpenVideo(attachment.video.videoId, attachment.video.title)
                }
            }
            is TubePostAttachment.SharedPlaylist -> {
                Spacer(Modifier.height(10.dp))
                TubePlaylistRow(attachment.playlist) {
                    onOpenPlaylist(attachment.playlist.playlistId, attachment.playlist.title)
                }
            }
            null -> Unit
        }

        // Counts and share: the like count is display only (no account to
        // like with); the comment count is plain text — comments land with
        // the watch page's comments work, so nothing here opens them yet.
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (post.likeCountText.isNotBlank()) {
                Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = post.likeCountText,
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.width(16.dp))
            }
            if (post.commentCountText.isNotBlank()) {
                Text(
                    text = post.commentCountText,
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/post/${post.id}")
                }
                context.startActivity(Intent.createChooser(share, "Share post"))
            }) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The post call failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubePostError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load the post",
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

/** The channel answered but brought no posts: plain words, no pretence. */
@Composable
private fun TubePostEmpty(title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * What the community list keeps across leaving and coming back — the same
 * screen-level-memory shape as the Home feed, because this app has no DI
 * graph and one channel's posts are open at a time. A different channel
 * clears it.
 */
internal object TubeCommunityMemory {
    var channelId: String? = null
        private set
    var posts: List<TubeCommunityPost> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        channelId: String,
        posts: List<TubeCommunityPost>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.channelId = channelId
        this.posts = posts
        this.continuation = continuation
        this.failed = failed
    }

    private var epoch: Int = -1

    /** A language/country switch drops the held posts. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        posts = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}
