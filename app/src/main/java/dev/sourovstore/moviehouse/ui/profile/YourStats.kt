package dev.sourovstore.moviehouse.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.admin.BarChart
import dev.sourovstore.moviehouse.admin.DonutChart
import dev.sourovstore.moviehouse.admin.HourStrip
import dev.sourovstore.moviehouse.admin.MhBlue
import dev.sourovstore.moviehouse.admin.MhTeal
import dev.sourovstore.moviehouse.admin.minutesOf
import dev.sourovstore.moviehouse.admin.shortDay
import dev.sourovstore.moviehouse.data.HistoryEntry
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import org.json.JSONObject

/**
 * THE VIEWER'S OWN NUMBERS (owner, 2026-10-08: "ইউজারদের ক্ষেত্রেও … Chart, Graph Chart,
 * Pie Chart … যা যা দেখানো উচিৎ")
 * =============================================================================================
 * One card on My Space, for a signed-in viewer: days in a row, time in the app this week,
 * a 14-day bar of their minutes, movies against series from their own history, and the
 * hours of the day they usually watch. The per-day numbers come from the same signal the
 * Admin Panel reads (`/v1/activity/me`, one read, nothing written); the movie/series split
 * is counted on the phone from Watch history. Signed out, the card is not drawn at all.
 */
private class Mine(
    val days: List<Pair<String, Long>>,
    val streak: Int,
    val weekSeconds: Long,
    val monthSeconds: Long,
    val hours: List<Int>,
)

private fun parseMine(text: String): Mine? = runCatching {
    val o = JSONObject(text)
    if (!o.optBoolean("ok")) return null
    val arr = o.optJSONArray("days") ?: return null
    val days = ArrayList<Pair<String, Long>>()
    for (i in 0 until arr.length()) {
        val d = arr.optJSONObject(i) ?: continue
        days.add(d.optString("day") to d.optLong("seconds"))
    }
    val hours = o.optJSONArray("hours")?.let { h -> List(h.length()) { h.optInt(it) } } ?: emptyList()
    Mine(
        days = days,
        streak = o.optInt("streak"),
        weekSeconds = days.takeLast(7).sumOf { it.second },
        monthSeconds = o.optLong("totalSeconds"),
        hours = hours,
    )
}.getOrNull()

@Composable
fun YourStatsCard(history: List<HistoryEntry>) {
    if (!Account.signedIn) return
    var mine by remember { mutableStateOf<Mine?>(null) }
    // Live while My Space is open (owner, 2026-10-09: "ইউজারের ক্ষেত্রেও"): re-read every two
    // minutes so a minute watched shows up without leaving the page; one small read each time,
    // nothing written. Leaving the page stops it. The charts glide to the new numbers.
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { Account.call("/v1/activity/me?days=30", null) }.getOrNull()?.let { parseMine(it) }?.let { mine = it }
            kotlinx.coroutines.delay(120_000L)
        }
    }
    val movies = history.count { it.type == "movie" }
    val series = history.count { it.type == "tv" }
    val m = mine

    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MhCard).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Your watching", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (m != null && m.streak > 1) Text("${m.streak}-day streak", color = MhTextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Big(if (m != null) minutesOf(m.weekSeconds) else "—", "this week")
            Big(if (m != null) minutesOf(m.monthSeconds) else "—", "30 days")
            Big("${history.size}", "titles watched")
        }
        if (m != null && m.days.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("MINUTES PER DAY", color = MhTextDim, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val last14 = m.days.takeLast(14)
            BarChart(values = last14.map { it.second / 60f }, labels = last14.map { shortDay(it.first) }, color = MhRed, height = 64, labelEvery = 4)
        }
        if (movies + series > 0) {
            Spacer(Modifier.height(12.dp))
            Text("WHAT YOU WATCH", color = MhTextDim, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            DonutChart(
                parts = listOf(Triple("Movies", movies.toFloat(), MhRed), Triple("Series", series.toFloat(), MhBlue)),
                centre = "${movies + series}", size = 84,
            )
        }
        if (m != null && m.hours.any { it > 0 }) {
            Spacer(Modifier.height(12.dp))
            Text("YOUR USUAL HOURS", color = MhTextDim, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            HourStrip(m.hours, MhTeal)
        }
        if (m == null) {
            Spacer(Modifier.height(8.dp))
            Text("Your daily minutes appear here after a day or two of watching.", color = MhTextDim, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun Big(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = MhTextSecondary, fontSize = 10.5.sp)
    }
}
