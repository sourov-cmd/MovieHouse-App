package dev.sourovstore.moviehouse.data

import android.media.MediaCodecList
import android.media.MediaFormat

/**
 * What this particular phone can actually decode.
 *
 * The gateway used to prefer H.264 over HEVC for every device on the theory that HEVC
 * does not decode everywhere. That is true of the fleet and false of almost any single
 * handset, and it cost the best servers their place: the HEVC DASH sources measured
 * fastest and most reliable of everything on offer. So the device states what it can do
 * and the ranking respects that, rather than either side guessing.
 */
object Device {
    private val codecs by lazy { MediaCodecList(MediaCodecList.REGULAR_CODECS) }

    // "This phone cannot decode it" is the safe answer to any failure here, but it is also
    // the answer that quietly costs the fastest servers their place, so the reason is
    // logged rather than assumed to be an honest no.
    private fun canDecode(mime: String): Boolean =
        catching("codec probe " + mime) {
            val f = MediaFormat.createVideoFormat(mime, 1280, 720)
            codecs.findDecoderForFormat(f) != null
        }.getOrDefault(false)

    val hevc: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_HEVC) }
    val av1: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_AV1) }
    val vp9: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_VP9) }

    /** Query string the play route reads, so the server never offers this phone a codec
     *  it cannot open. */
    fun capabilityQuery(): String =
        "&hevc=" + (if (hevc) "1" else "0") +
        "&av1=" + (if (av1) "1" else "0") +
        "&vp9=" + (if (vp9) "1" else "0")
}
