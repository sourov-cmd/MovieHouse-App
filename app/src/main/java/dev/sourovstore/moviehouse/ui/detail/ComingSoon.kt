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
import dev.sourovstore.moviehouse.data.Api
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
) {
    var count by remember(subjectId) { mutableIntStateOf(0) }
    var asked by remember(subjectId) { mutableStateOf(Settings.askedFor(subjectId)) }
    var sending by remember(subjectId) { mutableStateOf(false) }

    LaunchedEffect(subjectId) {
        if (subjectId.isBlank()) return@LaunchedEffect
        count = Api.titleRequests(listOf(subjectId))[subjectId] ?: 0
    }

    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1A1A1A)).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Not released yet",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                val date = comingSoonDate(releaseDate)
                Text(
                    if (date != null) "Expected $date. There is nothing to play or download yet."
                    else "There is nothing to play or download yet.",
                    color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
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
                    Settings.markAsked(subjectId)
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
