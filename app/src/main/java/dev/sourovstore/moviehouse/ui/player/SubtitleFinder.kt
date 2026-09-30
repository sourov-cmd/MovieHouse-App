package dev.sourovstore.moviehouse.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.MbRegion
import dev.sourovstore.moviehouse.data.OpenSubs
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconCheck
import dev.sourovstore.moviehouse.ui.common.IconDownload
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MbAccent
import dev.sourovstore.moviehouse.ui.theme.MbChipOff
import dev.sourovstore.moviehouse.ui.theme.MbSelected
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * Finding and keeping a caption file — the panel the reference app calls “Download
 * Subtitle”, in our own colours.
 *
 * Reported by the owner on 2026-09-18: their app can download a subtitle and ours could
 * not. Their panel is a name search over a caption database with a language filter, a row
 * per file and an arrow that saves it; the results are matched on the NAME they searched,
 * which is why their own screenshot of `Lenin [Hindi]` lists “Good Bye_ Lenin. (2003)”.
 *
 * Ours works the same way but searches our library first, so the film that is asked for is
 * the film whose captions come back, and every row can be either played at once or saved
 * onto the phone as a .srt file (see `SubtitleSaver`).
 */

/**
 * Caption files for a name the viewer typed.
 *
 * Their panel searches a caption database by name, which is why a search for
 * `Lenin [Hindi]` can answer with `Good Bye Lenin (2003)`. Ours searches our own library
 * first and then asks for that title's captions, so the film that was asked for is the film
 * whose captions come back — the same feature, without the wrong film in the list.
 *
 * Up to three matches are asked, because a name often matches a film and its series.
 */
suspend fun findSubtitlesByName(query: String, season: Int?, episode: Int?): List<SubtitleTrack> {
    val hits = runCatching { Api.search(query) }.getOrNull()?.results.orEmpty()
    val out = mutableListOf<SubtitleTrack>()
    for (card in hits.take(3)) {
        if (card.id <= 0) continue
        val list = runCatching {
            Api.subtitles(card.type, card.id, season, episode)
        }.getOrNull() ?: continue
        out += list.subtitles
        if (out.size >= 24) break
    }
    return out.distinctBy { it.url }
}

/** The search this panel starts with: the title, without the edition tag or the year. */
fun subtitleQueryFor(title: String): String {
    var t = title.trim()
    t = t.replace(Regex("\\s*[\\[(][^\\])]*[\\])]\\s*$"), " ")
    t = t.replace(Regex("\\s*[-–|]\\s*(Season|Series)\\s*\\d+.*$", RegexOption.IGNORE_CASE), " ")
    return t.replace(Regex("\\s{2,}"), " ").trim().ifBlank { title.trim() }
}

/**
 * One display name for a caption's language.
 *
 * The resolvers do not agree with themselves: measured against our own gateway on
 * 2026-09-18, a single episode of one series came back with `Arabic` AND `arabic`,
 * `english`, `bengali`, `french`. Left alone, that draws two chips for one language and a
 * lower-case row in the middle of the list. A two-letter code is answered with its real
 * name, so `bn` reads as Bengali rather than as “Bn”.
 */
fun subtitleLanguageName(raw: String): String {
    val t = raw.trim()
    if (t.isBlank()) return "Unknown"
    if (t.length <= 3 || (t.length > 2 && (t[2] == '-' || t[2] == '_'))) {
        val named = MbRegion.languageName(langBase(t))
        if (named.isNotBlank()) return named
    }
    return t.split(" ").filter { it.isNotBlank() }.joinToString(" ") { w ->
        w.lowercase().replaceFirstChar { c -> c.uppercase() }
    }
}

/**
 * The languages present in [list], commonest first, as the chips over the results.
 *
 * Counted rather than sorted alphabetically: a title with twenty English files and one
 * Bengali one should show English first, which is also the order their panel uses. Names
 * are normalised first ([subtitleLanguageName]), so one language is one chip.
 */
fun subtitleLanguages(list: List<SubtitleTrack>): List<String> =
    list.map { subtitleLanguageName(it.language) }
        .filter { it.isNotBlank() && it != "Unknown" }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }

/** Whether a row belongs under the chosen chip. An empty [language] means every row. */
fun subtitleMatchesLanguage(track: SubtitleTrack, language: String): Boolean {
    if (language.isBlank()) return true
    val a = track.language.trim()
    return a.equals(language.trim(), true) || langBase(a) == langBase(language)
}

/** The line under a caption's name: its language, and whether it is a hearing-impaired file. */
fun subtitleRowNote(track: SubtitleTrack): String {
    val lang = subtitleLanguageName(track.language)
    return if (track.hearingImpaired) "$lang  ·  SDH" else lang
}

/** What one row in the results list needs to draw itself. */
data class SubtitleRow(
    val track: SubtitleTrack,
    /** This row's file is the caption showing on the picture right now. */
    val playing: Boolean,
    /** Downloaded already (this visit or an earlier one): a tick instead of the arrow. */
    val done: Boolean,
    /** Being downloaded at this moment: a spinner instead of the arrow. */
    val loading: Boolean,
)

/**
 * The "Download subtitle" page of the subtitle sheet, laid out as theirs is (owner's
 * screen recording, 2026-09-30): the title in a search box with a Search button, a row of
 * language chips in their own scripts, and a list of subtitle FILE NAMES, each with a
 * download arrow. A tap downloads that file, switches it on and ticks it; it stays in the
 * title's subtitle list afterwards. There is no second "save to phone" arrow any more —
 * their panel has none, and a file that is switched on is already kept (SubtitlePicks).
 */
@Composable
internal fun SubtitleFinderPanel(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    searching: Boolean,
    langs: List<OpenSubs.Lang>,
    lang: String,
    onLang: (OpenSubs.Lang) -> Unit,
    rows: List<SubtitleRow>,
    note: String?,
    onRow: (SubtitleRow) -> Unit,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable { onBack() },
            contentAlignment = Alignment.Center,
        ) { IconBack(18.dp, Color.White) }
        Text(
            "Download subtitle",
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp),
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSearch(15.dp, MhTextDim)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(10.dp)).background(MhRed).clickable { onSearch() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (searching) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            else Text("Search", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        items(langs.size) { i ->
            val l = langs[i]
            val on = l.code == lang
            Text(
                l.label,
                color = if (on) Color.Black else Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.10f))
                    .clickable { onLang(l) }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }

    if (rows.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
            if (searching) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            else Text("No subtitle found for this search", color = MhTextSecondary, fontSize = 12.sp)
        }
    }

    LazyColumn(Modifier.heightIn(max = 280.dp).padding(top = 8.dp)) {
        items(rows.size) { i ->
            val row = rows[i]
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                    .then(if (row.playing) Modifier.background(MbSelected) else Modifier.background(Color.White.copy(alpha = 0.06f)))
                    .clickable(enabled = !row.loading) { onRow(row) }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    row.track.label.ifBlank { row.track.language }.take(90),
                    color = if (row.playing) Color.White else Color.White.copy(alpha = 0.88f),
                    fontWeight = if (row.playing) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 13.sp, maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    when {
                        row.loading -> CircularProgressIndicator(
                            color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(15.dp)
                        )
                        row.done || row.playing -> IconCheck(17.dp, Color(0xFF3DDC84))
                        else -> IconDownload(17.dp, Color.White.copy(alpha = 0.9f))
                    }
                }
            }
        }
    }

    note?.let {
        Text(it, color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
