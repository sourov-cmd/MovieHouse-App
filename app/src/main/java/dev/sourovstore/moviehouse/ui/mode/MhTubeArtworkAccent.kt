package dev.sourovstore.moviehouse.ui.mode

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The cover's own colour for tinting what stands behind or around it,
 * the way Flow derives it: the vivid swatch first (vibrant, then light
 * vibrant, then light muted), falling back to the darker base swatch
 * (dark muted, dark vibrant, dominant). Null until the colour is
 * known, so the surface stands plain first and takes the tint once
 * the cover is in.
 *
 * The picture is read from the image cache only, never downloaded for
 * a tint: pass the URL once the cover itself has loaded. The swatch
 * is kept per URL for the process (256 entries, Flow's bound), so a
 * card scrolled back into view does not run the palette again. The
 * sample is decoded at 64px, Flow's accent sample size.
 */
@Composable
internal fun rememberTubeArtworkAccent(thumbnailUrl: String?): Color? {
    val context = LocalContext.current
    var accent by remember(thumbnailUrl) {
        mutableStateOf(thumbnailUrl?.let { tubeArtworkAccents.get(it) })
    }
    LaunchedEffect(thumbnailUrl) {
        if (thumbnailUrl.isNullOrEmpty() || accent != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .allowHardware(false)
            .size(TUBE_ACCENT_SAMPLE_PX)
            .networkCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
            ?: return@LaunchedEffect
        val swatch = withContext(Dispatchers.Default) {
            val palette = Palette.from(result.image.toBitmap()).generate()
            val vivid = palette.vibrantSwatch
                ?: palette.lightVibrantSwatch
                ?: palette.lightMutedSwatch
            val base = palette.darkMutedSwatch
                ?: palette.darkVibrantSwatch
                ?: palette.dominantSwatch
            (vivid ?: base)?.let { Color(it.rgb) }
        } ?: return@LaunchedEffect
        tubeArtworkAccents.put(thumbnailUrl, swatch)
        accent = swatch
    }
    return accent
}

private const val TUBE_ACCENT_SAMPLE_PX = 64
private val tubeArtworkAccents = LruCache<String, Color>(256)
