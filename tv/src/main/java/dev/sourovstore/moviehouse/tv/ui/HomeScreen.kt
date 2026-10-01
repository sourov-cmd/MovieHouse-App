package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.MemoryProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the top band of a browse page holds: their billboard slide, or a first-shelf title. */
private data class HeroSlide(val card: Card, val art: String?, val wide: Boolean)

/**
 * A BROWSE PAGE (v1.1) — Home, Movies, Series and every category tab are this one page.
 * ======================================================================================
 *
 *  ┌ band (fixed height) ───────────────────────────────────────────────────────────┐
 *  │ HERO MODE: their billboard slide, whole at 16:9 on the right, name / facts /   │
 *  │ story / Play · More info · My List on the left; rotates at their own interval. │
 *  │ BROWSE MODE (focus in the shelves): the focused title's name, facts and story  │
 *  │ on a wash of its own colours.                                                  │
 *  ├ shelves (exactly one whole shelf + the next shelf's name) ─────────────────────┤
 *  │ the focused shelf is always brought to the top of this area                    │
 *  └────────────────────────────────────────────────────────────────────────────────┘
 *
 * Nothing is cropped (owner, 2026-10-01): the slide keeps its own shape, posters are whole,
 * rows end on whole cards and the area under the shelves shows the next shelf's NAME only,
 * never half a row of posters.
 */
