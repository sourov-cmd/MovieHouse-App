package dev.sourovstore.moviehouse.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
 * 1.2.5 put the video first and the page under it, which was right, and then got the
 * *feel* wrong. The owner, 2026-09-18: *"পেজটার কালার একদম কালো নিয়েছেন আর ছোটো ভিডিওর
 * স্ক্রিনের যে কালো ফাঁকাটা থাকে সেইটার সাথে মিলে যাওয়ায় মনে হয় এমন ফিল দিচ্ছে"* — the page
 * was the same pure black as the letterbox bars inside the picture, so the picture had no
 * edge and the page read as one black slab. And: *"Episode গুলো লাইন এক লাইনে দেখিয়েছেনই
 * তাহলে বেকার আবার গিয়ে আগেরমতো নিচে ওইগুলো আবার নেওয়ার কোনো দরকার আছে বলেন"* — the row of
 * numbered chips and a list of the same episodes under it were the same list twice.
 *
 * So, measured against his screenshots of the reference app rather than guessed:
 *
 *   - the page sits on its own surface ([WatchSurface]), a shade above the picture's
 *     black, with a hairline at the top: the picture now ends somewhere
 *   - one line of facts, in their order: (star) 7.7 | 2024 | United States | Biography | 4 seasons
 *   - Resources: the audio edition and the season as *sheets* that rise from the bottom
 *     (theirs are "Select language" and "4 seasons" — [PickSheet]), and the season's
 *     episodes as one row of numbered chips. No list underneath, because it was the same
 *     thing written twice.
 *   - the selected chip is our red, which is the one piece of colour on the page
 */

/*
 * The page's colours live in ui.theme.PlayerLook, because the full screen player wears the
 * same set — the owner's point of 2026-09-18 was that the two halves of one film must not
 * look like two different apps.
 */
private val ChipOff = MbChipOff
private val ChipOnText = MbAccent
private val Hairline = MbHairline
private val ChipOn = MbSelected

/** The name, with the one place the rest of the page's words live behind. */
@Composable
internal fun WatchTitleRow(title: String, infoOpen: Boolean, onInfo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onInfo() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, false),
        )
        Spacer(Modifier.width(8.dp))
        Text("Info", color = MhTextSecondary, fontSize = 13.sp)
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
            .background(Color(0xFF1E1E22))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** The action row: a line that scrolls, instead of buttons stacked down the page. */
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

/** The thing that opens one of their sheets: a bordered chip with a caret. */
@Composable
private fun PickerChip(label: String, onClick: () -> Unit) {
    Row(
        Modifier.padding(end = 10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1C1C20))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 148.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text("⌄", color = MhTextSecondary, fontSize = 12.sp)
    }
}

/**
 * Their sheet: a title, a close cross, and the choices as full-width rows with the chosen one in
 * red. It rises over the page instead of pushing it down, which is what made the old
 * in-page dropdown feel like a form rather than a player.
 *
 * THE SMALL SCREEN'S PICKERS STAY UNDER THE VIDEO TOO (owner, 2026-09-23)
 * ---------------------------------------------------------------------------------------------
 * *"আমাদের যে ছোটো পর্দার পেজের ক্ষেত্রেও যে Audio এবং Season পরিবর্তনের অপশন আছে দেখিয়েনতো সেগুলোও
 * কখনো ভিডিওর স্ক্রিনের উপর চলে যাবে নাকি যদি যায় তাহলে দয়া করে ফিক্সড করে দিয়েন"* — and they did:
 * this was a full-screen box with a 55% black scrim over everything (the picture included) and a
 * panel whose height simply grew with the number of options. Eight seasons at 64.dp a row is more
 * than 500.dp, so on his phone it climbed straight over the playing video.
 *
 * Now it is docked exactly like the download sheet: [dockTop] is where the player's bottom edge
 * really is ([dev.sourovstore.moviehouse.ui.downloads.SheetDock]), the scrim starts there — so the
 * picture is neither covered nor dimmed — and the options scroll inside whatever room is left.
 */
