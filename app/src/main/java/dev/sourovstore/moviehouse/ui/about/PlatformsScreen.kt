package dev.sourovstore.moviehouse.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Platforms
import dev.sourovstore.moviehouse.data.Site
import dev.sourovstore.moviehouse.ui.common.Glyph
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconChevron
import dev.sourovstore.moviehouse.ui.common.IconDownload
import dev.sourovstore.moviehouse.ui.common.hasGlyph
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhGreen
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MOVIEHOUSE ON EVERY SCREEN (owner, 2026-10-03) — the phone's page.
 * ---------------------------------------------------------------------------------------------
 * What the reference app has as "TV Download & Web Link", in our own shape: every other screen
 * MovieHouse runs on (or will), each in a frame with the app's real picture on it, version and
 * size live from the site, the way onto that screen spelled out, and the ones still being built
 * marked "In development". The list itself comes from the site (see Platforms), so a new
 * platform appears here the day it ships, framed like the others, with no app update.
 */
@Composable
fun PlatformsScreen(topInset: Dp, bottomInset: Dp, onBack: () -> Unit, onTvSignIn: () -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Platforms.load(); Site.load() }
    val list = Platforms.forDevice(tv = false)
    val ready = list.filter { it.available }
    val soon = list.filter { !it.available }

    LazyColumn(
        Modifier.fillMaxSize().background(MhBg),
        contentPadding = PaddingValues(bottom = bottomInset + 40.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
                Text("Every screen", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Text(
                "One account. Your list, history and where you stopped follow you to each of these.",
                color = MhTextSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            )
        }
        // Already have the TV app? Signing it in is one scan from here (owner, 2026-10-05; TvLink).
        item(key = "tvsignin") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp)).background(MhCard)
                    .clickable { onTvSignIn() }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF2E2F36)), contentAlignment = Alignment.Center) {
                    Glyph("tv", 19.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sign in on TV", color = Color.White, fontSize = 15.sp)
                    Text("Scan the code on your TV's sign-in page. Nothing to type with the remote.", color = MhTextSecondary, fontSize = 12.sp)
                }
                IconChevron(16.dp)
            }
        }
        ready.forEach { p -> item(key = p.id) { BigCard(p, onDownload = { openUrl(context, p.download) }) } }
        if (soon.isNotEmpty()) {
            item { SectionTitle("Coming next") }
            // Two to a row: the compact tiles for screens that are still being built.
            val rows = soon.chunked(2)
            rows.forEach { pair ->
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { p ->
                            if (p.image.isNotBlank()) BigCard(p, onDownload = {}, modifier = Modifier.weight(1f), inset = false)
                            else SoonTile(p, Modifier.weight(1f))
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            val tg = Site.links.telegram
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp)
                    .clip(RoundedCornerShape(14.dp)).background(MhCard)
                    .clickable { openUrl(context, tg) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF2E2F36)), contentAlignment = Alignment.Center) {
                    Glyph("telegram", 19.dp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Release news on Telegram", color = Color.White, fontSize = 15.sp)
                    Text("Every new screen is announced there first.", color = MhTextSecondary, fontSize = 12.sp)
                }
                IconChevron(16.dp)
            }
        }
    }
}

