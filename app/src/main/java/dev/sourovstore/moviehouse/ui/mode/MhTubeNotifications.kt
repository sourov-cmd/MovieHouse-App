package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — NOTIFICATIONS (owner, 2026-12-10 — queue step 5, fifteenth screen)
 * =============================================================================
 * New uploads from the channels the viewer follows, grouped by channel —
 * Flow's NotificationScreen groups its notifications the same way. This is
 * a LOCAL list ([TubeNotificationStore]): MH Tube signs into no YouTube
 * account, so there is no YouTube-side notification feed to call, and no
 * push notification either — the list is built by checking the followed
 * channels, here and on the Subscriptions tab.
 *
 * Opening the screen checks every followed channel once ([TubeClient.channel]
 * per channel, the Subscriptions tab's own call) and notes what is new; the
 * bell's number clears once that refresh has landed, so a notification the
 * viewer is looking at never stays unread. The first check of a channel
 * seeds it silently — the screen says so plainly — because without a
 * baseline there is no honest way to tell which of its videos are new.
 * A channel that does not answer is skipped, not fatal; only when every
 * channel fails does the screen say so, with a Retry that really reloads.
 * A video tap opens the watch page; a channel header opens the channel.
 *
 * The scroll place survives leaving the screen ([TubeNotificationsMemory],
 * the Home feed's shape); the rows come from the store's Compose state, so
 * a notification noted on the Subscriptions tab shows here without reload.
 */
@Composable
fun TubeNotificationsScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
) {
    val notifications = TubeNotificationStore.notifications
    val followedSorted = TubeFollowStore.followedIds.sorted()
    var checking by remember { mutableStateOf(false) }
    var failedAll by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        if (checking) return
        if (followedSorted.isEmpty()) {
            TubeNotificationStore.markOpened()
            return
        }
        checking = true
        failedAll = false
        var anyOk = false
        for (id in followedSorted) {
            val page = TubeClient.channel(id)
            if (page != null) {
                anyOk = true
                if (TubeSettingsStore.notifyUploads) {
                    TubeNotificationStore.noteVideos(page.channel, page.videos)
                }
            }
        }
        failedAll = !anyOk
        checking = false
        // Mark read only once the refresh has landed, so a notification
        // found by this very refresh is not left unread on screen.
        TubeNotificationStore.markOpened()
    }

    LaunchedEffect(Unit) { refresh() }

    // Where the list stood, so leaving and coming back lands on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeNotificationsMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeNotificationsMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeNotificationsMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeNotificationsMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    // Grouped by channel, in the order the newest notification of each
    // channel arrived — groupBy keeps first-appearance order, and the list
    // is newest first, so the freshest channel leads.
    val groups = notifications.groupBy { it.channelId }.entries.toList()

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top bar: back, the page's name, and a fresh check — the shell's shape.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(24.dp))
            }
            Text(
                text = "Notifications",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            if (checking) {
                CircularProgressIndicator(
                    color = MhTubeAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(20.dp),
                )
            } else {
                Text(
                    text = "Refresh",
                    color = MhTubeAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { scope.launch { refresh() } }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                followedSorted.isEmpty() -> TubeNotificationsEmpty(
                    title = "No subscriptions yet",
                    body = "Follow a channel and its new uploads will appear here.",
                )
                checking && notifications.isEmpty() -> CircularProgressIndicator(
                    color = MhTubeAccent,
                    strokeWidth = 2.dp,
                )
                failedAll && notifications.isEmpty() -> TubeNotificationsError(
                    onRetry = { scope.launch { refresh() } },
                )
                notifications.isEmpty() -> TubeNotificationsEmpty(
                    title = "No new uploads yet",
                    body = "New videos from channels you follow appear here after " +
                        "your first check of each channel.",
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // The count, and a way to wipe the list — the Library
                    // tab's Clear-all shape, a direct tap, no second ask.
                    item(key = "count") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${notifications.size} new uploads",
                                color = MhTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Clear all",
                                color = MhTubeAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { TubeNotificationStore.clear() }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                    groups.forEach { (channelId, notes) ->
                        val first = notes.first()
                        item(key = "h:$channelId") {
                            TubeNotifSectionHeader(
                                channel = TubeChannel(
                                    channelId = channelId,
                                    name = first.channelName,
                                    thumbnailUrl = first.channelAvatarUrl,
                                    subscriberText = null,
                                    videoCountText = null,
                                ),
                                count = notes.size,
                                onOpen = { onOpenChannel(channelId, first.channelName) },
                            )
                        }
                        items(notes, key = { "v:$channelId:${it.videoId}" }) { note ->
                            val video = note.toVideo()
                            TubeVideoRow(video) { onOpenVideo(video.videoId, video.title) }
                        }
                    }
                    item(key = "note") {
                        Text(
                            text = "Notices cover uploads that appear after your first " +
                                "check of a channel. MH Tube is not signed in to any " +
                                "YouTube account, so there is no push notification.",
                            color = MhTextDim,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

/** A channel's section header: avatar, name, how many new videos — a tap opens the channel. */
@Composable
private fun TubeNotifSectionHeader(channel: TubeChannel, count: Int, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!channel.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.thumbnailUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = channel.name.firstOrNull()?.uppercase() ?: "?",
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name.ifBlank { "Channel" },
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (count == 1) "1 new video" else "$count new videos",
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}

/** No follows, or no new uploads yet: plain words. */
@Composable
private fun TubeNotificationsEmpty(title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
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

/** Every followed channel failed to answer: plain words + Retry. */
@Composable
private fun TubeNotificationsError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not check for new uploads",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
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

/**
 * What the Notifications screen keeps across leaving and coming back — the
 * same screen-level-memory shape as the Home feed, because this app has no
 * DI graph. The rows themselves come from the store's Compose state.
 */
internal object TubeNotificationsMemory {
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}
