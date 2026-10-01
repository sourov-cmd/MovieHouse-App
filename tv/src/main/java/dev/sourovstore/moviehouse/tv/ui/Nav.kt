package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
    /** The four top-level pages behind the side menu. */
    enum class Section { HOME, SEARCH, MY_LIST, ACCOUNT }

    data class Main(val section: Section) : Route
    data class Detail(val card: Card, val startSeason: Int? = null, val startEpisode: Int? = null) : Route
    data class Player(val request: PlayRequest) : Route
    data object Login : Route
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

/**
 * The side menu: icons only until it has focus, then it opens with labels over the page
 * (the standard Google TV / big-OTT pattern). Pressing Left from any page's first column
 * reaches it, Right goes back into the page.
 */
@Composable
fun SideNav(
    current: Route.Section,
    onSelect: (Route.Section) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    // Entering the menu (Left from a page) lands on the page you are on, not on whichever
    // icon happens to sit level with the focused card.
    val req = remember { Route.Section.entries.associateWith { FocusRequester() } }
    Column(
        modifier
            .fillMaxHeight()
            .background(
                if (open) Brush.horizontalGradient(0f to Mh.Page, 0.8f to Mh.Page.copy(alpha = 0.96f), 1f to Color.Transparent)
                else Brush.horizontalGradient(0f to Mh.Page.copy(alpha = 0.9f), 1f to Color.Transparent)
            )
            .onFocusChanged { open = it.hasFocus }
            .focusProperties { onEnter = { req.getValue(current).requestFocus() } }
            .focusGroup()
            .animateContentSize()
            .padding(horizontal = 12.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painterResource(R.drawable.mh_glyph), contentDescription = "MovieHouse",
            modifier = Modifier.padding(start = 8.dp, bottom = 26.dp).height(28.dp),
        )
        NavItem(TvIcons.Search, "Search", current == Route.Section.SEARCH, open, req.getValue(Route.Section.SEARCH)) { onSelect(Route.Section.SEARCH) }
        NavItem(TvIcons.Home, "Home", current == Route.Section.HOME, open, req.getValue(Route.Section.HOME)) { onSelect(Route.Section.HOME) }
        NavItem(TvIcons.Bookmark, "My List", current == Route.Section.MY_LIST, open, req.getValue(Route.Section.MY_LIST)) { onSelect(Route.Section.MY_LIST) }
        NavItem(TvIcons.Person, "Account", current == Route.Section.ACCOUNT, open, req.getValue(Route.Section.ACCOUNT)) { onSelect(Route.Section.ACCOUNT) }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, open: Boolean, requester: FocusRequester, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.focusRequester(requester),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(24.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color(0x26FFFFFF) else Color.Transparent,
            contentColor = if (selected) Color.White else Mh.TextSecondary,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp).then(if (open) Modifier.width(150.dp) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
            if (open) {
                Spacer(Modifier.width(14.dp))
                Text(label, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
