package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeRankedRow
import dev.sourovstore.moviehouse.data.TubeRecapPeriod
import dev.sourovstore.moviehouse.data.TubeWatchStats
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MH TUBE — RECAP (owner, 2026-12-10 — queue step 5, seventeenth screen)
 * =============================================================================
 * What the viewer actually watched and listened to, folded from the
 * watch-time ledger ([TubeWatchStatsStore]) — Flow's Recap does the same
 * from its own ledger (their RecapModels / RecapAggregates: periods,
 * views, sessions, activity per day, top channels / videos / tracks).
 * Design and behaviour only — their code was not copied (GPL); this is
 * written fresh on our own ledger, in the Notes screen's shape.
 *
 * Periods: This week (the last 7 days), This month (this calendar
 * month), All time. The big numbers are minutes watched, videos watched
 * and songs played; below them the busiest day, then the top channels,
 * top videos and top songs by time watched. A video row opens the watch
 * page; a channel row has no channel id behind it (the ledger keeps the
 * name only), so it shows the time and stays put; a song row shows the
 * time and stays put too — a song's row is a stat, not a feed row.
 *
 * The ledger starts empty with this build: older history has no play
 * time in it, so it is not counted — the empty state says so plainly
 * instead of showing a zeroed recap as if the viewer watched nothing.
 * Shorts are not in here yet (the reel never opens a watch page — see
 * the ledger's header). Clearing the ledger lives in the Tube's
 * settings, with the other clear actions.
 */
internal object TubeRecapMemory {
    var period: TubeRecapPeriod = TubeRecapPeriod.MONTH
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}

@Composable
fun TubeRecapScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
) {
    // The ledger's Compose state, so a session landing while this screen
    // is open re-folds the numbers without a reload.
    val sessions = TubeWatchStatsStore.sessions
    var period by remember { mutableStateOf(TubeRecapMemory.period) }
    val summary = remember(sessions, period) { TubeWatchStats.summarize(sessions, period) }

    // Where the list stood, so leaving and coming back lands on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeRecapMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeRecapMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeRecapMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeRecapMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the title.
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
                text = "Your recap",
                color = MhTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // The period: one chip each, the Notes screen's chip shape.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            TubeRecapChip("This week", period == TubeRecapPeriod.WEEK) {
                period = TubeRecapPeriod.WEEK
                TubeRecapMemory.period = TubeRecapPeriod.WEEK
            }
            TubeRecapChip("This month", period == TubeRecapPeriod.MONTH) {
                period = TubeRecapPeriod.MONTH
                TubeRecapMemory.period = TubeRecapPeriod.MONTH
            }
            TubeRecapChip("All time", period == TubeRecapPeriod.ALL_TIME) {
                period = TubeRecapPeriod.ALL_TIME
                TubeRecapMemory.period = TubeRecapPeriod.ALL_TIME
            }
        }

        if (summary.sessions == 0) {
            // Nothing to fold yet — plain words, and why: the ledger only
            // started with this build, so older history has no play time.
            Column(Modifier.padding(horizontal = 32.dp, vertical = 32.dp)) {
                Text(
                    text = "No watch time yet",
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Watch a video or play a song and your recap will build " +
                        "from the time you actually play. It only counts from now on — " +
                        "older history has no play time in it, so it is not counted.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            }
            return@Column
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            // The big numbers: minutes watched, videos, songs.
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    TubeRecapStat(
                        value = TubeWatchStats.formatWatchTime(summary.totalSeconds),
                        label = "watched",
                        modifier = Modifier.weight(1f),
                    )
                    TubeRecapStat(
                        value = "${summary.distinctVideos}",
                        label = if (summary.distinctVideos == 1) "video" else "videos",
                        modifier = Modifier.weight(1f),
                    )
                    TubeRecapStat(
                        value = "${summary.distinctSongs}",
                        label = if (summary.distinctSongs == 1) "song" else "songs",
                        modifier = Modifier.weight(1f),
                    )
                }
                val busiest = summary.busiestDayStart
                if (busiest != null) {
                    Text(
                        text = "Most active day: ${formatRecapDay(busiest)} — " +
                            TubeWatchStats.formatWatchTime(summary.busiestDaySeconds),
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "${summary.sessions} ${if (summary.sessions == 1) "session" else "sessions"} " +
                        "(${TubeWatchStats.formatWatchTime(summary.videoSeconds)} video • " +
                        "${TubeWatchStats.formatWatchTime(summary.songSeconds)} music)",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Top channels by time watched — display rows: the ledger
            // keeps the name only, so there is no channel to open.
            if (summary.topChannels.isNotEmpty()) {
                item {
                    TubeRecapSectionHeader("Top channels")
                }
                items(summary.topChannels, key = { "ch:${it.id}" }) { row ->
                    TubeRecapRankedRow(row, onOpen = null)
                }
            }

            // Top videos by time watched — a tap opens the watch page.
            if (summary.topVideos.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    TubeRecapSectionHeader("Top videos")
                }
                items(summary.topVideos, key = { "v:${it.id}" }) { row ->
                    TubeRecapRankedRow(row) { onOpenVideo(row.id, row.title) }
                }
            }

            // Top songs by time watched — display rows, like the channels.
            if (summary.topSongs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    TubeRecapSectionHeader("Top songs")
                }
                items(summary.topSongs, key = { "s:${it.id}" }) { row ->
                    TubeRecapRankedRow(row, onOpen = null)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** One chip in the period row — the Notes screen's chip shape. */
@Composable
private fun TubeRecapChip(label: String, selected: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MhTubeAccent else MhCard)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** One big number: the value above its label. */
@Composable
private fun TubeRecapStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = MhTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = label,
            color = MhTextSecondary,
            fontSize = 12.sp,
        )
    }
}

/** A section title. */
@Composable
private fun TubeRecapSectionHeader(title: String) {
    Text(
        text = title,
        color = MhTextPrimary,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * One ranked row: poster where there is one, title, the channel or
 * artist, and the time watched with how many sessions it took. A tap
 * opens the video when [onOpen] is given; without it the row stays put.
 */
@Composable
private fun TubeRecapRankedRow(row: TubeRankedRow, onOpen: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            if (!row.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = row.thumbnailUrl,
                    contentDescription = row.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(
                    row.detail.takeIf { it.isNotBlank() },
                    TubeWatchStats.formatWatchTime(row.secondsWatched),
                    "${row.sessions} ${if (row.sessions == 1) "play" else "plays"}",
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "9 Dec" — the busiest day, in the app's own date shape. */
private fun formatRecapDay(dayStartMs: Long): String =
    SimpleDateFormat("d MMM", Locale.US).format(Date(dayStartMs))
