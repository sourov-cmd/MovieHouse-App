package dev.sourovstore.moviehouse.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            .background(MhBlack)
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
