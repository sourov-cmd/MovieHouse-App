package dev.sourovstore.moviehouse.ui.mbtest

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BG = Color(0xFF0B0B0F)
private val CARD = Color(0xFF16161C)
private val RED = Color(0xFFE50914)
private val GREEN = Color(0xFF46D369)
private val AMBER = Color(0xFFF0A500)

/**
 * Standalone verification screen. Runs MovieBoxProbe from the handset's own
 * residential IP and plays whatever it resolves, so playback can be proven
 * end to end on a real device rather than assumed.
 */
@Composable
fun MovieBoxTestScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("Lucifer") }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<MovieBoxProbe.Result?>(null) }

    Column(
        Modifier.fillMaxSize().background(BG)
            .padding(14.dp).verticalScroll(rememberScrollState())
    ) {
        Text("MovieBox — ডিভাইস প্রমাণ", color = Color.White,
            fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("আপনার ফোনের নিজের IP থেকে সরাসরি",
            color = Color(0xFF888888), fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).background(CARD, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = query, onValueChange = { query = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(RED),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    running = true; result = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { MovieBoxProbe.run(query.trim()) }
                        result = r; running = false
                    }
                },
                enabled = !running,
                colors = ButtonDefaults.buttonColors(containerColor = RED)
            ) { Text(if (running) "…" else "টেস্ট", fontWeight = FontWeight.Bold) }
        }

        Spacer(Modifier.height(10.dp))
        // Settles the Hong-Kong-or-proxy question from a Bangladeshi residential IP,
        // which is the only vantage point that can tell a geographic block apart
        // from a request-signing one.
        Button(
            onClick = {
                running = true; result = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) { MovieBoxProbe.probeMobileBff() }
                    result = r; running = false
                }
            },
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
        ) {
            Text(
                if (running) "…" else "মোবাইল BFF টেস্ট (bandar / GoT পাওয়া যায় কি?)",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(12.dp))
        if (running) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = RED)
            Spacer(Modifier.height(8.dp))
        }

        result?.let { res ->
            res.log.forEach { line ->
                val accent = when (line.kind) {
                    MovieBoxProbe.Kind.OK -> GREEN
                    MovieBoxProbe.Kind.BAD -> RED
                    MovieBoxProbe.Kind.WARN -> AMBER
                    MovieBoxProbe.Kind.INFO -> Color(0xFF555566)
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .background(CARD, RoundedCornerShape(7.dp))
                ) {
                    Box(Modifier.width(3.dp).height(34.dp).background(accent))
                    Text(
                        line.text, color = Color(0xFFEEEEEE), fontSize = 13.sp,
                        fontFamily = FontFamily.Default,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            val verdictOk = res.success
            Box(
                Modifier.fillMaxWidth()
                    .background(
                        if (verdictOk) Color(0xFF0D3D1C) else Color(0xFF3D0D0D),
                        RoundedCornerShape(9.dp)
                    ).padding(14.dp)
            ) {
                Text(
                    if (verdictOk) "✅ STREAM পাওয়া গেছে — নিচে প্লেয়ার"
                    else "❌ কোনো stream আসেনি",
                    color = if (verdictOk) GREEN else Color(0xFFFF6B6B),
                    fontWeight = FontWeight.Bold, fontSize = 14.sp
                )
            }

            if (verdictOk) {
                Spacer(Modifier.height(10.dp))
                ProbePlayer(ctx, res)
            }
        }
    }
}

@Composable
private fun ProbePlayer(ctx: Context, res: MovieBoxProbe.Result) {
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                     "(KHTML, like Gecko) Chrome/126.0 Safari/537.36"
            val dash = res.dashUrl
            val sign = res.signCookie
            if (!dash.isNullOrBlank() && !sign.isNullOrBlank()) {
                // HD path: the whole signCookie goes in X-MB-Token (form A)
                val f = DefaultHttpDataSource.Factory()
                    .setUserAgent(ua)
                    .setDefaultRequestProperties(
                        mapOf("X-MB-Token" to sign, "Referer" to "https://movie-box.co/")
                    )
                setMediaSource(
                    DashMediaSource.Factory(f).createMediaSource(
                        MediaItem.Builder().setUri(dash).setMimeType(MimeTypes.APPLICATION_MPD).build()
                    )
                )
            } else if (!res.mp4Url.isNullOrBlank()) {
                val f = DefaultHttpDataSource.Factory()
                    .setUserAgent(ua)
                    .setDefaultRequestProperties(mapOf("Referer" to "https://movie-box.co/"))
                setMediaSource(
                    ProgressiveMediaSource.Factory(f)
                        .createMediaSource(MediaItem.fromUri(res.mp4Url))
                )
            }
            prepare(); playWhenReady = false
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    AndroidView(
        factory = { c -> PlayerView(c).apply { this.player = player; useController = true } },
        modifier = Modifier.fillMaxWidth().height(230.dp)
            .background(Color.Black, RoundedCornerShape(8.dp))
    )
}
