package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRestorer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card as MhCard
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards

/**
 * WHERE THE FOCUS WAS (TV rule: Back must land on the card you left from)
 * --------------------------------------------------------------------------------------
 * Screens are not kept alive behind a page (that would keep every poster of the home
 * screen in memory while a film plays), so the focused card is remembered by key per
 * screen, and the card with that key asks for focus the first time it is drawn again.
 */
object FocusMemory {
    private val last = HashMap<String, String>()
    private val pending = HashSet<String>()
    fun remember(screen: String, key: String) { last[screen] = key }
    fun lastOf(screen: String): String? = last[screen]
    /** Called when a screen is shown again: its remembered card may take focus once. */
    fun arm(screen: String) { pending += screen }
    fun takeIfArmed(screen: String, key: String): Boolean {
        if (screen !in pending || last[screen] != key) return false
        pending -= screen
        return true
    }
    fun disarm(screen: String) { pending -= screen }

    /** A screen shown for the first time puts focus on its first card, exactly once. */
    private val initialDone = HashSet<String>()
    fun takeInitial(screen: String): Boolean {
        if (last.containsKey(screen) || screen in initialDone) return false
        initialDone += screen
        return true
    }
    fun forget(screen: String) { last.remove(screen); pending -= screen }
}

/** The key a card is remembered by. */
fun cardKey(c: MhCard): String = c.type + ":" + (c.mbId ?: c.id.toString())

/** Card widths in dp. 1080p TVs are 960 dp wide, so 7 posters and a peek fit across. */
object CardSize {
    val PosterW: Dp = 116.dp
    val PosterH: Dp = 174.dp
}

/**
 * One poster. Focus = a slight lift and a white frame — readable from three metres, and
 * cheap: scale and border are drawn by the card, no shadow layers, no blur.
 */
@Composable
fun PosterCard(
    card: MhCard,
    screen: String,
    modifier: Modifier = Modifier,
    width: Dp = CardSize.PosterW,
    progress: Float = -1f,
    autoFocus: Boolean = false,
    onFocus: (MhCard) -> Unit = {},
    onClick: (MhCard) -> Unit,
) {
    val key = cardKey(card)
    val fr = remember { FocusRequester() }
    val ctx = LocalContext.current
    // The poster URL asks the origin's own image service for a picture this wide, so a TV
    // never downloads or decodes a 1500-pixel original for a 200-pixel card.
    val url = remember(card.poster) { MbImg.poster(card.poster) ?: card.poster }
    val req = remember(url) {
        ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build()
    }
    Column(modifier.width(width)) {
        Card(
            onClick = { onClick(card) },
            modifier = Modifier
                .width(width)
                .aspectRatio(2f / 3f)
                .focusRequester(fr)
                .onFocusChanged {
                    if (it.isFocused) {
                        FocusMemory.remember(screen, key)
                        onFocus(card)
                    }
                },
            shape = CardDefaults.shape(RoundedCornerShape(6.dp)),
            scale = CardDefaults.scale(focusedScale = 1.08f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, Mh.Focus), shape = RoundedCornerShape(6.dp)),
            ),
            colors = CardDefaults.colors(containerColor = Mh.Card),
        ) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = req,
                    contentDescription = card.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                val corner = card.corner
                if (!corner.isNullOrBlank()) {
                    Text(
                        corner,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.TopStart)
                            .background(Mh.Red, RoundedCornerShape(bottomEnd = 6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(Mh.Red))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            MovieBoxCards.plainTitle(card.title),
            style = MaterialTheme.typography.bodySmall,
            color = Mh.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    LaunchedEffect(key) {
        if (FocusMemory.takeIfArmed(screen, key) || (autoFocus && FocusMemory.takeInitial(screen))) {
            fr.focusSoon()
        }
    }
}

/**
 * One shelf: a title and a row of posters. Asks for the next page when focus comes within
 * a few cards of the end, and stops at the memory profile's ceiling.
 */
@Composable
fun Shelf(
    title: String,
    cards: List<MhCard>,
    screen: String,
    modifier: Modifier = Modifier,
    progressOf: (MhCard) -> Float = { -1f },
    initialFocus: Boolean = false,
    onNeedMore: (() -> Unit)? = null,
    onFocus: (MhCard) -> Unit = {},
    onClick: (MhCard) -> Unit,
) {
    if (cards.isEmpty()) return
    val state = rememberLazyListState()
    if (onNeedMore != null) {
        LaunchedEffect(state, cards.size) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .collect { last -> if (last >= cards.size - 6) onNeedMore() }
        }
    }
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 48.dp, bottom = 10.dp),
        )
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides TvScroll.KeepVisible) {
        LazyRow(
            state = state,
            // focusRestorer: coming back up/down into this row lands on the card it left,
            // not on the first one — what every big TV app does.
            modifier = Modifier.focusRestorer().focusGroup(),
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(cards, key = { i, c -> cardKey(c) + "#" + i }, contentType = { _, _ -> "poster" }) { i, c ->
                PosterCard(c, screen, progress = progressOf(c), autoFocus = initialFocus && i == 0, onFocus = onFocus, onClick = onClick)
            }
        }
        }
    }
}

