package dev.sourovstore.moviehouse.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.sourovstore.moviehouse.account.MhButton
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.common.ScrollStateScrollbar
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.launch

/**
 * আপডেটের পর্দা — এখান থেকেই নামে, যাচাই হয়, ইনস্টল হয়। কোনো ব্রাউজার নয়।
 * =============================================================================
 * mandatory = true হলে ফেরার পথ নেই।
 *
 * মালিকের নিয়ম (২০২৬-০৯-০৮): এই পাতায় দেখতে হবে ঠিক কী কী নতুন — আসল স্ক্রিনশটসহ —
 * আর সাথে Telegram ও Facebook পেজ, যাতে ইউজার এখান থেকেই সাপোর্ট চাইতে পারে।
 * লেখা ও ছবি আসে [WhatsNew] থেকে (আলাদা ফাইল, তাই APK ছাড়াই বদলানো যায়);
 * না পাওয়া গেলে সার্ভারের `notes` লেখাটাই থাকে। সব লেখা ইংরেজিতে।
 *
 * পুরো পাতা স্ক্রল হয়: ছোট পর্দায় ছবি ঢুকলেও "Update now" বোতাম হাতের নাগালেই থাকে।
 *
 * ২০২৬-১০-০৪ থেকে অ্যাপ চালু হলে এই পাতা নয়, [UpdateDialog] পপ-আপটা দেখানো হয় (মালিকের চাওয়া)।
 * পাতাটা রাখা আছে — একই তথ্য, পুরো পর্দায় — যদি কখনো আবার দরকার হয়।
 */
