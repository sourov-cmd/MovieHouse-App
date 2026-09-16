package dev.sourovstore.moviehouse.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * The notifications inbox. Until push lands in phase 8 this shows the genuinely new
 * titles the catalogue already knows about, and nothing invented: no fake "someone liked
 * your list" entries.
 */
@Composable
fun NotificationsScreen(newReleases: List<Card>, topInset: Dp, bottomInset: Dp, onBack: () -> Unit, onOpen: (Card) -> Unit) {
    Column(Modifier.fillMaxSize().background(MhBlack)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            Text("Notifications", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (newReleases.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconBell(34.dp, MhTextDim)
                Spacer(Modifier.height(10.dp))
                Text("Nothing new yet", color = MhTextSecondary, fontSize = 14.sp)
            }
        } else LazyColumn {
            items(newReleases) { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(c) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = MbImg.thumb(c.backdrop ?: c.poster),
                        contentDescription = c.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(112.dp).aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(3.dp)).background(MhCard)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (c.type == "tv") "New episodes" else "Now available",
                            color = MhRed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(c.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        c.year?.let { Text(it, color = MhTextDim, fontSize = 11.sp) }
                    }
                }
            }
            item { Spacer(Modifier.height(bottomInset + 40.dp)) }
        }
    }
}
