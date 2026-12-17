package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — DOWNLOADS, THE PURE RULES (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * A Tube download is one muxed file (picture + sound together) taken through
 * the app's existing Media3 download engine — the same cache, service and
 * notifications the MovieHouse shelf uses, filed under its own id shape so
 * the two modes never mix on a shelf. Only muxed streams can be taken: an
 * adaptive picture-only stream downloaded alone would be a silent file, and
 * downloading two files and merging them offline is not what this piece does.
 * That caps a download at the best muxed quality YouTube offers a visitor
 * (usually 720p, often 360p) — the sheet says so plainly instead of
 * pretending at the adaptive heights.
 *
 * These rules carry no Android, so they are tested directly: the id shape,
 * the size estimate from the stream's own bitrate, and which fresh stream a
 * dead signed URL may be revived with — the same itag, or failing that the
 * same height muxed, never a different quality quietly substituted for the
 * one the viewer picked (the owner's standing download rule).
 */
object TubeDownloadRules {

    /** The download id: one per video and quality, so a re-tap is the same download. */
    fun idFor(videoId: String, itag: Int): String = "tube:$videoId:$itag"

    /** The video a download id belongs to, or null when the id is not a Tube download's. */
    fun videoIdOf(downloadId: String): String? {
        val parts = downloadId.split(":")
        if (parts.size != 3 || parts[0] != "tube" || parts[1].isBlank()) return null
        if (parts[2].toIntOrNull() == null) return null
        return parts[1]
    }

    /** The itag a download id was taken at, or null when the id is not a Tube download's. */
    fun itagOf(downloadId: String): Int? {
        if (videoIdOf(downloadId) == null) return null
        return downloadId.substringAfterLast(":").toIntOrNull()
    }

    /**
     * Roughly how big the file will be, from the stream's own bitrate and the
     * video's length — arithmetic, not a promise. Null when either number is
     * missing, so the sheet shows no size rather than an invented one.
     */
    fun estimateBytes(bitrate: Int, lengthSeconds: Long): Long? {
        if (bitrate <= 0 || lengthSeconds <= 0) return null
        return bitrate.toLong() / 8L * lengthSeconds
    }

    /**
     * The fresh stream a failed download may carry on with, from a new player
     * answer: the same itag muxed and playable, or failing that a muxed
     * stream at the same height. Anything else is refused — resuming one
     * quality's bytes into another quality's file is exactly the swap the
     * owner ruled out, and a picture-only stream would arrive silent.
     */
    fun refreshPick(streams: List<TubeStream>, itag: Int, height: Int): TubeStream? {
        // The same itag first, muxed or audio-only: an audio-only download
        // revives with its own track, never a different one. A picture-only
        // stream is never taken — it would arrive silent.
        streams.firstOrNull {
            it.itag == itag && it.playable && (it.isMuxed || it.isAudioOnly)
        }?.let { return it }
        if (height <= 0) return null
        return streams.firstOrNull { it.isMuxed && it.playable && it.height == height }
    }
}
