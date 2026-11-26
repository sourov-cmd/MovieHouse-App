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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.data.liveStatusLine
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.MemoryProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Back on Home (v1.2): TvActivity asks the page to go back to its top ([toTop]) and reads
 * whether it is already there ([atTop]) before offering "Press Back again to exit".
 */
object BrowseBack {
    var toTop by mutableIntStateOf(0)
    var atTop by mutableStateOf(true)
    /** Each browse page's place in its list, kept across visits
     *  (owner, 2026-11-26: coming back must find the page as it was —
     *  Home and the tabs alike, not the Live hub alone). */
    val scroll = mutableMapOf<String, Pair<Int, Int>>()
}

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
    onClips: (List<Card>, Int) -> Unit = { c, i -> c.getOrNull(i)?.let(onOpen) },
    onOpenPlatform: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit = {},
    onOpenLive: () -> Unit = {},
) {
    val screen = "browse:$tabId"
    // Their music channel publishes 16:9 video covers (measured on the lab TV, v1.1): those
    // shelves are drawn with wide cards, five across, so a cover is never a small picture
    // floating in a tall poster frame.
    // Sports and game videos are 16:9 too (lab v1.2, Cricket): wide cards, the billboard whole.
    val wideCards = tabId == HomeStore.MUSIC_ID || tabId in setOf("cricket", "football", "fight", "sports", "game")
    // A music video is neither a movie nor a series: its facts line says so.
    val kind: String? = when (tabId) {
        HomeStore.MUSIC_ID -> "Music video"
        "cricket", "football", "fight", "sports" -> "Sports"
        "game" -> "Gaming"
        "shorttv" -> "Short drama"
        else -> null
    }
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
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = BrowseBack.scroll[screen]?.first ?: 0,
        initialFirstVisibleItemScrollOffset = BrowseBack.scroll[screen]?.second ?: 0,
    )
    LaunchedEffect(listState, screen) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { BrowseBack.scroll[screen] = it }
    }
    val topShelf = if (resume.isNotEmpty()) "resume" else shelves?.firstOrNull()?.id
    if (home) {
        val atTop = heroMode || (slides.isEmpty() && (focusedShelf == null || focusedShelf == topShelf || focusedShelf == "platforms"))
        androidx.compose.runtime.SideEffect { BrowseBack.atTop = atTop }
        val seen = remember { mutableIntStateOf(BrowseBack.toTop) }
        LaunchedEffect(BrowseBack.toTop) {
            if (BrowseBack.toTop == seen.intValue) return@LaunchedEffect
            seen.intValue = BrowseBack.toTop
            runCatching { listState.scrollToItem(0) }
            if (slides.isNotEmpty()) { heroMode = true; heroWanted++ } else firstCardReq.focusSoon()
        }
    }
    // THE PAGE'S PICTURE (v1.2). v1.1 drew the billboard in the right 58% of the band only, so
    // the right half under it was an empty dark area (lab, Home). The big TV apps draw the
    // title's wide picture across the whole screen behind the page. A 16:9 picture on a 16:9
    // screen is drawn WHOLE — nothing is cut (owner's rule) — and fades into the page on the
    // left (behind the words) and at the bottom (behind the shelves).
    var art by remember(tab.id) { mutableStateOf<Pair<String, String?>?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        PageArt(art, maxWidth, maxHeight)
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
                        onArt = { a -> art = a },
                    )
                } else if (!heroMode) {
                    FocusBand(shown ?: focused, bandH, start, kind, wide = wideCards, onArt = { a -> art = a })
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (shelves == null) Spinner() }
                }
            }
            if (shelves == null) {
                Box(Modifier.fillMaxWidth().height(listH)) { ShelfPlaceholder(fit, start) }
            } else {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val pivot = remember(density) { with(density) { TvScroll.shelfPivot((ShelfHeader + FocusRoom).toPx()) } }
                val scope = rememberCoroutineScope()
                @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivot) {
                    LazyColumn(
                        state = listState,
                        // No solid block behind the shelves (owner, 2026-11-26):
                        // a filled strip sliced the hero picture at the band's
                        // edge — his home photo showed the backdrop's title art
                        // cut in half where Platforms began. The strip is clear
                        // now; PageScrims fades the picture out above the first
                        // shelf, so the banner melts into the page and the
                        // shelves start below it, whole.
                        modifier = Modifier.fillMaxWidth().height(listH).clipToBounds()
                            .onFocusChanged { if (it.hasFocus) heroMode = false }
                            // Up from the top shelf: the billboard comes back and Play takes focus.
                            // Its buttons are not drawn while browsing, so the platform's own
                            // search finds nothing above and the key would simply be lost (lab
                            // v1.1) — the key is therefore taken here, before the search runs.
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp &&
                                    slides.isNotEmpty() && (focusedShelf == topShelf || focusedShelf == "platforms")
                                ) { heroMode = true; heroWanted++; true } else false
                            }
                            .focusRestorer().focusGroup(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        // Room under the last shelf so it can sit where every other shelf sits.
                        // Without it the last shelf dropped to the bottom and the captions of the
                        // shelf above peeked out over the picture (Cricket, lab TV, 2026-10-02).
                        contentPadding = PaddingValues(bottom = gap + ShelfHeader),
                    ) {
                        val noHero = HomeStore.heroKnown(tab) && slides.isEmpty()
                        // The Library's platforms in one scrollable line directly under the
                        // hero, exactly like the phone's Home (the phone's rule since
                        // 2026-10-09: "উপরে শুধু Platform টা থাকুক"). The rail draws nothing
                        // until its list arrives, so while it loads — or if it fails — the
                        // shelves below simply keep the top.
                        if (home) item(key = "platforms", contentType = "shelf") {
                            PlatformsRail(
                                modifier = Modifier.onFocusChanged { if (it.hasFocus) focusedShelf = "platforms" },
                                onOpen = onOpenPlatform,
                            )
                        }
                        // The Live shelf directly under Platforms (owner's rule, 2026-11-25):
                        // the phone's Home carries Live banners, so the TV Home carries
                        // Live too — a user who never opens the side rail still finds it.
                        if (home) item(key = "live", contentType = "shelf") {
                            LiveRail(
                                startInset = start,
                                modifier = Modifier.onFocusChanged { if (it.hasFocus) focusedShelf = "live" },
                                onOpenLive = onOpenLive,
                            )
                        }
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
                                        // A shelf of short DRAMAS plays as shorts (the phone's rule). Their
                                        // sports-clip shelves (type 9) are ordinary videos on a TV: the
                                        // short feed has no file for them (measured on the lab TV, Cricket
                                        // "Videos"), the title page plays them in the full player.
                                        onClick = if (rail.subjectType == 7 && dev.sourovstore.moviehouse.ui.home.HomeShelves.drawsAsClipsRow(tab.id, rail.title, rail.subjectType)) {
                                            { c -> onClips(st.cards, st.cards.indexOf(c).coerceAtLeast(0)) }
                                        } else onOpen,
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

/** The wide picture behind the whole page, whole at 16:9, fading into the page. */
@Composable
private fun PageArt(art: Pair<String, String?>?, w: Dp, h: Dp) {
    val ctx = LocalContext.current
    val low = MemoryProfile.current.tier == MemoryProfile.Tier.LOW
    val px = pxFor(if (low) w * 0.67f else w)
    androidx.compose.animation.Crossfade(art, animationSpec = androidx.compose.animation.core.tween(if (low) 0 else 450), label = "art") { a ->
        if (a == null) return@Crossfade
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            // As wide as the page (right of the menu), so the picture is whole, never cut.
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                AmbientWash(a.second, Modifier.fillMaxSize(), alpha = 0.5f)
                val url = remember(a.first, px) { MbImg.sized(a.first, px, 84) ?: a.first }
                val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
                WholeArt(req)
            }
            // Behind the words on the left, and behind the shelves at the bottom.
            // The home fade completes higher than a detail page's (owner,
            // 2026-11-26): the shelves begin under the banner, and the
            // picture must melt away before them — never be sliced by them.
            PageScrims(bottomSolidAt = 0.64f)
        }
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
    onArt: (Pair<String, String?>?) -> Unit,
) {
    val ctx = LocalContext.current
    val px = pxFor(bandH * (16f / 9f))
    LaunchedEffect(s.art, s.wide) { onArt(if (s.wide && !s.art.isNullOrBlank()) s.art!! to s.card.blur else null) }
    var story by remember(s.card.mbId) { mutableStateOf(storyOf(s.card, null)) }
    LaunchedEffect(s.card.mbId) {
        if (story.isNotBlank()) return@LaunchedEffect
        delay(300)
        HomeStore.stillOf(s.card)
        story = storyOf(s.card, null)
    }
    Box(Modifier.fillMaxSize()) {
        if (s.wide && !s.art.isNullOrBlank()) {
            // Drawn by the page behind everything (PageArt).
        } else {
            AmbientWash(s.card.blur, Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(0.62f), alpha = 0.55f)
            Box(Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 40.dp, bottom = 14.dp).fillMaxHeight().aspectRatio(2f / 3f)) {
                val url = MbImg.sized(s.art, pxFor(bandH * (2f / 3f))) ?: s.art
                CoverImage(url, s.card.blur, null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
            }
        }
        Column(
            Modifier.align(Alignment.TopStart).padding(start = start, top = 22.dp).fillMaxWidth(0.5f),
        ) {
            if (label != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(Mh.Red, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary)
                }
                Spacer(Modifier.height(8.dp))
            }
            // One line, smaller for a long name: two lines of display type pushed the buttons
            // into the first shelf's name (lab v1.1, Anime: "Trending Now" touched Play).
            val name = MovieBoxCards.plainTitle(s.card.title)
            Text(
                name, style = if (name.length > 26) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            FactsLine(s.card, kind)
            Spacer(Modifier.height(8.dp))
            Text(
                story, style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.focusGroup()) {
                if (!s.card.comingSoon) HeroButton("Play", TvIcons.Play, solid = true, modifier = Modifier.focusRequester(playReq), onClick = onPlay)
                HeroButton("More info", TvIcons.Info, solid = false, modifier = if (s.card.comingSoon) Modifier.focusRequester(playReq) else Modifier, onClick = onInfo)
                var inList by remember(s.card.mbId) { mutableStateOf(MyList.contains(s.card)) }
                HeroButton(null, if (inList) TvIcons.Tick else TvIcons.Plus, solid = false) { inList = MyList.toggle(s.card) }
            }
            if (count > 1) {
                Spacer(Modifier.height(14.dp))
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
private fun FocusBand(card: Card?, bandH: Dp, start: Dp, kind: String?, wide: Boolean = false, onArt: (Pair<String, String?>?) -> Unit) {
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
        // A 16:9 cover (music) is itself the wide picture: drawn whole in the 16:9 frame,
        // never shrunk into a tall poster frame.
        val st = still ?: card.poster?.takeIf { wide && it.isNotBlank() }
        LaunchedEffect(st) { onArt(st?.let { it to card.blur }) }
        if (st != null) {
            // Drawn by the page behind everything (PageArt).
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
    // Focused look follows the real focus state too (see MhButton).
    var hasFocus by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        modifier = modifier.onFocusChanged { hasFocus = it.isFocused },
        shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ButtonDefaults.colors(
            // Unfocused, the main button is only a little brighter than the others: a white Play next
            // to a focused white "+" left two white buttons and no way to tell which one had focus
            // (lab TV, 2026-10-02). Focused: Play is red, every other button white.
            containerColor = if (hasFocus) (if (solid) Mh.Red else Color.White) else if (solid) Color(0x59FFFFFF) else Color(0x33FFFFFF),
            contentColor = if (hasFocus) (if (solid) Color.White else Color.Black) else Color.White,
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


/**
 * The Live shelf on Home (owner's rule, 2026-11-25): live and upcoming matches
 * from the same gateway feed the Live hub reads, plus a Live TV card. Every
 * card opens the Live hub — the hub owns the channel picking, exactly as a
 * tap on the phone's Home banners lands in Live. The shelf is always drawn,
 * feed or no feed, so Live is discoverable on Home even when the feed is slow.
 */
@Composable
private fun LiveRail(startInset: Dp, modifier: Modifier = Modifier, onOpenLive: () -> Unit) {
    var feed by remember { mutableStateOf<LiveFeed?>(null) }
    LaunchedEffect(Unit) { feed = runCatching { Api.liveEvents() }.getOrNull() }
    val now = System.currentTimeMillis()
    val f = feed
    val events = remember(f) {
        val all = f?.events.orEmpty()
        val live = all.filter { it.statusAt(now) == "live" }
        val upcoming = all.filter { it.statusAt(now) == "upcoming" }.sortedBy { it.startUtc }
        (live + upcoming).take(8)
    }
    Column(modifier) {
        Box(Modifier.padding(start = startInset).height(ShelfHeader), contentAlignment = Alignment.CenterStart) {
            Text("Live", style = MaterialTheme.typography.titleMedium)
        }
        LazyRow(
            modifier = Modifier.focusRestorer().focusGroup(),
            contentPadding = PaddingValues(start = startInset - FocusRoom, end = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(events, key = { "home-live:" + it.links + it.eventName }) { e ->
                LiveEventCard(e, f, now, onOpenLive)
            }
            if (events.isEmpty()) {
                item(key = "home-live:sports") {
                    LiveEntryCard("Live Sports", "Live matches, upcoming fixtures and highlights", onOpenLive)
                }
            }
            item(key = "home-live:tv") {
                LiveEntryCard("Live TV", "All your live channels in one place", onOpenLive)
            }
        }
    }
}

/** One match on the Home Live shelf — the hub's own event card, reused shape for shape. */
@Composable
private fun LiveEventCard(e: LiveEvent, feed: LiveFeed?, now: Long, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Column(Modifier.width(300.dp).height(168.dp).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = feed?.cats?.get(e.category)
                if (!icon.isNullOrBlank()) {
                    AsyncImage(model = icon, contentDescription = null, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(e.category, color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (e.statusAt(now) == "live") {
                    Box(Modifier.background(Mh.Red, RoundedCornerShape(4.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text("LIVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Text(liveStatusLine(e, now), color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
    }
}

/** A standing door into the hub: Live Sports when the feed is empty, Live TV always. */
@Composable
private fun LiveEntryCard(title: String, sub: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Column(Modifier.width(300.dp).height(168.dp).padding(16.dp)) {
            Icon(TvIcons.NavLive, contentDescription = null, modifier = Modifier.size(30.dp), tint = Mh.Red)
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(sub, color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
