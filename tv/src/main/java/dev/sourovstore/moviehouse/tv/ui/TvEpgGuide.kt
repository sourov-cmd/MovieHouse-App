package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.EpgGuide
import dev.sourovstore.moviehouse.data.EpgRow
import dev.sourovstore.moviehouse.data.TvChannel
import dev.sourovstore.moviehouse.data.liveTimeText

/**
 * THE EPG GUIDE ON TV (next-update queue: TV parity for queue step 7)
 * =====================================================================
 * The phone guide's television shape: one focusable row per channel, in
 * the grid's own order — what is on now (times + how far through it is)
 * and what follows. OK on a row opens the channel exactly like its grid
 * card, with the whole source kept as the player's dial.
 *
 * Today's channel lists carry no programme data, so every row honestly
 * says there is no programme information yet — no names are invented.
 * When the gateway starts sending [TvChannel.epg], the same rows fill in
 * with no app change. [now] is the hub's own one-second clock, so "now"
 * rolls over on its own while the guide stands open.
 */
@Composable
fun TvEpgGuide(
    channels: List<TvChannel>,
    now: Long,
    state: LazyListState,
    modifier: Modifier = Modifier,
    onOpenChannel: (TvChannel) -> Unit,
) {
    val rows = remember(channels, now) { EpgGuide.rows(channels, now) }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Guide", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(14.dp))
            Text(liveTimeText(now), color = Mh.Red, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (!EpgGuide.hasAnyProgrammeInfo(channels)) {
                Spacer(Modifier.width(14.dp))
                Text(
                    "Programme information is not available yet",
                    color = Mh.TextDim, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(rows, key = { it.channel.sid + ":" + it.channel.name }) { row ->
                TvGuideRow(row) { onOpenChannel(row.channel) }
            }
        }
    }
}

@Composable
private fun TvGuideRow(row: EpgRow, onClick: () -> Unit) {
    val ch = row.channel
    val dim = if (ch.down) 0.45f else 1f
    Surface(
        onClick = onClick,
        enabled = ch.servers.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xFF14161C),
            focusedContainerColor = Color(0xFF1D2028),
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Mh.Line), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.5.dp, Color.White), shape = RoundedCornerShape(12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The logo on its fixed white stage, as on the grid card.
            Box(
                Modifier.size(width = 96.dp, height = 58.dp).alpha(dim)
                    .clip(RoundedCornerShape(8.dp)).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                if (!ch.logo.isNullOrBlank()) {
                    AsyncImage(
                        model = ch.logo, contentDescription = ch.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ch.name,
                        color = Color.White.copy(alpha = dim),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (ch.plus) {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.background(Mh.Red, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("VIP", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
                    }
                    if (ch.down) {
                        Spacer(Modifier.width(10.dp))
                        Text("Down", color = Mh.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                val on = row.now
                if (on != null) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            on.title,
                            color = Color.White, style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            "${liveTimeText(on.startUtc)} - ${liveTimeText(on.endUtc)}",
                            color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().height(4.dp)
                            .clip(RoundedCornerShape(50)).background(Mh.Surface),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(row.progress.coerceIn(0f, 1f)).fillMaxHeight()
                                .clip(RoundedCornerShape(50)).background(Mh.Red),
                        )
                    }
                } else {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "No programme information for this channel",
                        color = Mh.TextDim, style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val next = row.next
                if (next != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Next ${liveTimeText(next.startUtc)} · ${next.title}",
                        color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