/** A focusable action button, red when it is the main action. */
@Composable
fun MhButton(
    text: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.colors(
            containerColor = if (primary) Mh.Red else Color(0x33FFFFFF),
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** A plain spinner, drawn — no extra library for one circle. */
@Composable
fun Spinner(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "spin")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "a")
    Canvas(modifier.size(size)) {
        drawArc(Mh.Red, a, 270f, false, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun CenterMessage(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = Mh.TextSecondary)
            action?.invoke()
        }
    }
}

/** The big picture behind a page, faded into the background on the left and bottom. */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxSize()) {
        if (!url.isNullOrBlank()) {
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            AsyncImage(req, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Mh.Bg, 0.45f to Mh.Bg.copy(alpha = 0.85f), 1f to Color.Transparent)
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to Mh.Bg)
            )
        )
    }
}

/** A small rounded tag ("2024", "HD", "Hindi"). */
@Composable
fun Tag(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Mh.Text,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun MetaRow(items: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        items.filter { it.isNotBlank() }.forEach { Tag(it) }
    }
}

/**
 * HOW A LIST SCROLLS UNDER THE D-PAD
 * --------------------------------------------------------------------------------------
 * Shelves: the focused shelf is brought to the top of the list area, so exactly one shelf
 * is "current" under the hero and no half-cut shelf hangs over it (big-OTT behaviour).
 * Rows: the focused card scrolls only as far as it must to be fully visible — the least
 * movement, the least re-layout on a weak box.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
object TvScroll {
    /** [lead] = room kept above the focused card for its shelf title and its focus lift. */
    fun shelfPivot(lead: Float) = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - lead
    }
    /**
     * A title page: whenever the focused thing would still be fully on screen with the page
     * at its very top, the page goes to its top (title, facts and Play all visible);
     * further down it pivots like the platform default (focused row 30% from the top).
     * Found on the lab TV 2026-10-01: the platform pivot pushed Play to 30% and cut the
     * title off every time focus came back to Play (an onFocusChanged scroll-to-top lost
     * the race against the platform's own bring-into-view).
     */
    fun titlePage(list: androidx.compose.foundation.lazy.LazyListState) = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
            val first = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
            if (first != null) {
                val toTop = first.offset.toFloat().coerceAtMost(0f)
                if (offset - toTop + size <= containerSize * 0.92f) return toTop
            }
            val lead = if (size <= containerSize && containerSize - 0.3f * containerSize < size) containerSize - size else 0.3f * containerSize
            return offset - lead
        }
    }
    val KeepVisible = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
            val trailing = offset + size
            return when {
                offset >= 0f && trailing <= containerSize -> 0f
                offset < 0f || size > containerSize -> offset
                else -> trailing - containerSize
            }
        }
    }
}

/**
 * Focus this as soon as its node is laid out. On a weak TV (and the software-rendered lab
 * TV) the first frame of a new panel can take a second; a request made before the node is
 * attached is simply lost, which left side menus open with nothing focused. Waits frame by
 * frame and gives up after [frames].
 */
suspend fun androidx.compose.ui.focus.FocusRequester.focusSoon(frames: Int = 90): Boolean {
    repeat(frames) {
        androidx.compose.runtime.withFrameNanos { }
        if (runCatching { requestFocus(androidx.compose.ui.focus.FocusDirection.Enter) }.getOrDefault(false)) return true
    }
    return false
}
