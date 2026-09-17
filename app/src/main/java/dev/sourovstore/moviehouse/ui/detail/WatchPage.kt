package dev.sourovstore.moviehouse.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * The watch page, built the way the reference app builds it.
 * =============================================================================
 * THE OWNER'S INSTRUCTION, 2026-09-17: *"বর্তমানে আমাদের সিস্টেমটা Netflix এর মতো আছে আমরা
 * চাই [reference app] এর মতো করতে। আমাদের এখানে ভিডিও চালু করতে গেলে একটা Details Page আসে
 * কিন্তু ... এতো Premium দেখতে না"*.
 *
 * The difference is not decoration, it is the order of things. The Netflix shape this page
 * had is: artwork, then two big buttons, then a description, then tabs — the video is three
 * decisions away. The shape he asked for puts the video first and everything else under it,
 * so a tap on a poster is a tap on Play:
 *
 *   1. the film, playing, in the page
 *   2. its name, with `Info ›` for everything that used to be shouted at the reader
 *   3. one thin line of facts (rating, year, country, genre, seasons)
 *   4. a scrolling row of actions instead of stacked slabs: Add to list, Share,
 *      Download, View downloads
 *   5. **Resources** — the audio edition, the season, and the episodes as numbered chips
 *   6. For you, with each poster's language on it
 *   7. one Download pill that floats over the page, always in reach
 *
 * Every piece below is one of those, and each is fed only by things measured to exist:
 * there are no per-episode stills or episode names in the library (season-info answers
 * `{se, maxEp, resolutions[]}` and nothing else, measured 2026-09-17), which is exactly
 * why the reference app draws numbered chips rather than artwork — and why the owner's
 * "সেগুলোর পোস্টারও নেই তাই এগুলো দেখতে খারাপ লাগতেছে" is answered by chips, not by
 * inventing pictures.
 */

/** The name, with the one place the rest of the page's words live behind. */
@Composable
internal fun WatchTitleRow(title: String, infoOpen: Boolean, onInfo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onInfo() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, false),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Info",
            color = MhTextSecondary, fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 1.dp),
        )
        Text(
            if (infoOpen) " ⌄" else " ›",
            color = MhTextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        )
    }
}

