package dev.sourovstore.moviehouse.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconPlus
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * The account's list (owner, 2026-09-29 — see MyList): every title added with
 * "Add to list", newest first, three to a row like the reference app's own list.
 * A tap opens the title; "Edit" puts a cross on every poster to take titles out.
 */
@Composable
fun MyListScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpen: (Card) -> Unit,
) {
    var items by remember { mutableStateOf(MyList.items) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        MyList.reload(); items = MyList.items
        if (MyList.sync()) items = MyList.items
    }

    Column(Modifier.fillMaxSize().background(MhBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            Text(
                "My List", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (items.isNotEmpty()) {
                Text(
                    if (editing) "Done" else "Edit",
                    color = if (editing) MhRed else MhTextSecondary,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { editing = !editing }.padding(6.dp),
                )
            }
        }
        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(MhCard),
                    contentAlignment = Alignment.Center,
                ) { IconPlus(26.dp, Color.White) }
                Spacer(Modifier.height(14.dp))
                Text("Your list is empty", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tap \"Add to list\" on any movie or series to keep it here.",
                    color = MhTextSecondary, fontSize = 13.sp,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { MyList.keyOf(it) }) { c ->
                    Column(
                        Modifier.clickable {
                            if (editing) { MyList.remove(c); items = MyList.items } else onOpen(c)
                        }
                    ) {
                        Box {
                            AsyncImage(
                                model = MbImg.thumb(c.poster),
                                contentDescription = c.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(4.dp)).background(MhCard),
                            )
                            if (editing) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp)
                                        .clip(CircleShape).background(Color(0xCC000000)),
                                    contentAlignment = Alignment.Center,
                                ) { IconClose(12.dp) }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            c.title, color = Color.White, fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item(span = { GridItemSpan(3) }) { Spacer(Modifier.height(bottomInset + 60.dp)) }
            }
        }
    }
}
