package dev.sourovstore.moviehouse.ui.live

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.liveStatusLine
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/** A second hand for the whole Live section: every countdown and elapsed clock reads this. */
@Composable
fun rememberLiveNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** The feed's own colour for a channel tag ("#08C7D6"), or the house red when it is not a colour. */
fun liveColor(hex: String?): Color {
    if (hex.isNullOrBlank()) return MhRed
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(MhRed)
}

/** The red LIVE lozenge with its breathing dot — drawn, never an emoji (owner's rule). */
@Composable
fun LiveBadge() {
    val pulse = rememberInfiniteTransition(label = "live-dot")
    val a by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "live-dot-alpha",
    )
    Row(
        Modifier.clip(RoundedCornerShape(4.dp)).background(MhRed).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).alpha(a).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(5.dp))
        Text("LIVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
    }
}

/** A team's flag as the feed serves it; a plain disc when there is none. */
@Composable
fun TeamFlag(url: String, size: androidx.compose.ui.unit.Dp = 26.dp) {
    if (url.isBlank()) {
        Box(Modifier.size(size).clip(CircleShape).background(MhCard))
        return
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(CircleShape).background(MhCard),
    )
}

/**
 * One event as a row: badge art, the two sides, and the status line that ticks.
 * The whole row is the tap; an event with no links file yet says so instead of opening
 * a player with nothing in it.
 */
@Composable
fun LiveEventRow(e: LiveEvent, now: Long, onClick: () -> Unit) {
    val status = e.statusAt(now)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = e.links.isNotBlank()) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e.eventLogo.isNotBlank()) {
            AsyncImage(
                model = e.eventLogo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(MhCard),
            )
        } else {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(MhCard),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    e.category.take(1).uppercase(),
                    color = MhTextSecondary, fontSize = 20.sp, fontWeight = FontWeight.Black,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.title,
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamFlag(e.teamAFlag, 16.dp)
                Spacer(Modifier.width(5.dp))
                TeamFlag(e.teamBFlag, 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    e.category + if (e.eventName.isNotBlank() && e.eventName != e.title) " · " + e.eventName else "",
                    color = MhTextDim, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                when {
                    e.links.isBlank() -> "No channels yet"
                    else -> liveStatusLine(e, now)
                },
                color = if (status == "live") Color(0xFFFF5A63) else MhTextSecondary,
                fontSize = 12.sp, fontWeight = if (status == "live") FontWeight.Bold else FontWeight.Normal,
            )
        }
        if (status == "live") {
            Spacer(Modifier.width(8.dp))
            LiveBadge()
        } else if (e.servers.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text("${e.servers.size} ch", color = MhTextDim, fontSize = 11.sp)
        }
    }
}
