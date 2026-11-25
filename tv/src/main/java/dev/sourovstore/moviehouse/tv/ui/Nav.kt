package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.tv.R

/** Every place the TV app can show. */
sealed interface Route {
    /** The top-level pages behind the side menu, in menu order. */
    enum class Section(val label: String) {
        SEARCH("Search"), HOME("Home"), LIVE("Live"), MOVIES("Movies"), SERIES("Series"), CATEGORIES("Categories"),
        CLIPS("Clips"), MUSIC("Music"), LIBRARY("Library"), MY_LIST("My List"), HISTORY("History"), NEW("New"),
        SETTINGS("Settings"),
    }

    data class Main(val section: Section) : Route
    /** One recipe tab opened from Categories (Anime, Bengali, Kids, Cricket, Midnight …). */
    data class Browse(val tabId: String, val title: String) : Route
    /** One Library platform or category, opened from the Library page or the Home platform row.
     *  The slug keeps the phone's meaning: a platform slug, or "lc:" + a category slug. */
    data class LibBrowse(val slug: String, val title: String) : Route
    data class Detail(val card: Card, val startSeason: Int? = null, val startEpisode: Int? = null, val autoPlay: Boolean = false) : Route
    data class Player(val request: PlayRequest) : Route
    /** The live player (owner, 2026-11-25): a dial of channels — one event's own
     *  channels, or one Live TV source's channels — opened from the Live hub.
     *  [startServer] is the channel picked before play for a sports event (the
     *  phone's rule: pick first, then play); [vod] marks a highlight recording. */
    data class LivePlay(
        val title: String,
        val channels: List<dev.sourovstore.moviehouse.tv.player.TvLiveChannel>,
        val at: Int = 0,
        val startServer: Int = 0,
        val vod: Boolean = false,
        /** True for a sports event (or its highlight): the player's
         *  "channels" are the one entry's servers, the window can be
         *  scrubbed, GO LIVE exists. False for Live TV: no chips row,
         *  no scrub, the progress sits at the live edge (owner,
         *  2026-11-26). */
        val sports: Boolean = false,
    ) : Route
    /** A shelf of shorts, played as shorts from the card picked (v1.2). */
    data class ClipFeed(val railId: String, val cards: List<Card>, val at: Int) : Route
    data object Login : Route
    /** The first page a signed-out TV shows (v1.2): what MovieHouse is, then Get started. */
    data object Welcome : Route
}

/** What the player is asked to play. Everything it needs, so it never has to look back. */
data class PlayRequest(
    val card: Card,
    val season: Int? = null,
    val episode: Int? = null,
    /** Episodes per season, for "next episode" (empty for a film). */
    val seasons: Map<Int, Int> = emptyMap(),
    val runtimeMin: Int? = null,
    val startOver: Boolean = false,
    /** The language edition the viewer picked on the title page (null = the title's own). */
    val edition: String? = null,
)

private fun iconOf(s: Route.Section): ImageVector = when (s) {
    Route.Section.SEARCH -> TvIcons.NavSearch
    Route.Section.HOME -> TvIcons.NavHome
    Route.Section.LIVE -> TvIcons.NavLive
    Route.Section.MOVIES -> TvIcons.NavMovies
    Route.Section.SERIES -> TvIcons.NavSeries
    Route.Section.CATEGORIES -> TvIcons.NavCategories
    Route.Section.CLIPS -> TvIcons.NavClips
    Route.Section.MUSIC -> TvIcons.NavMusic
    Route.Section.LIBRARY -> TvIcons.NavLibrary
    Route.Section.MY_LIST -> TvIcons.NavList
    Route.Section.HISTORY -> TvIcons.NavHistory
    Route.Section.NEW -> TvIcons.NavNew
    Route.Section.SETTINGS -> TvIcons.NavSettings
}

/** Collapsed width of the menu; pages start right of it. */
val NavRailWidth: Dp = 76.dp

/**
 * THE ONE MENU (v1.1). v1.0 had two — icons on the left AND a tab strip on top that ran into
 * the artwork and off the screen. Now there is only this rail: icons until it has focus, then
 * it opens OVER the page with labels (the Google TV / big-OTT pattern). Left from any page's
 * first column reaches it, Right goes back into the page. The brand at the top is the app's
 * own MovieHouse mark (R.drawable.mh_glyph), never a redrawn one.
 */
@Composable
fun SideNav(
    current: Route.Section?,
    onSelect: (Route.Section) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    // Entering the menu (Left from a page) lands on the page you are on, not on whichever
    // icon happens to sit level with the focused card.
    val req = remember { Route.Section.entries.associateWith { FocusRequester() } }
    val width by androidx.compose.animation.core.animateDpAsState(if (open) 232.dp else NavRailWidth, label = "nav")
    Box(modifier.fillMaxHeight().width(width)) {
        // The scrim is wider than the menu so the page darkens softly under it.
        // Drawn past the menu's own width (unbounded), so the labels always sit on solid ground
        // and the page fades out softly beyond them (lab v1.1: the page's title showed through).
        Box(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).fillMaxHeight()
                .width(if (open) 470.dp else NavRailWidth + 24.dp).background(
                    if (open) Brush.horizontalGradient(0f to Mh.Page, 0.5f to Mh.Page, 1f to Color.Transparent)
                    else Brush.horizontalGradient(0f to Mh.Page.copy(alpha = 0.92f), 0.7f to Mh.Page.copy(alpha = 0.6f), 1f to Color.Transparent)
                )
        )
        Column(
            Modifier
                .fillMaxHeight()
                .onFocusChanged { open = it.hasFocus }
                .focusProperties { onEnter = { current?.let { req.getValue(it).requestFocus() } } }
                .focusGroup()
                .padding(horizontal = 14.dp, vertical = 22.dp),
        ) {
            Row(Modifier.padding(start = 6.dp, bottom = 18.dp).height(30.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mh_glyph), contentDescription = "MovieHouse", modifier = Modifier.height(24.dp))
                if (open) {
                    Spacer(Modifier.width(12.dp))
                    Text("MovieHouse", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            val main = Route.Section.entries.filter { it != Route.Section.SETTINGS }
            main.forEach { s ->
                NavItem(iconOf(s), s.label, current == s, open, req.getValue(s)) { onSelect(s) }
            }
            // A fixed gap, not a weight: with a flexible gap the platform's focus search did not
            // reach Settings from the item above it on the lab TV (v1.1).
            Spacer(Modifier.height(14.dp))
            NavItem(iconOf(Route.Section.SETTINGS), Route.Section.SETTINGS.label, current == Route.Section.SETTINGS, open, req.getValue(Route.Section.SETTINGS)) {
                onSelect(Route.Section.SETTINGS)
            }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, open: Boolean, requester: FocusRequester, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.CenterStart) {
        Surface(
            onClick = onClick,
            modifier = Modifier.focusRequester(requester).padding(vertical = 1.dp),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (selected) Color.White else Mh.TextSecondary,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        ) {
            Row(
                Modifier.height(38.dp).padding(horizontal = 12.dp).then(if (open) Modifier.width(180.dp) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
                if (open) {
                    Spacer(Modifier.width(16.dp))
                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                }
            }
        }
        // The page you are on: a short red bar at the left edge, visible open or closed.
        if (selected) Box(Modifier.offset(x = (-9).dp).width(3.dp).height(16.dp).background(Mh.Red, RoundedCornerShape(2.dp)))
    }
}