@Composable
internal fun PickSheet(
    title: String,
    options: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
    dockTop: Dp = 0.dp,
) {
    Box(
        Modifier.fillMaxSize().padding(top = dockTop).background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        /*
         * ONE FIXED MEASURE FOR EVERY SHEET (owner, 2026-12-02): the reference sheet rises to
         * the same line every time; this panel used to wrap its content, so five options made
         * a short sheet and ten made a tall one — "এক এক সময় এক এক মাপে". The panel now fills
         * the whole docked area under the player, exactly like the Download sheet, and the
         * option list scrolls inside whatever room that leaves.
         */
        Column(
            Modifier.fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(Color(0xFF17171A))
                .clickable(enabled = false) { }
                .padding(bottom = 26.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(30.dp).clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) { IconClose(15.dp, Color(0xFFBDBDBD)) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            // Scrolls inside the sheet: a series with eight seasons, or a title with ten dubs,
            // cannot push this panel up over the video any more.
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                options.forEachIndexed { i, label ->
                    val on = i == selected
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (on) Modifier.background(ChipOn)
                                else Modifier.background(ChipOff)
                            )
                            .clickable { onPick(i) }
                            .padding(vertical = 17.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (on) ChipOnText else Color(0xFFD8D8D8),
                            fontSize = 15.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The docked shell with room for real rows instead of a pick list: [PickSheet]'s exact
 * geometry — the scrim starts at [dockTop] so the playing picture is never covered or
 * dimmed, and the panel fills the whole docked area at ONE fixed measure — carrying
 * whatever content the caller lays out (the Settings sheet's pages, 2026-12-02). A
 * sub-page passes [onBack] and gets a back arrow beside the title; the close cross
 * always closes the whole sheet.
 */
@Composable
internal fun DockSheet(
    title: String,
    onClose: () -> Unit,
    dockTop: Dp = 0.dp,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier.fillMaxSize().padding(top = dockTop).background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(Color(0xFF17171A))
                .clickable(enabled = false) { }
                .padding(bottom = 26.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    Box(
                        Modifier.size(30.dp).clickable { onBack() },
                        contentAlignment = Alignment.Center,
                    ) { IconBack(16.dp, Color(0xFFBDBDBD)) }
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(30.dp).clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) { IconClose(15.dp, Color(0xFFBDBDBD)) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                content = content,
            )
        }
    }
}

/**
 * **Resources**: what the library actually holds for this title, and nothing else.
 *
 * There are no per-episode stills or episode names at the origin (`season-info` answers
 * `{se, maxEp, resolutions[]}`, measured 2026-09-17), which is exactly why the reference
 * app draws numbered chips — and why there is no list of episodes under them any more.
 */
@Composable
internal fun ResourcesBlock(
    editions: List<String>,
    edition: Int,
    seasons: List<Int>,
    season: Int,
    episodes: Int,
    episode: Int?,
    onEpisode: (Int) -> Unit,
    fileLabel: String?,
    loading: Boolean,
    onSheet: (WatchSheet?) -> Unit,
    /** Opens the full episode list (the "All" chip); null hides the chip. */
    onAllEpisodes: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Resources", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            /*
             * WHO PUT THIS COPY HERE (owner, 2026-09-26)
             * ---------------------------------------------------------------------
             * *“আমাদের Uploaded by Moviehouse এটাই থাকবে অন্যকিছু নয়”*. The reference app
             * prints the uploader's own name beside this heading; the download sheet has
             * said “Uploaded by MovieHouse” since 1.2.x and this page said nothing at all.
             * It is our name on every copy, never the name the library happens to carry.
             */
            Spacer(Modifier.width(8.dp))
            Text(
                "Uploaded by MovieHouse",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 2.dp),
            )
            if (loading) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(
                    color = ChipOnText, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Row {
            if (editions.isNotEmpty()) {
                PickerChip(editions.getOrElse(edition) { editions.first() }) {
                    onSheet(WatchSheet.AUDIO)
                }
            }
            if (seasons.size > 1) {
                PickerChip("Season " + season.toString().padStart(2, '0')) {
                    onSheet(WatchSheet.SEASON)
                }
            }
        }
        if (episodes > 0) {
            Spacer(Modifier.height(12.dp))
            val listState = rememberLazyListState()
            // The row opens on the episode that is playing, so episode 34 of 53 is not
            // somewhere off to the right of the screen.
            LaunchedEffect(episode, episodes) {
                val at = ((episode ?: 1) - 3).coerceIn(0, (episodes - 1).coerceAtLeast(0))
                runCatching { listState.scrollToItem(at) }
            }
            // "All" stays pinned (owner, 2026-12-12): episodes swipe, All does
            // not — after swiping far the viewer should not have to swipe all
            // the way back to reach it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onAllEpisodes != null) {
                    EpisodeChip("All", false) { onAllEpisodes() }
                }
                LazyRow(state = listState, modifier = Modifier.weight(1f)) {
                    items((1..episodes).toList()) { n ->
                        EpisodeChip(n.toString().padStart(2, '0'), episode == n) { onEpisode(n) }
                    }
                }
            }
        } else if (loading) {
            // Skeleton episode chips while the seasons answer (owner, fix
            // round 3): chips in the shape of the strip, breathing — the
            // little spinner by the heading said nothing about what was coming.
            Spacer(Modifier.height(12.dp))
            LazyRow {
                items(6) {
                    dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                        Modifier.padding(end = 9.dp).size(54.dp, 44.dp)
                    )
                }
            }
        } else if (!fileLabel.isNullOrBlank()) {
            // A film has no episodes: the reference app shows the one copy it is playing.
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(ChipOn).padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    fileLabel,
                    color = ChipOnText, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

/**
 * The episodes sheet (owner, fix round 3; season dropdown and full-width grid
 * in fix round 4): a season dropdown on top and every episode of that season
 * as a grid under it, the playing one marked — the same chips the strip uses,
 * so the two never disagree about what is playing. Picking an episode plays
 * it; picking a season re-opens the grid on that season.
 */
@Composable
internal fun EpisodesSheetContent(
    seasons: List<Int>,
    season: Int,
    onSeason: (Int) -> Unit,
    episodes: Int,
    episode: Int?,
    onEpisode: (Int) -> Unit,
) {
    // The season is a DROPDOWN here, not a row of chips mixed in with the
    // episodes (owner, fix round 4 — the pattern he showed in MovieBox's own
    // sheet and the same one this page's Dub picker uses): one row naming the
    // season, a tap opens its options, a pick closes it and the grid below
    // becomes that season's.
    if (seasons.size > 1) {
        var seasonOpen by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(ChipOff)
                .clickable { seasonOpen = !seasonOpen }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Season " + season.toString().padStart(2, '0'),
                color = Color(0xFFD4D4D4), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(if (seasonOpen) "⌃" else "⌄", color = MhTextSecondary, fontSize = 13.sp)
        }
        if (seasonOpen) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                seasons.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp))
                            // One is a Brush, the other a Colour — the two cannot share one
                            // background() call, so they take separate branches, exactly as
                            // the chip below does.
                            .then(if (s == season) Modifier.background(ChipOn) else Modifier.background(ChipOff))
                            .clickable { onSeason(s); seasonOpen = false }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Season " + s.toString().padStart(2, '0'),
                            color = if (s == season) ChipOnText else Color(0xFFD4D4D4),
                            fontSize = 14.sp,
                            fontWeight = if (s == season) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
    // The grid fills the sheet's whole width (owner, fix round 4): the chips
    // used to keep their strip size and huddle on the left, leaving the right
    // side empty. The column count is worked out from the width on hand, and
    // each chip takes an equal share of its row.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = maxOf(1, ((maxWidth + 9.dp) / (54.dp + 9.dp)).toInt())
        val chipW = maxWidth / cols
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            (1..episodes).forEach { n ->
                EpisodeChip(n.toString().padStart(2, '0'), episode == n, Modifier.width(chipW)) { onEpisode(n) }
            }
        }
    }
}

