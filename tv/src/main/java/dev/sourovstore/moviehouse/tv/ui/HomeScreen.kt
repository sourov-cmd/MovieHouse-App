package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SCREEN = "home"

/** In-memory only: which tab was open, so Back from a title returns to it. */
private object HomeTabMemory { var tab: String? = null }

/**
 * HOME — immersive hero on top (the focused title's art, name and story), shelves below.
 * Only what is on screen is composed and only what is near the screen is fetched.
 */
@Composable
fun HomeScreen(onOpen: (Card) -> Unit, onResume: (HomeStore.ResumeItem) -> Unit) {
    LaunchedEffect(Unit) { HomeStore.loadLayout() }
    val layout = HomeStore.layout
    if (layout == null) {
        if (HomeStore.layoutFailed) CenterMessage("Could not reach MovieHouse. Check the internet connection.") {
            MhButton("Try again", primary = true) { HomeStore.retryLayout() }
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        LaunchedEffect(HomeStore.layoutFailed) { if (!HomeStore.layoutFailed) HomeStore.loadLayout() }
        return
    }
    val tabs = HomeStore.tabs()
    var tabId by rememberSaveable { mutableStateOf(HomeTabMemory.tab ?: tabs.firstOrNull()?.id ?: "") }
    val tab = tabs.firstOrNull { it.id == tabId } ?: tabs.firstOrNull()
    LaunchedEffect(tab?.id) {
        HomeTabMemory.tab = tab?.id
        tab?.let { HomeStore.loadTab(it) }
    }
    LaunchedEffect(Settings.familyMode) { HomeStore.familyModeIs(Settings.familyMode) }

    // The hero follows focus, but only once focus has rested for a moment: holding the
    // D-pad down a shelf must not start (and throw away) one big image per card it passes.
    var focused by remember { mutableStateOf<Card?>(null) }
    var hero by remember { mutableStateOf<Card?>(null) }
    LaunchedEffect(focused) {
        val f = focused ?: return@LaunchedEffect
        delay(280)
        hero = f
    }
    val banner = HomeStore.banners[tab?.id].orEmpty().firstOrNull()
    val heroCard = hero ?: banner?.hit?.let { MovieBoxCards.card(it) }
    val heroArt = when {
        hero != null -> MbImg.posterBig(hero!!.poster) ?: hero!!.poster
        banner != null -> MbImg.wide(banner.image) ?: banner.image
        else -> null
    }

    Box(Modifier.fillMaxSize().background(Mh.Bg)) {
        HeroArt(heroArt, portrait = hero != null)
        Column(Modifier.fillMaxSize()) {
            TabStrip(tabs.map { it.id to it.title }, tab?.id) { id -> if (id != tabId) { tabId = id; hero = null } }
            HeroText(heroCard)
            val shelves = HomeStore.shelves[tab?.id]
            if (shelves == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Spinner() }
            } else {
                val listState = rememberLazyListState()
                val density = androidx.compose.ui.platform.LocalDensity.current
                val pivot = remember(density) { with(density) { TvScroll.shelfPivot(52.dp.toPx()) } }
                val scope = rememberCoroutineScope()
                val resume = remember(tab?.id) { if (tab?.id == tabs.firstOrNull()?.id) HomeStore.continueWatching() else emptyList() }
                val myList = if (tab?.id == tabs.firstOrNull()?.id) MyList.items.take(40) else emptyList()
                @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivot) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).focusRestorer().focusGroup(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (resume.isNotEmpty()) item(key = "resume", contentType = "shelf") {
                        val byKey = resume.associateBy { cardKey(it.card) }
                        Shelf(
                            "Continue watching", resume.map { it.card }, SCREEN, initialFocus = true,
                            progressOf = { byKey[cardKey(it)]?.progress ?: -1f },
                            onFocus = { focused = it },
                            onClick = { c -> byKey[cardKey(c)]?.let(onResume) },
                        )
                    }
                    if (myList.isNotEmpty()) item(key = "mylist", contentType = "shelf") {
                        Shelf("My List", myList, SCREEN, initialFocus = resume.isEmpty(), onFocus = { focused = it }, onClick = onOpen)
                    }
                    val firstRail = shelves.firstOrNull()?.id
                    items(shelves, key = { it.id }, contentType = { "shelf" }) { rail ->
                        val st = HomeStore.rails[rail.id]
                        LaunchedEffect(rail.id) { if (st == null) HomeStore.loadMore(rail) }
                        if (st == null) {
                            ShelfPlaceholder(rail.title)
                        } else if (st.cards.isNotEmpty()) {
                            Shelf(
                                rail.title, st.cards, SCREEN,
                                initialFocus = rail.id == firstRail && resume.isEmpty() && myList.isEmpty(),
                                onNeedMore = { scope.launch { HomeStore.loadMore(rail) } },
                                onFocus = { focused = it },
                                onClick = onOpen,
                            )
                        }
                    }
                }
                }
            }
        }
    }
    LaunchedEffect(Unit) { FocusMemory.arm(SCREEN) }
}

@Composable
private fun ShelfPlaceholder(title: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
        Row(Modifier.padding(horizontal = 48.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(7) {
                Box(Modifier.width(CardSize.PosterW).height(CardSize.PosterH).background(Mh.Card, RoundedCornerShape(6.dp)))
            }
        }
    }
}

@Composable
private fun HeroArt(url: String?, portrait: Boolean) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth().height(400.dp)) {
        if (!url.isNullOrBlank()) {
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            AsyncImage(
                req, null, contentScale = ContentScale.Crop,
                alignment = if (portrait) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(if (portrait) 0.6f else 1f).height(400.dp),
            )
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
            0f to Mh.Bg, 0.4f to Mh.Bg.copy(alpha = 0.92f), 0.75f to Mh.Bg.copy(alpha = 0.35f), 1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0.45f to Color.Transparent, 1f to Mh.Bg)))
    }
}

@Composable
private fun HeroText(card: Card?) {
    Column(Modifier.padding(start = 48.dp, top = 6.dp, bottom = 10.dp).height(150.dp).widthIn(max = 560.dp)) {
        if (card == null) return@Column
        Text(
            MovieBoxCards.plainTitle(card.title),
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        MetaRow(listOfNotNull(
            card.year, if (card.type == "tv") "Series" else "Movie",
            card.score?.let { "%.1f".format(it) }, card.mbGenres.take(2).joinToString(" / "), card.corner,
        ))
        Spacer(Modifier.height(10.dp))
        Text(
            card.overview.orEmpty(), style = MaterialTheme.typography.bodyMedium,
            maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TabStrip(tabs: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    if (tabs.size <= 1) { Spacer(Modifier.height(24.dp)); return }
    // A tab is chosen by focusing it, after a short rest — like the big TV apps — so moving
    // across the strip does not load every tab on the way.
    var pending by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        delay(450)
        onSelect(p)
    }
    LazyRow(
        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp).focusRestorer().focusGroup(),
        contentPadding = PaddingValues(horizontal = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs, key = { it.first }) { (id, title) ->
            val on = id == selected
            Surface(
                onClick = { onSelect(id) },
                modifier = Modifier.onFocusChanged { if (it.isFocused && !on) pending = id },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (on) Color(0x33FFFFFF) else Color.Transparent,
                    contentColor = if (on) Color.White else Mh.TextSecondary,
                    focusedContainerColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp))
            }
        }
    }
}
