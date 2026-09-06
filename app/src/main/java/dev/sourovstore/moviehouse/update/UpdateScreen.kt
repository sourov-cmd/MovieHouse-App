package dev.sourovstore.moviehouse.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
 * বাধ্যতামূলক আপডেটের পর্দা — এখান থেকে ফেরার পথ নেই (mandatory = true হলে)।
 * পুরো কাজটা অ্যাপের ভেতরেই: নামানো, যাচাই, ইনস্টল। কোনো ব্রাউজার নয়।
 * সব লেখা ইংরেজিতে।
 */
@Composable
fun UpdateScreen(topInset: Dp, mandatory: Boolean, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val rel = Updater.latest
    val state = Updater.state

    Column(
        Modifier.fillMaxSize().background(MhBlack).padding(horizontal = 28.dp).padding(top = topInset + 90.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 40.dp)
        Spacer(Modifier.height(30.dp))
        Text(
            if (mandatory) "Update required" else "A new version is ready",
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (mandatory)
                "MovieHouse ${rel?.versionName ?: ""} is required to keep watching. " +
                    "The update installs from inside the app — it only takes a moment."
            else "MovieHouse ${rel?.versionName ?: ""} is available.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )
        if (!rel?.notes.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(rel!!.notes, color = MhTextDim, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(28.dp))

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
                    Spacer(Modifier.height(14.dp))
                    Text("Later", color = MhTextSecondary, fontSize = 13.sp,
                        modifier = Modifier.clickable { onSkip() })
                }
            }
        }

        if (Updater.error != null) {
            Spacer(Modifier.height(18.dp))
            Text(Updater.error!!, color = MhRed, fontSize = 12.sp, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(30.dp))
        if (rel != null && rel.sizeBytes > 0) {
            Text("${"%.1f".format(rel.sizeBytes / 1048576.0)} MB", color = MhTextDim, fontSize = 11.sp)
        }
    }
}
