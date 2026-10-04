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
            Text("${"%.1f".format(rel.sizeBytes / 1048576.0)} MB", color = MhTextDim, fontSize = 11.sp)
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
 * THE UPDATE IS A POP-UP, NOT A PAGE (owner, 2026-10-04: "App Update এর সিস্টেমটা পপ-আপ এর
 * মতো করা যায় না, বর্তমানে সম্পূর্ণ পেজ আছে")
 * -----------------------------------------------------------------------------------------
 * Same shape as [dev.sourovstore.moviehouse.account.SetPasswordDialog]: the app stays where it
 * was, blurred behind a dark scrim, and this card sits on top. The card never grows past 86 %
 * of the screen: the heading and the "Update now" button are always in view, and only the
 * "What's new" list scrolls between them, so the button is never pushed off a small phone.
 *
 * mandatory = true: no "Later", Back does nothing, tapping outside does nothing — the rule
 * "this version can no longer be used" stays unbreakable. While the file downloads, the card
 * cannot be dismissed either, so a stray Back press never throws the download away.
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
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp

    Dialog(
        onDismissRequest = { if (canSkip) onSkip() },
        properties = DialogProperties(
            dismissOnBackPress = canSkip,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(MhSurface)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ---- head: what this is, in two lines
            MhLogo(height = 28.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                if (mandatory) "Update required" else "A new version is ready",
                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append("MovieHouse ")
                    append(rel?.versionName ?: "")
                    if (rel != null && rel.sizeBytes > 0) append(" · ${"%.1f".format(rel.sizeBytes / 1048576.0)} MB")
                    append(if (mandatory) " is required to keep watching." else " is available.")
                    append(" It installs from inside the app — it only takes a moment.")
                },
                color = MhTextSecondary, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
            )

            // ---- middle: what's new (the only part that scrolls)
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("What's new", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                WhatsNewList(doc, release, rel?.notes.orEmpty())
                Spacer(Modifier.height(18.dp))
                SupportRow(WhatsNew.telegram(), WhatsNew.facebook())
            }

            // ---- foot: the button, always on screen
            Spacer(Modifier.height(18.dp))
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
                Updater.State.READY -> {
                    Text("Opening the installer…", color = MhGreen, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "If it did not open, or you closed it, press Install.",
                        color = MhTextDim, fontSize = 11.5.sp, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    MhButton("Install") { scope.launch { Updater.install(ctx) } }
                }
                else -> {
                    MhButton(if (Updater.error != null) "Try again" else "Update now") {
                        scope.launch { Updater.downloadAndInstall(ctx) }
                    }
                    if (!mandatory) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Later", color = MhTextSecondary, fontSize = 13.sp,
                            modifier = Modifier.clickable { onSkip() }.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            if (Updater.error != null) {
                Spacer(Modifier.height(10.dp))
                Text(Updater.error!!, color = MhRed, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