/** One action, drawn as a pill. Icon and word, the way the reference app has them. */
@Composable
private fun ActionPill(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        Modifier.padding(end = 9.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(Color(0xFF232323))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * The action row: a line that scrolls, instead of buttons stacked down the page.
 *
 * "View downloads" is in it for the same reason the reference app has it — the tap after
 * "Download" is almost always "where did it go", and this page is where the viewer is.
 */
@Composable
internal fun WatchActionRow(
    inList: Boolean,
    onList: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onViewDownloads: () -> Unit,
) {
    LazyRow(
        state = rememberLazyListState(),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        item {
            ActionPill(if (inList) "In my list" else "Add to list", onList) {
                if (inList) IconCheck(16.dp) else IconPlus(16.dp)
            }
        }
        item { ActionPill("Share", onShare) { IconShare(15.dp) } }
        item { ActionPill("Download", onDownload) { IconDownload(15.dp) } }
        item { ActionPill("View downloads", onViewDownloads) { IconDownloads(15.dp) } }
    }
}

/** A dropdown the page opens itself: no menu library, no surprise behaviour. */
@Composable
private fun PickerChip(label: String, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(end = 10.dp)
            .clip(RoundedCornerShape(7.dp))
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(7.dp))
        Text(if (open) "⌃" else "⌄", color = MhTextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun PickerList(options: List<String>, selected: String, onPick: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .clip(RoundedCornerShape(9.dp)).background(Color(0xFF181818)),
    ) {
        options.forEachIndexed { i, o ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(i) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    o,
                    color = if (o == selected) MhRed else Color.White,
                    fontSize = 13.sp,
                    fontWeight = if (o == selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                if (o == selected) IconCheck(15.dp, MhRed)
            }
        }
    }
}

/**
 * **Resources**: what the library actually holds for this title, and nothing else.
 *
 * `uploader` is shown only when the library publishes one for this title — the reference
 * app's "Uploaded by …" line. We do not invent a name to fill the space.
 */
@Composable
internal fun ResourcesBlock(
    editions: List<String>,
    edition: Int,
    onEdition: (Int) -> Unit,
    seasons: List<Int>,
    season: Int,
    onSeason: (Int) -> Unit,
    episodes: Int,
    episode: Int?,
    onEpisode: (Int?) -> Unit,
    fileLabel: String?,
    uploader: String?,
    loading: Boolean,
) {
    var open by remember { mutableStateOf(0) }       // 0 none, 1 audio, 2 season
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Resources", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (!uploader.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "Uploaded by $uploader",
                    color = MhTextSecondary, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
            if (loading) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(
                    color = MhRed, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Row {
            if (editions.isNotEmpty()) {
                PickerChip(editions.getOrElse(edition) { editions.first() }, open == 1) {
                    open = if (open == 1) 0 else 1
                }
            }
            if (seasons.size > 1) {
                PickerChip(
                    "Season " + season.toString().padStart(2, '0'), open == 2,
                ) { open = if (open == 2) 0 else 2 }
            }
        }
        if (open == 1) {
            PickerList(editions, editions.getOrElse(edition) { "" }) { open = 0; onEdition(it) }
        }
        if (open == 2) {
            val labels = seasons.map { "Season " + it.toString().padStart(2, '0') }
            PickerList(labels, "Season " + season.toString().padStart(2, '0')) { i ->
                open = 0
                seasons.getOrNull(i)?.let(onSeason)
            }
        }
        if (episodes > 0) {
            Spacer(Modifier.height(12.dp))
            // Numbered chips, because numbers are what the library publishes. "All" opens
            // the list underneath; a number starts that episode.
            LazyRow(state = rememberLazyListState()) {
                item { EpisodeChip("All", episode == null) { onEpisode(null) } }
                items((1..episodes).toList()) { n ->
                    EpisodeChip(n.toString().padStart(2, '0'), episode == n) { onEpisode(n) }
                }
            }
        } else if (!fileLabel.isNullOrBlank()) {
            // A film has no episodes: the reference app shows the one copy it is playing.
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF14262B)).padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    fileLabel,
                    color = Color(0xFF4FD1C5), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun EpisodeChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 9.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (on) Color(0x33E50914) else Color(0xFF232323))
            .clickable { onClick() }
            .defaultMinSize(minWidth = 52.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (on) MhRed else Color(0xFFD4D4D4),
            fontSize = 13.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/**
 * "For you", with each poster's language written on it.
 *
 * The badge is the library's own corner label for that row (`corner`, e.g. "Hindi",
 * "Bengali"), never a guess from the title — which is the same rule the audio menu
 * follows.
 */
@Composable
internal fun ForYouRow(cards: List<Card>, onOpen: (Card) -> Unit) {
    if (cards.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
            Column {
                Text("For you", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(30.dp).height(2.dp).background(MhRed))
            }
        }
        LazyRow(state = rememberLazyListState(), contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(cards) { c ->
                Column(Modifier.padding(horizontal = 4.dp).width(112.dp)) {
                    Box {
                        AsyncImage(
                            model = MbImg.poster(c.poster),
                            contentDescription = c.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(6.dp)).background(MhCard)
                                .clickable { onOpen(c) },
                        )
                        c.corner?.takeIf { it.isNotBlank() }?.let { tag ->
                            Box(
                                Modifier.align(Alignment.BottomEnd).padding(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xCC000000))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                            ) {
                                Text(tag, color = Color.White, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        MovieBoxCards.plainTitle(c.title),
                        color = Color(0xFFD4D4D4), fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The pill that floats over the page, so Download is never scrolled away from. */
@Composable
internal fun DownloadPill(onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(24.dp))
            .background(MhRed)
            .clickable { onClick() }
            .padding(horizontal = 26.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconDownload(18.dp)
        Spacer(Modifier.width(9.dp))
        Text("Download", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
