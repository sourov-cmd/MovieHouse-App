package dev.sourovstore.moviehouse.ui.mode

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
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

/**
 * The playing row's colours, keyed to its own cover the way Flow
 * derives them: the cover's vivid hue carried at the theme's
 * container tone for the row, at the on-container tone for its words
 * (moved until the words clear 4.5:1 on the row), and at the primary
 * tone for the waveform and track number (moved until it clears
 * 3:1). Null until the cover colour is known; the row then stands
 * in the plain card tone, as it did before.
 */
@Immutable
internal data class TubeArtworkColors(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
)

@Composable
internal fun rememberTubeArtworkColors(thumbnailUrl: String?): TubeArtworkColors? {
    val seed = rememberTubeArtworkAccent(thumbnailUrl) ?: return null
    val scheme = MaterialTheme.colorScheme
    return remember(seed, scheme) {
        val container = seed.atTone(scheme.primaryContainer.tone())
        TubeArtworkColors(
            container = container,
            onContainer = seed.atTone(scheme.onPrimaryContainer.tone())
                .movedUntilReadableOn(container, 4.5f),
            accent = seed.atTone(scheme.primary.tone())
                .movedUntilReadableOn(container, 3f),
        )
    }
}

private fun Color.tone(): Double {
    val lab = DoubleArray(3)
    ColorUtils.colorToLAB(toArgb(), lab)
    return lab[0]
}

private fun Color.atTone(tone: Double): Color {
    val lab = DoubleArray(3)
    ColorUtils.colorToLAB(toArgb(), lab)
    return Color(ColorUtils.LABToColor(tone.coerceIn(0.0, 100.0), lab[1], lab[2]))
}

private fun Color.contrastAgainst(other: Color): Float {
    val mine = luminance() + 0.05f
    val theirs = other.luminance() + 0.05f
    return maxOf(mine, theirs) / minOf(mine, theirs)
}

/** Steps this colour's tone away from [surface] until it reads on it. */
private fun Color.movedUntilReadableOn(surface: Color, minRatio: Float): Color {
    val lighten = surface.tone() < 50.0
    var candidate = this
    var tone = candidate.tone()
    while (candidate.contrastAgainst(surface) < minRatio &&
        if (lighten) tone < 98.0 else tone > 2.0
    ) {
        tone += if (lighten) 4.0 else -4.0
        candidate = candidate.atTone(tone)
    }
    return candidate
}

private const val TUBE_ACCENT_SAMPLE_PX = 64
private val tubeArtworkAccents = LruCache<String, Color>(256)

/**
 * Flow's sheet tint from the artwork: hue and chroma from the cover,
 * tones fixed (dark: container 16, raised 26, content 92, accent 80;
 * light: 92, 84, 20, 40), content and accent moved until they clear
 * 4.5:1 on the container. Theme container colours while the cover
 * colour is unknown or there is no artwork.
 */
@Immutable
internal data class TubeArtworkTint(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val raised: Color,
)

@Composable
internal fun rememberTubeArtworkTint(thumbnailUrl: String?): TubeArtworkTint {
    val seed = rememberTubeArtworkAccent(thumbnailUrl)
    val scheme = MaterialTheme.colorScheme
    return remember(seed, scheme) {
        if (seed == null) {
            TubeArtworkTint(
                container = scheme.surfaceContainerHigh,
                onContainer = scheme.onSurface,
                accent = scheme.primary,
                raised = scheme.surfaceContainerHighest,
            )
        } else {
            val dark = scheme.surface.tone() < 50.0
            val container = seed.atTone(if (dark) 16.0 else 92.0)
            TubeArtworkTint(
                container = container,
                onContainer = seed.atTone(if (dark) 92.0 else 20.0)
                    .movedUntilReadableOn(container, 4.5f),
                accent = seed.atTone(if (dark) 80.0 else 40.0)
                    .movedUntilReadableOn(container, 4.5f),
                raised = seed.atTone(if (dark) 26.0 else 84.0),
            )
        }
    }
}
