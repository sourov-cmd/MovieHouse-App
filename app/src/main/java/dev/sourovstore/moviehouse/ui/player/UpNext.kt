package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.PosterCard
import dev.sourovstore.moviehouse.ui.theme.MhRed

/*
 * UP NEXT (owner, 2026-09-30)
 * ---------------------------------------------------------------------------------------
 * *“সিরিজ … ছোটো পর্দায় অটোমেটিক পরেরটায় যায় না শেষ হলে শুধু স্ক্যান লোডিং নিতে থাকে”* and
 * *“ভিডিও শেষ হওয়ার কিছুক্ষণ আগে বড় পর্দায় হোক বা ছোটো পর্দায় … নিচে ডান দিকে কোর্ণারে পরের
 * Episode এ যাওয়ার Pop Up দেখাবে (লাইভ countdown সহ)”*.
 *
 * Only the full screen ever moved on by itself; the page's picture (and the floating window,
 * which plays the same host player) just stopped. Now the host moves on too (MediaNav, which
 * also knows the next SEASON), and both screens show a see-through card in the bottom-right
 * corner for the last [LEAD_MS] with a live countdown, "Play now" and a close button.
 *   - next episode in the season -> "Next episode · S1 E3"
 *   - last episode of a season   -> "Next season · S2 E1"
 *   - last episode of the title  -> no card; the film simply ends (nothing to offer)
 *   - previous episodes          -> no card; the ⏮ control already covers them
 * Closing the card means "not this time": that episode then simply ends.
 */
object UpNext {
    /** Ten seconds, the owner's call in the design round (2026-12-02; it was 15). */
    const val LEAD_MS = 10_000L
    /** Trailers and shorts are over before a card could be read. */
    const val MIN_RUNTIME_MS = 120_000L

    /** The episode whose card the viewer closed. */
    @Volatile var dismissed: String? = null

    fun key(type: String?, id: Int?, season: Int?, episode: Int?) = "$type:$id:$season:$episode"
    fun hostKey(): String? = PlaybackHost.target?.let { key(it.type, it.id, it.season, it.episode) }

    fun due(positionMs: Long, durationMs: Long): Boolean =
        durationMs >= MIN_RUNTIME_MS && positionMs > 0 && durationMs - positionMs in 0..LEAD_MS

    fun secondsLeft(positionMs: Long, durationMs: Long): Int =
        ((durationMs - positionMs + 999) / 1000).toInt().coerceIn(0, (LEAD_MS / 1000).toInt())

    /**
     * The last seconds of a copy that cannot be read. Proven on the rig 2026-09-30 (Lanterns
     * S1 E1, 1080p DASH): the final segment is cut short, media3 throws EOFException (2000)
     * at 56:33 of 56:40, and the player re-prepared the same spot for ever — the endless
     * spinner the owner saw instead of the next episode. An IO error this close to the end
     * IS the end: nothing is lost, and moving to another server for 7 s would be absurd.
     */
    const val TAIL_MS = 20_000L
    fun isTailError(code: Int, positionMs: Long, durationMs: Long): Boolean =
        code in 2000..2999 && durationMs >= MIN_RUNTIME_MS && positionMs > 0 &&
            durationMs - positionMs in 0..TAIL_MS

    fun label(fromSeason: Int?, toSeason: Int, toEpisode: Int): Pair<String, String> =
        (if (fromSeason != null && toSeason != fromSeason) "Next season" else "Next episode") to
            "S$toSeason E$toEpisode"

    /** The host's film ended (page picture or floating window): move on unless told not to. */
    fun onHostEnded(context: Context) {
        if (!Settings.autoplayNext) return
        val k = hostKey() ?: return
        if (dismissed == k || !MediaNav.hasNext()) return
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post { MediaNav.go(app, +1) }
    }
}

/** The corner card. [compact] is the page's small picture, where every dp counts. */
@Composable
fun UpNextCard(
    heading: String,
    title: String,
    secondsLeft: Int,
    compact: Boolean,
    onPlay: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(if (compact) 8.dp else 10.dp)
    val total = (UpNext.LEAD_MS / 1000).toFloat()
    val done = ((total - secondsLeft) / total).coerceIn(0f, 1f)
    Row(
        modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(start = if (compact) 10.dp else 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(max = if (compact) 110.dp else 170.dp)) {
            Text(
                heading, color = Color.White.copy(alpha = 0.7f),
                fontSize = if (compact) 10.sp else 11.sp, maxLines = 1,
            )
            Text(
                title, color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = if (compact) 12.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(if (compact) 8.dp else 12.dp))
        // "Play now" fills with red as the countdown runs, the way the big players do it.
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.18f))
                .clickable { onPlay() },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.matchParentSize().fillMaxWidth(done).background(MhRed))
            Row(
                Modifier.padding(horizontal = if (compact) 9.dp else 12.dp, vertical = if (compact) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPlay(if (compact) 11.dp else 13.dp, Color.White)
                Spacer(Modifier.width(5.dp))
                Text(
                    "${secondsLeft}s", color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 11.sp else 13.sp,
                )
            }
        }
        Box(
            Modifier.padding(start = 2.dp).size(if (compact) 26.dp else 32.dp).clickable { onDismiss() },
            contentAlignment = Alignment.Center,
        ) { IconClose(if (compact) 13.dp else 16.dp, Color.White.copy(alpha = 0.8f)) }
    }
}

/*
 * THE END CARD (owner design round, 2026-12-02)
 * ---------------------------------------------------------------------------------------
 * When a film runs out — or a series' last episode, or an episode whose Next the
 * viewer turned away — the picture used to stop on its last frame and offer nothing
 * at all. Now the end is a doorway: watch it again, go to the next episode when
 * there is one, or pick from More Like This (the same list the title's own page
 * builds). The card never rides into the PiP window or under an open sheet, and
 * closing it leaves the last frame exactly as it was.
 */
@Composable
fun EndCard(
    more: List<Card>,
    nextLabel: String?,
    onReplay: () -> Unit,
    onNext: (() -> Unit)?,
    onOpen: (Card) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f))) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(18.dp).size(34.dp)
                .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.10f))
                .clickable { onClose() },
            contentAlignment = Alignment.Center,
        ) { IconClose(16.dp, Color.White) }
        Column(
            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EndCardButton("Watch again", accent = false) { onReplay() }
                if (onNext != null && nextLabel != null) {
                    EndCardButton(nextLabel, accent = true) { onNext() }
                }
            }
            if (more.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                Text(
                    "More Like This",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(more) { c ->
                        Column(Modifier.width(92.dp)) {
                            PosterCard(c, width = 92.dp, onOpen = onOpen)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                c.title,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EndCardButton(label: String, accent: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (accent) MhRed else Color.White.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
