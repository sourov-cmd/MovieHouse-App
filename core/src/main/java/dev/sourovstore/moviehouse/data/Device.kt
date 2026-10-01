package dev.sourovstore.moviehouse.data

import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build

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

    private fun canDecode(mime: String): Boolean = try {
        val f = MediaFormat.createVideoFormat(mime, 1280, 720)
        codecs.findDecoderForFormat(f) != null
    } catch (_: Throwable) {
        false
    }

    /** Whether this handset has ANY decoder for an audio MIME, hardware or software. This is
     *  the honest question behind "will the FebBox 4K play": its video is HEVC (decoded on
     *  almost every phone) but its audio is often E-AC3/DTS/TrueHD, which are Dolby/DTS
     *  licensed and absent on many devices. findDecoderForType walks the same list ExoPlayer
     *  will, so a "true" here means the exact copy plays end to end, and a "false" means the
     *  gateway must not hand this phone that copy first. Nothing about the stream is changed;
     *  only the order it is offered in. */
    private fun canDecodeAudio(mime: String): Boolean = try {
        codecs.findDecoderForFormat(MediaFormat.createAudioFormat(mime, 48000, 2)) != null
    } catch (_: Throwable) {
        false
    }

    val hevc: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_HEVC) }
    val av1: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_AV1) }
    val vp9: Boolean by lazy { canDecode(MediaFormat.MIMETYPE_VIDEO_VP9) }

    /** E-AC3 (Dolby Digital Plus) is the audio on the vast majority of FebBox 4K files. */
    val eac3: Boolean by lazy {
        canDecodeAudio(MediaFormat.MIMETYPE_AUDIO_EAC3) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                canDecodeAudio(MediaFormat.MIMETYPE_AUDIO_EAC3_JOC))
    }
    /** DTS / DTS-HD, seen on some 4K REMUX. */
    val dts: Boolean by lazy { canDecodeAudio(MediaFormat.MIMETYPE_AUDIO_DTS) }
    /** Dolby TrueHD, the heaviest, rarest FebBox audio. */
    val truehd: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && canDecodeAudio(MediaFormat.MIMETYPE_AUDIO_DOLBY_TRUEHD)
    }

    /** True when the phone can play the hostile-audio 4K family end to end. Used only to
     *  decide ordering; a device that can decode these still gets 4K first, one that cannot
     *  gets a playable copy first instead of a silent spinner. */
    val hardAudioOk: Boolean by lazy { eac3 || dts || truehd }

    /** Query string the play route reads, so the server never offers this phone a codec
     *  it cannot open. Adds the audio-decoder facts so the FebBox 4K ranking is device-aware:
     *  older builds of the gateway simply ignore the extra params, so this is safe to send
     *  even before the gateway understands it. */
    fun capabilityQuery(): String =
        "&hevc=" + (if (hevc) "1" else "0") +
        "&av1=" + (if (av1) "1" else "0") +
        "&vp9=" + (if (vp9) "1" else "0") +
        "&eac3=" + (if (eac3) "1" else "0") +
        "&dts=" + (if (dts) "1" else "0") +
        "&hardaudio=" + (if (hardAudioOk) "1" else "0")
}
