package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * The real TMDB score, out of 10, with the number of votes behind it. This replaces the
 * invented "% Match" figure: MovieHouse has no personalised signal, so a match percentage
 * would have been a made-up number.
 */
@Composable
fun ScoreBadge(score: Double?, votes: Int? = null, small: Boolean = false) {
    if (score == null || score <= 0.0) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconStar(if (small) 10.dp else 12.dp)
        Spacer(Modifier.width(3.dp))
        Text(
            String.format("%.1f", score),
            color = Color.White,
            fontSize = if (small) 11.sp else 13.sp,
            fontWeight = FontWeight.Bold
        )
        if (votes != null && votes > 0 && !small) {
            Spacer(Modifier.width(4.dp))
            Text(formatVotes(votes), color = MhTextSecondary, fontSize = 11.sp)
        }
    }
}

fun formatVotes(v: Int): String = when {
    v >= 1_000_000 -> String.format("(%.1fM)", v / 1_000_000.0)
    v >= 1_000 -> String.format("(%.1fK)", v / 1_000.0)
    else -> "($v)"
}

@Composable
fun AgeBadge(cert: String?, adult: Boolean, mature: Boolean = false, modifier: Modifier = Modifier) {
    val label = cert?.takeIf { it.isNotBlank() } ?: if (adult || mature) "18+" else return
    // Whether this is an adult certificate is decided by the gateway, against the board that
    // issued it. Matching the text here was the bug: "A" is Adults-only in India and
    // All-ages in Spain, Mexico and Denmark, so RRR, a U/A film, was drawn as 18+.
    val isAdult = adult || mature
    Box(
        modifier
            .clip(RoundedCornerShape(2.dp))
            .background(if (isAdult) MhRed else Color(0x99000000))
            .border(1.dp, if (isAdult) MhRed else Color(0xFF6D6D6D), RoundedCornerShape(2.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Family Mode shield. The gateway already refuses to send adult titles when the mode is
 * on, so this is the second line of defence for anything reached another way: the art is
 * blurred, covered and made unopenable.
 */
/**
 * A poster with its name under it, one line, cut with an ellipsis when it will not fit.
 *
 * The owner's rule for 1.2.1, in his own words: the name goes under the poster, a long one
 * is shown as `xxxx…`, and it must never take two or three lines. Two lines would also
 * make the cards in one row different heights, which is why the height is fixed here
 * rather than left to the text.
 *
 * The name shown is the plain one — a title MovieBox publishes as "Toxic [Hindi]" is drawn
 * as "Toxic", because the edition is chosen inside the title, not by reading its heading.
 */
@Composable
fun PosterCardTitled(
    card: Card,
    onOpen: (Card) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    Column(modifier) {
        PosterCard(card, null, onOpen, modifier = Modifier.fillMaxWidth())
        if (showTitle) {
            Text(
                MovieBoxCards.plainTitle(card.title),
                color = Color(0xFFE6E6E6),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp, start = 1.dp, end = 1.dp),
            )
        }
    }
}

/**
 * THE SHELF CARD, SHAPED AND FILLED LIKE THE ORIGINAL'S
 * =============================================================================
 * THE OWNER, 2026-09-20: *“আমাদের পোস্টার আর হিরো আর্ট এখনো কেটে যাচ্ছে, তাদেরটা কখনো কাটে না”*.
 * On the billboard it was plain: a 302 dp slot (AR 1.19) against 16:9 artwork threw away
 * 16.5% of the picture on each side.
 *
 * The shelf card carried the same fault, measured off his own screenshots at 720x1560:
 * their card slot is 205 x 281 px = 102.5 x 140.5 dp (AR 0.730), ours was drawn at 2:3
 * (0.667). Their covers measure 0.667, 0.75, 0.80 and 0.864, so a 0.667 slot cut 8.3% off
 * each side of an 0.80 cover — and 0.80 and above are the majority of their catalogue (six
 * of twelve measured 2026-09-20: Waiting Hai 0.864, Lust Stories 3 0.800, Neagley 0.800;
 * Irumudi 0.750; Bigg Boss 0.667).
 *
 * So the slot takes THEIR shape and the artwork is fitted WHOLE inside it; the card's own
 * blurred preview fills the rest, which keeps a row coloured instead of striped with grey.
 * [fittedRect] is the arithmetic, and PosterFrameTest proves no cover shape in their
 * catalogue can be cut.
 */
internal object PosterFrame {
    /** Their own slot, measured: 102.5 dp wide, 140.5 dp tall. */
    const val W_DP = 102.5f
    const val H_DP = 140.5f
    /** width / height — what [Modifier.aspectRatio] takes. */
    const val AR = W_DP / H_DP

    /** The cover shapes their catalogue publishes (measured 2026-09-20). */
    val COVER_AR = listOf(0.667f, 0.75f, 0.80f, 0.864f)
}

/**
 * The whole artwork inside the slot, as fractions of it: left, top, right, bottom.
 * Fit, never Crop — the rectangle always stays inside 0..1 on both axes.
 */
internal fun fittedRect(coverAr: Float, boxAr: Float = PosterFrame.AR): FloatArray {
    if (coverAr <= 0f || boxAr <= 0f) return floatArrayOf(0f, 0f, 1f, 1f)
    // The box is 1 wide and 1/boxAr tall; the cover is 1 wide and 1/coverAr tall.
    val coverH = 1f / coverAr
    val boxH = 1f / boxAr
    val scale = minOf(1f, boxH / coverH)
    val w = scale
    val h = coverH * scale
    val l = (1f - w) / 2f
    val t = (boxH - h) / 2f
    return floatArrayOf(l, t / boxH, l + w, (t + h) / boxH)
}

@Composable
fun PosterCard(
    card: Card,
    width: Dp? = null,
    onOpen: (Card) -> Unit,
    modifier: Modifier = Modifier,
) {
    // `adult` on its own is TMDB's pornography flag and is false for almost everything,
    // which is why this blur and this badge have been sitting here doing nothing. `mature`
    // is the real age certificate the gateway now resolves, so an R or a TV-MA is finally
    // marked, and Family Mode finally hides it.
    val blocked = Settings.hidden(card.adult, card.mature, card.unrated)
    Box(
        modifier
            .let { if (width != null) it.width(width) else it }
            .aspectRatio(PosterFrame.AR)
            .clip(RoundedCornerShape(4.dp))
            .background(MhCard)
            .clickable(enabled = !blocked) { onOpen(card) }
    ) {
        /*
         * Two changes here, both from the owner's 2026-09-16 report that posters take too
         * long to appear and that the page feels unfinished on a slow connection.
         *
         *  1. The poster is asked for at the size a card actually draws (MbImg): measured
         *     4,435,586 bytes for thirty of them before, 615,584 after.
         *  2. Their own blurred preview of this poster fills the card at once, so a shelf
         *     is coloured immediately instead of being a row of grey boxes.
         */
        // The card's own blurred preview fills the slot first, so a cover that is not the
        // slot's exact shape sits on its own colour instead of on grey bars.
        blurPainter(card.blur)?.let { preview ->
            androidx.compose.foundation.Image(
                painter = preview,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        // Fit, not Crop: the whole poster is on the card, the way the original shows it
        // (owner, 2026-09-20). Nothing is trimmed off either side any more.
        AsyncImage(
            model = MbImg.poster(card.poster),
            contentDescription = card.title,
            contentScale = ContentScale.Fit,
            placeholder = null,
            modifier = if (blocked) Modifier.matchParentSize().blur(18.dp) else Modifier.matchParentSize()
        )
        // The language ribbon their own posters wear ("Hindi", "Bengali"), top-left, in
        // the brand red — the owner asked for the marks the original paints on a dubbed
        // edition. Text comes verbatim from the catalogue row; nothing is composed here.
        if (!blocked && !card.corner.isNullOrBlank()) {
            Text(
                // orEmpty(): Card now lives in :core, and Kotlin does not smart-cast a property
                // from another module. The branch above already proved it is not blank.
                card.corner.orEmpty(),
                color = Color.White,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(topStart = 4.dp, bottomEnd = 6.dp))
                    .background(MhRed)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        if (blocked) {
            Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconLock(20.dp, Color.White)
                    Spacer(Modifier.height(4.dp))
                    Text("18+", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (card.mature || card.adult) {
            // Family Mode off: the title is still shown, but nobody has to find out what it
            // is by playing it in front of the family.
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                AgeBadge(card.cert, card.adult, card.mature)
            }
        }
        // Coming Soon, said on the card rather than discovered by tapping it. Their own
        // app marks these the same way, and ours must not look like it can play one.
        if (card.comingSoon && !blocked) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Settings.askedTick  // read so the card redraws once its page is asked
                Text(
                    // Not "Coming Soon": most of these are out and simply have no file yet
                    // (owner, 2026-10-08), and a wrong promise reads as the app being behind.
                    // Not "Not available" either: that reads as "nothing here" and the viewer
                    // leaves; the card names what its page offers — asking for it.
                    if (Settings.askedFor(card.mbId ?: "")) "Requested" else "Tap to request",
                    color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                )
            }
        }
        if (card.score != null && !blocked && !card.comingSoon) {
            Box(
                Modifier.align(Alignment.BottomStart).padding(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Color.Black.copy(alpha = 0.66f))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) { ScoreBadge(card.score, null, small = true) }
        }
    }
}

/**
 * The launcher icon artwork itself, never a redrawn or retyped stand-in. One asset feeds
 * the icon, the opening ident and every logo slot in the interface, so they can never
 * drift apart.
 */
@Composable
fun MhLogo(height: Dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(dev.sourovstore.moviehouse.R.drawable.mh_glyph),
        contentDescription = "MovieHouse",
        contentScale = ContentScale.Fit,
        modifier = modifier.height(height)
    )
}

/**
 * A wide frame filled honestly when the only artwork is a portrait poster.
 *
 * Measured on the live catalogue 2026-09-11: 27 of 121 search results have no backdrop at
 * all, and 22% of a search page is far too much to hide — one of them could be the film
 * everybody is looking for that week. The old code simply cropped the poster into the wide
 * frame, which cut the poster's middle band out of context and looked broken.
 *
 * So the poster fills the frame twice: once blurred and dimmed as a background, once whole
 * and undistorted on top. That is what the big platforms do with a missing backdrop, it
 * needs no second artwork source, and nothing gets pushed down the page for want of a
 * landscape image.
 */
@Composable
fun WideArtwork(
    backdrop: String?,
    poster: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    scrim: Float = 0.35f,
    /** The origin's blurred preview of this artwork, drawn while it downloads. */
    blur: String? = null,
    /** How this frame is filled when the artwork really is a wide one. */
    contentScale: ContentScale = ContentScale.Crop,
) {
    val wide = backdrop?.takeIf { it.isNotBlank() }
    val tall = poster?.takeIf { it.isNotBlank() }
    Box(modifier.background(MhCard)) {
        if (wide != null) {
            AsyncImage(
                model = MbImg.wide(wide),
                contentDescription = contentDescription,
                contentScale = contentScale,
                placeholder = blurPainter(blur),
                modifier = Modifier.fillMaxSize(),
            )
            return@Box
        }
        if (tall == null) return@Box
        AsyncImage(
            model = MbImg.poster(tall),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            placeholder = blurPainter(blur),
            // blur() does nothing below API 31, which is why the scrim carries the effect
            // on its own there rather than leaving a hard cropped edge behind the poster.
            modifier = Modifier.fillMaxSize().blur(22.dp),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim)))
        AsyncImage(
            model = MbImg.posterBig(tall),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The origin's own BlurHash as something Coil can draw while it fetches.
 *
 * Null for a card that carries no hash — Coil then behaves exactly as it did before, so
 * nothing regresses for our own TMDB cards or for the legacy sources.
 */
@Composable
fun blurPainter(hash: String?): Painter? {
    val bmp = remember(hash) { BlurHash.bitmap(hash) } ?: return null
    return remember(bmp) { BitmapPainter(bmp.asImageBitmap()) }
}

/** Which way a [TriangleGlyph] points. */
enum class TriangleDir { Left, Right, Down }

/**
 * A triangle drawn as a shape, never as a character.
 *
 * U+25B6 / U+25C0 look like plain arrows in an editor, but Android's emoji font claims
 * both, so on a handset they arrive as colour emoji inside the player overlay. The app
 * shows no emoji anywhere, so every arrow the UI needs is painted here instead: same
 * silhouette, tinted with the colour it is given, no font involved.
 */
@Composable
fun TriangleGlyph(
    direction: TriangleDir,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path()
        when (direction) {
            TriangleDir.Right -> {
                p.moveTo(w * 0.15f, 0f); p.lineTo(w * 0.9f, h / 2f); p.lineTo(w * 0.15f, h)
            }
            TriangleDir.Left -> {
                p.moveTo(w * 0.85f, 0f); p.lineTo(w * 0.1f, h / 2f); p.lineTo(w * 0.85f, h)
            }
            TriangleDir.Down -> {
                p.moveTo(0f, h * 0.2f); p.lineTo(w, h * 0.2f); p.lineTo(w / 2f, h * 0.85f)
            }
        }
        p.close()
        drawPath(p, color)
    }
}
