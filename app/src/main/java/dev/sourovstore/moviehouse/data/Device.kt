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

    /**
     * Whether a *hardware* decoder exists for a MIME — the battery question, distinct from
     * the "can it play at all" question above. `findDecoderForFormat` happily returns
     * `c2.android.hevc.decoder`, the software fallback that ships on every phone, and a
     * film decoded in software runs the CPU flat out for its whole length. That is the
     * likeliest engine behind the owner's battery report (2026-09-16: 16% in 7 minutes of
     * foreground use, zero background use — the cost was the playing itself). HEVC is only
     * *preferred* when the phone decodes it in silicon; with software-only HEVC the phone
     * still plays everything, it just is not steered into the expensive copy first.
     */
    private fun hardwareDecoder(mime: String): Boolean = try {
        codecs.codecInfos.any { info ->
            !info.isEncoder &&
                info.supportedTypes.any { it.equals(mime, true) } &&
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isHardwareAccelerated
                // Before Q the flag does not exist; the software decoders are the ones
                // Android itself ships, and they are all named for it.
                else !(info.name.startsWith("OMX.google.") || info.name.startsWith("c2.android."))
        }
    } catch (_: Throwable) {
        false
    }

    val hevcHw: Boolean by lazy { hardwareDecoder(MediaFormat.MIMETYPE_VIDEO_HEVC) }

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
        // hevc=1 means "prefer HEVC for this phone": that is only true of a hardware
        // decoder. A software-only phone still plays HEVC when nothing else exists —
        // the flag decides ordering, not ability (see hevcHw).
        "&hevc=" + (if (hevcHw) "1" else "0") +
        "&av1=" + (if (av1) "1" else "0") +
        "&vp9=" + (if (vp9) "1" else "0") +
        "&eac3=" + (if (eac3) "1" else "0") +
        "&dts=" + (if (dts) "1" else "0") +
        "&hardaudio=" + (if (hardAudioOk) "1" else "0")
}
