package dev.sourovstore.moviehouse.download

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.ui.player.AudioLabels

/**
 * The choices a download offers, taken from the stream itself.
 * =============================================================================
 * The owner's rule: what a viewer picks is what a viewer gets — never a different quality,
 * never a different language. The only way to keep that promise is to build the menu out of
 * the stream's own tracks and then download those very tracks, so this file holds the
 * shapes, [DownloadStarter] does the selecting, and neither of them invents an option.
 *
 * That is also why a size is shown as "about": the number is the track's own declared
 * bitrate multiplied by the film's own duration, which is honest arithmetic on measured
 * values, and a size is left out entirely when the stream does not state a duration rather
 * than printed as a guess.
 */

/** One picture size this stream really offers, and the exact track it lives on. */
data class QualityChoice(
    val height: Int,
    val label: String,
    val bytes: Long?,
    val groupIndex: Int,
    val trackIndex: Int,
    val bitrate: Long?,
)

/** One audio track this stream really carries. */
data class AudioChoice(
    val lang: String,
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val bitrate: Long?,
    val isDefault: Boolean,
)

data class DownloadPlan(
    val qualities: List<QualityChoice>,
    val audios: List<AudioChoice>,
    val durationSec: Int,
    /** True for a single file with nothing to choose: it downloads exactly as it is. */
    val singleFile: Boolean,
)

/** "1.2 GB", "740 MB". Never a fake precision like "1.234 GB". */
fun sizeText(bytes: Long?): String? {
    val b = bytes ?: return null
    if (b <= 0) return null
    val mb = b / 1_048_576.0
    return if (mb >= 1024) String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024.0)
    else String.format(java.util.Locale.ROOT, "%.0f MB", mb)
}

/** Bitrate is bits per second, so this is the file's own arithmetic, not an opinion. */
fun estimateBytes(videoBitrate: Long?, audioBitrate: Long?, durationSec: Int): Long? {
    if (durationSec <= 0) return null
    val v = videoBitrate ?: return null
    val a = audioBitrate ?: 128_000L
    return ((v + a) / 8.0 * durationSec).toLong()
}

private fun heightLabel(h: Int): String = when {
    h >= 2160 -> "4K"
    h >= 1440 -> "1440p"
    h >= 1080 -> "1080p"
    h >= 720 -> "720p"
    h >= 480 -> "480p"
    h >= 360 -> "360p"
    else -> "${h}p"
}

/**
 * Turns the tracks Media3 read out of a stream into the menu, one row per picture size and
 * one per audio language. Only tracks this handset can decode are offered, because an
 * option that cannot play is the same lie as an option that does not exist.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun planFromTracks(tracks: Tracks, durationSec: Int): DownloadPlan {
    val qualities = ArrayList<QualityChoice>()
    val audios = ArrayList<AudioChoice>()
    var groupIndex = -1
    for (group in tracks.groups) {
        groupIndex += 1
        when (group.type) {
            C.TRACK_TYPE_VIDEO -> {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val f: Format = group.getTrackFormat(i)
                    val h = if (f.height != Format.NO_VALUE) f.height else continue
                    val br = if (f.bitrate != Format.NO_VALUE) f.bitrate.toLong()
                    else if (f.averageBitrate != Format.NO_VALUE) f.averageBitrate.toLong() else null
                    qualities.add(
                        QualityChoice(
                            height = h,
                            label = heightLabel(h),
                            bytes = estimateBytes(br, null, durationSec),
                            groupIndex = groupIndex,
                            trackIndex = i,
                            bitrate = br,
                        )
                    )
                }
            }

            C.TRACK_TYPE_AUDIO -> {
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val f = group.getTrackFormat(i)
                    val name = AudioLabels.display(f.language)
                    val extras = ArrayList<String>(2)
                    val own = f.label?.trim().orEmpty()
                    if (own.isNotEmpty() && !own.equals(name, true)) extras.add(own.take(20))
                    when {
                        f.channelCount >= 8 -> extras.add("7.1")
                        f.channelCount >= 6 -> extras.add("5.1")
                    }
                    audios.add(
                        AudioChoice(
                            lang = f.language.orEmpty(),
                            label = if (extras.isEmpty()) name else name + " · " + extras.joinToString(" · "),
                            groupIndex = groupIndex,
                            trackIndex = i,
                            bitrate = if (f.bitrate != Format.NO_VALUE) f.bitrate.toLong() else null,
                            isDefault = group.isTrackSelected(i),
                        )
                    )
                }
            }
        }
    }
    // Highest first, and one row per picture size: two representations of the same height
    // are the same choice to a viewer.
    val byHeight = qualities.sortedWith(compareByDescending<QualityChoice> { it.height }.thenByDescending { it.bitrate ?: 0 })
        .distinctBy { it.height }
    val byLang = audios.distinctBy { it.label }
    return DownloadPlan(
        qualities = byHeight,
        audios = byLang,
        durationSec = durationSec,
        singleFile = byHeight.size <= 1 && byLang.size <= 1,
    )
}

/** The size the whole download will be, once a quality and an audio track are chosen. */
fun planBytes(plan: DownloadPlan, quality: QualityChoice?, audio: AudioChoice?): Long? =
    estimateBytes(quality?.bitrate, audio?.bitrate, plan.durationSec)