/** An app that exists (or a coming one with a picture): its screen in a frame, then the facts. */
@Composable
private fun BigCard(p: Platforms.Platform, onDownload: () -> Unit, modifier: Modifier = Modifier, inset: Boolean = true) {
    val context = LocalContext.current
    val version = Platforms.versionLine(p)
    var steps by remember(p.id) { mutableStateOf(false) }
    Column(
        modifier.padding(horizontal = if (inset) 16.dp else 0.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF25161A), Color(0xFF1C1C22), MhSurface)))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Frame(p)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(p.available)
            Spacer(Modifier.weight(1f))
            if (version != null) Text(version, color = MhTextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(p.app, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(p.name, color = MhTextSecondary, fontSize = 13.sp)
        if (p.blurb.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(p.blurb, color = Color(0xFFD2D2D6), fontSize = 13.sp, lineHeight = 19.sp)
        }
        if (p.points.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            p.points.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    pair.forEach { pt ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Glyph("check", 14.dp, MhGreen)
                            Spacer(Modifier.width(6.dp))
                            Text(pt, color = MhTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (p.available) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (p.download.isNotBlank()) {
                    Row(
                        Modifier.clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(listOf(MhRed, MhRedDark)))
                            .clickable { onDownload() }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconDownload(16.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Download ${shortName(p)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (p.address.isNotBlank()) Pill("Copy link") { copy(context, "https://" + p.address) }
            }
            if (p.install.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { steps = !steps }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("How to install", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(if (steps) "⌄" else "›", color = MhTextSecondary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                if (steps) {
                    Spacer(Modifier.height(6.dp))
                    p.install.forEachIndexed { i, s -> Step(i + 1, s) }
                    if (p.address.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.35f))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                .clickable { copy(context, "https://" + p.address) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Glyph("globe", 15.dp, MhTextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Text(p.address, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("Copy", color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** "TV app", "Android app" — what the button says it downloads. */
private fun shortName(p: Platforms.Platform): String = when (p.id) {
    "tv" -> "TV app"
    "android" -> "Android app"
    else -> p.app
}

/** The screen in its frame, with the app's own picture on it. */
@Composable
private fun Frame(p: Platforms.Platform) {
    when (p.frame) {
        "phone" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(118.dp).aspectRatio(9f / 19f).clip(RoundedCornerShape(16.dp))
                    .background(Color.Black).border(2.dp, Color(0xFF3A3B42), RoundedCornerShape(16.dp)).padding(3.dp)
                    .clip(RoundedCornerShape(13.dp)),
            ) { Shot(p) }
        }
        "desktop" -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(10.dp))
                    .background(Color.Black).border(2.dp, Color(0xFF3A3B42), RoundedCornerShape(10.dp)).padding(3.dp)
                    .clip(RoundedCornerShape(7.dp)),
            ) { Shot(p) }
            Box(Modifier.fillMaxWidth(0.5f).height(5.dp).background(Color(0xFF2A2B31), RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)))
        }
        else -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
                    .background(Color.Black).border(2.dp, Color(0xFF3A3B42), RoundedCornerShape(8.dp)).padding(2.dp)
                    .clip(RoundedCornerShape(6.dp)),
            ) { Shot(p) }
            Box(Modifier.width(26.dp).height(10.dp).background(Color(0xFF2A2B31)))
            Box(Modifier.width(90.dp).height(4.dp).background(Color(0xFF3A3B42), RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun Shot(p: Platforms.Platform) {
    if (p.image.isNotBlank()) {
        // The brand mark sits under the picture, so the frame is never an empty black
        // rectangle while the picture loads or when it cannot be fetched.
        Box(Modifier.fillMaxSize().background(Color(0xFF0F1013)), contentAlignment = Alignment.Center) {
            MhLogo(28.dp, Modifier.alpha(0.35f))
            AsyncImage(
                model = p.image, contentDescription = p.app,
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            )
        }
    } else Box(Modifier.fillMaxSize().background(Color(0xFF17171B)), contentAlignment = Alignment.Center) {
        if (hasGlyph(p.icon)) Glyph(p.icon, 34.dp, Color(0xFF4A4B52))
    }
}

/** A screen that is still being built, with no picture yet: name, icon, "In development". */
@Composable
private fun SoonTile(p: Platforms.Platform, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(MhCard)
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2E2F36)), contentAlignment = Alignment.Center) {
            if (hasGlyph(p.icon)) Glyph(p.icon, 20.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(p.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(p.app, color = MhTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        StatusPill(false)
    }
}

@Composable
private fun StatusPill(available: Boolean) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (available) MhGreen else Color(0xFFE0A030)))
        Spacer(Modifier.width(6.dp))
        Text(
            if (available) "Available" else "In development",
            color = if (available) MhGreen else Color(0xFFE0A030), fontSize = 11.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(MhRed), contentAlignment = Alignment.Center) {
            Text(n.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color(0xFFD2D2D6), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = MhTextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
    )
}

private fun copy(context: android.content.Context, text: String) {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    cm?.setPrimaryClip(android.content.ClipData.newPlainText("MovieHouse", text))
    android.widget.Toast.makeText(context, "Copied: $text", android.widget.Toast.LENGTH_SHORT).show()
}
