package dev.sourovstore.moviehouse.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.common.IconChevron
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.common.IconGear
import dev.sourovstore.moviehouse.ui.common.IconHistory
import dev.sourovstore.moviehouse.ui.common.IconLock
import dev.sourovstore.moviehouse.ui.common.IconPlus
import dev.sourovstore.moviehouse.ui.common.IconProfile
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhGreen
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.Canvas
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.HistoryEntry
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.common.IconThumbUp
import dev.sourovstore.moviehouse.data.Site
import dev.sourovstore.moviehouse.data.SiteDocs
import dev.sourovstore.moviehouse.ui.common.Glyph
import androidx.compose.runtime.LaunchedEffect

/*
 * MY SPACE, PREMIUM (owner, 2026-09-29 and again 2026-09-30: *"My Space এর ভিতরে যত কিছু … আরো
 * নতুন নতুন কিছু এড করা বা আরো নতুন ডিজাইন দেওয়া … যেনো দেখতে আরো Premium লাগে"*)
 * -----------------------------------------------------------------------------------------
 * 1.2.37 gave it a profile card, three numbers and grouped rows. Round 5 adds what the big
 * apps' "My" pages have and ours did not, all from real data on this phone:
 *  - a settings shortcut in the header;
 *  - CONTINUE WATCHING: the titles left part-way, poster + how far in, one tap resumes
 *    at the saved second (the same entries and the same resume as Watch history);
 *  - counts beside Watch history / Downloads / My List;
 *  - SHARE & HELP: share the app with a friend, and the team's Telegram and Facebook (the
 *    links the What's New page already uses — WhatsNew.telegram()/facebook());
 *  - SIGN OUT ASKS FIRST. One stray tap used to sign the viewer out on the spot, and
 *    signing back in costs an e-mailed code (and the day's mail quota is finite).
 * Every row that existed still opens exactly what it opened before.
 */
