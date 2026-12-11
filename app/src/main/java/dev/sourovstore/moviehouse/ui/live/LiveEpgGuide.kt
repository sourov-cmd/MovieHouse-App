package dev.sourovstore.moviehouse.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import dev.sourovstore.moviehouse.data.EpgGuide
import dev.sourovstore.moviehouse.data.EpgRow
import dev.sourovstore.moviehouse.data.TvChannel
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

private val GuideCard = Color(0xFF131B2E)

/**
 * THE EPG GUIDE (next-update queue step 7)
 * =====================================================================
 * One row per channel, in the grid's own order: what is on now (with its
 * times and how far through it is) and what follows. A tap opens the
 * channel, exactly like its grid card.
 *
 * Today's channel lists carry no programme data, so every row honestly
 * says there is no programme information yet — no names are invented.
 * When the gateway starts sending [TvChannel.epg], the same rows fill in
 * with no app change. The clock ticks every 30 seconds so "now" rolls
 * over on its own while the guide stands open.
 */
@Composable
fun LiveEpgGuide(
    channels: List<TvChannel>,
    modifier: Modifier = Modifier,
    onOpenChannel: (TvChannel) -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    val rows = remember(channels, now) { EpgGuide.rows(channels, now) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Guide", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                liveTimeText(now),
                color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            if (!EpgGuide.hasAnyProgrammeInfo(channels)) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "Programme information is not available yet",
                    color = MhTextDim, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows, key = { it.channel.sid + ":" + it.channel.name }) { row ->
                GuideRow(row) { onOpenChannel(row.channel) }
            }
        }
    }
}

@Composable
private fun GuideRow(row: EpgRow, onClick: () -> Unit) {
    val ch = row.channel
    val dim = if (ch.down) 0.45f else 1f
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(GuideCard)
            .clickable(enabled = ch.servers.isNotEmpty()) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 54.dp, height = 44.dp).alpha(dim)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xFFF2F3F5)),
            contentAlignment = Alignment.Center,
        ) {
            val logo = ch.logo
            if (!logo.isNullOrBlank()) {
                AsyncImage(
                    model = logo, contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                )
            } else {
                MhLogo(24.dp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ch.name,
                    color = Color.White.copy(alpha = dim),
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (ch.plus) {
                    Spacer(Modifier.width(6.dp))
                    Text("VIP", color = MhRed, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                if (ch.down) {
                    Spacer(Modifier.width(6.dp))
                    Text("Down", color = MhTextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            val on = row.now
            if (on != null) {
                Spacer(Modifier.height(3.dp))
                Text(
                    on.title,
                    color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${liveTimeText(on.startUtc)} - ${liveTimeText(on.endUtc)}",
                    color = MhTextSecondary, fontSize = 11.sp, maxLines = 1,
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.fillMaxWidth().height(3.dp)
                        .clip(RoundedCornerShape(50)).background(Color(0xFF1D2A44)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(row.progress.coerceIn(0f, 1f)).height(3.dp)
                            .clip(RoundedCornerShape(50)).background(MhRed),
                    )
                }
            } else {
                Spacer(Modifier.height(3.dp))
                Text(
                    "No programme information for this channel",
                    color = MhTextDim, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val next = row.next
            if (next != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Next ${liveTimeText(next.startUtc)} · ${next.title}",
                    color = MhTextSecondary, fontSize = 11.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
