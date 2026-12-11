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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * Pure, tested: one card per [cardKey], first one wins, order kept.
 *
 * A lazy row/grid item's key must be the card alone, never card + index. With the index in
 * the key, a list that shifts under the viewer (a sync merging history, a shelf refreshing,
 * a row removed) changes the focused card's key, so its item is disposed while the row's
 * focusRestorer still remembers it — and the next focus entry pins that disposed item:
 * "Pin should not be called on an already disposed item", the TV crash seen across the
 * fleet on 1.2.13. Stable keys need unique cards, so duplicates (the same title handed
 * twice by a shelf) are dropped here instead of being kept apart by their index.
 */
fun distinctCards(cards: List<MhCard>): List<MhCard> = cards.distinctBy { cardKey(it) }

/** Card widths in dp (fallback for grids that do not measure). 1080p TVs are 960 dp wide. */
object CardSize {
    val PosterW: Dp = 116.dp
    val PosterH: Dp = 174.dp
}

/**
 * WHOLE CARDS ONLY (owner, 2026-10-01: "এখানে যেনো কখনোই Poster গুলো কেটে না যায়")
 * --------------------------------------------------------------------------------------
 * Two different ways a poster can be "cut", and both are ruled out here:
 *
 *  1. THE PICTURE ITSELF. A card never crops its artwork. A cover within 4% of the card's
 *     own 2:3 shape fills it (a 4% stretch is invisible; nothing is thrown away); any other
 *     shape is drawn WHOLE, letter-boxed on its own blurred colours ([CoverImage]).
 *  2. THE CARD AT THE EDGE OF THE SCREEN. A row is sized so that an exact number of cards
 *     fits ([RowFit]), its viewport ends just past the last whole card, and it scrolls one
 *     card at a time ([TvScroll.keepInside]) — so the row never shows a half card at either
 *     edge, before or after scrolling. Pages do the same vertically: the list area is as tall
 *     as one whole shelf plus the next shelf's name, never a half shelf of posters.
 */
data class RowFit(val cardW: Dp, val cardH: Dp, val gap: Dp, val count: Int) {
    val viewport: Dp get() = cardW * count + gap * (count - 1)
    companion object {
        /** [count] whole 2:3 cards across [available] (the row's own width, insets removed). */
        fun of(available: Dp, count: Int, gap: Dp = 14.dp, aspect: Float = 2f / 3f): RowFit {
            val w = (available - gap * (count - 1)) / count
            return RowFit(w, w / aspect, gap, count)
        }
    }
}

/** Room around a row's viewport for the focus lift and frame (scale 1.06 on ~105 dp + 2.5 dp). */
val FocusRoom: Dp = 8.dp

/** Pixel width to ask the picture host for, for a card [w] wide on this screen. */
@Composable
fun pxFor(w: Dp): Int = with(androidx.compose.ui.platform.LocalDensity.current) { w.roundToPx() }

/**
 * A cover drawn whole. Its BlurHash (shipped with the row, no network) is painted first and
 * stays behind the picture, so a slow line shows the poster's colours at once instead of a
 * grey hole, and a cover of an odd shape sits on its own colours rather than on black bars.
 */
