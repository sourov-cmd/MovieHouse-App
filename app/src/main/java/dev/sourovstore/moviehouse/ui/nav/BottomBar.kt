package dev.sourovstore.moviehouse.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.common.IconHome
import dev.sourovstore.moviehouse.ui.common.IconProfile
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

enum class Tab { HOME, SEARCH, DOWNLOADS, PROFILE }

@Composable
fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Column(Modifier.background(Color(0xFF0B0B0B))) {
        HorizontalDivider(color = Color(0xFF1C1C1C), thickness = 1.dp)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Item(
                label = "Home",
                on = selected == Tab.HOME,
                onClick = { onSelect(Tab.HOME) },
                icon = { tint -> IconHome(23.dp, tint, filled = selected == Tab.HOME) }
            )
            Item(
                label = "Search",
                on = selected == Tab.SEARCH,
                onClick = { onSelect(Tab.SEARCH) },
                icon = { tint -> IconSearch(23.dp, tint) }
            )
            Item(
                label = "Downloads",
                on = selected == Tab.DOWNLOADS,
                onClick = { onSelect(Tab.DOWNLOADS) },
                icon = { tint -> IconDownloads(23.dp, tint) }
            )
            Item(
                label = "My MovieHouse",
                on = selected == Tab.PROFILE,
                onClick = { onSelect(Tab.PROFILE) },
                icon = { tint -> IconProfile(23.dp, tint, filled = selected == Tab.PROFILE) }
            )
        }
    }
}

@Composable
private fun Item(
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val tint = if (on) Color.White else MhTextSecondary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 6.dp)
    ) {
        icon(tint)
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
        )
    }
}