/** Which sheet the watch page has open. */
internal enum class WatchSheet { AUDIO, SEASON, SETTINGS, EPISODES }

@Composable
private fun EpisodeChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.padding(end = 9.dp)
            .clip(RoundedCornerShape(7.dp))
            .then(if (on) Modifier.background(ChipOn) else Modifier.background(ChipOff))
            .clickable { onClick() }
            .defaultMinSize(minWidth = 54.dp)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (on) ChipOnText else Color(0xFFD4D4D4),
            fontSize = 13.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/**
 * "For you", with each poster's language written on it.
 *
 * The badge is the library's own corner label for that row (`corner`, e.g. "Hindi"),
 * never a guess from the title — the same rule the audio menu follows.
 */
@Composable
internal fun ForYouRow(cards: List<Card>, onOpen: (Card) -> Unit) = ForYouRow(cards, "For you", onOpen)

/** The same row under any heading (the home's "New in MovieHouse Library" row reuses it). */
@Composable
internal fun ForYouRow(cards: List<Card>, title: String, onOpen: (Card) -> Unit) {
    if (cards.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
            Column {
                Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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

/**
 * The pill that floats over the page, so Download is never scrolled away from.
 *
 * Compact, because the owner circled the old one: it was a slab across the middle of the
 * page and it was covering the rows it sat on.
 */
@Composable
internal fun DownloadPill(onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(22.dp))
            .background(MhRed)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconDownload(15.dp)
        Spacer(Modifier.width(7.dp))
        Text("Download", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