@Composable
fun ProfileScreen(
    topInset: Dp,
    bottomInset: Dp,
    onSettings: () -> Unit,
    onNotifications: () -> Unit,
    onFeedback: () -> Unit = {},
    onHistory: () -> Unit = {},
    onAdmin: () -> Unit = {},
    onMyList: () -> Unit = {},
    onDownloads: () -> Unit = {},
    onResume: (HistoryEntry) -> Unit = {},
    onPlatforms: () -> Unit = {},
    onTvSignIn: () -> Unit = {},
    onLegal: (SiteDocs.Page) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val listCount = MyList.items.size
    val rev = Downloads.revision
    val dlCount = remember(rev) {
        runCatching { Downloads.init(context); Downloads.forActiveProfile().size }.getOrDefault(0)
    }
    val used = remember(rev) { runCatching { Downloads.bytesOnDisk() }.getOrDefault(0L) }
    val free = remember(rev) { runCatching { TransferRate.freeBytes(context) }.getOrDefault(0L) }
    val history = remember { runCatching { Settings.history() }.getOrDefault(emptyList()) }
    val resumable = remember(history) { continueWatching(history) }
    val email = Account.email
    val initial = email?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
    var askSignOut by remember { mutableStateOf(false) }
    // The team's channels: the server's list where it has answered, the compiled fallback until then.
    LaunchedEffect(Unit) { Site.load() }
    val links = Site.links

    LazyColumn(Modifier.fillMaxSize().background(MhBg)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = topInset + 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "My Space", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable { onSettings() },
                    contentAlignment = Alignment.Center,
                ) { IconGear(21.dp, Color.White) }
            }
        }
        // ---- Profile card
        item {
            Column(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF32100F), Color(0xFF1C1C22), MhSurface)))
                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The ACTIVE PROFILE's face and name (owner, 2026-12-10):
                    // whoever entered, that profile is who this space belongs
                    // to — no longer just the mail's first letter. The name
                    // is never cut: it wraps instead of ellipsising.
                    val activeProfile = ProfileStore.active
                    Box(
                        Modifier.size(60.dp).clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        activeProfile?.let { Color(it.colourArgb) } ?: MhRed,
                                        (activeProfile?.let { Color(it.colourArgb) } ?: MhRed)
                                            .copy(alpha = 0.55f),
                                    ),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconProfile(32.dp, Color.White, filled = true)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            activeProfile?.name ?: email ?: "Your account",
                            color = Color.White, fontSize = 18.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2,
                        )
                        if (activeProfile != null && email != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                email, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            (Account.entitlement?.plan ?: "free").replaceFirstChar { it.uppercase() } + " plan",
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth()) {
                    Stat("$listCount", "My List", Modifier.weight(1f).clickable { onMyList() })
                    StatDivider()
                    Stat("$dlCount", "Downloads", Modifier.weight(1f).clickable { onDownloads() })
                    StatDivider()
                    Stat(sizeText(used.takeIf { it > 0 }) ?: "0 MB", "Saved", Modifier.weight(1f).clickable { onDownloads() })
                }
                if (free > 0) {
                    Spacer(Modifier.height(14.dp))
                    val share = (used.toFloat() / (used + free).toFloat()).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x22FFFFFF))) {
                        Box(
                            Modifier.fillMaxWidth(share.coerceAtLeast(if (used > 0) 0.02f else 0f)).fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(MhRed, Color(0xFFFF5A63))))
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloads use ${sizeText(used.takeIf { it > 0 }) ?: "0 MB"} · ${sizeText(free) ?: "0 MB"} free on this phone",
                        color = MhTextSecondary, fontSize = 11.sp,
                    )
                }
            }
        }
        // ---- Continue watching (only when there is something to continue)
        if (resumable.isNotEmpty()) {
            item { SectionTitle("Continue watching") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(resumable.size) { i ->
                        val (h, f) = resumable[i]
                        ResumeCard(h, f) { onResume(h) }
                    }
                }
            }
        }
        // ---- The viewer's own numbers (signed in only; owner, 2026-10-08)
        if (Account.signedIn) {
            item { SectionTitle("Your watching") }
            item { YourStatsCard(history) }
        }
        item { SectionTitle("Library") }
        item {
            Group {
                Line("Watch history", onHistory, count = history.size) { IconHistory(20.dp, Color.White) }
                Line("Downloads", onDownloads, count = dlCount) { IconDownloads(20.dp, Color.White) }
                Line("My List", onMyList, last = true, count = listCount) { IconPlus(20.dp, Color.White) }
            }
        }
        item { SectionTitle("App") }
        item {
            Group {
                Line("Notifications", onNotifications) { IconBell(20.dp, Color.White) }
                /*
                 * MOVIEHOUSE ON EVERY SCREEN (owner, 2026-10-03): the TV app, and the screens
                 * still being built, each in a frame with the real picture — see PlatformsScreen.
                 */
                Line("MovieHouse on TV & other screens", onPlatforms, note = "TV · Web · Desktop") { Glyph("screens", 20.dp) }
                // SIGN IN ON TV (owner, 2026-10-05): scan the TV's QR or type its code here; the TV
                // signs in as this account with one tap — nothing typed on the remote (TvLink).
                Line("Sign in on TV", onTvSignIn, note = "Scan the TV's code") { Glyph("tv", 20.dp) }
                // অ্যাডমিন সারিটা শুধু তখনই বসে যখন সার্ভার বলে এই অ্যাকাউন্ট অ্যাডমিন।
                // অন্য কারো ফোনে এই অপশনটার অস্তিত্বই নেই।
                Line("App Settings", onSettings, last = !Account.isAdmin) { IconGear(20.dp, Color.White) }
                if (Account.isAdmin) Line("Admin", onAdmin, last = true) { IconLock(20.dp, MhRed) }
            }
        }
        /*
         * EVERY CHANNEL, AND THE RIGHT LINKS (owner, 2026-10-03)
         * -----------------------------------------------------------------------------------
         * *"এখনো মনে হয় Facebook, Tiktok, YouTube, Email ইত্যাদি এরকম সবগুলোই দেখানো হয় নাই (আর
         * লিংক বর্তমানে আলাদাও হতে পারে)"*. Two rows became six, and the addresses come from the
         * server's `support` block (Site) — the two that were compiled in before were dead.
         */
        item { SectionTitle("Share & help") }
        item {
            Group {
                Line("Feedback", onFeedback, note = "Tell us how it went") { IconThumbUp(19.dp, Color.White) }
                Line("Share MovieHouse", { shareApp(context) }) { IconShare(19.dp, Color.White) }
                Line("Telegram", { openLink(context, links.telegram) }, note = links.handle(links.telegram)) { Glyph("telegram", 19.dp) }
                Line("YouTube", { openLink(context, links.youtube) }, note = links.handle(links.youtube).substringAfterLast('/')) { Glyph("youtube", 19.dp) }
                Line("TikTok", { openLink(context, links.tiktok) }, note = links.handle(links.tiktok).substringAfterLast('/')) { Glyph("tiktok", 19.dp) }
                Line("Facebook", { openLink(context, links.facebook) }, note = links.handle(links.facebook).substringAfterLast('/')) { Glyph("facebook", 19.dp) }
                Line("Email support", { openLink(context, links.emailUrl) }, last = true, note = links.email) { Glyph("mail", 19.dp) }
            }
        }
        /*
         * THE LEGAL PAGES, IN THE APP (owner, 2026-10-03): *"app এও কি privacy policy, User
         * Agreement ইত্যাদি … দেখানো উচিৎ না"*. The site's own text, read in place (LegalScreen).
         */
        item { SectionTitle("About") }
        item {
            Group {
                Line("Privacy Policy", { onLegal(SiteDocs.Page.PRIVACY) }) { Glyph("shield", 19.dp) }
                Line("Terms of Use", { onLegal(SiteDocs.Page.TERMS) }) { Glyph("doc", 19.dp) }
                Line("Copyright", { onLegal(SiteDocs.Page.COPYRIGHT) }) { Glyph("copyright", 19.dp) }
                Line("Website", { openLink(context, links.website) }, last = true, note = links.handle(links.website)) { Glyph("globe", 19.dp) }
            }
        }
        item {
            if (Settings.familyModeEffective) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconLock(16.dp, MhGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Family Mode is on", color = MhGreen, fontSize = 12.sp)
                }
            }
        }
        item {
            Box(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF3A3B42), RoundedCornerShape(12.dp))
                    .clickable { askSignOut = true }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Sign out", color = MhRed, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        item {
            Text(
                "MovieHouse ${BuildConfig.VERSION_NAME}",
                color = MhTextDim, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        item { Spacer(Modifier.height(bottomInset + 100.dp)) }
    }

    if (askSignOut) {
        SignOutDialog(
            email = email,
            onConfirm = { askSignOut = false; scope.launch { Account.signOut() } },
            onDismiss = { askSignOut = false },
        )
    }
}

