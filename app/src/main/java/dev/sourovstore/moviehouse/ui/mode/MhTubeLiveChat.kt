package dev.sourovstore.moviehouse.ui.mode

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChatKind
import dev.sourovstore.moviehouse.data.TubeChatMessage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * MH TUBE — LIVE CHAT / CHAT REPLAY (night queue 1)
 * =============================================================================
 * The chat beside a live video, and the kept chat of a finished
 * stream, on the watch page under the title block. The seed token
 * comes from the watch-next answer ([TubeClient.liveChat] pages
 * from there); a video with no seed shows no section at all —
 * nothing pretends at a chat it does not have.
 *
 * Live: the page asks again after the wait YouTube itself asks
 * for (kept inside a sane band), new lines land at the end, and
 * the list follows them. Hiding the section stops the asking —
 * a hidden chat spends no network. A chat that ends (no next
 * token) says so and stops; a chat that will not answer says so
 * with a Retry that really starts again, instead of asking
 * forever.
 *
 * Replay: the first page opens at the place playback stands,
 * lines show as playback reaches where they were written, and
 * the next page is fetched before the shown lines run out. A
 * jump in playback (a seek far from where the chat stands)
 * starts the replay again from the seed at the new place, so
 * the chat never shows lines from the wrong part of the video.
 *
 * Read-only throughout: MH Tube signs into no YouTube account,
 * so there is no message box pretending at one. Paid and
 * membership lines keep the words and amounts YouTube prints.
 */
@Composable
internal fun TubeLiveChatSection(
    seed: String,
    isReplay: Boolean,
    positionMs: Long,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    inPane: Boolean = false,
    onClose: (() -> Unit)? = null,
    inSheet: Boolean = false,
) {
    var expanded by remember(seed) { mutableStateOf(true) }
    var messages by remember(seed) { mutableStateOf<List<TubeChatMessage>>(emptyList()) }
    var loading by remember(seed) { mutableStateOf(false) }
    var failed by remember(seed) { mutableStateOf(false) }
    var ended by remember(seed) { mutableStateOf(false) }
    // Bumping this restarts the asking from the seed (the Retry button).
    var attempt by remember(seed) { mutableIntStateOf(0) }
    val positionRef = rememberUpdatedState(positionMs)
    val listState = rememberLazyListState()

    // The asking loop. It runs only while the section is shown;
    // hiding it cancels the loop, showing it starts again from
    // the seed — a live chat rejoins at the newest lines, a
    // replay at the place playback stands.
    LaunchedEffect(seed, isReplay, expanded, attempt) {
        if (!expanded) return@LaunchedEffect
        messages = emptyList()
        failed = false
        ended = false
        loading = true
        var token: String? = seed
        var failures = 0
        var firstPage = true
        // Where the replay's lines have reached, and where
        // playback stood when they were fetched — a far jump
        // between the two is a seek, and the replay re-seeds.
        var fetchedToMs = 0L
        while (token != null) {
            val page = TubeClient.liveChat(
                continuation = token,
                replay = isReplay,
                playerOffsetMs = if (isReplay && firstPage) positionRef.value else null,
            )
            if (page == null) {
                failures++
                if (failures >= 3) {
                    // Three unanswered asks in a row: say so and
                    // stop. What already loaded stays on screen.
                    failed = true
                    break
                }
                delay(FAILURE_WAIT_MS)
                continue
            }
            failures = 0
            loading = false
            firstPage = false
            if (page.messages.isNotEmpty()) {
                val have = messages.map { it.messageId }.toSet()
                val fresh = page.messages.filterNot { it.messageId in have }
                if (fresh.isNotEmpty()) {
                    // Keep the newest lines only: a chat left open
                    // for hours must not grow without bound. A
                    // replay keeps the lines around playback
                    // instead, so fetched-ahead lines cannot push
                    // the ones on screen out of the list.
                    messages = if (isReplay) {
                        (messages + fresh)
                            .filter {
                                (it.offsetMs ?: Long.MAX_VALUE) >=
                                    positionRef.value - REPLAY_KEEP_BEHIND_MS
                            }
                            .takeLast(MAX_LINES * 2)
                    } else {
                        (messages + fresh).takeLast(MAX_LINES)
                    }
                }
                fetchedToMs = maxOf(
                    fetchedToMs,
                    page.messages.mapNotNull { it.offsetMs }.maxOrNull() ?: fetchedToMs,
                )
            }
            token = page.continuation
            if (token == null) {
                ended = true
                break
            }
            if (isReplay) {
                // Wait until playback nears the last fetched line
                // before asking for more — and watch for a seek
                // while waiting: playback moving further in one
                // tick than playing could explain is a jump, and
                // the replay starts again at the new place. A
                // page with no offsets at all cannot be paced, so
                // it pages on after a pause. Paused playback
                // simply waits here; hiding the section or
                // leaving the page cancels the loop.
                if (fetchedToMs == 0L) {
                    delay(REPLAY_TICK_MS)
                } else {
                    var previousMs = positionRef.value
                    while (positionRef.value < fetchedToMs - REPLAY_LEAD_MS) {
                        delay(REPLAY_TICK_MS)
                        val now = positionRef.value
                        if (kotlin.math.abs(now - previousMs) > SEEK_JUMP_MS) {
                            messages = emptyList()
                            fetchedToMs = 0L
                            token = seed
                            firstPage = true
                            break
                        }
                        previousMs = now
                    }
                }
            } else {
                // The wait YouTube asks for, kept inside a sane
                // band so a strange answer can neither hammer the
                // door nor stall the chat for minutes.
                delay((page.timeoutMs ?: DEFAULT_WAIT_MS).coerceIn(MIN_WAIT_MS, MAX_WAIT_MS))
            }
        }
        loading = false
    }

    // Replay lines show when playback reaches them; live lines
    // all show. A line with no offset in a replay shows at once
    // rather than never.
    val shown = if (isReplay) {
        messages.filter { (it.offsetMs ?: 0L) <= positionMs + REPLAY_SHOW_LEAD_MS }
    } else {
        messages
    }

    // Follow the newest line as it lands.
    LaunchedEffect(shown.size, expanded) {
        if (expanded && shown.isNotEmpty()) {
            listState.scrollToItem(shown.lastIndex)
        }
    }

    Column(
        (when {
            inPane -> Modifier.fillMaxSize()
            // The small-screen sheet (Flow's live chat bottom
            // sheet): a tall sheet under the video, the list
            // taking the room the header leaves.
            inSheet -> Modifier.fillMaxWidth().height(600.dp)
            else -> Modifier.fillMaxWidth()
        }).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isReplay) "Chat replay" else "Live chat",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (!isReplay && !ended) {
                Text(
                    text = "LIVE",
                    color = MhRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(12.dp))
            }
            if ((inPane || inSheet) && onClose != null) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            } else {
                Text(
                    text = if (expanded) "Hide" else "Show",
                    color = MhTubeAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
        }
        if (!expanded) return@Column
        Spacer(Modifier.height(8.dp))
        when {
            failed && shown.isEmpty() -> {
                Text(
                    text = "Chat could not be loaded.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { attempt++ },
                    colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                ) {
                    Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
                }
            }
            shown.isEmpty() && loading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = MhTubeAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Loading chat",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
            shown.isEmpty() -> {
                Text(
                    text = when {
                        ended -> "Chat has ended."
                        isReplay -> "No chat lines at this point yet."
                        else -> "No chat messages yet."
                    },
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            }
            else -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (inPane || inSheet) Modifier.weight(1f)
                            else Modifier.height(320.dp),
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(MhCard)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        items(shown, key = { it.messageId }) { message ->
                            TubeChatRow(message, onOpenChannel)
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Chat stopped answering.",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { attempt++ },
                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                        ) {
                            Text("Retry", color = MhTextPrimary, fontSize = 14.sp)
                        }
                    }
                } else if (ended) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isReplay) "End of chat replay." else "Chat has ended.",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

