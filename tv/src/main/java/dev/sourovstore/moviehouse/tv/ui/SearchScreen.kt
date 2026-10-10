package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.height
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.LocalContentColor
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

private const val SCREEN = "search"

/** Kept across opening a result and coming back. */
private object SearchMemory {
    var query = ""
    var results: List<Card> = emptyList()
    var top: List<Card> = emptyList()
}

/**
 * The on-screen keyboard's rules, kept apart from the UI so they are unit-tested.
 * Letters a-z then digits, six across (the layout Netflix / YouTube TV use), lower case
 * because catalogue search ignores case.
 */
internal object SearchKeys {
    const val MAX = 80
    const val COLUMNS = 6
    val LETTERS: List<Char> = ('a'..'z') + ('1'..'9') + '0'
    fun type(q: String, ch: Char): String = (q + ch).take(MAX)
    /** One space between words; never a leading or doubled space. */
    fun space(q: String): String = if (q.isEmpty() || q.endsWith(' ')) q else (q + ' ').take(MAX)
    fun delete(q: String): String = q.dropLast(1)
    /** A key from a real keyboard or the remote's number pad: what it types, or null. */
    fun charOf(unicode: Int): Char? {
        if (unicode <= 0) return null
        val c = unicode.toChar()
        return when {
            c == ' ' -> ' '
            c.isLetterOrDigit() -> c.lowercaseChar()
            c in "-'&.:" -> c
            else -> null
        }
    }
    private val EXPLICIT = listOf("sex", "xxx", "porn", "nude", "naked", "hentai", "erotic", "nsfw", "18+", "boob", "ullu")
    /**
     * Their suggestion words are not rated. On a family TV a phrase like "xxx …" never shows
     * unless this TV has opted in to adult titles (Settings.adultOnHome: Family Mode off,
     * consent given, age confirmed) — the same gate the adult shelves use.
     */
    fun explicit(s: String): Boolean { val l = s.lowercase(); return EXPLICIT.any { it in l } }
    /** How many suggestions the chip row shows (v1.2.1: all that are asked for, not three). */
    const val SUGGESTIONS = 8
    /** Letters and digits only, lower case: "Spider-Man: Brand New Day" == "spider-man brand new day". */
    fun same(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
    /**
     * Their list often repeats one title in other spellings; each title shows once, in the
     * properly written form when there is one (the variant with capitals), in their order.
     */
    fun suggestionsFor(all: List<String>, typed: String, adultOk: Boolean): List<String> {
        val t = same(typed)
        val groups = LinkedHashMap<String, String>()
        for (raw in all) {
            val s = raw.trim()
            val k = same(s)
            if (k.isEmpty() || k == t || (!adultOk && explicit(s))) continue
            val had = groups[k]
            if (had == null || (had.none { it.isUpperCase() } && s.any { it.isUpperCase() })) groups[k] = s
        }
        return groups.values.take(SUGGESTIONS)
    }
    /** The box shows the end of a long query, the way a TV search box scrolls. */
    fun shown(q: String, room: Int = 24): String = if (q.length <= room) q else "\u2026" + q.takeLast(room - 1)
}

/**
 * SEARCH, BUILT FOR THE REMOTE (v1.2, 2026-10-02)
 * --------------------------------------------------------------------------------------
 * The big TV apps never send a remote to the phone-style system keyboard: it covers half the
 * screen and takes over the D-pad. Here the keyboard is part of the page — letters and digits
 * six across, then Space / Delete / Clear, then Voice (when the TV has voice input) and
 * Keyboard (the system keyboard, for Bangla and other scripts). Results update as you type;
 * Right goes from the keys to the posters, Left comes back to the same key. A real keyboard
 * or the remote's number keys type straight in.
 */
@Composable
fun SearchScreen(onOpen: (Card) -> Unit) {
    var query by remember { mutableStateOf(SearchMemory.query) }
    var results by remember { mutableStateOf(SearchMemory.results) }
    /** MovieHouse Library hits (see Lib): drawn after the MovieBox posters with their own badge, never merged. */
    var libResults by remember { mutableStateOf<List<Card>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(0) }
    var instant by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var inside by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    var top by remember { mutableStateOf(SearchMemory.top) }
    val fieldFr = remember { FocusRequester() }
    val firstKey = remember { FocusRequester() }
    val sysKey = remember { FocusRequester() }
    val firstPoster = remember { FocusRequester() }
    // A suggestion was chosen: when its results come in, the remote goes to the first poster
    // (the chosen chip itself disappears from the new suggestions, so focus must not stay on it).
    var toResults by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a film, series or song")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    // Shown only where the TV really has voice input (Google TV, most Android TV boxes);
    // plain AOSP boxes without a recogniser get no dead button.
    val canVoice = remember { runCatching { voiceIntent.resolveActivity(ctx.packageManager) != null }.getOrDefault(false) }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (said.isNotEmpty()) { query = said.take(SearchKeys.MAX); instant = true; now++ }
    }
    fun set(q: String, now0: Boolean = false) { query = q; if (now0) { instant = true; now++ } }

