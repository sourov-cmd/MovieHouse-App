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

/**
 * ONE ROW PER LANGUAGE, IN THAT LANGUAGE'S OWN WRITING
 * =============================================================================
 * THE OWNER, 2026-09-24: *“Moviebox এ যা যা আছে ওই অনুযায়ী না করলেতো কাজ করবে না”*, about the
 * subtitle list among the rest.
 *
 * His recording of 2026-09-25 shows both lists side by side. The reference app: one row per
 * language, written the way that language writes itself — `English`, `العربية`, `বাংলা`,
 * `Français`, `Português`, `Русский`, `中文` — with a download arrow on each. This app: one row
 * per FILE, doubled and tripled (`English · English` twice, `Czech · Czech` twice, `Norwegian`
 * twice), because the gateway answers with every file it can find. Measured the same day for
 * Fight Club: 40 files across 15 languages, twelve of them Czech.
 *
 * So the list a viewer chooses from is languages, and the files stay where files belong — behind
 * “Download subtitle”, which is where the reference app keeps them too. The name is not invented:
 * it is the language's own display name for itself, from the JDK's own CLDR data.
 */
data class SubtitleLanguageRow(
    /** The language in its own writing: `বাংলা`, `العربية`, `English`. */
    val name: String,
    /** Which caption in the list this row plays — the first file of that language. */
    val index: Int,
    /** How many files of this language there are, for the finder behind the list. */
    val files: Int,
)

/** A language's own name for itself, falling back to [subtitleLanguageName]. */
fun subtitleLanguageNative(raw: String): String {
    val plain = subtitleLanguageName(raw)
    val base = langBase(raw.trim())
    if (base.isBlank()) return plain
    val native = runCatching {
        val l = java.util.Locale.forLanguageTag(base)
        l.getDisplayLanguage(l)
    }.getOrNull()?.trim().orEmpty()
    // An unknown tag makes the JDK echo the tag back; that is not a name.
    if (native.isBlank() || native.equals(base, true)) return plain
    return native.replaceFirstChar { if (it.isLowerCase()) it.titlecaseChar() else it }
}

/**
 * The caption list as the viewer picks from it: one row per language, commonest first, each
 * pointing at the first file of that language.
 */
fun subtitleLanguageRows(list: List<SubtitleTrack>): List<SubtitleLanguageRow> {
    val order = ArrayList<String>()
    val first = HashMap<String, Int>()
    val count = HashMap<String, Int>()
    list.forEachIndexed { i, t ->
        val key = subtitleLanguageName(t.language)
        if (key.isBlank()) return@forEachIndexed
        if (!first.containsKey(key)) { first[key] = i; order.add(key) }
        count[key] = (count[key] ?: 0) + 1
    }
    return order
        .sortedWith(compareByDescending<String> { count[it] ?: 0 }.thenBy { first[it] ?: 0 })
        .map {
            SubtitleLanguageRow(
                name = subtitleLanguageNative(list[first.getValue(it)].language),
                index = first.getValue(it),
                files = count[it] ?: 1,
            )
        }
}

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
    val index: Int,
    val playing: Boolean,
    val saved: Boolean,
    val saving: Boolean,
)

@Composable
internal fun SubtitleFinderPanel(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    searching: Boolean,
    language: String,
    languages: List<String>,
    onLanguage: (String) -> Unit,
    rows: List<SubtitleRow>,
    note: String?,
    onPlay: (SubtitleRow) -> Unit,
    onSave: (SubtitleRow) -> Unit,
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
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MbChipOff)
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
                cursorBrush = SolidColor(MbAccent),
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

    if (languages.isNotEmpty()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        ) {
            items(languages.size + 1) { i ->
                val name = if (i == 0) "" else languages[i - 1]
                val on = name.equals(language, true)
                Text(
                    if (i == 0) "All" else name,
                    color = if (on) Color.White else MhTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(7.dp))
                        .then(if (on) Modifier.background(MhRed) else Modifier.background(MbChipOff))
                        .clickable { onLanguage(name) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }

    if (rows.isEmpty()) {
        Text(
            if (searching) "Looking for captions" else "No caption file for this search yet",
            color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp),
        )
    }

    LazyColumn(Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
        items(rows.size) { i ->
            val row = rows[i]
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(8.dp))
                    .then(if (row.playing) Modifier.background(MbSelected) else Modifier.background(MbChipOff))
                    .clickable { onPlay(row) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        row.track.label.ifBlank { row.track.language }.take(70),
                        color = if (row.playing) MbAccent else Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp, maxLines = 2,
                    )
                    Text(subtitleRowNote(row.track), color = MhTextSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !row.saving && !row.saved) { onSave(row) },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        row.saving -> CircularProgressIndicator(
                            color = MbAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp)
                        )
                        row.saved -> IconCheck(16.dp, MbAccent)
                        else -> IconDownload(17.dp, Color.White)
                    }
                }
            }
        }
    }

    Text(
        note ?: "Tap a row to switch the caption on. The arrow saves it to your phone.",
        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
    )
}
