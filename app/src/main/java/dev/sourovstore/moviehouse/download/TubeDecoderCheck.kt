package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import dev.sourovstore.moviehouse.data.TubeStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * MH TUBE — WHETHER THIS DEVICE PLAYS A DOWNLOAD SMOOTHLY
 * =============================================================================
 * Flow keeps a download to formats this device plays smoothly unless the
 * viewer picks one that does not: a hardware decoder takes the stream's
 * profile, size and rate, or a software one does and the stream is no
 * bigger than 1080p at 30 fps (software AV1 never counts, it stutters
 * even small). The same rule in our own code, asked once per codec,
 * size and rate and remembered. A stream that cannot be judged (no
 * size, unknown codec) and a decoder query that fails both answer
 * smooth, so nothing is held back on a guess.
 */
@UnstableApi
object TubeDecoderCheck {

    private val answers = ConcurrentHashMap<String, Boolean>()

    fun playsSmoothly(context: Context, stream: TubeStream): Boolean {
        if (stream.width <= 0 || stream.height <= 0) return true
        val codecs = Regex("codecs=\"?([^\";]+)\"?")
            .find(stream.mimeType)?.groupValues?.get(1)?.trim()
        val mime = mimeFor(codecs, stream.mimeType) ?: return true
        val fps = Regex("(\\d+)p(\\d+)")
            .find(stream.qualityLabel.orEmpty())
            ?.groupValues?.get(2)?.toIntOrNull() ?: 0
        val key = "$mime|$codecs|${stream.width}x${stream.height}@$fps"
        return answers.getOrPut(key) {
            query(context, mime, codecs, stream.width, stream.height, fps)
        }
    }

    private fun mimeFor(codecs: String?, mimeType: String): String? {
        val c = codecs?.lowercase().orEmpty()
        return when {
            c.startsWith("av01") -> MimeTypes.VIDEO_AV1
            c.startsWith("vp09") || c.startsWith("vp9") -> MimeTypes.VIDEO_VP9
            c.startsWith("avc1") || c.startsWith("mp4v") -> MimeTypes.VIDEO_H264
            c.startsWith("hev1") || c.startsWith("hvc1") -> MimeTypes.VIDEO_H265
            else -> MimeTypes.getVideoMediaMimeType(codecs)
                ?.takeIf { it != MimeTypes.VIDEO_UNKNOWN }
                ?: mimeType.substringBefore(";").trim().lowercase()
                    .takeIf { it.startsWith("video/") && it != "video/mp4" && it != "video/webm" }
        }
    }

    private fun query(
        context: Context,
        mime: String,
        codecs: String?,
        width: Int,
        height: Int,
        fps: Int,
    ): Boolean = try {
        val format = Format.Builder()
            .setSampleMimeType(mime)
            .setCodecs(codecs)
            .setWidth(width)
            .setHeight(height)
            .apply { if (fps > 0) setFrameRate(fps.toFloat()) }
            .build()
        val softwareCanKeepUp = mime != MimeTypes.VIDEO_AV1 &&
            max(width, height) <= 1920 && min(width, height) <= 1080 &&
            fps <= 30
        MediaCodecUtil.getDecoderInfos(mime, false, false).any { info ->
            info.isFormatSupported(context, format) &&
                (info.hardwareAccelerated || softwareCanKeepUp)
        }
    } catch (e: Exception) {
        true
    }
}
