package dev.sourovstore.moviehouse.ui.mode

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeCommunityPost
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeHiddenRows
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubePlaylistQueue
import dev.sourovstore.moviehouse.data.TubePostAttachment
import dev.sourovstore.moviehouse.data.TubeRecentSearch
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TubeRecentSearches
import dev.sourovstore.moviehouse.data.TubeSearchCorrection
import dev.sourovstore.moviehouse.data.TubeSearchDuration
import dev.sourovstore.moviehouse.data.TubeSearchFeature
import dev.sourovstore.moviehouse.data.TubeSearchFilters
import dev.sourovstore.moviehouse.data.TubeSearchSort
import dev.sourovstore.moviehouse.data.TubeSearchType
import dev.sourovstore.moviehouse.data.TubeSearchUpload
import dev.sourovstore.moviehouse.data.TubeSearchWatchFilter
import dev.sourovstore.moviehouse.data.TubeSearchWatchState
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeShortsVisibility
import dev.sourovstore.moviehouse.data.TubeShelfKind
import dev.sourovstore.moviehouse.data.TubeSearchSuggestions
import dev.sourovstore.moviehouse.data.TubeSuggestion
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.TubeWatchedLine
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — SEARCH (owner, 2026-12-10 — queue step 5, third screen;
 * suggestions, filters and recent searches landed with the search
 * refinements)
 * =============================================================================
 * The search page over the current tab. Typing opens the panel Flow shows
 * before a search is submitted: the viewer's own recent searches first
 * (matching ones while typing, the newest few with Show all before), then
 * YouTube's typeahead suggestions under them, de-duplicated against the
 * recents already shown. A suggestion's arrow fills the field instead of
 * searching, so the words can be finished by hand. Tapping a row, or the
 * Search key, submits: the results page by continuation token as the
 * finger nears the end, and the submitted words join the recents — local
 * only, and only while the History switch is on.
 *
 * The bar stands the way Flow lays its own out: back outside the field,
 * a slim pill carrying only the words and their clear button, the mic
 * outside the pill when the phone can take speech, and the filter and
 * grid/list buttons only once results stand. Over the results a chip
 * row carries the type in YouTube's order (Shorts second) with
 * Recently uploaded, Unwatched and Watched as quick toggles over the
 * same fields the filter dialog edits. Back while typing over a
 * finished search returns to that search first; a pasted YouTube link
 * opens what it names instead of searching its text.
 *
 * The filter button beside the field opens YouTube's own narrowing:
 * type, sort, upload date, duration and features, carried in the search
 * door's `params` token ([TubeSearchFilters]). Changing them over a
 * finished search runs that search again under the new narrowing.
 *
 * The last submitted query, its filters and its results are kept in
 * [TubeSearchMemory], so closing the page (or turning the phone) and
 * opening it again shows the same results without asking YouTube again.
 *
 * Watched/unwatched stands with the other filters but is local: YouTube
 * honours it only signed-in, so it filters the returned rows against
 * the local watch history ([TubeSearchWatchFilter]) and never enters
 * the `params` token. A page that filters down to almost nothing is
 * not "no results": the screen fetches further pages on its own
 * (bounded, then a Load more button) while a continuation stands.
 *
 * The viewer's local hides (2026-12-12, the Shorts More sheet's
 * store, shared with Home) filter the results the same way: a row's
 * menu carries Not interested / Don't show this channel, the hidden
 * rows leave at once, and an Undo bar stands under the results. A
 * page hidden down to nothing says so plainly with a Load more,
 * never "no results".
 */
