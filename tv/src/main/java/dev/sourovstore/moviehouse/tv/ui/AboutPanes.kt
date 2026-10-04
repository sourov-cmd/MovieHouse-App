package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import dev.sourovstore.moviehouse.tv.R
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Platforms
import dev.sourovstore.moviehouse.data.Site
import dev.sourovstore.moviehouse.data.SiteDocs

/*
 * OTHER SCREENS, AND THE LEGAL PAGES, ON THE TV (owner, 2026-10-03)
 * =============================================================================================
 * The TV's half of what the phone got the same day. A TV has no browser worth sending anyone
 * to, so everything here is readable from the sofa: the phone app in its frame with a QR code
 * that opens moviehouse.bond, the screens still being built, and Privacy / Terms / Copyright as
 * text on the screen, paragraph by paragraph under the remote. The channels end as QR codes
 * too — a phone camera is the fastest way from a TV to a web page.
 *
 * Same data as the phone (Platforms, Site, SiteDocs), so the two can never disagree.
 */

/** Settings › Other screens. */
@Composable
internal fun ScreensPane() {
    LaunchedEffect(Unit) { Platforms.load(); Site.load() }
    val list = Platforms.forDevice(tv = true)
    val ready = list.filter { it.available }
    val soon = list.filter { !it.available }
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("MovieHouse on every screen", style = MaterialTheme.typography.headlineSmall)
        Text(
            "One account. Your list, history and where you stopped follow you to each of these.",
            style = MaterialTheme.typography.bodyMedium, color = Mh.TextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        ready.forEach { p -> ReadyCard(p) }
        if (soon.isNotEmpty()) {
            Text("COMING NEXT", style = MaterialTheme.typography.labelMedium, color = Mh.TextSecondary, modifier = Modifier.padding(top = 10.dp))
            soon.forEach { p -> SoonRow(p) }
        }
    }
}