/** One chat line: avatar, author and time, the words, and a paid amount when there is one. */
@Composable
private fun TubeChatRow(
    message: TubeChatMessage,
    onOpenChannel: (channelId: String, name: String) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MhSurface)
                .then(
                    message.authorChannelId?.takeIf { it.isNotBlank() }?.let { channelId ->
                        Modifier.clickable { onOpenChannel(channelId, message.authorName) }
                    } ?: Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (!message.authorAvatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = message.authorAvatarUrl,
                    contentDescription = message.authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = message.authorName.trim().firstOrNull()?.uppercase() ?: "?",
                    color = MhTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = listOfNotNull(
                    message.authorName.takeIf { it.isNotBlank() },
                    message.timestampText.takeIf { it.isNotBlank() },
                    message.badgeText?.takeIf { it.isNotBlank() },
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val body = listOfNotNull(
                message.amountText?.takeIf { it.isNotBlank() },
                message.text.takeIf { it.isNotBlank() },
            ).joinToString(" — ")
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    color = if (message.kind == TubeChatKind.TEXT) {
                        MhTextPrimary
                    } else {
                        MhTubeAccent
                    },
                    fontSize = 14.sp,
                    fontWeight = if (message.kind == TubeChatKind.TEXT) {
                        FontWeight.Normal
                    } else {
                        FontWeight.Bold
                    },
                )
            }
        }
    }
}

// The newest lines kept on screen; older ones fall away.
private const val MAX_LINES = 200

// Live asking waits: YouTube's own timeout, kept inside this band.
private const val DEFAULT_WAIT_MS = 5_000L
private const val MIN_WAIT_MS = 1_000L
private const val MAX_WAIT_MS = 15_000L
private const val FAILURE_WAIT_MS = 5_000L

// Replay pacing: fetch the next page this far before the fetched
// lines run out, show a line a breath before its moment, and
// treat a jump past this as a seek that re-seeds the replay.
private const val REPLAY_LEAD_MS = 30_000L
private const val REPLAY_SHOW_LEAD_MS = 2_000L
private const val SEEK_JUMP_MS = 15_000L
private const val REPLAY_TICK_MS = 1_000L
private const val REPLAY_KEEP_BEHIND_MS = 300_000L

/**
 * The chat's resting card atop the wide pane's related list
 * (Flow's preview: live dot, chat mark, title, arrow); tapping
 * it stands the whole chat in the pane.
 */
@Composable
internal fun TubeLiveChatPreview(
    isReplay: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MhCard.copy(alpha = 0.5f))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isReplay) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MhRed),
            )
            Spacer(Modifier.width(10.dp))
        }
        androidx.compose.material3.Icon(
            imageVector = Icons.Outlined.ChatBubbleOutline,
            contentDescription = null,
            tint = MhTextSecondary,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (isReplay) "Chat replay" else "Live chat",
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.weight(1f))
        androidx.compose.material3.Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MhTextSecondary,
        )
    }
}
