package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeComment
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — SHORTS COMMENTS (2026-12-11, the parity checklist's shorts gap)
 * =============================================================================
 * The rail's Comments button opens this sheet over the reel. A Short is a
 * video, so its comments ride the watch page's own plumbing unchanged: the
 * watch-next answer for the short's id carries the printed count and the
 * token that opens the comments ([TubeClient.watchNext]), then
 * [TubeClient.comments] pages them and [TubeClient.commentReplies] opens a
 * comment's replies in place — the rows themselves are the watch page's
 * [TubeCommentRow], shared, not copied. Read-only, like the watch page:
 * MH Tube signs into no YouTube account, so there is no comment box and no
 * reply-writing button pretending at one.
 *
 * The short keeps playing behind the sheet (it loops, as it does on the
 * reel); closing the sheet is what returns the finger to the tap-to-pause
 * picture. What was read is kept in [TubeShortsMemory] beside the player
 * answers, so closing and reopening — or swiping away and back — shows the
 * same comments without asking YouTube again. A watch-next answer with no
 * comments token (comments off, or a shape we do not read yet) is the
 * plain "No comments to show", never a spinner that never ends.
 */

/** What one short's comments sheet keeps across closing and reopening. */
internal data class TubeShortCommentsCache(
    val countText: String?,
    val comments: List<TubeComment>,
    val token: String?,
    val repliesByComment: Map<String, TubeRepliesState>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeShortCommentsSheet(
    videoId: String,
    onDismiss: () -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cached = remember(videoId) { TubeShortsMemory.comments(videoId) }
    var countText by remember(videoId) { mutableStateOf(cached?.countText) }
    var comments by remember(videoId) {
        mutableStateOf(cached?.comments ?: emptyList())
    }
    var token by remember(videoId) { mutableStateOf(cached?.token) }
    var repliesByComment by remember(videoId) {
        mutableStateOf(cached?.repliesByComment ?: emptyMap())
    }
    // True once the watch-next answer is in — from the cache, or from the
    // first load below. Its token may still be null: that is "no comments
    // to show", not "not loaded yet", and it must not reload on reopen.
    var opened by remember(videoId) { mutableStateOf(cached != null) }
    var loading by remember(videoId) { mutableStateOf(false) }
    var failed by remember(videoId) { mutableStateOf(false) }

    suspend fun loadCommentsPage() {
        if (loading) return
        loading = true
        failed = false
        // A page can answer with a header and no comments yet a token
        // for more (the watch page measured the same): keep paging,
        // bounded, until rows stand or the token runs out, so an empty
        // first page never reads as "no comments" with more behind it.
        var pages = 0
        while (pages < 5) {
            pages++
            val pageToken = token ?: break
            val page = TubeClient.comments(pageToken)
            if (page == null) {
                // The token stands, so Load more (or Retry, when no
                // rows stand yet) asks for the same page again.
                failed = true
                break
            }
            val have = comments.map { it.commentId }.toSet()
            comments = comments + page.comments.filterNot { it.commentId in have }
            token = page.continuation
            page.countText?.let { countText = it }
            if (comments.isNotEmpty() || token == null) break
        }
        loading = false
    }

    suspend fun loadFirst() {
        if (loading || opened) return
        loading = true
        failed = false
        val next = TubeClient.watchNext(videoId)
        if (next == null) {
            failed = true
            loading = false
            return
        }
        countText = next.commentCountText
        token = next.commentsContinuation
        opened = true
        loading = false
        if (token != null) loadCommentsPage()
    }

    fun updateReplies(commentId: String, change: (TubeRepliesState) -> TubeRepliesState) {
        val current = repliesByComment[commentId] ?: TubeRepliesState()
        repliesByComment = repliesByComment + (commentId to change(current))
    }

    suspend fun loadReplies(comment: TubeComment, more: Boolean) {
        val state = repliesByComment[comment.commentId] ?: TubeRepliesState()
        if (state.loading) return
        val repliesToken = (if (more) state.token else comment.repliesContinuation) ?: return
        updateReplies(comment.commentId) { it.copy(open = true, loading = true, failed = false) }
        val page = TubeClient.commentReplies(repliesToken)
        if (page == null) {
            updateReplies(comment.commentId) { it.copy(loading = false, failed = true) }
            return
        }
        updateReplies(comment.commentId) { current ->
            val have = current.replies.map { it.commentId }.toSet()
            current.copy(
                replies = current.replies + page.comments.filterNot { it.commentId in have },
                token = page.continuation,
                loading = false,
                failed = false,
                open = true,
                loaded = true,
            )
        }
    }

    fun toggleReplies(comment: TubeComment) {
        val state = repliesByComment[comment.commentId] ?: TubeRepliesState()
        if (state.open) {
            updateReplies(comment.commentId) { it.copy(open = false) }
        } else {
            updateReplies(comment.commentId) { it.copy(open = true) }
            if (!state.loaded && !state.loading) {
                scope.launch { loadReplies(comment, more = false) }
            }
        }
    }

    LaunchedEffect(videoId) { if (!opened) loadFirst() }

    // Keep what was read beside the reel, so reopening does not ask
    // YouTube again. A replies load still in flight is cached as not
    // loading: the sheet closing mid-load must not leave a spinner
    // standing forever on the next open.
    LaunchedEffect(opened, comments, token, countText, repliesByComment) {
        if (opened) {
            TubeShortsMemory.cacheComments(
                videoId,
                TubeShortCommentsCache(
                    countText = countText,
                    comments = comments,
                    token = token,
                    repliesByComment = repliesByComment.mapValues {
                        it.value.copy(loading = false)
                    },
                ),
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MhCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = listOfNotNull(
                        "Comments",
                        countText?.takeIf { it.isNotBlank() },
                    ).joinToString("  "),
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close comments",
                        tint = MhTextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                failed && comments.isEmpty() -> {
                    Text(
                        text = "Comments could not be loaded.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                if (opened) loadCommentsPage() else loadFirst()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                    ) {
                        Text(
                            "Retry",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                comments.isEmpty() && (loading || !opened) -> {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = MhTubeAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                comments.isEmpty() -> {
                    Text(
                        text = "No comments to show for this Short.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
                else -> {
                    LazyColumn(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(comments, key = { it.commentId }) { comment ->
                            TubeCommentRow(
                                comment = comment,
                                // Leaving for a channel closes the sheet
                                // first, so Back returns to the reel, not
                                // to a sheet still standing over it.
                                onOpenChannel = { channelId, name ->
                                    onDismiss()
                                    onOpenChannel(channelId, name)
                                },
                                repliesByComment = repliesByComment,
                                onToggleReplies = { toggleReplies(it) },
                                onLoadMoreReplies = { c ->
                                    scope.launch { loadReplies(c, more = true) }
                                },
                                onRetryReplies = { c ->
                                    scope.launch {
                                        val state = repliesByComment[c.commentId]
                                        loadReplies(c, more = state?.loaded == true)
                                    }
                                },
                            )
                        }
                        if (token != null) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = { scope.launch { loadCommentsPage() } },
                                        enabled = !loading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MhTubeAccent,
                                        ),
                                    ) {
                                        Text(
                                            text = if (loading) {
                                                "Loading"
                                            } else {
                                                "Load more comments"
                                            },
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    if (failed) {
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "That page did not load.",
                                            color = MhTextSecondary,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Comments are read-only in MH Tube.",
                color = MhTextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}