@Composable
private fun ReadyCard(p: Platforms.Platform) {
    val version = Platforms.versionLine(p)
    val address = p.address.ifBlank { "moviehouse.bond" }
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = {},
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x14FFFFFF), contentColor = Color.White,
            focusedContainerColor = Color(0x22FFFFFF), focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(16.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            // The app on that screen, in its frame.
            if (p.image.isNotBlank()) {
                val tall = p.frame == "phone"
                Box(
                    Modifier.width(if (tall) 96.dp else 220.dp).aspectRatio(if (tall) 9f / 19f else 16f / 9f)
                        .clip(RoundedCornerShape(if (tall) 14.dp else 8.dp)).background(Color.Black)
                        .border(2.dp, Color(0xFF3A3B42), RoundedCornerShape(if (tall) 14.dp else 8.dp)).padding(3.dp)
                        .clip(RoundedCornerShape(if (tall) 11.dp else 6.dp)),
                ) {
                    // The brand mark under the picture: never an empty black frame while it loads or if it fails.
                    Box(Modifier.fillMaxSize().background(Color(0xFF0F1013)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.mh_glyph), null, Modifier.height(if (tall) 22.dp else 30.dp).alpha(0.35f))
                        AsyncImage(p.image, p.app, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.width(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(Mh.Green); Spacer(Modifier.width(8.dp))
                    Text("Available", style = MaterialTheme.typography.labelMedium, color = Mh.Green)
                    if (version != null) {
                        Spacer(Modifier.width(14.dp))
                        Text(version, style = MaterialTheme.typography.labelMedium, color = Mh.TextSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(p.app, style = MaterialTheme.typography.titleLarge)
                Text(p.name, style = MaterialTheme.typography.bodyMedium, color = Mh.TextSecondary)
                if (p.blurb.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(p.blurb, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                p.install.forEachIndexed { i, s -> StepLine(i + 1, s) }
            }
            Spacer(Modifier.width(22.dp))
            // The way across: scan with the phone, or type the address.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                QrTile("https://$address", 132.dp)
                Spacer(Modifier.height(8.dp))
                Text(address, style = MaterialTheme.typography.titleSmall)
                Text("Scan with your phone", style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary)
            }
        }
    }
}

@Composable
private fun SoonRow(p: Platforms.Platform) {
    Surface(
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x0FFFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(TvIcons.forPlatform(p.icon), null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                Text(p.app + (if (p.blurb.isNotBlank()) " · " + p.blurb else ""), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(16.dp))
            Text("In development", style = MaterialTheme.typography.labelMedium, color = Color(0xFFE0A030))
        }
    }
}

/** Settings › Privacy & terms: the three pages, then every channel as a QR code. */
@Composable
internal fun LegalPane(onRead: (SiteDocs.Page) -> Unit) {
    LaunchedEffect(Unit) { Site.load() }
    val links = Site.links
    Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Privacy & terms", style = MaterialTheme.typography.headlineSmall)
        PageRow("Privacy Policy", "What the app keeps, why, and what you control.") { onRead(SiteDocs.Page.PRIVACY) }
        PageRow("Terms of Use", "The rules for using MovieHouse.") { onRead(SiteDocs.Page.TERMS) }
        PageRow("Copyright", "How to send a notice, and what we do with it.") { onRead(SiteDocs.Page.COPYRIGHT) }
        Text("REACH US", style = MaterialTheme.typography.labelMedium, color = Mh.TextSecondary, modifier = Modifier.padding(top = 10.dp))
        Text("Point your phone's camera at a code.", style = MaterialTheme.typography.bodyMedium, color = Mh.TextSecondary)
        val channels = listOf(
            Triple("Telegram", links.telegram, "@" + links.handle(links.telegram).substringAfterLast('/')),
            Triple("YouTube", links.youtube, links.handle(links.youtube).substringAfterLast('/')),
            Triple("TikTok", links.tiktok, links.handle(links.tiktok).substringAfterLast('/')),
            Triple("Facebook", links.facebook, "/" + links.handle(links.facebook).substringAfterLast('/')),
            Triple("Email", links.emailUrl, links.email.replace("@", "@\u200B")), // may break after the @
            Triple("Website", links.website, links.handle(links.website)),
        )
        channels.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (name, url, handle) -> ChannelTile(name, url, handle, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun PageRow(title: String, note: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x0FFFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(note, style = MaterialTheme.typography.bodySmall, color = if (focused) Color(0xFF3A3B40) else Mh.TextSecondary)
            }
            Icon(TvIcons.ChevronRight, null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ChannelTile(name: String, url: String, handle: String, modifier: Modifier) {
    Surface(
        onClick = {},
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x14FFFFFF), contentColor = Color.White,
            focusedContainerColor = Color(0x26FFFFFF), focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(14.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            QrTile(url, 110.dp)
            Spacer(Modifier.height(8.dp))
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(handle, style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QrTile(text: String, size: androidx.compose.ui.unit.Dp) {
    val img = remember(text) { qrImage(text, 256) }
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(6.dp), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, text, modifier = Modifier.fillMaxSize(), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
    }
}

@Composable
private fun Dot(c: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(c))

@Composable
private fun StepLine(n: Int, text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(20.dp).background(Mh.Red, CircleShape), contentAlignment = Alignment.Center) {
            Text(n.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
    }
}

/**
 * A legal page, full screen, under the remote: Up/Down walks the paragraphs (each one is a
 * focusable row, so the list scrolls with the focus), Back closes.
 */
@Composable
internal fun LegalReader(page: SiteDocs.Page, onClose: () -> Unit) {
    var blocks by remember(page) { mutableStateOf<List<SiteDocs.Block>?>(null) }
    var failed by remember(page) { mutableStateOf(false) }
    var attempt by remember(page) { mutableIntStateOf(0) }
    val firstFr = remember { FocusRequester() }
    LaunchedEffect(page, attempt) {
        failed = false
        val b = SiteDocs.load(page)
        if (b == null) failed = true else blocks = b
    }
    androidx.activity.compose.BackHandler { onClose() }
    Box(Modifier.fillMaxSize().background(Mh.Bg)) {
        val list = blocks
        when {
            list != null -> {
                LazyColumn(
                    Modifier.fillMaxSize().focusRestorer().focusGroup(),
                    contentPadding = PaddingValues(start = 96.dp, end = 96.dp, top = 48.dp, bottom = 64.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(list) { i, b ->
                        ReaderBlock(b, if (i == 0) Modifier.focusRequester(firstFr) else Modifier)
                    }
                    item {
                        Spacer(Modifier.height(16.dp))
                        Text("Also at " + page.url.removePrefix("https://") + " · Press Back to return", style = MaterialTheme.typography.labelMedium, color = Mh.TextSecondary)
                    }
                }
                LaunchedEffect(list) { firstFr.focusSoon() }
            }
            failed -> CenterMessage("Couldn't load this page. Check the TV's connection.") {
                MhButton("Try again", primary = true) { attempt += 1 }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        }
    }
}

@Composable
private fun ReaderBlock(b: SiteDocs.Block, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val style = when (b.kind) {
        SiteDocs.Kind.TITLE -> MaterialTheme.typography.headlineMedium
        SiteDocs.Kind.NOTE -> MaterialTheme.typography.labelMedium
        SiteDocs.Kind.H2 -> MaterialTheme.typography.titleLarge
        SiteDocs.Kind.H3 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.bodyLarge
    }
    val top = when (b.kind) { SiteDocs.Kind.H2 -> 18.dp; SiteDocs.Kind.H3 -> 10.dp; else -> 0.dp }
    Surface(
        onClick = {},
        modifier = modifier.fillMaxWidth().padding(top = top).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = if (b.kind == SiteDocs.Kind.NOTE) Mh.TextSecondary else Color.White,
            focusedContainerColor = Color(0x1AFFFFFF), focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (b.kind == SiteDocs.Kind.LI) {
                Text("•", style = style, color = Mh.Red)
                Spacer(Modifier.width(12.dp))
            }
            Text(b.text, style = style, fontWeight = if (b.kind == SiteDocs.Kind.H2 || b.kind == SiteDocs.Kind.TITLE) FontWeight.Bold else null)
        }
    }
}
