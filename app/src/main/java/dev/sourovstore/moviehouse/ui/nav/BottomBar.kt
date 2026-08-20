package dev.sourovstore.moviehouse.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.common.IconHome
import dev.sourovstore.moviehouse.ui.common.IconProfile
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

enum class Tab { HOME, SEARCH, DOWNLOADS, PROFILE }

/**
 * A floating pill that clears the system navigation bar, the way Netflix does it, so the
 * last rail is never trapped underneath it. It slides away while the list is moving and
 * animates back the moment scrolling stops.
 */
@Composable
fun BottomBar(
    selected: Tab,
    visible: Boolean,
    bottomInset: Dp,
    onSelect: (Tab) -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(220)) { it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160))
    ) {
        Box(Modifier.fillMaxWidth().padding(bottom = bottomInset + 10.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xF21A1A1A))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Item("Home", selected == Tab.HOME, { onSelect(Tab.HOME) }) { t -> IconHome(21.dp, t, filled = selected == Tab.HOME) }
                Item("Search", selected == Tab.SEARCH, { onSelect(Tab.SEARCH) }) { t -> IconSearch(21.dp, t) }
                Item("Downloads", selected == Tab.DOWNLOADS, { onSelect(Tab.DOWNLOADS) }) { t -> IconDownloads(21.dp, t) }
                Item("My Space", selected == Tab.PROFILE, { onSelect(Tab.PROFILE) }) { t -> IconProfile(21.dp, t, filled = selected == Tab.PROFILE) }
            }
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
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (on) Color(0x1FFFFFFF) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 5.dp)
    ) {
        icon(tint)
        Spacer(Modifier.height(3.dp))
        Text(label, color = tint, fontSize = 9.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}
