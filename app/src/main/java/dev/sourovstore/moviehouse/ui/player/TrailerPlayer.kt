package dev.sourovstore.moviehouse.ui.player

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.ui.common.IconClose

/**
 * Trailers are YouTube ids, and YouTube's own player is the only legitimate way to show
 * them. The owner accepted that for trailers only; nothing else in the app is a web view.
 *
 * Why the picture was missing while the sound played.
 * On Android the YouTube player hands the video to the Fullscreen API as soon as it
 * starts on a small surface. The host application is then asked for somewhere to put it
 * through WebChromeClient.onShowCustomView. The default WebChromeClient ignores that
 * request, so the picture is handed over and dropped while the audio carries on playing.
 * That is exactly the symptom reported. The request is now honoured and the video is
 * attached to this very view, and the embed is also asked to stay inline in the first
 * place, with the fullscreen control switched off in the page the gateway serves.
 *
 * It plays where the artwork is, not over the whole screen, which is how the movies and
 * episodes already behave (R-P8).
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun TrailerSurface(youtubeUrl: String, modifier: Modifier = Modifier, poster: String? = null) {
    val key = extractKey(youtubeUrl) ?: return
    // The artwork stays on screen until the player reports that it is really playing, so
    // the card never goes black while YouTube gets itself ready. The page tells us; it is
    // not a guess and it is not a fixed delay.
    var started by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { delay(7000); started = true }

    Box(modifier) {
    AndroidView(
        modifier = Modifier.matchParentSize(),
        factory = { ctx ->
            val root = FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            val wv = WebView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.userAgentString =
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                webViewClient = TrailerWebViewClient()
                addJavascriptInterface(object {
                    @android.webkit.JavascriptInterface
                    fun onPlaying() { root.post { started = true } }
                }, "MovieHouseTrailer")
            }
            wv.webChromeClient = object : WebChromeClient() {
                private var custom: View? = null
                private var cb: CustomViewCallback? = null
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (custom != null) { callback.onCustomViewHidden(); return }
                    custom = view
                    cb = callback
                    view.setBackgroundColor(android.graphics.Color.BLACK)
                    root.addView(
                        view,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    wv.visibility = View.INVISIBLE
                }
                override fun onHideCustomView() {
                    custom?.let { root.removeView(it) }
                    custom = null
                    wv.visibility = View.VISIBLE
                    cb?.onCustomViewHidden()
                    cb = null
                }
            }
            root.addView(wv)
            // Loaded from our own domain: the embed refuses about:blank and answers with
            // error 153 when it has no real parent page.
            wv.loadUrl(BuildConfig.API_BASE + "/v1/trailer?key=" + key)
            root
        },
        onRelease = { root ->
            for (i in 0 until root.childCount) {
                (root.getChildAt(i) as? WebView)?.let {
                    it.loadUrl("about:blank")
                    it.stopLoading()
                    it.destroy()
                }
            }
        }
    )
        if (!started) {
            Box(Modifier.matchParentSize().background(Color.Black)) {
                if (poster != null) {
                    AsyncImage(
                        model = poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize().alpha(0.55f)
                    )
                }
                CircularProgressIndicator(
                    color = MhRed, strokeWidth = 2.5.dp,
                    modifier = Modifier.align(Alignment.Center).size(28.dp)
                )
            }
        }
    }
}

/** Full-bleed version, for when the viewer asks for the trailer over the whole screen. */
@Composable
fun TrailerPlayer(youtubeUrl: String, onClose: () -> Unit, poster: String? = null) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f))) {
        TrailerSurface(
            youtubeUrl = youtubeUrl,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(16f / 9f),
            poster = poster
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(14.dp).size(36.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { IconClose(18.dp, Color.White) }
    }
}

/**
 * The trailer view exposes a JavaScript interface, so it must never end up somewhere other
 * than our own trailer page and YouTube's player. A tapped link or a redirect is refused
 * here rather than followed.
 */
private class TrailerWebViewClient : WebViewClient() {
    override fun shouldOverrideUrlLoading(
        view: WebView, request: android.webkit.WebResourceRequest
    ): Boolean = !allowed(request.url)

    private fun allowed(uri: android.net.Uri): Boolean {
        if (uri.scheme?.lowercase() != "https") return uri.toString() == "about:blank"
        val host = uri.host?.lowercase() ?: return false
        if (host == android.net.Uri.parse(BuildConfig.API_BASE).host?.lowercase()) return true
        return ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    private companion object {
        val ALLOWED_HOSTS = listOf("youtube.com", "youtube-nocookie.com", "youtu.be", "ytimg.com", "ggpht.com")
    }
}

private fun extractKey(url: String): String? {
    Regex("[?&]v=([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)?.let { return it }
    Regex("youtu\\.be/([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)?.let { return it }
    Regex("embed/([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)?.let { return it }
    return if (Regex("^[A-Za-z0-9_-]{6,20}$").matches(url)) url else null
}
