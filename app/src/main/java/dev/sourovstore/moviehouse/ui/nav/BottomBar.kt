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
import dev.sourovstore.moviehouse.ui.common.IconClips
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.common.IconMusic
import dev.sourovstore.moviehouse.ui.common.IconHome
import dev.sourovstore.moviehouse.ui.common.IconProfile
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

enum class Tab { HOME, CLIPS, MUSIC, SEARCH, DOWNLOADS, PROFILE }

/**
 * WHERE THE APP GOES WHEN THE CONNECTION COMES BACK (owner, 2026-09-26: *“আর যেটা আপনার চোখে
 * পরলো ওইটাও ঠিক করেন”*)
 * ---------------------------------------------------------------------------------------
 * Opening the app with no connection parks it on Downloads, which is right — nothing else
 * can be shown. What was wrong is that it stayed there after the line came back: the viewer
 * was left looking at their own files with a working connection behind them.
 *
 * So the tab it was parked FROM is remembered, and when the connection returns the app goes
 * back to it — but only if the viewer has not moved in the meantime. If they chose a tab
 * themselves, or opened a page on top of the shell, nothing is taken away from them.
 *
 * @param parkedFrom the tab that was showing when the connection dropped, null when the app
 *                   was not parked by the connection at all
 * @param now        the tab showing right now
 * @param stackDepth how many screens are open; 1 is the shell alone
 * @return the tab to move to, or null for "leave it alone"
 */
fun tabAfterReconnect(parkedFrom: Tab?, now: Tab, stackDepth: Int): Tab? {
    if (parkedFrom == null) return null            // never parked: not ours to move
    if (now != Tab.DOWNLOADS) return null          // they picked a tab themselves
    if (stackDepth > 1) return null                // they are reading a page on top of it
    if (parkedFrom == Tab.DOWNLOADS) return null   // they were on Downloads anyway
    return parkedFrom
}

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
    clips: Boolean = false,
    music: Boolean = false,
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
                /*
                 * Clips and Music, side by side, as their own sections — the owner asked for
                 * exactly this on 2026-09-15 with a screenshot of Netflix's own Clips tab,
                 * and asked twice that neither appear among the home shelves.
                 *
                 * They are drawn only when the gateway offers them, so a phone whose recipe
                 * has no such sections keeps the four-entry bar it has today rather than two
                 * entries that lead nowhere.
                 */
                if (clips) {
                    Item("Clips", selected == Tab.CLIPS, { onSelect(Tab.CLIPS) }) { t -> IconClips(21.dp, t, filled = selected == Tab.CLIPS) }
                }
                if (music) {
                    Item("Music", selected == Tab.MUSIC, { onSelect(Tab.MUSIC) }) { t -> IconMusic(21.dp, t, filled = selected == Tab.MUSIC) }
                }
                /*
                 * Search left the bar on 2026-09-16, on the owner's instruction: the way in
                 * is the search box at the top of home, the way the original does it, and
                 * two entries to one screen were one too many. Tab.SEARCH itself stays — the
                 * screen is unchanged, only the doorway moved.
                 */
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
