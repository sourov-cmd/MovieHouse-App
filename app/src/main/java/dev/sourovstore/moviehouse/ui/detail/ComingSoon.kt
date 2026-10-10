package dev.sourovstore.moviehouse.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlayableEdition
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/*
 * =============================================================================
 * A TITLE THAT CANNOT PLAY YET OFFERS SOMETHING ELSE (owner, 2026-09-16)
 * =============================================================================
 * মালিকের কথা, ২০২৬-০৯-১৬ — ‘Coming Soon গুলোর ক্ষেত্রে যেনো কখনোই Play ও Download Option না
 * থাকে নাহলে বেকার ইউজাররা বিভ্রান্ত হবে … সেখানে ওদের অ্যাপের মতো থাকে যেখান থেকে ইউজাররা
 * admin কে রিকোয়েস্ট করতে পারবে’ — (ওদের নামটা এই গাছের কোনো উদ্ধৃতিতে লেখা যায় না, তাই
 * ‘ওদের অ্যাপ’)।
 *
 * Measured before anything was written, 2026-09-16: their release calendar carries 41
 * titles, and every one of the 39 they mark as holding no file was asked twice for a
 * stream — flat, and season 1 episode 1 — and answered with none. The two they do not mark
 * really play. So the marking on our cards is their own truth, and a page carrying that
 * mark has nothing to play: Play and Download are not disabled here, they are absent, and
 * the space they took is where a viewer asks for the title instead.
 *
 * Three things are deliberately NOT done:
 *
 *  • **No trailer.** Their detail answer does carry `trailer.VideoAddress.url` for these
 *    titles, and it is the same 21-second file for every one of them — verified again on
 *    2026-09-16 (Daayra and The Weight both return `b164fbfb…mp4`) after the same finding
 *    across forty subjects on 2026-09-14. It is their app promotion, not this title's
 *    trailer, and one title's video must never play inside another title's page.
 *  • **No borrowed number.** Their own reservation count exists in their data
 *    (`appointmentCnt`, 139 for Daayra) and the yellow "+2363" on their page is not it —
 *    no such field is in their answer at all. The number here is our own viewers' asks and
 *    is described as exactly that.
 *  • **No date invented.** The line reads a date only when they published one.
 */

/** "2026-09-18" as "18 September 2026". Blank or unparseable dates draw nothing. */
internal fun comingSoonDate(raw: String?): String? {
    val s = raw?.trim().orEmpty()
    val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(s) ?: return s.ifBlank { null }
    val months = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    val month = m.groupValues[2].toIntOrNull() ?: return s
    if (month < 1 || month > 12) return s
    val day = m.groupValues[3].toIntOrNull() ?: return s
    return "$day ${months[month - 1]} ${m.groupValues[1]}"
}

/** "1 person has asked for this" / "24 people have asked for this". Never a fake zero. */
internal fun askedLine(count: Int): String? = when {
    count <= 0 -> null
    count == 1 -> "1 person has asked for this"
    else -> "$count people have asked for this"
}

/**
 * The panel that stands where Play and Download would be.
 *
 * [subjectId] is the origin's own id for the title, which is what the request book counts
 * by, so a request survives a reinstall and cannot be double counted.
 */
@Composable
fun ComingSoonPanel(
    subjectId: String,
    title: String,
    poster: String?,
    releaseDate: String?,
    year: String? = null,
    type: String = "movie",
    /** Opens another card's page — the edition of this title that does play. */
    onOpen: (Card) -> Unit = {},
) {
    var count by remember(subjectId) { mutableIntStateOf(0) }
    var asked by remember(subjectId) { mutableStateOf(Settings.askedFor(subjectId)) }
    var sending by remember(subjectId) { mutableStateOf(false) }
    /*
     * The same title in an edition that plays (owner, 2026-10-08). MovieBox names the
     * other editions of a subject in its detail answer (`dubs`); the search for the title
     * says which of them hold a file. "Pressure Cooker" (no file) → "Pressure Cooker
     * [Bengali]" (plays), measured live. Null until looked up, empty when there is none.
     */
    var playable by remember(subjectId) { mutableStateOf<List<Card>?>(null) }

    LaunchedEffect(subjectId) {
        if (subjectId.isBlank()) return@LaunchedEffect
        count = Api.titleRequests(listOf(subjectId))[subjectId] ?: 0
    }
    LaunchedEffect(subjectId) {
        if (subjectId.isBlank() || title.isBlank()) { playable = emptyList(); return@LaunchedEffect }
        val dubIds = runCatching { MovieBoxClient.editionsOf(subjectId) }.getOrNull().orEmpty()
            .map { it.subjectId }.filter { it != subjectId }.toSet()
        val hits = runCatching { MovieBoxClient.catalogueSearch(MovieBoxCards.plainTitle(title)) }.getOrNull().orEmpty()
        val cards = MovieBoxCards.cards(hits, collapseEditions = false)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        playable = PlayableEdition.candidates(subjectId, title, year, dubIds, cards).take(3)
    }

    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1A1A1A)).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                val soon = PlayableEdition.wording(releaseDate) == PlayableEdition.Wording.COMING_SOON
                val date = comingSoonDate(releaseDate)
                Text(
                    if (soon) "Coming soon" else "Not in the library yet",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    when {
                        soon && date != null -> "Expected $date. There is nothing to play or download yet."
                        soon -> "There is nothing to play or download yet."
                        date != null -> "Released $date. No file for this edition yet — request it and we will tell you when it arrives."
                        else -> "No file for this edition yet — request it and we will tell you when it arrives."
                    },
                    color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // The edition that plays, one tap away — above Request, because it answers the
        // question the viewer actually came with.
        playable.orEmpty().forEach { c ->
            Row(
                Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color.White)
                    .clickable { onOpen(c) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Watch " + c.title,
                    color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(4.dp))
                .then(
                    if (asked) Modifier.border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(4.dp))
                    else Modifier.background(MhRed)
                )
                .clickable(enabled = !asked && !sending && subjectId.isNotBlank()) {
                    sending = true
                    // The button reads "Requested" the moment it is tapped; the number that
                    // appears under it is the one the gateway answers with.
                    asked = true
                    Settings.markAsked(subjectId, title, poster, type, year)
                    scope.launch {
                        val n = Api.requestTitle(
                            subjectId = subjectId,
                            title = title,
                            poster = poster,
                            releaseDate = releaseDate,
                            who = Account.deviceKey.ifBlank { Account.deviceId },
                        )
                        if (n > 0) count = n
                        sending = false
                    }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (asked) "Requested" else "Request this title",
                color = if (asked) Color.White else Color.White,
                fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
        }
        val line = askedLine(count)
        if (line != null) {
            Spacer(Modifier.height(6.dp))
            Text(line, color = MhTextSecondary, fontSize = 11.sp)
        }
        if (asked && line == null) {
            Spacer(Modifier.height(6.dp))
            Text("Your request has been sent.", color = MhTextSecondary, fontSize = 11.sp)
        }
    }
}
