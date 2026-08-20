package dev.sourovstore.moviehouse.ui.player

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.sourovstore.moviehouse.ui.common.IconClose

/**
 * Trailers come from TMDB as YouTube ids, and the only legitimate way to play them is
 * YouTube's own embedded player, which carries YouTube's branding. The owner accepted
 * that trade for trailers specifically. Nothing else in the app uses a web view for its
 * interface: this is a video surface, not a shell.
 *
 * Loading the embed URL on its own fails with YouTube error 153, "video player
 * configuration error", because the embed insists on being inside a page with a real
 * origin. So the gateway serves that page from our own domain and the iframe sits inside
 * it. Verified end to end: the inner player reaches readyState 4 and the clock advances.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerPlayer(youtubeUrl: String, onClose: () -> Unit) {
    val key = extractKey(youtubeUrl) ?: return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f))) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(16f / 9f)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                        settings.allowContentAccess = true
                        settings.allowFileAccess = false
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl(dev.sourovstore.moviehouse.BuildConfig.API_BASE + "/v1/trailer?key=" + key)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(14.dp).size(36.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { IconClose(18.dp, Color.White) }
    }
}

private fun extractKey(url: String): String? {
    val v = Regex("[?&]v=([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)
    if (v != null) return v
    return Regex("youtu\\.be/([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)
}

private fun html(key: String) = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;padding:0;background:#000;height:100%}iframe{border:0;width:100%;height:100%}</style>
</head><body>
<iframe src="https://www.youtube.com/embed/$key?autoplay=1&playsinline=1&modestbranding=1&rel=0"
 allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
</body></html>
""".trimIndent()
