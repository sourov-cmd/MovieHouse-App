package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * Downloads. The transfer engine arrives in phase 5; this is the shelf it will fill, and
 * it already reports the real settings that will govern it rather than inventing entries.
 */
@Composable
fun DownloadsScreen(topInset: Dp, bottomInset: Dp) {
    Column(Modifier.fillMaxSize().background(MhBlack)) {
        Text(
            "Downloads",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, top = topInset + 14.dp, bottom = 8.dp)
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 34.dp, vertical = 0.dp).padding(bottom = bottomInset + 90.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconDownloads(44.dp, MhTextDim)
            Spacer(Modifier.height(14.dp))
            Text(
                if (Connectivity.online) "Nothing downloaded yet" else "You are offline",
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            if (!Connectivity.online) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Anything you have downloaded still plays with no connection. Everything else waits here until you are back on.",
                    color = MhTextSecondary, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Downloads are unlimited and live on this device, so they never cost you a plan slot. " +
                    "Only the resolution follows your plan.",
                color = MhTextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Text(
                "Quality: ${Settings.downloadQuality}   ·   " +
                    if (Settings.wifiOnlyDownloads) "Wi-Fi only" else "Wi-Fi and mobile data",
                color = MhTextDim,
                fontSize = 11.sp
            )
        }
    }
}
