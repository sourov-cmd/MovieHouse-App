package dev.sourovstore.moviehouse.ui.music

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * The music section's own search.
 *
 * Separate from the app's search, as the owner asked — a music query answers with music and
 * nothing else. It is their library and their search endpoint, and since 1.2.4 it is asked
 * *as a music search*: their `tabId` takes their own tab NAME, and `"Music"` answers twenty
 * songs a page where the numeric id we used to send answered nothing at all. That was the
 * owner's *"Music এরটাতো সার্চ অনুযায়ী কাজই করে না"* (2026-09-16). Their suggestions are
 * offered while typing here too. See [MovieBoxClient.musicSearch].
 *
 * A row here is a line with a running time, like everywhere else in this section, and it
 * opens the ordinary title page so the player, the download and the audio menu are the
 * same ones the rest of the app uses.
 */
@Composable
internal fun MusicSearch(
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Card>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf("") }
    var hints by remember { mutableStateOf<List<String>>(emptyList()) }
    var hintsOpen by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // Their own suggestion words, 180 ms after the last keystroke.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { hints = emptyList(); return@LaunchedEffect }
        delay(180)
        val got = runCatching { MovieBoxClient.searchSuggest(q, 6) }.getOrNull().orEmpty()
        if (query.trim() == q) hints = got
    }

    // Typing is not a search. The query settles first, so a three-page walk is not started
    // over on every keystroke.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList(); asked = ""; return@LaunchedEffect
        }
        delay(350)
        if (q == asked) return@LaunchedEffect
        searching = true
        val hits = runCatching { MovieBoxClient.musicSearch(q) }.getOrNull().orEmpty()
        results = MovieBoxCards.cards(hits, emptySet(), false, MovieBoxCards.EXTRAS)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        asked = q
        searching = false
    }

    BackHandler(enabled = true) { onClose() }
    Box(Modifier.fillMaxSize().background(MhBlack)) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(topInset + 10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp))
                        .background(MhCard).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconSearch(size = 18.dp)
                        Spacer(Modifier.width(9.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text("Songs, artists, albums", color = MhTextSecondary, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it; hintsOpen = true },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    color = Color.White, fontSize = 14.sp,
                                ),
                                cursorBrush = SolidColor(MhRed),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { asked = "" }),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "Cancel",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onClose() }.padding(8.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            val showHints = if (hintsOpen && query.isNotBlank()) {
                hints.filter { it.trim().lowercase() != query.trim().lowercase() }.take(5)
            } else emptyList()
            for (word in showHints) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable { query = word; hintsOpen = false }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSearch(size = 15.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(word, color = Color.White, fontSize = 13.sp, maxLines = 1)
                }
            }
            when {
                searching && results.isEmpty() ->
                    Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                        CircularProgressIndicator(color = MhRed)
                    }
                results.isEmpty() && asked.isNotEmpty() ->
                    Text(
                        "Nothing in the music library for \"$asked\".",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                    )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(results, key = { it.id }) { c ->
                        SongRow(null, c) { picked -> hintsOpen = false; onOpen(picked) }
                    }
                    item { Spacer(Modifier.height(bottomInset + 96.dp)) }
                }
            }
        }
    }
}