@Composable
fun TubeSearchScreen(
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPlaylist: (TubePlaylist) -> Unit = {},
    onOpenPost: (String) -> Unit = {},
    onOpenMusicArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenMusicSong: (videoId: String, playlistId: String?) -> Unit = { _, _ -> },
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit = { _, _ -> },
    onOpenLikedMusic: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    val searchStale = remember {
        TubeSearchMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    }
    var query by remember { mutableStateOf(TubeSearchMemory.query) }
    var submitted by remember { mutableStateOf(TubeSearchMemory.query) }
    var items by remember { mutableStateOf(TubeSearchMemory.items) }
    var continuation by remember { mutableStateOf(TubeSearchMemory.continuation) }
    var filters by remember { mutableStateOf(TubeSearchMemory.filters) }
    var correction by remember { mutableStateOf(TubeSearchMemory.correction) }
    // The words stand exactly as typed (the "Search instead for"
    // door): no correction row, and a filter change keeps them exact.
    var exactQuery by remember { mutableStateOf(TubeSearchMemory.exactQuery) }
    var loading by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var pagingFailed by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(TubeSearchMemory.failed) }
    var panelOpen by remember { mutableStateOf(TubeSearchMemory.query.isEmpty()) }
    var suggestions by remember { mutableStateOf<List<TubeSuggestion>>(emptyList()) }
    var showAllRecent by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var confirmClearRecent by remember { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var autoPages by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val fieldFocus = remember { FocusRequester() }
    // Opening Search raises the keyboard by itself, unless the viewer
    // turned that off (Flow's search setting, default on).
    LaunchedEffect(Unit) {
        if (panelOpen && TubeSettingsStore.searchAutoKeyboard) {
            runCatching { fieldFocus.requestFocus() }
        }
    }
    // Back while typing over a finished search returns to that search
    // first (Flow); only then does Back leave the page.
    BackHandler(enabled = panelOpen && submitted.isNotBlank()) {
        query = submitted
        panelOpen = false
        focusManager.clearFocus()
    }

    // The rows the watch-state filter lets through; everything else
    // (paging, memory) works on the raw rows YouTube returned.
    val watchedIds = TubeWatchedLine.watchedIds(TubeHistoryStore.history)
    val beforeHidden = TubeSearchWatchFilter.apply(items, filters.watchState, watchedIds)
    // The viewer's own hides over the results, as on Home. Both lists
    // are Compose state, so hiding a row drops it at once and Undo
    // brings it back without searching again.
    val hiddenFiltered = TubeHiddenRows.filter(
        beforeHidden,
        TubeHiddenStore.hiddenVideoIds.toSet(),
        TubeHiddenStore.hiddenChannels.keys,
    )
    // The Shorts master switch (Flow): with Shorts hidden, mixed
    // results lose every Short row and the inline Shorts strip; only
    // the kept Shorts chip's own results still carry them.
    val displayed = if (
        TubeShortsVisibility.searchShowsShorts(
            TubeSettingsStore.shortsContent,
            TubeSettingsStore.searchShortsWhenHidden,
            filters.type == TubeSearchType.SHORTS,
        )
    ) {
        hiddenFiltered
    } else {
        hiddenFiltered.mapNotNull { item ->
            when (item) {
                is TubeFeedItem.Video -> item.takeUnless { it.video.isShort }
                is TubeFeedItem.Shelf -> when {
                    item.kind == TubeShelfKind.SHORTS -> null
                    else -> item.copy(
                        videos = item.videos.filterNot { it.isShort },
                    ).takeIf { it.videos.isNotEmpty() || it.posts.isNotEmpty() }
                }
                else -> item
            }
        }
    }
    // The last row hide, for the Undo bar under the results.
    var hiddenNotice by remember { mutableStateOf<TubeHiddenNotice?>(null) }
    LaunchedEffect(hiddenNotice) {
        if (hiddenNotice != null) {
            delay(6_000)
            hiddenNotice = null
        }
    }

    suspend fun runSearch(q: String, with: TubeSearchFilters, exact: Boolean = exactQuery) {
        if (q.length < 2) return
        val gen = ++generation
        autoPages = 0
        loading = true
        failed = false
        pagingFailed = false
        items = emptyList()
        continuation = null
        correction = null
        val result = TubeClient.search(q, filters = with, exactQuery = exact)
        if (gen != generation) return
        loading = false
        if (result != null) {
            items = result.items
            continuation = result.continuation
            correction = if (exact) null else result.correction
            failed = false
        } else {
            failed = true
        }
        TubeSearchMemory.put(q, items, continuation, failed, with, correction, exact)
    }

    // The held results were dropped for a language/country switch:
    // the same words are asked again in the new language.
    LaunchedEffect(Unit) {
        if (searchStale && submitted.length >= 2 && !panelOpen) {
            runSearch(submitted, filters)
        }
    }

    fun applyFilters(next: TubeSearchFilters) {
        val picked = next.normalized()
        if (picked == filters) return
        val serverChanged = picked.serverPart() != filters.serverPart()
        filters = picked
        autoPages = 0
        TubeSearchMemory.put(submitted, items, continuation, failed, picked, correction, exactQuery)
        // A watch-state-only change filters the rows already here;
        // only YouTube's own narrowing needs a new search.
        if (serverChanged && submitted.length >= 2 && !panelOpen) {
            scope.launch { runSearch(submitted, picked) }
        }
    }

    fun submit(
        raw: String,
        voice: Boolean = false,
        withFilters: TubeSearchFilters? = null,
    ) {
        val q = raw.trim()
        // A pasted YouTube link opens what it names (Flow), it is not
        // searched as words. A search link searches its words.
        when (val link = TubeYouTubeLink.parse(q)) {
            is TubeYouTubeLink.Video -> {
                // A YouTube Music watch link plays in the music player,
                // with its list as the queue (Flow); the account's own
                // lists cannot be read, so those play alone.
                if (link.isMusic && !link.isShort) {
                    onOpenMusicSong(
                        link.videoId,
                        tubeMusicLinkQueueId(link.playlistId),
                    )
                    return
                }
                // A watch link from inside a playlist plays with that
                // playlist as its queue, standing at the linked video
                // (Flow); account lists and mixes play alone, and so
                // does a list that cannot be read or does not hold it.
                val queueListId = if (link.isShort) null
                    else tubeWatchLinkQueueId(link.playlistId)
                if (queueListId != null) {
                    scope.launch {
                        openWatchLinkQueue(link.videoId, queueListId) { video ->
                            onOpenVideo(video)
                        }
                    }
                    return
                }
                TubePlaylistQueueMemory.clear()
                onOpenVideo(
                    TubeVideo(
                        videoId = link.videoId, title = "", channelName = "",
                        channelId = null, thumbnailUrl = null, durationText = null,
                        viewCountText = null, publishedText = null,
                        isShort = link.isShort,
                    ),
                )
                return
            }
            is TubeYouTubeLink.Channel -> {
                if (link.isMusic) {
                    onOpenMusicArtist(link.channelId, "")
                } else {
                    onOpenChannel(TubeChannel(link.channelId, "", null, null, null))
                }
                return
            }
            is TubeYouTubeLink.ChannelLink -> {
                // An @handle or old-style channel link names no id;
                // resolve it the way the site would, then open that
                // channel. No channel behind it: search the words.
                scope.launch {
                    val id = TubeClient.resolveChannelId(link.url)
                    if (id != null) {
                        onOpenChannel(TubeChannel(id, "", null, null, null))
                    } else {
                        submit(link.words, voice, withFilters)
                    }
                }
                return
            }
            is TubeYouTubeLink.Playlist -> {
                // The account's own lists are this phone's lists here
                // (Flow): LL is Liked videos, WL is Watch Later, LM is
                // Liked music — no YouTube account stands behind them.
                when (tubeAccountListDestination(link.playlistId)) {
                    TubeAccountList.LIKED_VIDEOS -> {
                        onOpenLocalPlaylist(
                            dev.sourovstore.moviehouse.data.TubePlaylistStore
                                .LIKED_VIDEOS_ID,
                            "Liked videos",
                        )
                        return
                    }
                    TubeAccountList.WATCH_LATER -> {
                        onOpenLocalPlaylist(
                            dev.sourovstore.moviehouse.data.TubePlaylistStore
                                .WATCH_LATER_ID,
                            "Watch Later",
                        )
                        return
                    }
                    TubeAccountList.LIKED_MUSIC -> {
                        onOpenLikedMusic()
                        return
                    }
                    null -> Unit
                }
                if (link.isMusic) {
                    // Albums and music playlists share the album page;
                    // its browse door wants the VL-prefixed id.
                    onOpenMusicAlbum("VL" + link.playlistId, "")
                } else {
                    onOpenPlaylist(TubePlaylist(link.playlistId, "", "", null, null))
                }
                return
            }
            is TubeYouTubeLink.Album -> {
                onOpenMusicAlbum(link.browseId, "")
                return
            }
            is TubeYouTubeLink.Post -> {
                onOpenPost(link.postId)
                return
            }
            is TubeYouTubeLink.Unsupported -> {
                Toast.makeText(
                    context,
                    "MH Tube can't open this kind of link",
                    Toast.LENGTH_SHORT,
                ).show()
                return
            }
            is TubeYouTubeLink.Search -> return submit(link.query, voice, withFilters)
            null -> Unit
        }
        if (q.length < 2) return
        // A recent row runs again under the filters it was kept with
        // (Flow); anything else runs under the filters standing.
        val used = (withFilters ?: filters).normalized()
        filters = used
        query = q
        submitted = q
        panelOpen = false
        showAllRecent = false
        exactQuery = false
        focusManager.clearFocus()
        // Deep Flow keeps the search out of recent searches (Flow).
        if (TubeSettingsStore.allowsSearchHistory()) {
            TubeRecentSearchStore.record(q, voice = voice, filters = used)
        }
        scope.launch { runSearch(q, used, exact = false) }
    }

    // "Search instead for": the typed words exactly, no spelling
    // correction — the same filters, the correction row gone.
    fun submitExactly(q: String) {
        query = q
        submitted = q
        panelOpen = false
        exactQuery = true
        focusManager.clearFocus()
        scope.launch { runSearch(q, filters, exact = true) }
    }

    // Voice search (Flow): the mic stands only when a speech recogniser
    // answers on this phone; spoken words fill the field and search.
    val voiceAvailable = remember(context) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        val pm = context.packageManager
        val match = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.resolveActivity(intent, 0)
        }
        match != null
    }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { submit(it, voice = true) }
        }
    }
    fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search\u2026")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            // The recogniser vanished between the check and the tap.
        }
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || panelOpen) return
        val gen = generation
        paging = true
        pagingFailed = false
        val result = TubeClient.search(submitted, token)
        if (result != null && gen == generation && !panelOpen) {
            val have = items.map { it.key() }.toSet()
            val fresh = result.items.filterNot { it.key() in have }
            items = items + fresh
            continuation = result.continuation
            TubeSearchMemory.put(
                submitted, items, continuation, failed = false, filters, correction, exactQuery,
            )
        } else if (result == null && gen == generation && !panelOpen) {
            // The next page did not arrive: the footer says so and
            // offers Retry instead of silently stopping (Flow).
            pagingFailed = true
        }
        paging = false
    }

    // Typeahead, debounced a little: the suggest host is a light call, so
    // it waits less than a search would. An answer for words already typed
    // past is thrown away, never shown under the new words.
    // A hashtag tap elsewhere asked for these words (Flow).
    LaunchedEffect(TubeSearchMemory.pendingQuery) {
        val want = TubeSearchMemory.pendingQuery ?: return@LaunchedEffect
        TubeSearchMemory.pendingQuery = null
        submit(want)
    }
    LaunchedEffect(query, panelOpen) {
        val q = query.trim()
        if (!panelOpen || q.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150)
        if (query.trim() != q || !panelOpen) return@LaunchedEffect
        val got = TubeClient.searchSuggestions(q)
        if (query.trim() == q && panelOpen) suggestions = got
    }

    // A filtered page can shrink to almost nothing while more pages
    // stand behind it: keep fetching (bounded) until a screenful shows
    // or the pages run out, instead of calling that "no results".
    // paging is deliberately not a key, and the fetch runs in the
    // screen scope: keying on it would restart this effect the moment
    // paging flips and cancel the very fetch it started.
    // displayed.size is a key so returning from watching a result
    // (history grew, rows shrank) refills the same way.
    LaunchedEffect(items, continuation, filters, panelOpen, loading, failed, displayed.size) {
        if (panelOpen || loading || failed || paging) return@LaunchedEffect
        // The same bounded filling when the viewer's hides, not the
        // watch-state filter, thinned the page to nothing.
        val hiddenThin = displayed.isEmpty() && beforeHidden.isNotEmpty() &&
            continuation != null && autoPages < TubeSearchWatchFilter.MAX_AUTO_PAGES
        if (hiddenThin || TubeSearchWatchFilter.needsMore(
                filters.watchState, displayed.size, continuation != null, autoPages,
            )
        ) {
            autoPages++
            scope.launch { loadMore() }
        }
    }

    if (showFilters) {
        TubeSearchFilterDialog(
            initial = filters,
            onDismiss = { showFilters = false },
            onApply = { picked ->
                showFilters = false
                applyFilters(picked)
            },
        )
    }
    if (confirmClearRecent) {
        AlertDialog(
            onDismissRequest = { confirmClearRecent = false },
            containerColor = MhCard,
            title = { Text("Clear recent searches?", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Your recent searches in MH Tube will be removed. This cannot be undone.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TubeRecentSearchStore.clear()
                    confirmClearRecent = false
                }) {
                    Text("Clear", color = MhTubeAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearRecent = false }) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The bar the way Flow lays its own out: back and the mic sit
        // outside the field; the pill carries only the words and their
        // clear button. Filter and grid/list stand only over results.
        val showResults = !panelOpen && submitted.isNotBlank()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MhCard)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search videos, channels...",
                            color = MhTextSecondary,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            panelOpen = true
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fieldFocus)
                            .onFocusChanged { if (it.isFocused) panelOpen = true },
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            query = ""
                            panelOpen = true
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = MhTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (voiceAvailable) {
                IconButton(onClick = { startVoiceSearch() }) {
                    Icon(Icons.Filled.Mic, contentDescription = "Voice Search", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
                }
            }
            if (showResults) {
                Box {
                    IconButton(onClick = { showFilters = true }) {
                        Icon(
                            Icons.Filled.Tune,
                            contentDescription = "Search filters",
                            tint = if (filters.activeCount > 0) MhTubeAccent else MhTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (filters.activeCount > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(MhTubeAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = filters.activeCount.toString(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        TubeSettingsStore.setSearchGridMode(!TubeSettingsStore.searchGridMode)
                    },
                ) {
                    Icon(
                        if (TubeSettingsStore.searchGridMode) Icons.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = "Toggle view mode",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        if (showResults) {
            TubeSearchChipBar(filters = filters, onChange = { applyFilters(it) })
            // YouTube changed or questioned the spelling: the row
            // stands over the results, as in Flow, never on an exact
            // search the viewer asked for.
            correction?.takeUnless { exactQuery || loading }?.let { row ->
                TubeSearchCorrectionRow(
                    correction = row,
                    onSearchExactly = { submitExactly(it) },
                    onSearchCorrected = { submit(it) },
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
                panelOpen -> TubeSearchPanel(
                    query = query.trim(),
                    recent = TubeRecentSearches.recentOrMatching(
                        TubeRecentSearchStore.entries, query,
                    ),
                    suggestions = suggestions,
                    showAllRecent = showAllRecent,
                    onShowAllRecent = { showAllRecent = true },
                    onSubmit = { submit(it) },
                    onSubmitRecent = { entry ->
                        submit(entry.query, voice = entry.voice, withFilters = entry.filters)
                    },
                    onFill = { query = it },
                    onRemoveRecent = { TubeRecentSearchStore.remove(it) },
                    onClearRecent = { confirmClearRecent = true },
                )
                loading && items.isEmpty() -> when {
                    filters.type == TubeSearchType.SHORTS -> TubeShortsGridSkeleton()
                    else -> TubeSearchResultsSkeleton()
                }
                failed -> TubeSearchError(onRetry = { scope.launch { runSearch(submitted, filters) } })
                items.isEmpty() -> TubeSearchEmpty(submitted)
                displayed.isEmpty() && beforeHidden.isNotEmpty() -> TubeHiddenEmpty(
                    canLoadMore = continuation != null,
                    paging = paging,
                    onLoadMore = {
                        autoPages = 0
                        scope.launch { loadMore() }
                    },
                )
                displayed.isEmpty() -> TubeSearchFilteredEmpty(
                    state = filters.watchState,
                    searchingFurther = paging || TubeSearchWatchFilter.needsMore(
                        filters.watchState, 0, continuation != null, autoPages,
                    ),
                    canLoadMore = continuation != null && !paging,
                    onLoadMore = {
                        autoPages = 0
                        scope.launch { loadMore() }
                    },
                )
                filters.type == TubeSearchType.SHORTS -> TubeSearchShortsGrid(
                    displayed = displayed,
                    paging = paging,
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenPost = onOpenPost,
                    onHideNotice = { hiddenNotice = it },
                    onNearEnd = { scope.launch { loadMore() } },
                )
                else -> TubeSearchResults(
                    displayed = displayed,
                    paging = paging,
                    pagingFailed = pagingFailed,
                    endReached = continuation == null,
                    showLoadMore = continuation != null &&
                        filters.watchState != TubeSearchWatchState.ALL &&
                        displayed.size < TubeSearchWatchFilter.MIN_VISIBLE,
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenPost = onOpenPost,
                    onHideNotice = { hiddenNotice = it },
                    onNearEnd = { scope.launch { loadMore() } },
                    onLoadMore = {
                        autoPages = 0
                        scope.launch { loadMore() }
                    },
                )
            }
        }
        hiddenNotice?.let { notice ->
            TubeHiddenNoticeBar(notice) { hiddenNotice = null }
        }
    }
}

/**
 * Before a search is submitted: recent searches first, then suggestions,
 * on the page's own background (Flow's panel). Before typing, the newest
 * few recents stand with Show all for the rest; while typing, the
 * matching recents stand (prefix matches first) and the suggestions
 * follow, minus any already shown as a recent. A recent row carries a
 * mic when the search was spoken, the history mark otherwise, and the
 * filters it ran with as a line under the words; tapping it runs the
 * search again under those filters. The completion the viewer has not
 * typed yet stands semibold, as YouTube emphasises it.
 */
@Composable
private fun TubeSearchPanel(
    query: String,
    recent: List<TubeRecentSearch>,
    suggestions: List<TubeSuggestion>,
    showAllRecent: Boolean,
    onShowAllRecent: () -> Unit,
    onSubmit: (String) -> Unit,
    onSubmitRecent: (TubeRecentSearch) -> Unit,
    onFill: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
) {
    val shownRecent = if (showAllRecent) recent else recent.take(TubeRecentSearches.SHOWN)
    val shownKeys = shownRecent.map { it.query.trim().lowercase() }.toSet()
    val shownSuggestions = suggestions.filterNot { it.text.trim().lowercase() in shownKeys }
    // Flow's Deep Flow switch leads the panel until typing starts, when
    // the viewer turned it on in Settings.
    val deepFlowRow = TubeSettingsStore.deepFlowOnSearch && query.isBlank()
    // Under Data Saver a channel suggestion keeps its words and drops
    // its picture, as Flow's panel leaves it.
    val context = LocalContext.current
    val dataSaverOn = remember(context) { tubeDataSaverOn(context) }
    // Nothing to suggest yet: the panel stands empty on the page's own
    // background, the way Flow's does — no idle card.
    if (!deepFlowRow && shownRecent.isEmpty() && shownSuggestions.isEmpty()) return
    LazyColumn(Modifier.fillMaxSize()) {
        if (deepFlowRow) {
            item(key = "deepflow") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MhCard)
                        .clickable {
                            TubeSettingsStore.setDeepFlow(!TubeSettingsStore.deepFlowActive)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = MhTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Deep Flow Mode",
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                        )
                        Text(
                            text = TubeSettingsStore.deepFlowStatusLine()
                                ?: "Pause learning and search history",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = TubeSettingsStore.deepFlowActive,
                        onCheckedChange = { TubeSettingsStore.setDeepFlow(it) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MhTubeAccent,
                            checkedThumbColor = Color.White,
                        ),
                    )
                }
            }
        }
        if (shownRecent.isNotEmpty()) {
            item(key = "recent-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent Searches",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearRecent) {
                        Text("Clear search history", color = MhTubeAccent, fontSize = 14.sp)
                    }
                }
            }
            items(shownRecent, key = { "recent:${it.query.lowercase()}" }) { entry ->
                TubeSuggestionRow(
                    text = entry.query,
                    query = query,
                    supporting = entry.filters?.summary(),
                    onClick = { onSubmitRecent(entry) },
                    trailing = {
                        IconButton(
                            onClick = { onRemoveRecent(entry.query) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remove",
                                tint = MhTextSecondary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                ) {
                    Icon(
                        if (entry.voice) Icons.Filled.Mic else Icons.Filled.History,
                        contentDescription = null,
                        tint = MhTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            if (shownRecent.size < recent.size) {
                item(key = "recent-show-all") {
                    TextButton(onClick = onShowAllRecent, modifier = Modifier.padding(start = 4.dp)) {
                        Text("Show all", color = MhTubeAccent, fontSize = 14.sp)
                    }
                }
            }
        }
        items(shownSuggestions, key = { "suggestion:${it.text}" }) { suggestion ->
            TubeSuggestionRow(
                text = suggestion.text,
                query = query,
                supporting = suggestion.description,
                onClick = { onSubmit(suggestion.text) },
                trailing = {
                    IconButton(
                        onClick = { onFill(suggestion.text) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Filled.NorthWest,
                            contentDescription = "Fill search",
                            tint = MhTextSecondary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
            ) {
                val picture = TubeSearchSuggestions.pictureUrl(suggestion, dataSaverOn)
                if (picture != null) {
                    AsyncImage(
                        model = picture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MhCard),
                    )
                } else {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MhTextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

/**
 * One typeahead row at Flow's list-item size: 16dp sides, a 24dp mark
 * (or the entity's 28dp round picture), the words at 16sp with the
 * untyped completion semibold, a 12sp line under them when there is
 * one, and the trailing button. One line stands 56dp tall, two 72dp.
 */
@Composable
private fun TubeSuggestionRow(
    text: String,
    query: String,
    supporting: String?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    leading: @Composable () -> Unit,
) {
    val label = remember(text, query) {
        val completion = TubeRecentSearches.completion(text, query)
        if (completion == null) {
            buildAnnotatedString { append(text) }
        } else {
            buildAnnotatedString {
                append(completion.first)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(completion.second)
                }
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (supporting.isNullOrBlank()) 56.dp else 72.dp)
            .clickable { onClick() }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = MhTextPrimary,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            supporting?.takeIf { it.isNotBlank() }?.let { line ->
                Text(
                    text = line,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

/** YouTube's narrowing, as chips: one choice per section, features toggle. */
@Composable
private fun TubeSearchFilterDialog(
    initial: TubeSearchFilters,
    onDismiss: () -> Unit,
    onApply: (TubeSearchFilters) -> Unit,
) {
    // Flow's dialog shape: one dropdown row per single-choice group in
    // Flow's order (Type, Duration, Upload date, Watched, Sort by),
    // then the multi-choice features as chips. Choices stay in the
    // draft until Apply, so a half-made pick never restarts the list.
    var draft by remember { mutableStateOf(initial) }
    val videoish = draft.type != TubeSearchType.CHANNELS && draft.type != TubeSearchType.PLAYLISTS
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = { Text("Filters", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TubeFilterRow(
                    label = "Type",
                    value = draft.type.label,
                    options = TubeSearchType.entries,
                    optionLabel = { it.label },
                    onSelect = { draft = draft.copy(type = it).normalized() },
                )
                if (videoish) {
                    TubeFilterRow(
                        label = "Duration",
                        value = draft.duration.label,
                        options = TubeSearchDuration.entries,
                        optionLabel = { it.label },
                        onSelect = { draft = draft.copy(duration = it) },
                    )
                    TubeFilterRow(
                        label = "Upload date",
                        value = draft.upload.label,
                        options = TubeSearchUpload.entries,
                        optionLabel = { it.label },
                        onSelect = { draft = draft.copy(upload = it) },
                    )
                    TubeFilterRow(
                        label = "Watched",
                        value = draft.watchState.label,
                        options = TubeSearchWatchState.entries,
                        optionLabel = { it.label },
                        onSelect = { draft = draft.copy(watchState = it) },
                    )
                }
                TubeFilterRow(
                    label = "Sort by",
                    value = draft.sort.label,
                    options = TubeSearchSort.entries,
                    optionLabel = { it.label },
                    onSelect = { draft = draft.copy(sort = it) },
                )
                if (videoish) {
                    HorizontalDivider(color = MhTextSecondary.copy(alpha = 0.25f))
                    Text(
                        text = "Features",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TubeSearchFeature.entries
                            .filterNot { it == TubeSearchFeature.LIVE }
                            .forEach { feature ->
                                TubeFilterChip(feature.label, feature in draft.features) {
                                    draft = draft.copy(
                                        features = if (feature in draft.features) {
                                            draft.features - feature
                                        } else {
                                            draft.features + feature
                                        },
                                    )
                                }
                            }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draft) }) {
                Text("Apply", color = MhTubeAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

/** One single-choice group: name on the left, current value and a
 *  drop arrow on the right; tapping opens the choices. */
@Composable
private fun <T> TubeFilterRow(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            Text(text = value, color = MhTextPrimary, fontSize = 16.sp)
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun TubeFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) MhTubeAccent else MhBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/**
 * The search answered, but the watch-state filter let nothing through
 * yet. While further pages are being fetched that is said plainly;
 * when the pages run out (or automatic filling hit its bound) it is
 * still not the plain "No results" — the words did find videos.
 */
@Composable
private fun TubeSearchFilteredEmpty(
    state: TubeSearchWatchState,
    searchingFurther: Boolean,
    canLoadMore: Boolean,
    onLoadMore: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        if (searchingFurther) {
            CircularProgressIndicator(
                color = MhTubeAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(14.dp))
        }
        Text(
            text = if (searchingFurther) "Looking further" else "Nothing ${state.label.lowercase()} yet",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                searchingFurther ->
                    "Checking more results for ${state.label.lowercase()} videos."
                canLoadMore ->
                    "No ${state.label.lowercase()} videos in the results checked " +
                        "so far. More results stand behind them."
                else ->
                    "No ${state.label.lowercase()} videos in these results. " +
                        "Try different words or filters."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        if (!searchingFurther && canLoadMore) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onLoadMore,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
            ) {
                Text("Load more", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The search answered but brought nothing back for these words. */
@Composable
private fun TubeSearchEmpty(query: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No results",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Nothing found for \"$query\". Try different words or filters.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The search failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeSearchError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not search",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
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
 * The type chips over the results, in the order YouTube shows them —
 * Shorts second, so the chip reached for most never scrolls off.
 * Recently uploaded, Unwatched and Watched follow as quick toggles over
 * the same fields the filter dialog edits, so the two always agree;
 * they leave when the type has no videos.
 */
@Composable
private fun TubeSearchChipBar(
    filters: TubeSearchFilters,
    onChange: (TubeSearchFilters) -> Unit,
) {
    // Flow's rule: the Shorts chip stands only while Shorts are shown,
    // or while the viewer kept it for hidden Shorts.
    val order = listOfNotNull(
        TubeSearchType.ALL,
        TubeSearchType.SHORTS.takeIf {
            TubeSettingsStore.effectiveSearchShortsChip
        },
        TubeSearchType.VIDEOS,
        TubeSearchType.LIVE,
        TubeSearchType.CHANNELS,
        TubeSearchType.PLAYLISTS,
        TubeSearchType.MOVIES,
    )
    val videoish = filters.type != TubeSearchType.CHANNELS &&
        filters.type != TubeSearchType.PLAYLISTS
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(order, key = { it.name }) { type ->
            TubeSearchBarChip(type.label, filters.type == type) {
                onChange(filters.copy(type = type))
            }
        }
        if (videoish) {
            item(key = "recently-uploaded") {
                val recent = filters.upload == TubeSearchUpload.THIS_WEEK
                TubeSearchBarChip("Recently uploaded", recent) {
                    onChange(
                        filters.copy(
                            upload = if (recent) TubeSearchUpload.ANY else TubeSearchUpload.THIS_WEEK,
                        ),
                    )
                }
            }
            item(key = "unwatched") {
                val selected = filters.watchState == TubeSearchWatchState.UNWATCHED
                TubeSearchBarChip("Unwatched", selected) {
                    onChange(
                        filters.copy(
                            watchState = if (selected) {
                                TubeSearchWatchState.ALL
                            } else {
                                TubeSearchWatchState.UNWATCHED
                            },
                        ),
                    )
                }
            }
            item(key = "watched") {
                val selected = filters.watchState == TubeSearchWatchState.WATCHED
                TubeSearchBarChip("Watched", selected) {
                    onChange(
                        filters.copy(
                            watchState = if (selected) {
                                TubeSearchWatchState.ALL
                            } else {
                                TubeSearchWatchState.WATCHED
                            },
                        ),
                    )
                }
            }
        }
    }
}

/** One chip of the results bar: filled when picked, plain when not, no check. */
@Composable
private fun TubeSearchBarChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color.White else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * The results laid out by the feed plan, as Flow lays them out: the
 * toggle's standing flag set means thumbnail-left rows in one column
 * at every width; unset, stacked cards fill as many columns as the
 * width and the Feed columns setting give — one full-width column on
 * a phone, more on a wider screen. Channel heroes and shelves span
 * their row; a grid row that cannot be filled gives its trailing
 * cards a full thumbnail-left row each. The tail is Flow's paging
 * footer: a spinner while the next page loads, an error with Retry
 * when it did not arrive, and "End of results" between two rules
 * once the pages run out.
 */
@Composable
private fun TubeSearchResults(
    displayed: List<TubeFeedItem>,
    paging: Boolean,
    pagingFailed: Boolean,
    endReached: Boolean,
    showLoadMore: Boolean,
    onOpenVideo: (TubeVideo) -> Unit,
    onOpenChannel: (TubeChannel) -> Unit,
    onOpenPlaylist: (TubePlaylist) -> Unit,
    onOpenPost: (String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onNearEnd: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = TubeSearchMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeSearchMemory.scrollOffset,
    )
    LaunchedEffect(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) {
        TubeSearchMemory.scrollIndex = gridState.firstVisibleItemIndex
        TubeSearchMemory.scrollOffset = gridState.firstVisibleItemScrollOffset
    }
    LaunchedEffect(gridState, displayed.size) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (displayed.isNotEmpty() && last >= displayed.size - 4) onNearEnd()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plan = tubeFeedGridPlan(
            widthDp = maxWidth.value,
            listMode = TubeSettingsStore.searchGridMode,
            spansOwnRow = displayed.map {
                it is TubeFeedItem.Channel || it is TubeFeedItem.Shelf
            },
            includeLastRun = endReached,
        )
        val sidePadding = when {
            plan.dense -> 4.dp
            plan.columns == 1 && plan.isCompact && !plan.listMode -> 0.dp
            else -> 12.dp
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(plan.columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = sidePadding,
                end = sidePadding,
                top = 8.dp,
                bottom = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(if (plan.dense) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(plan.rowSpacingDp.dp),
        ) {
            gridItemsIndexed(
                displayed,
                key = { _, item -> item.key() },
                span = { index, item ->
                    if (
                        item is TubeFeedItem.Channel ||
                        item is TubeFeedItem.Shelf ||
                        index in plan.partialRows
                    ) {
                        GridItemSpan(maxLineSpan)
                    } else {
                        GridItemSpan(1)
                    }
                },
            ) { index, item ->
                when (item) {
                    is TubeFeedItem.Video -> when {
                        plan.isListCard(index) -> TubeSearchListRow(
                            video = item.video,
                            thumbnailWidthDp = plan.listThumbnailWidthDp,
                        ) { onOpenVideo(item.video) }
                        plan.columns == 1 -> TubeVideoRow(
                            item.video,
                            onOpenChannel = onOpenChannel,
                            onHideNotice = onHideNotice,
                        ) { onOpenVideo(item.video) }
                        else -> TubeSearchGridCard(item.video) {
                            onOpenVideo(item.video)
                        }
                    }
                    is TubeFeedItem.Channel -> TubeSearchChannelHero(
                        item = item,
                        onOpenChannel = { onOpenChannel(item.channel) },
                        onOpenVideo = onOpenVideo,
                    )
                    is TubeFeedItem.Playlist -> if (plan.isListCard(index) || plan.columns == 1) {
                        TubePlaylistRow(item.playlist) { onOpenPlaylist(item.playlist) }
                    } else {
                        TubeSearchPlaylistCard(item.playlist) {
                            onOpenPlaylist(item.playlist)
                        }
                    }
                    is TubeFeedItem.Shelf -> TubeSearchShelf(
                        shelf = item,
                        onOpenVideo = onOpenVideo,
                        onOpenChannel = onOpenChannel,
                        onOpenPost = onOpenPost,
                        onHideNotice = onHideNotice,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                TubePagingFooter(
                    paging = paging,
                    pagingFailed = pagingFailed,
                    endReached = endReached && displayed.isNotEmpty(),
                    showLoadMore = showLoadMore,
                    onRetry = onNearEnd,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

/** First-page placeholders in the same plan the results will land in. */
@Composable
private fun TubeSearchResultsSkeleton() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plan = tubeFeedGridPlan(
            widthDp = maxWidth.value,
            listMode = TubeSettingsStore.searchGridMode,
            spansOwnRow = emptyList(),
            includeLastRun = true,
        )
        when {
            plan.listMode || (plan.columns == 1 && !plan.isCompact) ->
                TubeListRowSkeleton()
            plan.columns > 1 -> TubeGridSkeleton(columns = plan.columns)
            else -> TubeFeedSkeleton()
        }
    }
}

/**
 * One thumbnail-left result row: the poster at the plan's width, then
 * title and the channel/views/date line beside it.
 */
@Composable
internal fun TubeSearchListRow(
    video: TubeVideo,
    thumbnailWidthDp: Int,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(vertical = 6.dp),
    ) {
        Box(
            Modifier
                .width(thumbnailWidthDp.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MhCard),
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val badge = when {
                video.isLive -> "LIVE"
                video.isShort -> "Shorts"
                else -> video.durationText
            }
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (video.isLive) MhTubeAccent
                            else Color.Black.copy(alpha = 0.8f),
                        )
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                video.channelName.takeIf { it.isNotBlank() },
                video.viewCountText,
                video.publishedText,
            ).joinToString(" \u00b7 ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = meta,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * A playlist standing in a grid cell, as Flow's shelf card: the
 * stacked cover full width, then the compact title, worded count
 * and byline under it.
 */
@Composable
internal fun TubeSearchPlaylistCard(playlist: TubePlaylist, onOpen: () -> Unit) {
    Column(
        Modifier
            .clickable { onOpen() }
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TubePlaylistArtwork(playlist, Modifier.fillMaxWidth())
        TubePlaylistCardText(playlist, compact = true)
    }
}

/**
 * The tail of a paged feed, as Flow ends it: spinner while the next
 * page loads, the failure named with a Retry, the viewer's own Load
 * more when automatic filling stopped at its bound, and "End of
 * results" between two rules once the pages run out.
 */
@Composable
internal fun TubePagingFooter(
    paging: Boolean,
    pagingFailed: Boolean,
    endReached: Boolean,
    showLoadMore: Boolean = false,
    onRetry: () -> Unit = {},
    onLoadMore: () -> Unit = {},
) {
    when {
        paging -> Box(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                color = MhTubeAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        }
        pagingFailed -> Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Couldn't load more results",
                color = MhTextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            TextButton(onClick = onRetry) {
                Text(
                    "Retry",
                    color = MhTubeAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        showLoadMore -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(onClick = onLoadMore) {
                Text(
                    "Load more",
                    color = MhTubeAccent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        endReached -> Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HorizontalDivider(Modifier.weight(1f), color = MhCard)
            Text(
                text = "End of results",
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
            )
            HorizontalDivider(Modifier.weight(1f), color = MhCard)
        }
        else -> Spacer(Modifier.height(8.dp))
    }
}

/**
 * The Shorts type stands in its own portrait grid, never mixed with
 * long-form cards and never turned into rows by the grid/list toggle:
 * Flow sizes the cells adaptively from a 160dp minimum, 12dp apart
 * with 12dp at the sides, each card a 9:16 poster over its title and
 * view count. Anything that is not a video (a shelf or channel the
 * answer interleaved anyway) keeps a full-width row of its own.
 */
@Composable
private fun TubeSearchShortsGrid(
    displayed: List<TubeFeedItem>,
    paging: Boolean,
    onOpenVideo: (TubeVideo) -> Unit,
    onOpenChannel: (TubeChannel) -> Unit,
    onOpenPlaylist: (TubePlaylist) -> Unit,
    onOpenPost: (String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onNearEnd: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState, displayed.size) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (displayed.isNotEmpty() && last >= displayed.size - 4) onNearEnd()
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        gridItems(
            displayed,
            key = { it.key() },
            span = { item ->
                if (item is TubeFeedItem.Video) GridItemSpan(1) else GridItemSpan(maxLineSpan)
            },
        ) { item ->
            when (item) {
                is TubeFeedItem.Video -> TubeSearchShortCard(item.video) {
                    onOpenVideo(item.video)
                }
                is TubeFeedItem.Channel -> TubeSearchChannelHero(
                    item = item,
                    onOpenChannel = { onOpenChannel(item.channel) },
                    onOpenVideo = onOpenVideo,
                )
                is TubeFeedItem.Playlist -> TubePlaylistRow(item.playlist) {
                    onOpenPlaylist(item.playlist)
                }
                is TubeFeedItem.Shelf -> TubeSearchShelf(
                    shelf = item,
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPost = onOpenPost,
                    onHideNotice = onHideNotice,
                )
            }
        }
        if (paging) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MhTubeAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * One portrait reel card, shared by the Shorts grid and the inline
 * strip: 9:16 poster with large corners, an 8dp gap, the title in
 * two semibold lines, then the view count under it.
 */
@Composable
private fun TubeSearchShortCard(video: TubeVideo, onOpen: () -> Unit) {
    Column(Modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard),
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (video.title.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        video.viewCountText?.takeIf { it.isNotBlank() }?.let { views ->
            Text(
                text = views,
                color = MhTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The creator block search puts above the results for a channel-name
 * query, laid out as Flow lays its own out: a full-width card (8dp
 * margin and gap, 14dp padding, large corners), 56dp avatar 14dp
 * from the name, titleMedium name with a 15dp verified mark, one
 * bodySmall metadata line (handle, subscribers, videos), then the
 * wide Subscribe beside an outlined "Go to channel" — inline in a
 * 360dp column once the card is 640dp or wider, and the subscribed
 * control shrinks to bell + arrow so Go to channel takes the rest.
 * The creator's latest uploads stand inside the card under their
 * heading, 10dp apart. Flow tints the card from the avatar; we have
 * no artwork-tint helper yet, so the card stands on the card colour
 * (named gap).
 */
@Composable
private fun TubeSearchChannelHero(
    item: TubeFeedItem.Channel,
    onOpenChannel: () -> Unit,
    onOpenVideo: (TubeVideo) -> Unit,
) {
    val channel = item.channel
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard),
    ) {
        val actionsInline = maxWidth >= 640.dp
        val cardWidth = (maxWidth / if (maxWidth < 600.dp) 1.6f else 3.2f)
            .coerceIn(160.dp, 320.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpenChannel() }
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MhBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!channel.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = channel.thumbnailUrl,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (channel.name.isNotBlank()) {
                        Text(
                            text = channel.name.trim().first().uppercase(),
                            color = MhTextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = channel.name,
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (channel.isVerified) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = "Verified",
                                tint = MhTextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    val meta = listOfNotNull(
                        channel.handle,
                        channel.subscriberText,
                        channel.videoCountText,
                    ).joinToString(" \u2022 ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (actionsInline) {
                    TubeSearchHeroActions(
                        channel = channel,
                        onOpenChannel = onOpenChannel,
                        modifier = Modifier.width(360.dp),
                    )
                }
            }
            if (!actionsInline) {
                TubeSearchHeroActions(
                    channel = channel,
                    onOpenChannel = onOpenChannel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                )
            }
            if (item.latestVideos.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.latestTitle?.let { title ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onOpenChannel() }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = title,
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MhTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(item.latestVideos, key = { it.videoId }) { video ->
                            Box(Modifier.width(cardWidth)) {
                                TubeSearchGridCard(video) { onOpenVideo(video) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The hero's action row: wide Subscribe, then outlined Go to channel. */
@Composable
private fun TubeSearchHeroActions(
    channel: TubeChannel,
    onOpenChannel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val followed = channel.channelId in
        dev.sourovstore.moviehouse.data.TubeFollowStore.followedIds
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(if (followed) Modifier else Modifier.weight(1f)) {
            TubeSubscribeControl(channel.channelId, channel.name, wide = !followed)
        }
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(50))
                .border(1.dp, MhTextSecondary, RoundedCornerShape(50))
                .clickable { onOpenChannel() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Go to channel",
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One strip YouTube interleaves between search results, fenced by
 * dividers the way Flow fences its own: the Shorts strip draws its
 * own branded heading, the others take the answer's title
 * (titleMedium, 12dp in, 10dp up and down). A videos strip opens at
 * the count YouTube collapses it to, with Show more / Show less in
 * the middle; posts scroll sideways as fixed cards.
 */
@Composable
private fun TubeSearchShelf(
    shelf: TubeFeedItem.Shelf,
    onOpenVideo: (TubeVideo) -> Unit,
    onOpenChannel: (TubeChannel) -> Unit,
    onOpenPost: (String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        HorizontalDivider(color = MhCard)
        if (shelf.kind != TubeShelfKind.SHORTS) {
            shelf.title?.let { title ->
                Text(
                    text = title,
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        when (shelf.kind) {
            TubeShelfKind.SHORTS -> TubeSearchShortsStrip(shelf.videos, onOpenVideo)
            TubeShelfKind.VIDEOS -> {
                var expanded by rememberSaveable(shelf.id) { mutableStateOf(false) }
                val collapsed = shelf.collapsedItemCount ?: shelf.videos.size
                val shown = if (expanded) shelf.videos else shelf.videos.take(collapsed)
                shown.forEach { video ->
                    TubeVideoRow(
                        video,
                        onOpenChannel = onOpenChannel,
                        onHideNotice = onHideNotice,
                    ) { onOpenVideo(video) }
                }
                if (shelf.videos.size > collapsed) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(
                                text = if (expanded) "Show less" else "Show more",
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess
                                else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MhTextPrimary,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
            TubeShelfKind.POSTS -> LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shelf.posts, key = { it.id }) { post ->
                    TubeSearchPostCard(
                        post = post,
                        onClick = { onOpenPost(post.id) },
                        onAuthorClick = post.authorChannelId?.let { id ->
                            {
                                onOpenChannel(
                                    TubeChannel(id, post.authorName, post.authorAvatarUrl, null, null),
                                )
                            }
                        },
                    )
                }
            }
        }
        HorizontalDivider(color = MhCard)
    }
}

/** The inline Shorts strip: portrait cards side by side under its heading. */
@Composable
private fun TubeSearchShortsStrip(videos: List<TubeVideo>, onOpenVideo: (TubeVideo) -> Unit) {
    Column {
        Text(
            text = "Shorts",
            color = MhTextPrimary,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(videos, key = { it.videoId }) { video ->
                Box(Modifier.width(160.dp)) {
                    TubeSearchShortCard(video) { onOpenVideo(video) }
                }
            }
        }
    }
}

/**
 * One community post in the search strip, shaped as Flow shapes its
 * own: a 280dp outlined card, 12dp padding, author line (24dp
 * avatar, name, time), then the text beside a 72dp square preview.
 */
@Composable
private fun TubeSearchPostCard(
    post: TubeCommunityPost,
    onClick: () -> Unit,
    onAuthorClick: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .width(280.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MhCard, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = if (onAuthorClick != null) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAuthorClick() }
            } else {
                Modifier
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MhCard),
                contentAlignment = Alignment.Center,
            ) {
                if (!post.authorAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = post.authorAvatarUrl,
                        contentDescription = post.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Text(
                text = post.authorName,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (post.publishedTimeText.isNotBlank()) {
                Text(
                    text = post.publishedTimeText,
                    color = MhTextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = post.text,
                color = MhTextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val preview = when (val attachment = post.attachment) {
                is TubePostAttachment.Images -> attachment.urls.firstOrNull()
                is TubePostAttachment.SharedVideo ->
                    attachment.video.thumbnailUrl?.takeIf { it.isNotBlank() }
                is TubePostAttachment.SharedPlaylist ->
                    attachment.playlist.thumbnailUrl?.takeIf { it.isNotBlank() }
                else -> null
            }
            if (preview != null) {
                AsyncImage(
                    model = preview,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(72.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}

/** One video in the grid: picture with its length, title, channel and views. */
@Composable
internal fun TubeSearchGridCard(video: TubeVideo, onOpen: () -> Unit) {
    Column(Modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MhCard),
        ) {
            if (video.thumbnailUrl != null) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val badge = when {
                video.isLive -> "LIVE"
                video.isShort -> "Shorts"
                else -> video.durationText
            }
            if (!badge.isNullOrBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (video.isLive) MhTubeAccent else Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(badge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = rememberTubeDisplayTitle(video),
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
            video.channelName.takeIf { it.isNotBlank() },
            video.viewCountText,
            video.publishedText,
        ).joinToString(" \u00b7 ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * What a pasted link names, read the way Flow reads one: YouTube,
 * YouTube Music and the front-ends (Piped, Invidious) all name the
 * same things by the same paths, and a share message around the link
 * still finds it. Only shapes that name a video, short, channel,
 * playlist, album, community post or search are read; anything else
 * stays words, and a mix or an account list standing alone is
 * [Unsupported] rather than searched as text. A handle link, an old
 * /c/ or /user/ link and a bare custom name carry no channel id, so
 * they stand as a [ChannelLink] to be resolved before opening; a
 * reserved top-level page is never a channel.
 */
/** The queue a music watch link carries: its list, unless it is one of
 * the account's own (LL/WL/LM), which no visitor answer can read. */
internal fun tubeMusicLinkQueueId(playlistId: String?): String? =
    playlistId?.takeUnless { it in setOf("LL", "WL", "LM") }

/** The queue a plain watch link carries: its list, unless it is one of
 * the account's own (LL/WL/LM) or a mix YouTube builds around the video
 * (RD…, bar the RDCLAK radio lists), which play alone (Flow). */
/** Which of this phone's lists an account-list link names (Flow). */
internal enum class TubeAccountList { LIKED_VIDEOS, WATCH_LATER, LIKED_MUSIC }

internal fun tubeAccountListDestination(playlistId: String): TubeAccountList? =
    when (playlistId) {
        "LL" -> TubeAccountList.LIKED_VIDEOS
        "WL" -> TubeAccountList.WATCH_LATER
        "LM" -> TubeAccountList.LIKED_MUSIC
        else -> null
    }

internal fun tubeWatchLinkQueueId(playlistId: String?): String? =
    playlistId?.takeUnless {
        it in setOf("LL", "WL", "LM") ||
            (it.startsWith("RD") && !it.startsWith("RDCLAK"))
    }

/**
 * Opens a watch link's video with its playlist as the queue: the list
 * is read a page at a time (bounded, Flow's ten pages) until the linked
 * video stands in it, then the queue memory holds the rows read so far
 * plus the continuation, so the watch page pages on as the end nears.
 * A list that cannot be read, or never holds the video, opens it alone.
 */
private suspend fun openWatchLinkQueue(
    videoId: String,
    playlistId: String,
    open: (TubeVideo) -> Unit,
) {
    fun alone() {
        TubePlaylistQueueMemory.clear()
        open(
            TubeVideo(
                videoId = videoId, title = "", channelName = "",
                channelId = null, thumbnailUrl = null, durationText = null,
                viewCountText = null, publishedText = null, isShort = false,
            ),
        )
    }
    val first = TubeClient.playlist(playlistId) ?: return alone()
    var videos = first.videos.distinctBy { it.videoId }
    var continuation = first.continuation
    var pages = 1
    while (videos.none { it.videoId == videoId } &&
        continuation != null && pages < 10
    ) {
        val feed = TubeClient.playlistMore(continuation) ?: break
        pages++
        val have = videos.map { it.videoId }.toSet()
        videos = videos + feed.items.filterIsInstance<TubeFeedItem.Video>()
            .map { it.video }.filterNot { it.videoId in have }
            .distinctBy { it.videoId }
        continuation = feed.continuation
    }
    val row = videos.firstOrNull { it.videoId == videoId } ?: return alone()
    TubePlaylistQueueMemory.start(
        TubePlaylistQueue.start(first.playlist.title, videos),
        remotePlaylistId = playlistId,
        continuation = continuation,
    )
    open(row)
}

internal sealed interface TubeYouTubeLink {
    data class Video(
        val videoId: String,
        val isShort: Boolean,
        val isMusic: Boolean = false,
        val playlistId: String? = null,
    ) : TubeYouTubeLink

    data class Channel(val channelId: String, val isMusic: Boolean = false) :
        TubeYouTubeLink

    data class ChannelLink(val url: String, val words: String) : TubeYouTubeLink
    data class Playlist(val playlistId: String, val isMusic: Boolean = false) :
        TubeYouTubeLink

    data class Album(val browseId: String) : TubeYouTubeLink
    data class Post(val postId: String) : TubeYouTubeLink
    data class Search(val query: String) : TubeYouTubeLink
    data object Unsupported : TubeYouTubeLink

    companion object {
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
        private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]{2,}")
        private val ALBUM_ID = Regex("MPREb_[A-Za-z0-9_-]+")
        private val POST_ID = Regex("Ug[A-Za-z0-9_-]{8,}")
        private val HANDLE = Regex("@[\\p{L}\\p{N}._-]{3,}")
        private val NAME = Regex("[\\p{L}\\p{N}._-]+")
        private val URL_IN_TEXT = Regex("(?i)https?://\\S+")
        private val MUSIC_HOSTS = setOf("music.youtube.com", "m.music.youtube.com")
        private val VIDEO_PATHS = setOf("live", "embed", "v", "e")
        private val CHANNEL_TABS = setOf(
            "featured", "videos", "shorts", "streams", "playlists",
            "community", "posts", "about",
        )
        private val RESERVED = setOf(
            "watch", "playlist", "shorts", "channel", "browse", "c",
            "user", "results", "live", "embed", "v", "e", "about",
            "account", "ads", "attribution_link", "clip", "creators",
            "feed", "gaming", "hashtag", "howyoutubeworks", "iframe_api",
            "jobs", "kids", "live_chat", "logout", "music", "new",
            "oembed", "post", "premium", "redirect", "reporthistory",
            "s", "signin", "sitemap.xml", "robots.txt", "favicon.ico",
            "studio", "t", "upload", "trending",
        )
        // A mix cannot be browsed from a bare link here; it is named
        // unsupported, never searched. The account's own lists (LL/WL/LM)
        // open this phone's lists instead (Flow).

        fun parse(raw: String): TubeYouTubeLink? {
            val uri = firstUri(raw.trim()) ?: return null
            val host = uri.host?.lowercase() ?: return null
            val seg = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            val query = queryOf(uri)
            fun under(domain: String) = host == domain || host.endsWith(".$domain")
            return when {
                under("youtu.be") ->
                    seg.firstOrNull()?.takeIf { VIDEO_ID.matches(it) }
                        ?.let { Video(it, isShort = false) }
                under("youtube.com") || under("youtube-nocookie.com") -> {
                    val isMusic = host in MUSIC_HOSTS
                    pathLink(seg, query, isMusic)
                        ?: customName(seg).takeUnless { isMusic }
                }
                under("piped.video") || under("yewtu.be") ->
                    pathLink(seg, query, isMusic = false)
                else -> null
            }
        }

        private fun firstUri(text: String): java.net.URI? {
            val found = URL_IN_TEXT.find(text)?.value
                ?.trimEnd { it in ".,;:!?)]}>\"'" }
            val candidate = found
                ?: text.takeIf { it.isNotEmpty() && it.none { c -> c.isWhitespace() } }
                    ?.let { "https://$it" }
                ?: return null
            return runCatching { java.net.URI(candidate) }.getOrNull()
        }

        private fun queryOf(uri: java.net.URI): Map<String, String> =
            uri.rawQuery.orEmpty().split('&').mapNotNull { pair ->
                val key = pair.substringBefore('=')
                if (key.isEmpty()) {
                    null
                } else {
                    val value = pair.substringAfter('=', "")
                    key to runCatching {
                        java.net.URLDecoder.decode(value, "UTF-8")
                    }.getOrDefault(value)
                }
            }.toMap()

        private fun pathLink(
            seg: List<String>,
            query: Map<String, String>,
            isMusic: Boolean,
        ): TubeYouTubeLink? {
            val first = seg.firstOrNull() ?: return null
            val second = seg.getOrNull(1)
            return when {
                first == "watch" -> {
                    val list = query["list"]?.takeIf { PLAYLIST_ID.matches(it) }
                    query["v"]?.takeIf { VIDEO_ID.matches(it) }
                        ?.let { Video(it, isShort = false, isMusic, list) }
                        ?: list?.let { playlist(it, isMusic) }
                }
                first == "playlist" -> query["list"]?.let { playlist(it, isMusic) }
                first == "shorts" ->
                    second?.takeIf { VIDEO_ID.matches(it) }
                        ?.let { Video(it, isShort = true) }
                first in VIDEO_PATHS ->
                    second?.takeIf { VIDEO_ID.matches(it) }
                        ?.let { Video(it, isShort = false, isMusic) }
                first == "channel" ->
                    second?.takeIf { CHANNEL_ID.matches(it) }
                        ?.let { Channel(it, isMusic) }
                first == "browse" -> second?.let { browse(it, isMusic) }
                (first == "c" || first == "user") &&
                    second?.let { NAME.matches(it) } == true ->
                    ChannelLink("https://www.youtube.com/$first/$second", second)
                first.startsWith("@") ->
                    first.takeIf { HANDLE.matches(it) }?.let {
                        ChannelLink("https://www.youtube.com/$it", it)
                    }
                first == "post" ->
                    second?.takeIf { POST_ID.matches(it) }?.let { Post(it) }
                first == "results" ->
                    query["search_query"]?.trim()?.takeIf { it.isNotEmpty() }
                        ?.let { Search(it) }
                else -> null
            }
        }

        /** What a browse id opens: an album, a channel or a playlist. */
        private fun browse(browseId: String, isMusic: Boolean): TubeYouTubeLink? =
            when {
                ALBUM_ID.matches(browseId) -> Album(browseId)
                CHANNEL_ID.matches(browseId) -> Channel(browseId, isMusic)
                browseId.startsWith("VL") ->
                    playlist(browseId.removePrefix("VL"), isMusic)
                else -> null
            }

        private fun playlist(id: String, isMusic: Boolean): TubeYouTubeLink? {
            if (!PLAYLIST_ID.matches(id)) return null
            val mix = id.startsWith("RD") && !id.startsWith("RDCLAK")
            if (mix) return Unsupported
            // An album playlist is music wherever it is linked from.
            return Playlist(id, isMusic || id.startsWith("OLAK5uy_"))
        }

        /** A bare custom name, optionally on one of its channel tabs. */
        private fun customName(seg: List<String>): TubeYouTubeLink? {
            val name = seg.firstOrNull() ?: return null
            if (seg.size > 2 || (seg.size == 2 && seg[1] !in CHANNEL_TABS)) {
                return null
            }
            if (name.lowercase() in RESERVED || !NAME.matches(name)) return null
            return ChannelLink("https://www.youtube.com/$name", name)
        }
    }
}

/**
 * What the search page keeps across a close or a rotation — the same
 * screen-level-memory shape as the Home feed, because this app has no DI
 * graph and there is one search page.
 */
/**
 * The spelling-correction row over the results, as Flow lays it out:
 * "Showing results for" with the corrected words in italics and a
 * "Search instead for" button for the typed words, or one "Did you
 * mean" button offering the corrected words as a new search.
 */
@Composable
private fun TubeSearchCorrectionRow(
    correction: TubeSearchCorrection,
    onSearchExactly: (String) -> Unit,
    onSearchCorrected: (String) -> Unit,
) {
    fun templated(template: String) = buildAnnotatedString {
        val at = template.indexOf("%1\$s")
        if (at < 0) {
            append(template)
            return@buildAnnotatedString
        }
        append(template.substring(0, at))
        correction.runs.forEach { run ->
            if (run.changed) {
                withStyle(
                    SpanStyle(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium),
                ) { append(run.text) }
            } else {
                append(run.text)
            }
        }
        append(template.substring(at + 4))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        when (correction.kind) {
            TubeSearchCorrection.Kind.SHOWING -> {
                Text(
                    text = templated("Showing results for %1\$s"),
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                correction.originalQuery?.let { original ->
                    TextButton(onClick = { onSearchExactly(original) }) {
                        Text(
                            "Search instead for $original",
                            color = MhTubeAccent,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            TubeSearchCorrection.Kind.DID_YOU_MEAN -> {
                TextButton(onClick = { onSearchCorrected(correction.correctedQuery) }) {
                    Text(
                        text = templated("Did you mean %1\$s"),
                        color = MhTubeAccent,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

internal object TubeSearchMemory {
    /**
     * A search asked for from elsewhere (a description hashtag,
     * Flow's openSearch): the shell opens Search and the page runs
     * these words once, then clears them.
     */
    var pendingQuery by mutableStateOf<String?>(null)

    var query: String = ""
        private set
    var items: List<TubeFeedItem> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var filters: TubeSearchFilters = TubeSearchFilters.DEFAULT
        private set
    var correction: TubeSearchCorrection? = null
        private set
    var exactQuery: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        query: String,
        items: List<TubeFeedItem>,
        continuation: String?,
        failed: Boolean,
        filters: TubeSearchFilters = TubeSearchFilters.DEFAULT,
        correction: TubeSearchCorrection? = null,
        exactQuery: Boolean = false,
    ) {
        this.query = query
        this.items = items
        this.continuation = continuation
        this.failed = failed
        this.filters = filters
        this.correction = correction
        this.exactQuery = exactQuery
    }

    private var epoch: Int = -1

    /**
     * A language/country switch drops the held results, keeping the
     * words and filters. True when it dropped a finished search, so
     * the screen asks again in the new language at once.
     */
    fun clearIfStale(currentEpoch: Int): Boolean {
        if (epoch == currentEpoch) return false
        epoch = currentEpoch
        val hadSearch = query.length >= 2 && (items.isNotEmpty() || failed)
        items = emptyList()
        continuation = null
        failed = false
        correction = null
        scrollIndex = 0
        scrollOffset = 0
        return hadSearch
    }
}

/**
 * Whether Android's Data Saver is holding this app's background use back
 * on the current network (metered link, restriction enabled) — Flow's
 * test for dropping suggestion pictures. Unreadable means off, so a
 * picture is never dropped by mistake.
 */
private fun tubeDataSaverOn(context: Context): Boolean = try {
    val manager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    manager != null && manager.isActiveNetworkMetered &&
        manager.restrictBackgroundStatus ==
        ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
} catch (_: Exception) {
    false
}
