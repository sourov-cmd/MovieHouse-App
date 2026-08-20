package dev.sourovstore.moviehouse.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.HomeFeed
import dev.sourovstore.moviehouse.ui.theme.*

@Composable
fun HomeScreen(feed: HomeFeed?, onOpen: (Card) -> Unit, onSearch: () -> Unit = {}) {
    if (feed == null) {
        Box(Modifier.fillMaxSize().background(MhBlack), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MhRed)
        }
        return
    }
    val hero = feed.hero.firstOrNull()
    LazyColumn(Modifier.fillMaxSize().background(MhBlack)) {
        item { if (hero != null) Hero(hero, onSearch) { onOpen(hero) } }
        items(feed.rows) { row -> Rail(row.title, row.items, row.numbered, onOpen) }
        item { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun Hero(card: Card, onSearch: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(560.dp)) {
        AsyncImage(
            model = card.backdrop ?: card.posterHi,
            contentDescription = card.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.70f),
                    0.35f to Color.Transparent,
                    0.75f to Color.Black.copy(alpha = 0.60f),
                    1f to Color.Black
                )
            )
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MOVIEHOUSE", color = MhRed, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            Text("Search", color = Color.White, fontSize = 13.sp, modifier = Modifier.clickable { onSearch() })
            Spacer(Modifier.width(16.dp))
            Text("Profile", color = Color.White, fontSize = 13.sp)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 24.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                card.title.uppercase(),
                color = Color.White,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                card.rating?.let {
                    Text("$it% Match", color = MhGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                }
                card.year?.let { Text(it, color = MhTextSecondary, fontSize = 13.sp); Spacer(Modifier.width(10.dp)) }
                Text("HD", color = MhTextSecondary, fontSize = 11.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) { Text("Play", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {},
                    shape = RoundedCornerShape(4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0x996D6D6E), contentColor = Color.White
                    )
                ) { Text("My List", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Rail(title: String, items: List<Card>, numbered: Boolean, onOpen: (Card) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 20.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(if (numbered) 2.dp else 8.dp)
        ) {
            items(items) { c ->
                if (numbered) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${items.indexOf(c) + 1}",
                            color = Color(0xFF2A2A2A),
                            fontSize = 78.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                        Poster(c, 96.dp, onOpen)
                    }
                } else {
                    Poster(c, 112.dp, onOpen)
                }
            }
        }
    }
}

@Composable
private fun Poster(c: Card, width: androidx.compose.ui.unit.Dp, onOpen: (Card) -> Unit) {
    AsyncImage(
        model = c.poster,
        contentDescription = c.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(4.dp))
            .background(MhCard)
            .clickable { onOpen(c) }
    )
}
