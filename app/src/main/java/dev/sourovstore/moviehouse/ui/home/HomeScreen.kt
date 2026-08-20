package dev.sourovstore.moviehouse.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * Home. The gateway sends the first eight rails with the payload and a manifest of the
 * rest; each further rail loads itself the first time it scrolls into view, which is how
 * the catalogue can be forty-odd rails deep without a slow first paint.
 */
@Composable
fun HomeScreen(
    feed: HomeFeed?,
    onOpen: (Card) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onBrowse: (String) -> Unit,
) {
    if (feed == null) {
        Box(Modifier.fillMaxSize().background(MhBlack), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MhRed)
        }
        return
    }
    val loaded = remember { mutableStateMapOf<String, Row>() }
    val hero = feed.hero.firstOrNull()

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { if (hero != null) Hero(hero) { onOpen(hero) } }
            items(feed.rows) { row -> Rail(row.title, row.items, row.numbered, onOpen) }
            items(feed.more) { ref ->
                LaunchedEffect(ref.id, Settings.familyMode) {
                    if (loaded[ref.id] == null) {
                        runCatching { Api.row(ref.id) }.onSuccess { loaded[ref.id] = it }
                    }
                }
                val row = loaded[ref.id]
                if (row == null) RailPlaceholder(ref.title)
                else Rail(row.title, row.items, row.numbered, onOpen)
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
        TopBar(onSearch, onNotifications, onProfile, onBrowse)
    }
}

@Composable
private fun TopBar(
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onBrowse: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.85f),
                1f to Color.Transparent
            )
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 46.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MH", color = MhRed, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.clickable { onSearch() }.padding(7.dp)) { IconSearch(21.dp, Color.White) }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.clickable { onNotifications() }.padding(7.dp)) { IconBell(21.dp, Color.White) }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(MhRed)
                    .clickable { onProfile() },
                contentAlignment = Alignment.Center
            ) { IconProfile(17.dp, Color.White, filled = true) }
        }
        Row(Modifier.padding(start = 12.dp, bottom = 6.dp)) {
            Chip("Series") { onBrowse("tv") }
            Chip("Films") { onBrowse("movie") }
            Chip("Categories") { onBrowse("genres") }
        }
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(20.dp))
            .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 5.dp)
    ) { Text(label, color = Color.White, fontSize = 12.sp) }
}

@Composable
private fun Hero(card: Card, onOpen: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(540.dp).clickable { onOpen() }) {
        AsyncImage(
            model = card.posterHi ?: card.backdrop,
            contentDescription = card.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    0.32f to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.55f),
                    1f to MhBlack
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(bottom = 22.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                card.title.uppercase(),
                color = Color.White,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreBadge(card.score, card.votes)
                card.year?.let {
                    Spacer(Modifier.width(10.dp))
                    Text(it, color = MhTextSecondary, fontSize = 13.sp)
                }
                if (card.adult) {
                    Spacer(Modifier.width(10.dp))
                    AgeBadge(null, true)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                        .clickable { onOpen() }
                        .padding(horizontal = 26.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconPlay(15.dp, Color.Black)
                    Spacer(Modifier.width(7.dp))
                    Text("Play", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0x996D6D6E))
                        .clickable { onOpen() }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconPlus(15.dp, Color.White)
                    Spacer(Modifier.width(7.dp))
                    Text("My List", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Rail(title: String, items: List<Card>, numbered: Boolean, onOpen: (Card) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(if (numbered) 0.dp else 8.dp)
        ) {
            itemsIndexed(items) { index, c ->
                if (numbered) {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(end = 6.dp)) {
                        Text(
                            "${index + 1}",
                            color = Color(0xFF2A2A2A),
                            fontSize = 74.sp,
                            fontWeight = FontWeight.Black
                        )
                        PosterCard(c, 92.dp, onOpen)
                    }
                } else {
                    PosterCard(c, 108.dp, onOpen)
                }
            }
        }
    }
}

@Composable
private fun RailPlaceholder(title: String) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(6) {
                Box(Modifier.width(108.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(4.dp)).background(MhCard))
            }
        }
    }
}
