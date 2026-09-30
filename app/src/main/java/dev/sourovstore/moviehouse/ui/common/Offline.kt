package dev.sourovstore.moviehouse.ui.common

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.OfflineShelves
import kotlinx.coroutines.delay

/*
 * OFFLINE, THE WAY THE REFERENCE APP SAYS IT (owner, 2026-09-29)
 * =============================================================================
 * Both pieces are drawn from his recording of MovieBox with the phone offline:
 *  - [OfflineCard]: in the feed, under the billboard — a wifi-off mark, "Connect to the
 *    internet", and two buttons side by side, [Go to Settings] and a green [Retry]. After
 *    a Retry that finds no connection, a short "No network connection" note.
 *  - [OfflinePage]: a tab that has nothing kept to show — a wifi-off mark over a dim band,
 *    "Connect to the internet", a card listing what comes back with the connection, a
 *    wide Retry and a Go to Settings under it. The bottom bar stays usable, so Downloads
 *    is one tap away.
 * The accent is our red where theirs is green.
 */

private val OffAccent = Brush.horizontalGradient(listOf(Color(0xFFE50914), Color(0xFFFF4D57)))
private val OffCard = Color(0xFF1B1D22)

/** Opens the phone's own connection panel (Android 10+), or its network settings. */
fun openConnectionSettings(context: Context) {
    val panel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    } else Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
    runCatching { context.startActivity(panel.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
}

/**
 * A Retry that tells the truth: back online, the page reloads from the network; still
 * offline, a spinner for a moment (a real check of the connection) and then the note.
 */
@Composable
private fun rememberRetry(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    var checking by remember { mutableStateOf(false) }
    var ask by remember { mutableIntStateOf(0) }
    LaunchedEffect(ask) {
        if (ask == 0) return@LaunchedEffect
        checking = true
        delay(700)
        checking = false
        if (Connectivity.online) OfflineShelves.networkReturned()
        else Toast.makeText(context, "No network connection", Toast.LENGTH_SHORT).show()
    }
    return checking to { if (!checking) ask += 1 }
}

@Composable
fun WifiOffMark(size: Dp, tint: Color = Color(0xFFFF4D57)) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val c = Offset(w / 2f, w * 0.78f)
        val st = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        for ((i, r) in listOf(0.62f, 0.42f, 0.22f).withIndex()) {
            val rr = w * r
            drawArc(
                tint.copy(alpha = 1f - i * 0.12f), startAngle = 225f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2), style = st,
            )
        }
        drawCircle(tint, radius = w * 0.06f, center = c)
        drawLine(tint, Offset(w * 0.16f, w * 0.12f), Offset(w * 0.86f, w * 0.90f), w * 0.085f, StrokeCap.Round)
    }
}

/** The card in the feed: the page above and below it is what was kept from last time. */
@Composable
fun OfflineCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (checking, retry) = rememberRetry()
    Column(
        modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF22262E), Color(0xFF181A1F))))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (checking) {
            Box(Modifier.height(74.dp), Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            WifiOffMark(17.dp, Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Connect to the internet", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable { openConnectionSettings(context) },
                Alignment.Center,
            ) { Text("Go to Settings", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp))
                    .background(OffAccent).clickable { retry() },
                Alignment.Center,
            ) { Text("Retry", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** A tab with nothing kept to show while offline. */
@Composable
fun OfflinePage(topPadding: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (checking, retry) = rememberRetry()
    Column(
        modifier.fillMaxSize().padding(top = topPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(150.dp).background(
                Brush.verticalGradient(listOf(Color(0xFF1A1D23), Color(0xFF0E0F12)))
            ),
            Alignment.Center,
        ) { WifiOffMark(64.dp) }
        if (checking) {
            Spacer(Modifier.height(60.dp))
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
            return@Column
        }
        Spacer(Modifier.height(10.dp))
        Text("Connect to the internet", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier.padding(horizontal = 18.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(OffCard).padding(16.dp)
        ) {
            Text("When your internet connection is restored:", color = Color.White, fontSize = 14.sp,
                fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(12.dp))
            OfflineBullet("FREE", "Explore movies, TV series, anime and more")
            OfflineBullet("HD", "Stream and download in the best quality your line carries")
            OfflineBullet("\u2193", "Watch your downloads any time, even offline")
        }
        Spacer(Modifier.height(26.dp))
        Box(
            Modifier.padding(horizontal = 56.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp))
                .background(OffAccent).clickable { retry() },
            Alignment.Center,
        ) { Text("Retry", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.padding(horizontal = 56.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.10f)).clickable { openConnectionSettings(context) },
            Alignment.Center,
        ) { Text("Go to Settings", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun OfflineBullet(badge: String, text: String) {
    Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(width = 30.dp, height = 20.dp).clip(RoundedCornerShape(4.dp))
                .border(1.dp, Color(0xFFFF4D57), RoundedCornerShape(4.dp)),
            Alignment.Center,
        ) { Text(badge, color = Color(0xFFFF4D57), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
    }
}