@Composable
fun CoverImage(
    url: String?,
    blur: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    aspect: Float = 2f / 3f,
) {
    val ctx = LocalContext.current
    var scale by remember(url) { mutableStateOf<ContentScale>(ContentScale.FillBounds) }
    Box(modifier) {
        val hash = remember(blur) { BlurHash.bitmap(blur)?.asImageBitmap() }
        if (hash != null) {
            androidx.compose.foundation.Image(hash, null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        if (!url.isNullOrBlank()) {
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            AsyncImage(
                model = req,
                contentDescription = contentDescription,
                contentScale = scale,
                onSuccess = { st ->
                    val sz = st.painter.intrinsicSize
                    if (sz.width > 0f && sz.height > 0f) {
                        scale = if (coverFills(sz.width / sz.height, aspect)) ContentScale.FillBounds else ContentScale.Fit
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Pure, tested: the audio edition a watched title is, as a corner tag — "The Punisher [Hindi]"
 * → "HINDI", the plain original → null. History and Continue watching keep each edition apart
 * (each has its own place in the episode), and the caption there is the episode and time, so
 * without this two editions of one show looked like the same card twice. A print marker such
 * as [CAM] is not an edition and gives no tag.
 */
fun editionBadge(title: String?): String? =
    MovieBoxCards.languageTag(title ?: "")?.uppercase()

/**
 * Pure, tested: a story worth showing, or null. Some catalogue uploads carry their own file
 * name as the "description" — "The Vvaan: Force of the Forrest [Hindi][CAM][Full movie]" was
 * printed as the billboard story on the CI build. A story that is only the title again
 * (once its [tags] are off) says nothing, so it is treated as no story at all.
 */
fun storyText(overview: String?, title: String?): String? {
    val o = overview?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val a = MovieBoxCards.norm(MovieBoxCards.plainTitle(o))
    if (a.isEmpty() || a == MovieBoxCards.norm(MovieBoxCards.plainTitle(title.orEmpty()))) return null
    return o
}

/** Pure, tested: may a cover of shape [ar] fill a card of shape [target] without visible change? */
fun coverFills(ar: Float, target: Float): Boolean = kotlin.math.abs(ar / target - 1f) <= 0.04f

/**
 * One poster with its name under it. Focus = a slight lift and a white frame — readable from
 * three metres and cheap (no shadow layers, no blur). The name sits 12 dp below the card, so
 * the lifted frame can never touch it (v1.0 drew the frame over the name).
 */
@Composable
fun PosterCard(
    card: MhCard,
    screen: String,
    modifier: Modifier = Modifier,
    width: Dp = CardSize.PosterW,
    progress: Float = -1f,
    caption: String? = null,
    badge: String? = null,
    aspect: Float = 2f / 3f,
    autoFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocus: (MhCard) -> Unit = {},
    /** A long press of OK on the card; null means the card has no second action. */
    onLongClick: ((MhCard) -> Unit)? = null,
    onClick: (MhCard) -> Unit,
) {
    val key = cardKey(card)
    val fr = focusRequester ?: remember { FocusRequester() }
    // The poster URL asks the origin's own image service for a picture exactly this wide on
    // this screen, so a TV never downloads or decodes a 1500-pixel original for a 210-pixel card.
    val px = pxFor(width)
    val url = remember(card.poster, px) { MbImg.sized(card.poster, px) ?: card.poster }
    Column(modifier.width(width)) {
        Card(
            onClick = { onClick(card) },
            onLongClick = onLongClick?.let { l -> { l(card) } },
            modifier = Modifier
                .width(width)
                .aspectRatio(aspect)
                .focusRequester(fr)
                .onFocusChanged {
                    if (it.isFocused) {
                        FocusMemory.remember(screen, key)
                        onFocus(card)
                    }
                },
            shape = CardDefaults.shape(RoundedCornerShape(8.dp)),
            scale = CardDefaults.scale(focusedScale = 1.06f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(2.5.dp, Mh.Focus), shape = RoundedCornerShape(8.dp)),
            ),
            colors = CardDefaults.colors(containerColor = Mh.Card),
        ) {
            Box(Modifier.fillMaxSize()) {
                CoverImage(url, card.blur, card.title, Modifier.fillMaxSize(), aspect = aspect)
                if (card.comingSoon) {
                    Text(
                        // Names what the page offers for a title with no file yet (Request);
                        // "NOT YET" / "Not available" read as "nothing here" (owner, 2026-10-08).
                        "REQUEST", style = MaterialTheme.typography.labelSmall, color = Color.White,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (badge != null) {
                    Text(
                        badge, style = MaterialTheme.typography.labelSmall, color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (progress > 0f) {
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                            .height(3.dp).background(Color(0x66FFFFFF), RoundedCornerShape(2.dp)),
                    ) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0.03f, 1f)).height(3.dp).background(Mh.Red, RoundedCornerShape(2.dp)))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Fixed height: every row and grid is laid out on whole-card strides (RowFit), and a
        // name that measured a pixel taller on some box would push the stride off the grid.
        Text(
            caption ?: MovieBoxCards.plainTitle(card.title),
            style = MaterialTheme.typography.bodySmall,
            color = Mh.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(CaptionH),
        )
    }
    LaunchedEffect(key) {
        if (FocusMemory.takeIfArmed(screen, key) || (autoFocus && FocusMemory.takeInitial(screen))) {
            fr.focusSoon()
        }
    }
}

/** Height of one shelf block: its name, the lifted card and the name under the card. */
fun shelfBlockHeight(cardH: Dp): Dp = ShelfHeader + FocusRoom + cardH + FocusRoom + 12.dp + CaptionH
val CaptionH: Dp = 18.dp
val ShelfHeader: Dp = 30.dp

/**
 * One shelf: a name and a row of whole posters. Asks for the next page when focus comes
 * within a few cards of the end, and stops at the memory profile's ceiling.
 *
 * [ranked] draws their chart the way charts are drawn: the first ten only, each with its big
 * outlined position number standing BESIDE the poster (never over it); the focused one's
 * number turns brand red.
 */
@Composable
fun Shelf(
    title: String,
    cards: List<MhCard>,
    screen: String,
    fit: RowFit,
    modifier: Modifier = Modifier,
    startInset: Dp = 40.dp,
    ranked: Boolean = false,
    progressOf: (MhCard) -> Float = { -1f },
    captionOf: (MhCard) -> String? = { null },
    badgeOf: (MhCard) -> String? = { null },
    initialFocus: Boolean = false,
    firstRequester: FocusRequester? = null,
    onNeedMore: (() -> Unit)? = null,
    onFocus: (MhCard) -> Unit = {},
    onClick: (MhCard) -> Unit,
) {
    if (cards.isEmpty()) return
    val aspect = fit.cardW / fit.cardH
    // A chart needs room for its numbers beside 2:3 posters; wide cards are never ranked.
    val ranked = ranked && aspect < 1f
    val shown = distinctCards(cards).let { if (ranked) it.take(10) else it }
    val state = rememberLazyListState()
    if (onNeedMore != null && !ranked) {
        LaunchedEffect(state, shown.size) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .collect { last -> if (last >= shown.size - 6) onNeedMore() }
        }
    }
    var focusedIdx by remember { mutableIntStateOf(-1) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pad = with(density) { FocusRoom.toPx() }
    val spec = remember(pad) { TvScroll.keepInside(pad) }
    // A ranked item is a number + a poster; five of them fill the same width seven posters do.
    val rankW = if (ranked) ((fit.viewport - fit.gap * 4) / 5 - fit.cardW) else 0.dp
    Column(modifier) {
        Row(Modifier.padding(start = startInset).height(ShelfHeader), verticalAlignment = Alignment.Top) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ranked) {
                Spacer(Modifier.width(10.dp))
                Text(
                    "TOP 10", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.padding(top = 2.dp).background(Mh.Red, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec) {
            LazyRow(
                state = state,
                // focusRestorer: coming back up/down into this row lands on the card it left,
                // not on the first one — what every big TV app does.
                modifier = Modifier
                    .padding(start = startInset - FocusRoom)
                    .width(fit.viewport + FocusRoom * 2)
                    .focusRestorer()
                    .focusGroup(),
                contentPadding = PaddingValues(horizontal = FocusRoom, vertical = FocusRoom),
                horizontalArrangement = Arrangement.spacedBy(fit.gap),
            ) {
                itemsIndexed(shown, key = { _, c -> cardKey(c) }, contentType = { _, _ -> if (ranked) "ranked" else "poster" }) { i, c ->
                    if (ranked) {
                        Row(verticalAlignment = Alignment.Top) {
                            RankNumber(i + 1, focusedIdx == i, Modifier.width(rankW).height(fit.cardH))
                            PosterCard(
                                c, screen, width = fit.cardW, autoFocus = initialFocus && i == 0,
                                focusRequester = if (i == 0) firstRequester else null,
                                onFocus = { focusedIdx = i; onFocus(it) }, onClick = onClick,
                            )
                        }
                    } else {
                        PosterCard(
                            c, screen, width = fit.cardW, progress = progressOf(c), caption = captionOf(c),
                            badge = badgeOf(c), aspect = aspect, autoFocus = initialFocus && i == 0,
                            focusRequester = if (i == 0) firstRequester else null,
                            onFocus = onFocus, onClick = onClick,
                        )
                    }
                }
            }
        }
    }
}

/** A chart position, outlined; filled red while its poster has focus. Drawn, not an image. */
@Composable
fun RankNumber(n: Int, focused: Boolean, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.BottomEnd) {
        val size = if (n >= 10) 64.sp else 92.sp
        val base = androidx.compose.ui.text.TextStyle(
            fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = size,
            letterSpacing = if (n >= 10) (-6).sp else 0.sp, lineHeight = size,
        )
        if (focused) {
            Text(n.toString(), style = base, color = Mh.Red, modifier = Modifier.padding(end = 6.dp))
        } else {
            Text(
                n.toString(),
                style = base.copy(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)),
                color = Color(0x99FFFFFF),
                modifier = Modifier.padding(end = 6.dp),
            )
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
    // The focused look follows the real focus state (onFocusChanged), not only the button's
    // own focus interaction: a button focused from code right after a page change kept the
    // unfocused colour although it held focus (Sign in with your phone, lab TV, 2026-10-02).
    var hasFocus by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Button(
        onClick = onClick,
        modifier = modifier.onFocusChanged { hasFocus = it.isFocused },
        colors = ButtonDefaults.colors(
            containerColor = if (hasFocus) Color.White else if (primary) Mh.Red else Color(0x33FFFFFF),
            contentColor = if (hasFocus) Color.Black else Color.White,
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

/**
 * The big picture behind a page — never cropped (owner's rule).
 *
 * Wide artwork (16:9 stills / banners) is drawn whole at its own shape in the top-right of
 * the page, as tall as [height] allows, and only FADED into the page along its left and
 * bottom edges so text beside it stays readable. A portrait poster is never stretched into a
 * wide slot (v1.0 did that and cut the top and bottom off): it is drawn whole at the right,
 * standing on a wash of its own colours.
 */
@Composable
fun Backdrop(url: String?, wide: Boolean, blur: String? = null, modifier: Modifier = Modifier, height: Dp = 400.dp) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxSize()) {
        AmbientWash(blur, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.75f).height(height))
        if (!url.isNullOrBlank()) {
            val req = remember(url) { ImageRequest.Builder(ctx).data(url).memoryCacheKey(url).build() }
            if (wide) {
                // Full width like the home page (and the big apps' title pages): the still is
                // whole at 16:9 and the words sit on a dark scrim. The old 400dp still on the
                // right put the description over the bright middle of the picture (Naruto, lab
                // TV, 2026-10-02).
                Box(Modifier.align(Alignment.TopEnd).fillMaxWidth().aspectRatio(16f / 9f)) {
                    WholeArt(req)
                }
                PageScrims()
            } else {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 56.dp).height(height - 80.dp).aspectRatio(2f / 3f)) {
                    CoverImage(url, blur, null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
                }
            }
        }
    }
}

/** Fades a picture to nothing at all four edges (an off-screen layer masked with DstIn). */
internal fun Modifier.softEdges(edge: Float = 0.14f): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val stops = arrayOf(0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent)
        drawRect(Brush.horizontalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        drawRect(Brush.verticalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }

/**
 * A picture drawn WHOLE (never cut, owner's rule) inside a 16:9 box. A picture that is not 16:9
 * (a 4:3 or square thumbnail) used to show hard edges in the middle of the page (Fight Zone and
 * Naruto, lab TV, 2026-10-02); such a picture now melts into the page on every side.
 */
@Composable
fun WholeArt(req: ImageRequest) {
    var ratio by remember(req) { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val r = ratio
        val off = r != null && kotlin.math.abs(r - 16f / 9f) > 0.04f
        val m = when {
            r == null || !off -> Modifier.fillMaxSize()
            r > 16f / 9f -> Modifier.fillMaxWidth().aspectRatio(r).softEdges()
            else -> Modifier.fillMaxHeight().aspectRatio(r).softEdges()
        }
        AsyncImage(
            req, null, contentScale = ContentScale.Fit, modifier = m,
            onSuccess = { st ->
                val sz = st.painter.intrinsicSize
                if (sz.width > 0f && sz.height > 0f) ratio = sz.width / sz.height
            },
        )
    }
}

/** The page's scrims: dark behind the words on the left and behind the rows at the bottom. */
@Composable
fun PageScrims(bottomSolidAt: Float = 0.70f) {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Mh.Bg, 0.22f to Mh.Bg.copy(alpha = 0.93f), 0.42f to Mh.Bg.copy(alpha = 0.62f), 0.62f to Mh.Bg.copy(alpha = 0.12f), 0.78f to Color.Transparent)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.38f to Color.Transparent, (bottomSolidAt - 0.14f) to Mh.Bg.copy(alpha = 0.82f), bottomSolidAt to Mh.Bg)))
}

/** Left and bottom fades over a picture, into the page colour. Nothing of the picture is cut. */
@Composable
fun EdgeFades(left: Float = 0.38f, bottom: Float = 0.32f) {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Mh.Bg, left to Color.Transparent)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient((1f - bottom) to Color.Transparent, 1f to Mh.Bg)))
}

/** A soft field of a title's own colours (its BlurHash), fading out to the page on every side. */
@Composable
fun AmbientWash(blur: String?, modifier: Modifier = Modifier, alpha: Float = 0.42f) {
    val bmp = remember(blur) { BlurHash.bitmap(blur, 16, 9)?.asImageBitmap() } ?: return
    Box(modifier) {
        androidx.compose.foundation.Image(bmp, null, contentScale = ContentScale.FillBounds, alpha = alpha, modifier = Modifier.fillMaxSize())
        EdgeFades(left = 0.6f, bottom = 0.6f)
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
    /**
     * Keep the focused item inside [pad] of both edges and move no further than that. With a
     * viewport sized to whole items ([RowFit]) every move is exactly one item, so the row
     * stays aligned to whole cards however far it scrolls.
     */
    fun keepInside(pad: Float, endPad: Float = pad) = object : androidx.compose.foundation.gestures.BringIntoViewSpec {
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
            val end = containerSize - endPad
            return when {
                offset >= pad && offset + size <= end -> 0f
                offset < pad || size > end - pad -> offset - pad
                else -> offset + size - end
            }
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


/**
 * A grid of whole posters (My List, History, Search results, Music …): seven across, and a
 * viewport exactly N rows tall that scrolls one row at a time, so no row is ever half on
 * screen (owner's rule, 2026-10-01). [header] is drawn above the grid and is not scrolled.
 */
@Composable
fun PosterGrid(
    cards: List<MhCard>,
    screen: String,
    modifier: Modifier = Modifier,
    start: Dp = 40.dp,
    end: Dp = 28.dp,
    headerHeight: Dp = 96.dp,
    columns: Int = 7,
    header: @Composable () -> Unit = {},
    progressOf: (MhCard) -> Float = { -1f },
    captionOf: (MhCard) -> String? = { null },
    badgeOf: (MhCard) -> String? = { null },
    autoFocusFirst: Boolean = true,
    /** Lets the screen move the remote to the first card (Search after a suggestion). */
    firstFocus: FocusRequester? = null,
    onNeedMore: (() -> Unit)? = null,
    onLongClick: ((MhCard) -> Unit)? = null,
    onClick: (MhCard) -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().background(Mh.Bg)) {
        val fit = RowFit.of(maxWidth - start - end, columns)
        val gapV = 22.dp
        val stride = fit.cardH + 12.dp + CaptionH + gapV
        val rows = ((maxHeight - headerHeight - FocusRoom) / stride).toInt().coerceAtLeast(1)
        val gridH = FocusRoom + stride * rows
        val density = androidx.compose.ui.platform.LocalDensity.current
        val spec = remember(density) {
            with(density) { TvScroll.keepInside(FocusRoom.toPx(), (gapV + 12.dp + CaptionH).toPx()) }
        }
        val shown = distinctCards(cards)
        val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        if (onNeedMore != null) {
            LaunchedEffect(state, shown.size) {
                snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                    .collect { last -> if (last >= shown.size - 14) onNeedMore() }
            }
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(headerHeight).padding(start = start, end = end)) { header() }
            @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec) {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                    state = state,
                    modifier = Modifier.padding(start = start - FocusRoom).width(fit.viewport + FocusRoom * 2).height(gridH)
                        .focusRestorer().focusGroup(),
                    contentPadding = PaddingValues(start = FocusRoom, end = FocusRoom, top = FocusRoom),
                    verticalArrangement = Arrangement.spacedBy(gapV),
                    horizontalArrangement = Arrangement.spacedBy(fit.gap),
                ) {
                    itemsIndexed(shown, key = { _, c -> cardKey(c) }, contentType = { _, _ -> "poster" }) { i, c ->
                        PosterCard(
                            c, screen, width = fit.cardW, progress = progressOf(c), caption = captionOf(c),
                            badge = badgeOf(c), autoFocus = autoFocusFirst && i == 0,
                            focusRequester = if (i == 0) firstFocus else null, onLongClick = onLongClick, onClick = onClick,
                        )
                    }
                }
            }
        }
    }
}
