package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.tv.TvUpdater
import kotlinx.coroutines.launch

private const val SCREEN = "new"

/**
 * NEW (v1.1, the phone's bell): what is new for this viewer, and nothing invented.
 *  - an update of the TV app, when the server has one for the TV line;
 *  - "What's new in this version" (the same page shown once after an update);
 *  - their catalogue newest-first, films and series ("Latest" order of their own catalogue).
 * The phone's inbox draws the newest row of our TMDB feed; those rows have no library id the
 * TV can open, so the TV asks the library itself for its newest titles instead.
 */
@Composable
fun NewScreen(onOpen: (Card) -> Unit, onWhatsNew: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { runCatching { TvUpdater.check() } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        val start = 40.dp
        val fit = RowFit.of(maxWidth - start - 28.dp, 7)
        val gap = 22.dp
        val listH = shelfBlockHeight(fit.cardH) + gap + ShelfHeader
        val bandH = maxHeight - listH
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().height(bandH).padding(start = start, top = 36.dp)) {
                Text("New on MovieHouse", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text("Fresh arrivals, and what changed in this app.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.focusGroup()) {
                    val rel = TvUpdater.latest
                    if (rel != null && TvUpdater.updateAvailable()) {
                        Box(Modifier.size(8.dp).background(Mh.Red, CircleShape))
                        MhButton("Update to ${rel.versionName}", TvIcons.ChevronDown, primary = true) {
                            scope.launch { TvUpdater.downloadAndInstall(ctx) }
                        }
                    }
                    MhButton("What's new in this version", TvIcons.Sparkle) { onWhatsNew() }
                }
                TvUpdater.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            val density = androidx.compose.ui.platform.LocalDensity.current
            val pivot = remember(density) { with(density) { TvScroll.shelfPivot((ShelfHeader + FocusRoom).toPx()) } }
            @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivot) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().height(listH).clipToBounds().focusRestorer().focusGroup(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    items(HomeStore.NEW_RAILS, key = { it.id }) { rail ->
                        val st = HomeStore.rails[rail.id]
                        LaunchedEffect(rail.id) { if (st == null) HomeStore.loadMore(rail) }
                        if (st == null) {
                            Box(Modifier.padding(start = start).height(shelfBlockHeight(fit.cardH))) {
                                Text(rail.title, style = MaterialTheme.typography.titleMedium)
                            }
                        } else if (st.cards.isNotEmpty()) {
                            Shelf(
                                rail.title, st.cards, SCREEN, fit, startInset = start,
                                onNeedMore = { scope.launch { HomeStore.loadMore(rail) } },
                                onClick = onOpen,
                            )
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { FocusMemory.arm(SCREEN) }
}

/** One highlight of a release: a drawn icon, a line of title, a line of explanation. */
data class WhatsNewItem(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val body: String)

/** What changed in this TV version. Written for viewers, shipped in the APK (works offline). */
val TV_WHATS_NEW = listOf(
    // 1.2.6 (2026-10-08). Keep this list to THIS version: the overlay is shown once per update.
    WhatsNewItem(TvIcons.Search, "Copies that play come first", "Search puts the editions that play at the top. A title with no file yet sits below them, marked Request, so you never open one by mistake."),
    WhatsNewItem(TvIcons.Info, "Honest words on a title that is not here", "A title that is already out but not in the library no longer says it is unreleased. It says the library has no file yet."),
    WhatsNewItem(TvIcons.Play, "A missing episode says so", "When one episode in a season has no file, the player says which episode is missing and points you to the next one."),
    WhatsNewItem(TvIcons.Trash, "Remove one title from your history", "Hold OK on a title in Watch history to remove just that one — here and on your account — without clearing the rest."),
    WhatsNewItem(TvIcons.Captions, "See-through player menus", "Quality, Audio, Subtitles and Picture no longer darken the whole screen; the film shows through, as on the phone."),
)

/**
 * A NEW TV VERSION IS READY (v1.2). The phone app tells its viewers about an update inside the
 * app; v1.1 on TV only found one when someone opened Settings, About, Check for update. Shown
 * once per app start on the browse pages (never over a film), with the server's notes.
 */
/**
 * mandatory = true (owner, 2026-10-04: "TV তেও যেনো কখনোই App Update ছাড়া ব্যাবহার করা না যায়"):
 * the same card without "Later" — the server's `min` says this TV build is no longer allowed,
 * so the only way forward is Update now. Progress, "Opening the installer…" and any error are
 * shown right here, so the viewer is never left looking at a button that seems to do nothing.
 */
@Composable
fun UpdateOverlay(onLater: () -> Unit, mandatory: Boolean = false) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val rel = dev.sourovstore.moviehouse.tv.TvUpdater.latest ?: return
    val nowFr = remember { androidx.compose.ui.focus.FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF70B0C0F)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp)) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(dev.sourovstore.moviehouse.tv.R.drawable.mh_glyph), "MovieHouse",
                modifier = Modifier.height(30.dp),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                if (mandatory) "Update required" else "MovieHouse TV ${rel.versionName} is ready",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(8.dp))
            if (mandatory) {
                Text(
                    "MovieHouse TV ${rel.versionName} is required to keep watching. " +
                        "The update installs from inside the app — it only takes a moment.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(rel.notes.ifBlank { "A new version with fixes and improvements." }, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(22.dp))
            val st = dev.sourovstore.moviehouse.tv.TvUpdater.state
            if (st == "downloading") {
                Text("Downloading ${(dev.sourovstore.moviehouse.tv.TvUpdater.progress * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(dev.sourovstore.moviehouse.tv.TvUpdater.progress).height(4.dp).background(Mh.Red))
                }
            } else if (st == "ready") {
                Text("Opening the installer…", style = MaterialTheme.typography.titleSmall, color = Color(0xFF46D369))
                Spacer(Modifier.height(6.dp))
                Text("If it did not open, or you closed it, press Install.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MhButton("Install", primary = true, modifier = Modifier.focusRequester(nowFr)) {
                        scope.launch { dev.sourovstore.moviehouse.tv.TvUpdater.install(ctx) }
                    }
                    if (!mandatory) MhButton("Later") { onLater() }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MhButton(
                        if (dev.sourovstore.moviehouse.tv.TvUpdater.error != null) "Try again" else "Update now",
                        primary = true, modifier = Modifier.focusRequester(nowFr),
                    ) {
                        scope.launch { dev.sourovstore.moviehouse.tv.TvUpdater.downloadAndInstall(ctx) }
                    }
                    if (!mandatory) MhButton("Later") { onLater() }
                }
                dev.sourovstore.moviehouse.tv.TvUpdater.error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF8A8A))
                }
            }
        }
    }
    // Focus lands on the button whenever one is on screen — also when the card comes back
    // from Downloading to Install, so the remote's OK always has something to press.
    val focusKey = dev.sourovstore.moviehouse.tv.TvUpdater.state
    LaunchedEffect(focusKey) { if (focusKey != "downloading") nowFr.focusSoon() }
}

/** The once-per-version "What's new" page (also reachable from New and Settings). */
@Composable
fun WhatsNewOverlay(versionName: String, onClose: () -> Unit) {
    val okFr = remember { androidx.compose.ui.focus.FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF70B0C0F)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(720.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(dev.sourovstore.moviehouse.tv.R.drawable.mh_glyph), "MovieHouse",
                    modifier = Modifier.height(30.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("What's new", style = MaterialTheme.typography.headlineMedium)
                    Text("MovieHouse TV $versionName", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(22.dp))
            TV_WHATS_NEW.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                    pair.forEach { item ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(40.dp).background(Color(0x1FE50914), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(item.icon, null, tint = Mh.Red, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(3.dp))
                                Text(item.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MhButton("Start watching", primary = true, modifier = Modifier.focusRequester(okFr)) { onClose() }
        }
    }
    LaunchedEffect(Unit) { okFr.focusSoon() }
}