/**
 * The titles worth continuing: watched part-way (a saved second and a known length), not
 * finished (a finished title saves 0), newest first, at most ten. Each with how far in.
 */
internal fun continueWatching(history: List<HistoryEntry>, limit: Int = 10): List<Pair<HistoryEntry, Float>> =
    history.asSequence()
        .filter { it.positionMs > 0 }
        .mapNotNull { h ->
            val d = Settings.loadDuration(h.type, h.id, h.season, h.episode, h.mbId)
            if (d <= 0) null else h to (h.positionMs.toFloat() / d).coerceIn(0.02f, 1f)
        }
        .take(limit)
        .toList()

/** "Sign out?" — asked before the only action on this page that is costly to undo. */
@Composable
internal fun SignOutDialog(email: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1D22),
        title = { Text("Sign out?", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                (if (email != null) "You are signed in as $email. " else "") +
                    "To sign back in you will need a new code by e-mail. " +
                    "Your downloads stay on this phone.",
                color = MhTextSecondary, fontSize = 14.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Sign out", color = MhRed, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Color.White) }
        },
    )
}

@Composable
private fun ResumeCard(h: HistoryEntry, fraction: Float, onClick: () -> Unit) {
    Column(Modifier.width(112.dp).clickable { onClick() }) {
        Box(Modifier.width(112.dp).height(160.dp).clip(RoundedCornerShape(10.dp)).background(MhCard)) {
            if (!h.poster.isNullOrBlank()) {
                AsyncImage(
                    model = h.poster, contentDescription = h.title,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
                )
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(46.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
            )
            Box(
                Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { PlayGlyph(13.dp) }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                    .height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MhRed))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            h.title + (if (h.season != null && h.episode != null) " · S${h.season} E${h.episode}" else ""),
            color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlayGlyph(size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        drawPath(Path().apply { moveTo(w * 0.18f, 0f); lineTo(w, h / 2f); lineTo(w * 0.18f, h); close() }, Color.White)
    }
}

private fun openLink(context: android.content.Context, url: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
    if (context !is android.app.Activity) i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(i) }
}

/** The app's own page (share.sourovstore.dev): poster, a "Get the app" button, the App Link. */
internal const val SHARE_APP_URL = "https://share.sourovstore.dev"

private fun shareApp(context: android.content.Context) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_SUBJECT, "MovieHouse")
        putExtra(android.content.Intent.EXTRA_TEXT, "Movies, series and anime on MovieHouse:\n$SHARE_APP_URL")
    }
    val chooser = android.content.Intent.createChooser(send, "Share MovieHouse")
    if (context !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(chooser) }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = MhTextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.padding(vertical = 8.dp).width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.10f)))
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = MhTextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MhCard),
        content = content,
    )
}

@Composable
private fun Line(
    label: String,
    onClick: () -> Unit,
    last: Boolean = false,
    count: Int? = null,
    /** A small second line — the handle behind a channel, what a page holds. */
    note: String? = null,
    icon: @Composable () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = if (note != null) 11.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF2E2F36)),
                contentAlignment = Alignment.Center,
            ) { icon() }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = Color.White, fontSize = 15.sp)
                if (note != null) Text(note, color = MhTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (count != null && count > 0) {
                Text(
                    count.toString(), color = MhTextSecondary, fontSize = 13.sp,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            IconChevron(16.dp)
        }
        if (!last) HorizontalDivider(color = Color(0xFF2B2C33), thickness = 1.dp, modifier = Modifier.padding(start = 62.dp))
    }
}