    LaunchedEffect(Unit) {
        if (top.isEmpty()) {
            val hits = runCatching { MovieBoxClient.topSearched() }.getOrNull().orEmpty()
            top = MovieBoxCards.cards(hits, collapseEditions = true).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            SearchMemory.top = top
        }
    }
    // Typing pauses for 600 ms before a search goes out: one request per word, not per letter.
    // Search / a suggestion / voice skip the pause ([now] changes).
    // Their search answers at most 20 a page (MovieBoxMobile.PER_PAGE_MAX — more is refused
    // with HTTP 400 LIMIT_EXCEED, which is why asking for 30 once showed "Nothing found"),
    // so the first page shows at once and the second is added behind it.
    LaunchedEffect(query, now) {
        SearchMemory.query = query
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); libResults = emptyList(); suggestions = emptyList(); failed = false; loading = false; toResults = false; return@LaunchedEffect }
        if (!instant) delay(600)
        instant = false
        loading = true; failed = false
        val libJob = async {
            if (!dev.sourovstore.moviehouse.data.Sources.library) emptyList()
            else runCatching { dev.sourovstore.moviehouse.data.Api.libSearch(q) }.getOrNull()?.results.orEmpty()
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        }
        // Kept aside until the results are in: the chip row (and the chip the remote may be on)
        // stays as it was while "Searching…" shows, then both change together.
        val nextSuggestions = SearchKeys.suggestionsFor(
            runCatching { MovieBoxClient.searchSuggest(q, SearchKeys.SUGGESTIONS) }.getOrNull().orEmpty(), q, Settings.adultOnHome(),
        )
        val first = runCatching { MovieBoxClient.catalogueSearch(q, MovieBoxMobile.PER_PAGE_MAX, "All", 1) }
        failed = first.isFailure
        var got = MovieBoxCards.cards(first.getOrNull().orEmpty(), collapseEditions = false)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            // Playable first, their order otherwise kept (owner, 2026-10-08): a row with no file
            // ("Coming soon") must never sit above the same title's edition that plays.
            .sortedBy { if (it.comingSoon) 1 else 0 }
        results = got; SearchMemory.results = got
        libResults = runCatching { libJob.await() }.getOrNull().orEmpty()
        loading = false
        if (toResults) {
            toResults = false
            if (got.isNotEmpty()) firstPoster.focusSoon() else firstKey.focusSoon()
        }
        suggestions = nextSuggestions
        if (got.size >= MovieBoxMobile.PER_PAGE_MAX / 2) {
            val second = runCatching { MovieBoxClient.catalogueSearch(q, MovieBoxMobile.PER_PAGE_MAX, "All", 2) }.getOrNull().orEmpty()
            val have = got.map { cardKey(it) }.toSet()
            val more = MovieBoxCards.cards(second, collapseEditions = false)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) && cardKey(it) !in have }
            if (more.isNotEmpty() && query.trim() == q) { got = (got + more).sortedBy { if (it.comingSoon) 1 else 0 }; results = got; SearchMemory.results = got }
        }
    }
    // Keyboard key: the system keyboard comes up in the box; Search / Up / Down bring the
    // remote back to the on-screen keys.
    LaunchedEffect(editing) {
        if (editing) { if (fieldFr.focusSoon()) keyboard?.show() else editing = false }
    }
    fun leaveField() { keyboard?.hide(); runCatching { sysKey.requestFocus() }; editing = false }

    val shown = if (query.trim().length >= 2) results + libResults else top
    val key = 38.dp
    val gap = 5.dp
    Row(
        Modifier.fillMaxSize().background(Mh.Bg)
            .onFocusChanged { inside = it.hasFocus }
            // A real keyboard, or the remote's number keys, types straight in from anywhere on
            // the page (not while the system keyboard owns the box — it types there itself).
            .onPreviewKeyEvent {
                if (editing || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (it.key == Key.Backspace) { set(SearchKeys.delete(query)); return@onPreviewKeyEvent true }
                val ch = SearchKeys.charOf(it.nativeKeyEvent.unicodeChar) ?: return@onPreviewKeyEvent false
                set(if (ch == ' ') SearchKeys.space(query) else SearchKeys.type(query, ch)); true
            },
    ) {
        Column(
            Modifier.width(key * SearchKeys.COLUMNS + gap * (SearchKeys.COLUMNS - 1) + 48.dp).fillMaxHeight()
                .padding(start = 32.dp, top = 24.dp, end = 16.dp),
        ) {
            // The search box: shows what is typed; focusable only after Keyboard is pressed.
            BasicTextField(
                value = query,
                onValueChange = { set(it.take(SearchKeys.MAX)) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontFamily = Inter),
                cursorBrush = SolidColor(Mh.Red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { instant = true; now++; leaveField() }),
                modifier = Modifier.fillMaxWidth()
                    .focusProperties { canFocus = editing }
                    .focusRequester(fieldFr)
                    .onFocusChanged { if (!it.isFocused && editing) editing = false }
                    .onPreviewKeyEvent {
                        if (it.type == KeyEventType.KeyDown && (it.key == Key.DirectionDown || it.key == Key.DirectionUp)) {
                            leaveField(); true
                        } else false
                    },
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth().height(44.dp)
                            .background(if (editing) Color(0x40FFFFFF) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.tv.material3.Icon(TvIcons.NavSearch, null, tint = Mh.TextSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (editing) inner()
                            else if (query.isEmpty()) Text("Movies, series, music", style = MaterialTheme.typography.titleMedium, color = Mh.TextDim, maxLines = 1)
                            // A query wider than the box shows its end (where the typing is), the
                            // way TV search boxes scroll; a short one starts at the left.
                            else Row(
                                Modifier.clipToBounds()
                                    .wrapContentWidth(Alignment.End, unbounded = true),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(SearchKeys.shown(query), style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, softWrap = false)
                                Box(Modifier.padding(start = 2.dp).width(2.dp).height(20.dp).background(Mh.Red))
                            }
                        }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.focusRestorer().focusGroup(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                SearchKeys.LETTERS.chunked(SearchKeys.COLUMNS).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEachIndexed { c, ch ->
                            KeyCap(
                                width = key, height = key,
                                modifier = if (r == 0 && c == 0) Modifier.focusRequester(firstKey) else Modifier,
                                onClick = { set(SearchKeys.type(query, ch)) },
                            ) { Text(ch.toString(), style = MaterialTheme.typography.titleMedium, color = LocalContentColor.current) }
                        }
                    }
                }
                val span3 = key * 3 + gap * 2
                val span2 = key * 2 + gap
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    KeyCap(span2, key, onClick = { set(SearchKeys.space(query)) }) { KeyLabel("Space") }
                    KeyCap(span2, key, onClick = { set(SearchKeys.delete(query)) }, label = "Delete") {
                        androidx.tv.material3.Icon(TvIcons.Backspace, "Delete", modifier = Modifier.size(22.dp), tint = LocalContentColor.current)
                    }
                    KeyCap(span2, key, onClick = { set("") }) { KeyLabel("Clear") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    if (canVoice) {
                        KeyCap(span3, key, onClick = { runCatching { voice.launch(voiceIntent) } }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.tv.material3.Icon(TvIcons.Mic, null, modifier = Modifier.size(20.dp), tint = LocalContentColor.current)
                                Spacer(Modifier.width(6.dp)); KeyLabel("Voice")
                            }
                        }
                    }
                    KeyCap(
                        if (canVoice) span3 else key * 6 + gap * 5, key,
                        modifier = Modifier.focusRequester(sysKey),
                        onClick = { editing = true },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.tv.material3.Icon(TvIcons.Keyboard, null, modifier = Modifier.size(20.dp), tint = LocalContentColor.current)
                            Spacer(Modifier.width(6.dp)); KeyLabel("Keyboard")
                        }
                    }
                }
            }
        }
        // Suggestions sit in one row above the results (the Google TV / Prime Video layout): all
        // of them fit, long names are never cut, and nothing competes with the keyboard for room
        // on TVs with a large font. Right from the top keys, or Up from the first posters, lands here.
        val chips = query.trim().length >= 2 && suggestions.isNotEmpty()
        PosterGrid(
            shown, SCREEN, modifier = Modifier.weight(1f), start = 12.dp, end = 28.dp,
            headerHeight = if (chips) 120.dp else 64.dp, columns = 5,
            autoFocusFirst = false, firstFocus = firstPoster,
            header = {
              Column {
                Text(
                    when {
                        query.trim().length < 2 -> "Popular searches"
                        loading -> "Searching\u2026"
                        results.isEmpty() && libResults.isEmpty() && failed -> "Search is not answering right now. Check the connection and try again."
                        results.isEmpty() && libResults.isEmpty() -> "Nothing found for \u201c${query.trim()}\u201d"
                        libResults.isNotEmpty() -> "Results for \u201c${query.trim()}\u201d \u00b7 ${libResults.size} in MovieHouse Library"
                        else -> "Results for \u201c${query.trim()}\u201d"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 32.dp),
                )
                if (chips) {
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().focusRestorer().focusGroup(),
                    ) {
                        items(suggestions, key = { it }) { sug ->
                            SuggestionChip(sug) { toResults = true; set(sug, now0 = true) }
                        }
                    }
                }
              }
            },
            badgeOf = { if (it.source == "lib") "Library" else null },
            onClick = onOpen,
        )
    }
    // First visit: focus on "a", the way TV search opens. Coming back from a result: that
    // poster takes focus again (FocusMemory); if it is no longer there, "a" does.
    LaunchedEffect(Unit) {
        // The memory is armed only for this moment: left armed, a remembered poster would
        // grab focus later, whenever it reappeared in the results (seen in the lab after Clear).
        if (FocusMemory.lastOf(SCREEN) == null) { FocusMemory.disarm(SCREEN); firstKey.focusSoon() }
        else {
            FocusMemory.arm(SCREEN)
            delay(900)
            FocusMemory.disarm(SCREEN)
            if (!inside) firstKey.focusSoon()
        }
    }
}

@Composable
private fun KeyLabel(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, color = LocalContentColor.current, maxLines = 1)

/** One key of the on-screen keyboard: dim at rest, white when the remote is on it. */
@Composable
private fun KeyCap(
    width: Dp, height: Dp,
    modifier: Modifier = Modifier,
    label: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color(0x1AFFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            pressedContainerColor = Color(0xFFDDDDDD), pressedContentColor = Color.Black,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        modifier = modifier.width(width).height(height)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** One suggestion: a pill with a search mark, white when the remote is on it. */
@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color(0x1FFFFFFF), contentColor = Mh.TextSecondary,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            pressedContainerColor = Color(0xFFDDDDDD), pressedContentColor = Color.Black,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        // At least 36 dp, taller when the TV's font is large: the name is never clipped.
        modifier = Modifier.heightIn(min = 36.dp),
    ) {
        Row(
            Modifier.heightIn(min = 36.dp).padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.tv.material3.Icon(TvIcons.NavSearch, null, modifier = Modifier.size(16.dp), tint = LocalContentColor.current)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, color = LocalContentColor.current)
        }
    }
}