@Composable
fun BrowseScreen(
    tabId: String,
    home: Boolean,
    label: String?,
    onOpen: (Card) -> Unit,
    onPlay: (Card) -> Unit,
    onResume: (HomeStore.ResumeItem) -> Unit,
) {
    val screen = "browse:$tabId"
    // Their music channel publishes 16:9 video covers (measured on the lab TV, v1.1): those
    // shelves are drawn with wide cards, five across, so a cover is never a small picture
    // floating in a tall poster frame.
    val wideCards = tabId == HomeStore.MUSIC_ID
    // A music video is neither a movie nor a series: its facts line says so.
    val kind: String? = if (tabId == HomeStore.MUSIC_ID) "Music video" else null
    LaunchedEffect(Unit) { HomeStore.loadLayout() }
    val layout = HomeStore.layout
    if (layout == null) {
        if (HomeStore.layoutFailed) CenterMessage("Could not reach MovieHouse. Check the internet connection.") {
            MhButton("Try again", primary = true) { HomeStore.retryLayout() }
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        LaunchedEffect(HomeStore.layoutFailed) { if (!HomeStore.layoutFailed) HomeStore.loadLayout() }
        return
    }
    val tab = HomeStore.tab(tabId)
    if (tab == null) {
        CenterMessage("This section is not available right now.")
        return
    }
    LaunchedEffect(tab.id) { HomeStore.loadTab(tab) }
    LaunchedEffect(Settings.familyMode) { HomeStore.familyModeIs(Settings.familyMode) }

    val shelves = HomeStore.shelves[tab.id]
    val resume = remember(tab.id) { if (home) HomeStore.continueWatching() else emptyList() }
    val myList = if (home) MyList.items.take(40) else emptyList()

    // The pool of hero slides: their billboard for this tab, else the first shelf's leaders.
    val banners = HomeStore.banners[tab.id].orEmpty()
    val firstRail = shelves?.firstOrNull()
    val firstCards = firstRail?.let { HomeStore.rails[it.id]?.cards }.orEmpty()
    val slides = remember(banners, firstCards.size > 0) {
        if (banners.isNotEmpty()) banners.take(10).map { b ->
            HeroSlide(MovieBoxCards.card(b.hit!!), b.image, b.width <= 0 || b.width > b.height)
        } else firstCards.take(5).map { HeroSlide(it, it.poster, wideCards) }
    }
    val every = (HomeStore.bannerEvery[tab.id] ?: 0).let { if (it in 5..30) it else 8 } * 1000L

    var heroMode by remember { mutableStateOf(true) }
    var slide by remember(tab.id) { mutableIntStateOf(0) }
    // The band follows focus in browse mode, but only once focus has rested for a moment:
    // holding the D-pad down a shelf must not redraw the band for every card it passes.
    var focused by remember { mutableStateOf<Card?>(null) }
    var shown by remember { mutableStateOf<Card?>(null) }
    LaunchedEffect(focused) {
        val f = focused ?: return@LaunchedEffect
        delay(220)
        shown = f
    }
    LaunchedEffect(heroMode, slides.size, every) {
        if (!heroMode || slides.size < 2) return@LaunchedEffect
        while (true) {
            delay(every)
            slide = (slide + 1) % slides.size
        }
    }

    val heroReq = remember { FocusRequester() }
    var heroWanted by remember { mutableIntStateOf(0) }
    var focusedShelf by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(heroWanted) { if (heroWanted > 0) heroReq.focusSoon() }
    val firstCardReq = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        val start = 40.dp
        val end = 28.dp
        val fit = if (wideCards) RowFit.of(maxWidth - start - end, 5, aspect = 16f / 9f) else RowFit.of(maxWidth - start - end, 7)
        val gap = 22.dp
        val listH = shelfBlockHeight(fit.cardH) + gap + ShelfHeader
        val bandH = (maxHeight - listH).coerceAtLeast(200.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(bandH).onFocusChanged { if (it.hasFocus) heroMode = true }) {
                val cur = slides.getOrNull(slide.coerceIn(0, (slides.size - 1).coerceAtLeast(0)))
                if (heroMode && cur != null) {
                    HeroBand(
                        cur, slide, slides.size, bandH, start, heroReq, label, kind,
                        onPlay = { onPlay(cur.card) }, onInfo = { onOpen(cur.card) },
                    )
                } else if (!heroMode) {
                    FocusBand(shown ?: focused, bandH, start, kind, wide = wideCards)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (shelves == null) Spinner() }
                }
            }
            if (shelves == null) {
                Box(Modifier.fillMaxWidth().height(listH)) { ShelfPlaceholder(fit, start) }
            } else {
                val listState = rememberLazyListState()
                val density = androidx.compose.ui.platform.LocalDensity.current
                val pivot = remember(density) { with(density) { TvScroll.shelfPivot((ShelfHeader + FocusRoom).toPx()) } }
                val scope = rememberCoroutineScope()
                val topShelf = if (resume.isNotEmpty()) "resume" else shelves.firstOrNull()?.id
                @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivot) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().height(listH).clipToBounds()
                            .onFocusChanged { if (it.hasFocus) heroMode = false }
                            // Up from the top shelf: the billboard comes back and Play takes focus.
                            // Its buttons are not drawn while browsing, so the platform's own
                            // search finds nothing above and the key would simply be lost (lab
                            // v1.1) — the key is therefore taken here, before the search runs.
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp &&
                                    slides.isNotEmpty() && focusedShelf == topShelf
                                ) { heroMode = true; heroWanted++; true } else false
                            }
                            .focusRestorer().focusGroup(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        val noHero = HomeStore.heroKnown(tab) && slides.isEmpty()
                        if (resume.isNotEmpty()) item(key = "resume", contentType = "shelf") {
                            val byKey = resume.associateBy { cardKey(it.card) }
                            Shelf(
                                "Continue watching", resume.map { it.card }, screen, fit, startInset = start,
                                modifier = Modifier.onFocusChanged { if (it.hasFocus) focusedShelf = "resume" },
                                initialFocus = noHero, firstRequester = firstCardReq,
                                progressOf = { byKey[cardKey(it)]?.progress ?: -1f },
                                captionOf = { byKey[cardKey(it)]?.caption },
                                badgeOf = { editionBadge(it.title) },
                                onFocus = { focused = it },
                                onClick = { c -> byKey[cardKey(c)]?.let(onResume) },
                            )
                        }
                        items(shelves.withIndex().toList(), key = { it.value.id }, contentType = { "shelf" }) { (i, rail) ->
                            val st = HomeStore.rails[rail.id]
                            LaunchedEffect(rail.id) { if (st == null) HomeStore.loadMore(rail) }
                            Column(Modifier.onFocusChanged { if (it.hasFocus) focusedShelf = rail.id }) {
                                if (st == null) {
                                    ShelfPlaceholder(fit, start, rail.title)
                                } else if (st.cards.isNotEmpty()) {
                                    Shelf(
                                        rail.title, st.cards, screen, fit, startInset = start,
                                        ranked = rail.groups.isNotEmpty(),
                                        initialFocus = noHero && resume.isEmpty() && i == 0,
                                        firstRequester = if (resume.isEmpty() && i == 0) firstCardReq else null,
                                        onNeedMore = { scope.launch { HomeStore.loadMore(rail) } },
                                        onFocus = { focused = it },
                                        onClick = onOpen,
                                    )
                                } else if (st.failed) {
                                    Text(
                                        rail.title + " could not be loaded.", style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(start = start),
                                    )
                                }
                                // My List sits after the first two shelves on Home, like the big apps.
                                if (home && i == 1 && myList.isNotEmpty()) {
                                    Spacer(Modifier.height(gap))
                                    Shelf("My List", myList, screen, fit, startInset = start, onFocus = { focused = it }, onClick = onOpen)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(tab.id, slides.isNotEmpty(), HomeStore.heroKnown(tab)) {
        if (!HomeStore.heroKnown(tab)) return@LaunchedEffect
        FocusMemory.arm(screen)
        // First visit: Play on the hero. Coming back: the remembered card takes focus itself.
        if (FocusMemory.lastOf(screen) == null && slides.isNotEmpty() && FocusMemory.takeInitial(screen)) heroReq.focusSoon()
    }
}

@Composable
private fun ShelfPlaceholder(fit: RowFit, start: Dp, title: String? = null) {
    Column {
        Box(Modifier.padding(start = start).height(ShelfHeader)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.padding(start = start, top = FocusRoom), horizontalArrangement = Arrangement.spacedBy(fit.gap)) {
            repeat(fit.count) {
                Box(Modifier.width(fit.cardW).height(fit.cardH).background(Mh.Card, RoundedCornerShape(8.dp)))
            }
        }
    }
}

/**
 * THE BILLBOARD. Their slide is drawn WHOLE at its own shape (16:9, or square on the tabs
 * that publish square slides), as tall as the band, against the right edge; it is only faded
 * into the page on its left and bottom so the text beside it reads. A first-shelf title with
 * no slide shows its poster whole instead, never a poster stretched wide (v1.0's fault).
 */
@Composable
private fun HeroBand(
    s: HeroSlide,
    index: Int,
    count: Int,
    bandH: Dp,
    start: Dp,
    playReq: FocusRequester,
    label: String?,
    kind: String?,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
) {
    val ctx = LocalContext.current
    val px = pxFor(bandH * (16f / 9f))
    var story by remember(s.card.mbId) { mutableStateOf(storyOf(s.card, null)) }
    LaunchedEffect(s.card.mbId) {
        if (story.isNotBlank()) return@LaunchedEffect
        delay(300)
        HomeStore.stillOf(s.card)
        story = storyOf(s.card, null)
    }
    Box(Modifier.fillMaxSize()) {
        if (s.wide && !s.art.isNullOrBlank()) {
            val url = remember(s.art, px) { MbImg.sized(s.art, px, 84) ?: s.art }
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            // At most 58% of the page wide, so the name and the buttons never sit on the picture.
            Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(0.58f), contentAlignment = Alignment.TopEnd) {
              Box(Modifier.aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)) {
                AmbientWash(s.card.blur, Modifier.fillMaxSize(), alpha = 0.5f)
                AsyncImage(req, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                EdgeFades(left = 0.42f, bottom = 0.28f)
              }
            }
        } else {
            AmbientWash(s.card.blur, Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(0.62f), alpha = 0.55f)
            Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 40.dp, bottom = 14.dp).fillMaxHeight().aspectRatio(2f / 3f)) {
                val url = MbImg.sized(s.art, pxFor(bandH * (2f / 3f))) ?: s.art
                CoverImage(url, s.card.blur, null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
            }
        }
        Column(
            Modifier.align(Alignment.TopStart).padding(start = start, top = 26.dp).fillMaxWidth(0.5f),
        ) {
            if (label != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(Mh.Red, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary)
                }
                Spacer(Modifier.height(8.dp))
            }
            Text(
                MovieBoxCards.plainTitle(s.card.title), style = MaterialTheme.typography.displaySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            FactsLine(s.card, kind)
            Spacer(Modifier.height(10.dp))
            Text(
                story, style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.focusGroup()) {
                if (!s.card.comingSoon) HeroButton("Play", TvIcons.Play, solid = true, modifier = Modifier.focusRequester(playReq), onClick = onPlay)
                HeroButton("More info", TvIcons.Info, solid = false, modifier = if (s.card.comingSoon) Modifier.focusRequester(playReq) else Modifier, onClick = onInfo)
                var inList by remember(s.card.mbId) { mutableStateOf(MyList.contains(s.card)) }
                HeroButton(null, if (inList) TvIcons.Tick else TvIcons.Plus, solid = false) { inList = MyList.toggle(s.card) }
            }
            if (count > 1) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(count) { i ->
                        Box(
                            Modifier.height(3.dp).width(if (i == index) 22.dp else 8.dp)
                                .background(if (i == index) Color.White else Color(0x55FFFFFF), RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The focused title, while browsing the shelves: its own wide still (asked once focus has
 * rested, the big-OTT browse look), drawn whole at 16:9 on the right; until it arrives — or
 * when a title has none — its poster, whole, on a wash of its own colours. Name, facts and
 * story on the left.
 */
@Composable
private fun FocusBand(card: Card?, bandH: Dp, start: Dp, kind: String?, wide: Boolean = false) {
    val ctx = LocalContext.current
    var still by remember(card?.mbId) { mutableStateOf(card?.mbId?.let { HomeStore.details[it]?.still?.takeIf { s -> s.isNotBlank() } }) }
    LaunchedEffect(card?.mbId) {
        val c = card ?: return@LaunchedEffect
        if (still != null) return@LaunchedEffect
        delay(450)
        still = HomeStore.stillOf(c)
    }
    Box(Modifier.fillMaxSize()) {
        if (card == null) return@Box
        val px = pxFor(bandH * (16f / 9f))
        // A 16:9 cover (music) is itself the wide picture: drawn whole in the 16:9 frame,
        // never shrunk into a tall poster frame.
        val st = still ?: card.poster?.takeIf { wide && it.isNotBlank() }
        if (st != null) {
            val url = remember(st, px) { MbImg.sized(st, px, 84) ?: st }
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(0.58f), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)) {
                    AmbientWash(card.blur, Modifier.fillMaxSize(), alpha = 0.45f)
                    AsyncImage(req, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    EdgeFades(left = 0.45f, bottom = 0.3f)
                }
            }
        } else {
            AmbientWash(card.blur, Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(0.62f), alpha = 0.5f)
            Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 40.dp, bottom = 14.dp).fillMaxHeight().aspectRatio(2f / 3f)) {
                val url = MbImg.sized(card.poster, pxFor(bandH * (2f / 3f))) ?: card.poster
                CoverImage(url, card.blur, null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = start, bottom = 22.dp).widthIn(max = 520.dp)) {
            Text(
                MovieBoxCards.plainTitle(card.title), style = MaterialTheme.typography.displaySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            FactsLine(card, kind)
            Spacer(Modifier.height(10.dp))
            Text(
                storyOf(card, still), style = MaterialTheme.typography.bodyMedium,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The card's own story, else the title page's (asked while the band rested on it). */
private fun storyOf(card: Card, @Suppress("UNUSED_PARAMETER") recompose: Any?): String =
    oneLine(storyText(card.overview, card.title) ?: card.mbId?.let { storyText(HomeStore.details[it]?.overview, card.title) }.orEmpty())

/** A story as running text: line breaks (music tracklists) would waste the band's few lines. */
internal fun oneLine(s: String): String = s.replace(Regex("\\s+"), " ").trim()

/** "(drawn star) 8.1 · 2026 · Movie · Action / Drama · 16+" — plain text facts, never invented. */
@Composable
fun FactsLine(card: Card, kind: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val score = card.score?.takeIf { it > 0 }
        if (score != null) {
            Icon(TvIcons.Star, null, tint = Mh.Gold, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text("%.1f".format(score), style = MaterialTheme.typography.titleSmall, color = Mh.Gold)
        }
        val rest = listOfNotNull(
            card.year,
            kind ?: if (card.type == "tv") "Series" else "Movie",
            card.mbGenres.take(2).joinToString(" / ").ifBlank { null },
        )
        rest.forEachIndexed { i, t ->
            if (i > 0 || score != null) Dot()
            Text(t, style = MaterialTheme.typography.titleSmall, color = Mh.TextSecondary, maxLines = 1)
        }
        card.cert?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.width(10.dp))
            Text(
                it, style = MaterialTheme.typography.labelMedium, color = Mh.TextSecondary,
                modifier = Modifier.background(Color(0x1FFFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun Dot() {
    Box(Modifier.padding(horizontal = 8.dp).size(3.dp).background(Mh.TextDim, CircleShape))
}

/** The billboard's buttons: Play is solid white, the others glass; all go white on focus. */
@Composable
fun HeroButton(
    text: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    solid: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ButtonDefaults.colors(
            containerColor = if (solid) Color(0xF2FFFFFF) else Color(0x33FFFFFF),
            contentColor = if (solid) Color.Black else Color.White,
            focusedContainerColor = if (solid) Mh.Red else Color.White,
            focusedContentColor = if (solid) Color.White else Color.Black,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.05f),
        contentPadding = if (text == null) PaddingValues(10.dp) else PaddingValues(start = 16.dp, end = 20.dp, top = 9.dp, bottom = 9.dp),
    ) {
        Icon(icon, contentDescription = text ?: "My List", modifier = Modifier.size(20.dp))
        if (text != null) {
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