@Composable
fun UpdateScreen(topInset: Dp, mandatory: Boolean, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rel = Updater.latest
    val state = Updater.state

    // নতুন ভার্সনের বদলগুলো — ইউজার এখনো সেই ভার্সনে নেই, তাই তার নিজের APK-তে
    // এই লেখা বা ছবি থাকতেই পারে না; সেজন্যই বাইরে থেকে আনা হয়।
    LaunchedEffect(Unit) { WhatsNew.load() }
    val doc = WhatsNew.doc
    val release = pickRelease(doc, rel?.versionCode ?: Updater.currentVersion)

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = topInset + 40.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 34.dp)
        Spacer(Modifier.height(22.dp))
        Text(
            if (mandatory) "Update required" else "A new version is ready",
            color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (mandatory)
                "MovieHouse ${rel?.versionName ?: ""} is required to keep watching. " +
                    "The update installs from inside the app — it only takes a moment."
            else "MovieHouse ${rel?.versionName ?: ""} is available.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )

        Spacer(Modifier.height(22.dp))

        // ---- ধাপ ১: নামানো/ইনস্টল করার বোতাম উপরেই, যাতে খুঁজতে না হয়
        when (state) {
            Updater.State.DOWNLOADING, Updater.State.VERIFYING -> {
                LinearProgressIndicator(
                    progress = { Updater.progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MhRed,
                    trackColor = MhCard,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (state == Updater.State.VERIFYING) "Checking the file…"
                    else "Downloading… ${(Updater.progress * 100).toInt()}%",
                    color = MhTextSecondary, fontSize = 12.sp,
                )
            }
            Updater.State.READY -> Text("Opening the installer…", color = MhGreen, fontSize = 13.sp)
            else -> {
                MhButton("Update now") { scope.launch { Updater.downloadAndInstall(ctx) } }
                if (!mandatory) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Later", color = MhTextSecondary, fontSize = 13.sp,
                        modifier = Modifier.clickable { onSkip() },
                    )
                }
            }
        }

        if (Updater.error != null) {
            Spacer(Modifier.height(16.dp))
            Text(Updater.error!!, color = MhRed, fontSize = 12.sp, textAlign = TextAlign.Center)
        }

        if (rel != null && rel.sizeBytes > 0) {
            Spacer(Modifier.height(12.dp))
            Text("${"%.2f".format(rel.sizeBytes / 1000000.0)} MB", color = MhTextDim, fontSize = 11.sp)
        }

        // ---- ধাপ ২: ঠিক কী কী নতুন, ছবিসহ
        Spacer(Modifier.height(26.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("What's new", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        WhatsNewList(doc, release, rel?.notes.orEmpty())

        // ---- ধাপ ৩: সাপোর্ট
        Spacer(Modifier.height(26.dp))
        SupportRow(WhatsNew.telegram(), WhatsNew.facebook())
    }
}

/* ----------------------------------------------------------------- popup */
/**
 * THE UPDATE TAKES THE WHOLE SCREEN NOW (owner, 2026-11-25 — the design of
 * the reference app's update screen, which he recorded and sent): the
 * pop-up card is gone. An eyebrow line, the illustration (a person before
 * the phone, jumping for joy until the update starts, then turning its
 * gear while it runs — [UpdateIllustration]), the version in display
 * type, what is installed and what is available, then what is new in
 * Bangla and English tabs (Bangla first — his words), and one big button
 * that FILLS with the download as it comes down, the way theirs does.
 * The whole page scrolls under a scroll line at its right edge.
 *
 * The rules underneath do not change: mandatory means no way back (no
 * Later, Back does nothing, tapping outside does nothing), and while the
 * file downloads the page cannot be dismissed either — only Cancel,
 * which really cancels. The download machinery is [Updater]'s, untouched.
 */
@Composable
fun UpdateDialog(mandatory: Boolean, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rel = Updater.latest
    val state = Updater.state
    val busy = state == Updater.State.DOWNLOADING || state == Updater.State.VERIFYING
    val canSkip = !mandatory && !busy

    LaunchedEffect(Unit) { WhatsNew.load() }
    val doc = WhatsNew.doc
    val release = pickRelease(doc, rel?.versionCode ?: Updater.currentVersion)
    // Bangla first (owner, 2026-11-25): the tab is selected before the
    // English one, and a release without Bangla points shows its English
    // ones here rather than an empty tab.
    var bnTab by remember { mutableStateOf(true) }
    // The Bangla tab also covers a release that came from the notes
    // alone (no What's New doc entry): without this the tab does
    // nothing there and the points stay English under it.
    val notesRelease = remember(rel?.notes) { notesAsRelease(rel?.notes.orEmpty()) }
    val shownRelease = when {
        bnTab && release != null -> release.copy(highlights = visibleHighlightsBn(release))
        bnTab && notesRelease != null -> notesRelease.copy(highlights = visibleHighlightsBn(notesRelease))
        release != null -> release
        else -> notesRelease
    }
    val pageScroll = rememberScrollState()
    val sizeMb = (rel?.sizeBytes ?: 0L) / 1000000.0

    Dialog(
        onDismissRequest = { if (canSkip) onSkip() },
        properties = DialogProperties(
            dismissOnBackPress = canSkip,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(Modifier.fillMaxSize().background(MhBg)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScroll)
                    .padding(horizontal = 22.dp)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 20.dp, bottom = 28.dp),
            ) {
                Text(
                    if (mandatory) "UPDATE REQUIRED" else "NEW UPDATE",
                    color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(18.dp))
                UpdateIllustration(working = busy, tv = false)
                Spacer(Modifier.height(22.dp))
                Text(
                    "Version ${rel?.versionName ?: ""} " +
                        if (mandatory) "is required." else "is ready.",
                    color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold,
                    lineHeight = 34.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (mandatory) {
                        "MovieHouse ${rel?.versionName ?: ""} is required to keep watching. " +
                            "The update installs from inside the app — it only takes a moment."
                    } else {
                        "MovieHouse ${rel?.versionName ?: ""} is available. " +
                            "The update installs from inside the app — it only takes a moment."
                    },
                    color = MhTextSecondary, fontSize = 13.sp, lineHeight = 19.sp,
                )
                Spacer(Modifier.height(18.dp))
                // Installed / available, the reference screen's own table.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MhCard)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Installed", color = MhTextDim, fontSize = 12.5.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            dev.sourovstore.moviehouse.BuildConfig.VERSION_NAME +
                                installedSizeMb(ctx).let { if (it > 0) " · ${"%.2f".format(it)} MB" else "" },
                            color = MhTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Available", color = MhTextDim, fontSize = 12.5.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            (rel?.versionName ?: "") +
                                if (rel != null && rel.sizeBytes > 0) " · ${"%.2f".format(sizeMb)} MB" else "",
                            color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                // What's new, in two languages — Bangla selected first.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("What's new", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    UpdateLangTab("বাংলা", bnTab) { bnTab = true }
                    Spacer(Modifier.width(6.dp))
                    UpdateLangTab("English", !bnTab) { bnTab = false }
                }
                Spacer(Modifier.height(12.dp))
                WhatsNewList(doc, shownRelease, rel?.notes.orEmpty())
                Spacer(Modifier.height(22.dp))
                SupportRow(WhatsNew.telegram(), WhatsNew.facebook())
                Spacer(Modifier.height(28.dp))
                // The one big button, and what rides under it per state.
                when (state) {
                    Updater.State.DOWNLOADING -> {
                        UpdateFillButton(Updater.progress, "Downloading · ${(Updater.progress * 100).toInt()}%")
                        Spacer(Modifier.height(9.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${"%.2f".format(sizeMb * Updater.progress)} MB of ${"%.2f".format(sizeMb)} MB",
                                color = MhTextDim, fontSize = 11.5.sp,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "CANCEL", color = MhTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { Updater.cancelDownload() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Updater.State.VERIFYING -> {
                        UpdateFillButton(1f, "Checking the file…")
                    }
                    Updater.State.READY -> {
                        Box(
                            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable { scope.launch { Updater.install(ctx) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Install update", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(9.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Downloaded · ${"%.2f".format(sizeMb)} MB",
                                color = MhTextDim, fontSize = 11.5.sp,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "DOWNLOAD AGAIN", color = MhTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { scope.launch { Updater.downloadAndInstall(ctx) } }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                    else -> {
                        Box(
                            Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp))
                                .background(MhRed)
                                .clickable { scope.launch { Updater.downloadAndInstall(ctx) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (Updater.error != null) "Try again" else "Download update",
                                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        if (!mandatory) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Later", color = MhTextSecondary, fontSize = 13.sp,
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { onSkip() }
                                    .padding(vertical = 4.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (Updater.error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        Updater.error!!, color = MhRed, fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "APK · DIRECT FROM SERVER",
                    color = MhTextDim, fontSize = 10.5.sp, letterSpacing = 1.5.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
            ScrollStateScrollbar(
                pageScroll,
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 12.dp),
            )
        }
    }
}

/** One language tab of the update page: a pill, red when it is the one showing. */
@Composable
private fun UpdateLangTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) MhRed else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 6.dp),
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** The downloading button: a dark red track the brand red fills as the
 * file comes down, its label riding on top — the reference screen's own
 * way of showing progress, no separate thin line. */
@Composable
private fun UpdateFillButton(progress: Float, label: String) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF4A0F0D)),
    ) {
        Box(
            Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                .background(MhRed),
        )
        Text(
            label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}


/** Installed APK size in decimal MB, the same measure the Available row
 *  uses, so the two rows compare honestly. */
private fun installedSizeMb(ctx: android.content.Context): Double = try {
    val dir = ctx.packageManager.getApplicationInfo(ctx.packageName, 0).sourceDir
    java.io.File(dir).length() / 1000000.0
} catch (e: Exception) { 0.0 }
