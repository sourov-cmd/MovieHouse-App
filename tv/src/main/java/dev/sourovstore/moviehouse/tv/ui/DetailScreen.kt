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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.PlayableEdition
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.Settings

/** Per-title page memory: Back from the player shows the page at once, already filled. */
private object DetailCache {
    val details = HashMap<String, MovieBoxMobile.Detail>()
    val seasons = HashMap<String, Map<Int, Int>>()
    val more = HashMap<String, List<Card>>()
    val editions = HashMap<String, List<MovieBoxMobile.Dub>>()
}

/**
 * THE TITLE PAGE — art, facts, Play/Resume, My List, seasons and episodes, other languages,
 * and more like this. Built exactly like the phone's page for a library title
 * (DetailScreen's `mbCard` branch): the card is registered in MbRegistry before anything can
 * navigate away, seasons are the library's own answer (never invented), and Coming Soon titles
 * get no Play button.
 */
@Composable
fun DetailScreen(
    card: Card,
    startSeason: Int?,
    startEpisode: Int?,
    autoPlay: Boolean = false,
    onPlay: (PlayRequest) -> Unit,
    onOpen: (Card) -> Unit,
) {
    val sid = card.mbId.orEmpty()
    val isSeries = card.type == "tv"
    val screen = "detail:$sid"
    LaunchedEffect(sid) {
        MbRegistry.put(card.id, sid, card.mbPath.orEmpty(), card.title, card.year)
    }
    var detail by remember(sid) { mutableStateOf(DetailCache.details[sid] ?: HomeStore.details[sid]) }
    var seasonMap by remember(sid) { mutableStateOf(DetailCache.seasons[sid]) }
    var more by remember(sid) { mutableStateOf(DetailCache.more[sid].orEmpty()) }
    var editions by remember(sid) { mutableStateOf(DetailCache.editions[sid].orEmpty()) }
    var edition by remember(sid) { mutableStateOf<String?>(null) }
    var inList by remember(sid) { mutableStateOf(MyList.contains(card)) }

    LaunchedEffect(sid) {
        // A MovieHouse Library title (see Lib): its seasons are the gateway's answer, and nothing
        // about it is asked of MovieBox.
        if (dev.sourovstore.moviehouse.data.Lib.isLib(card.id)) {
            if (isSeries && seasonMap == null) {
                seasonMap = runCatching { dev.sourovstore.moviehouse.data.Api.title(card.type, card.id) }.getOrNull()
                    ?.seasons?.associate { it.number to it.episodes }.orEmpty()
            }
            return@LaunchedEffect
        }
        if (sid.isBlank()) return@LaunchedEffect
        if (isSeries && seasonMap == null) {
            seasonMap = runCatching { MovieBoxClient.seasonsOf(sid) }.getOrNull().orEmpty().also { DetailCache.seasons[sid] = it }
        }
        if (detail == null) {
            runCatching { MovieBoxClient.detailOf(sid) }.getOrNull()?.let { detail = it; DetailCache.details[sid] = it }
        }
        if (editions.isEmpty()) {
            val got = runCatching { MovieBoxClient.editionsOf(sid) }.getOrNull().orEmpty()
            editions = if (got.size > 1) got else emptyList()
            DetailCache.editions[sid] = editions
        }
        if (more.isEmpty()) {
            val hits = runCatching {
                MovieBoxClient.moreLikeThis(
                    subjectId = sid, type = card.type,
                    genres = card.mbGenres.ifEmpty { detail?.genres.orEmpty() },
                    country = card.mbCountry ?: detail?.country, title = card.title,
                )
            }.getOrNull().orEmpty()
            more = MovieBoxCards.cards(hits, emptySet(), false, collapseEditions = true)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) && it.mbId != sid }
            DetailCache.more[sid] = more
        }
        // Captions only, exactly as the phone's DetailScreen: the same film in TMDB if the
        // gateway's search is sure about it, so the player can add our own caption list
        // (TvPlayback.gatherCaptions). Nothing on this page or about playback uses it.
        if (card.id <= 0 && dev.sourovstore.moviehouse.data.MbTmdb.get(card.id) == null) runCatching {
            val plain = MovieBoxCards.plainTitle(card.title)
            val hit = dev.sourovstore.moviehouse.data.Api.search(plain).results.firstOrNull { c ->
                c.id > 0 && c.type == card.type &&
                    MovieBoxCards.norm(c.title) == MovieBoxCards.norm(plain) &&
                    (card.year == null || c.year == null || c.year == card.year)
            }
            if (hit != null) dev.sourovstore.moviehouse.data.MbTmdb.put(card.id, hit.id)
        }
    }

    val seasons = seasonMap.orEmpty().keys.sorted()
    var season by remember(sid, seasons) {
        mutableIntStateOf(lastWatchedSeason(card)?.takeIf { seasons.isEmpty() || it in seasons } ?: startSeason?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1)
    }
    val episodeCount = seasonMap?.get(season) ?: 0
    val comingSoon = card.comingSoon

    // What Play does: resume where the viewer left off, or start. History first: the
    // episode a Continue-watching card carried is stale once autoplay moved on (lab
    // 2026-10-01: E3 watched, page still offered "Resume S1 E2").
    val resumeEp = if (isSeries) (lastWatchedEpisode(card, season) ?: startEpisode?.takeIf { startSeason == season } ?: 1) else null
    val resumeAt = Settings.loadProgress(card.type, card.id, if (isSeries) season else null, resumeEp, card.mbId)
    val runtime = detail?.runtimeMinutes ?: (card.durationSeconds / 60).takeIf { it > 0 }
    fun request(ep: Int?, startOver: Boolean = false) = PlayRequest(
        card = card, season = if (isSeries) season else null, episode = ep,
        seasons = seasonMap.orEmpty(), runtimeMin = if (isSeries) null else runtime,
        startOver = startOver, edition = edition,
    )

    // Play on a billboard opens this page and starts at once, once the page knows what to play
    // (a series needs its seasons first). Returning from the player does not start it again:
    // the route is replaced with autoPlay = false when the player opens (TvActivity).
    LaunchedEffect(sid, autoPlay, seasonMap != null) {
        if (!autoPlay || comingSoon) return@LaunchedEffect
        if (isSeries && seasonMap == null) return@LaunchedEffect
        onPlay(request(resumeEp))
    }

    val playFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var pageHasFocus by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Mh.Bg)) {
        // Never cropped (owner, 2026-10-01): their wide still drawn whole at 16:9, or — when a
        // title has none — the poster drawn whole on its own colours (v1.0 stretched the
        // poster across the page and cut it).
        val still = detail?.still?.takeIf { it.isNotBlank() }
        val art = still?.let { MbImg.wide(it) ?: it } ?: (MbImg.posterBig(card.poster) ?: card.poster)
        Backdrop(art, wide = still != null, blur = card.blur)
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides remember(listState) { TvScroll.titlePage(listState) }) {
        LazyColumn(
            Modifier.fillMaxSize().onFocusChanged { pageHasFocus = it.hasFocus }.focusRestorer().focusGroup(),
            state = listState,
            contentPadding = PaddingValues(top = 56.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "head") {
                // Coming back up to Play / My List shows the whole header again (title included),
                // not just enough of it to reveal the focused button.
                // The page's BringIntoViewSpec (TvScroll.titlePage) brings the whole header back.
                Column(Modifier.padding(start = 56.dp).widthIn(max = 620.dp).onFocusChanged {
                    if (it.hasFocus) FocusMemory.forget(screen)
                }) {
                    Text(MovieBoxCards.plainTitle(card.title), style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    MetaRow(listOfNotNull(
                        card.year ?: detail?.releaseDate?.take(4),
                        if (isSeries) "${seasons.size.coerceAtLeast(1)} Season${if (seasons.size > 1) "s" else ""}" else runtime?.let { "${it / 60}h ${it % 60}m" },
                        (detail?.imdbRating ?: card.score)?.takeIf { it > 0 }?.let { "IMDb %.1f".format(it) },
                        (card.cert ?: detail?.certificate)?.takeIf { it.isNotBlank() },
                        card.corner,
                    ))
                    Spacer(Modifier.height(10.dp))
                    val genres = card.mbGenres.ifEmpty { detail?.genres.orEmpty() }
                    if (genres.isNotEmpty()) Text(genres.take(4).joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        (storyText(card.overview, card.title) ?: storyText(detail?.overview, card.title)).orEmpty(),
                        style = MaterialTheme.typography.bodyLarge, color = Mh.TextSecondary,
                        maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                    val cast = detail?.cast.orEmpty().take(5).joinToString(", ") { it.name }
                    if (cast.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Cast: $cast", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.focusGroup()) {
                        if (comingSoon) {
                            // "Coming soon" only while the published date is ahead; a title that
                            // is out and simply has no file says so (owner, 2026-10-08).
                            Tag(
                                if (PlayableEdition.wording(detail?.releaseDate) == PlayableEdition.Wording.COMING_SOON) "Coming soon"
                                else "Not in the library yet"
                            )
                        } else {
                            val label = when {
                                resumeAt > 0 && isSeries -> "Resume S$season E$resumeEp"
                                resumeAt > 0 -> "Resume"
                                isSeries -> "Play S$season E$resumeEp"
                                else -> "Play"
                            }
                            MhButton(label, TvIcons.Play, primary = true, modifier = Modifier.focusRequester(playFocus)) {
                                onPlay(request(resumeEp))
                            }
                            if (resumeAt > 0) MhButton("Start over", TvIcons.Restart) { onPlay(request(resumeEp, startOver = true)) }
                        }
                        MhButton(if (inList) "In My List" else "My List", if (inList) TvIcons.Check else TvIcons.Add) {
                            inList = MyList.toggle(card)
                        }
                    }
                }
            }
            if (editions.isNotEmpty() && !comingSoon) item(key = "editions") {
                Column {
                    SectionTitle("Audio language")
                    RowScroll { LazyRow(
                        contentPadding = PaddingValues(horizontal = 56.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.focusRestorer().focusGroup(),
                    ) {
                        items(editions, key = { it.subjectId + it.name }) { d ->
                            val on = (edition ?: editions.firstOrNull { it.subjectId == sid }?.name) == d.name
                            Chip(d.name, on) { edition = d.name }
                        }
                    } }
                }
            }
            if (isSeries && !comingSoon && seasons.isNotEmpty()) {
                if (seasons.size > 1) item(key = "seasons") {
                    RowScroll { LazyRow(
                        contentPadding = PaddingValues(horizontal = 56.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.focusRestorer().focusGroup(),
                    ) {
                        items(seasons, key = { it }) { s -> Chip("Season $s", s == season) { season = s } }
                    } }
                }
                item(key = "episodes:$season") {
                    Column {
                        SectionTitle("Episodes")
                        RowScroll { LazyRow(
                            contentPadding = PaddingValues(horizontal = 56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.onFocusChanged { if (it.hasFocus) FocusMemory.forget(screen) }.focusRestorer().focusGroup(),
                        ) {
                            items((1..episodeCount.coerceAtLeast(1)).toList(), key = { it }) { ep ->
                                val pos = Settings.loadProgress(card.type, card.id, season, ep, card.mbId)
                                val dur = Settings.loadDuration(card.type, card.id, season, ep, card.mbId)
                                EpisodeTile(ep, if (pos > 0 && dur > 0) pos.toFloat() / dur else 0f) { onPlay(request(ep)) }
                            }
                        } }
                    }
                }
            }
            if (more.isNotEmpty()) item(key = "more") {
                Shelf(
                    "More like this", more, screen,
                    RowFit.of(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 56.dp - 28.dp, 7),
                    startInset = 56.dp, onClick = onOpen,
                )
            }
        }
        }
    }
    // Coming back to this page (from the player or another title): a remembered "More like
    // this" card takes focus itself (PosterCard). Otherwise — or if that card is not on screen
    // any more — the page goes back to its top and Play / Resume takes focus. Found on the lab
    // TV: returning from an episode left the page scrolled down with nothing focused, and OK
    // did nothing.
    LaunchedEffect(sid) {
        FocusMemory.arm(screen)
        if (FocusMemory.lastOf(screen) != null) {
            repeat(30) { androidx.compose.runtime.withFrameNanos { }; if (pageHasFocus) return@LaunchedEffect }
            if (pageHasFocus) return@LaunchedEffect
            FocusMemory.forget(screen)
        }
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) listState.scrollToItem(0)
        playFocus.focusSoon()
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 56.dp, bottom = 10.dp))
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Mh.Red else Color(0x26FFFFFF),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
    }
}

@Composable
private fun EpisodeTile(ep: Int, progress: Float, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.width(150.dp).height(84.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Card, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.align(Alignment.CenterStart).padding(14.dp)) {
                Text("Episode $ep", style = MaterialTheme.typography.titleSmall)
            }
            if (progress > 0f) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x55000000))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(Mh.Red))
                }
            }
        }
    }
}

private fun lastWatchedSeason(card: Card): Int? =
    Settings.history().firstOrNull { it.type == card.type && (it.mbId == card.mbId || it.id == card.id) }?.season

private fun lastWatchedEpisode(card: Card, season: Int): Int? =
    Settings.history().firstOrNull {
        it.type == card.type && (it.mbId == card.mbId || it.id == card.id) && it.season == season
    }?.episode

/** Rows inside the title page scroll the least they must (like Home's rows), and never read
 *  the page's own vertical spec. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RowScroll(content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides TvScroll.KeepVisible, content = content)
