package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — DOWNLOADS, THE PURE RULES (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * A Tube download is taken through the app's existing Media3 download
 * engine — the same cache, service and notifications the MovieHouse shelf
 * uses, filed under its own id shape so the two modes never mix on a shelf.
 * A muxed stream (picture + sound in one file) and an audio-only track
 * stand alone. An adaptive picture-only stream — the tall heights YouTube
 * only offers that way — is taken with a companion audio download beside
 * it (its id carries a trailing ":a"), and offline play merges the pair,
 * the same pairing Flow's downloader makes before it remuxes. A picture
 * alone is never saved: that would be a silent file.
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

    /**
     * The companion sound download that rides with an adaptive picture:
     * the audio track's own itag, marked so the shelf shows one row for
     * the pair and offline play knows which file is the sound.
     */
    fun companionIdFor(videoId: String, audioItag: Int): String =
        "tube:$videoId:$audioItag:a"

    /** True when this id is the companion sound of an adaptive download. */
    fun isCompanion(downloadId: String): Boolean {
        val parts = downloadId.split(":")
        return parts.size == 4 && parts[3] == "a" && videoIdOf(downloadId) != null
    }

    /** The video a download id belongs to, or null when the id is not a Tube download's. */
    fun videoIdOf(downloadId: String): String? {
        val parts = downloadId.split(":")
        if (parts.size !in 3..4 || parts[0] != "tube" || parts[1].isBlank()) return null
        if (parts.size == 4 && parts[3] != "a") return null
        if (parts[2].toIntOrNull() == null) return null
        return parts[1]
    }

    /** The itag a download id was taken at, or null when the id is not a Tube download's. */
    fun itagOf(downloadId: String): Int? {
        if (videoIdOf(downloadId) == null) return null
        return downloadId.split(":")[2].toIntOrNull()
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
     * answer: the same itag and playable — muxed, audio-only, or the
     * picture-only half of an adaptive pair (its companion sound is a
     * download of its own and revives the same way) — or failing that a
     * muxed stream at the same height. Anything else is refused: resuming
     * one quality's bytes into another quality's file is exactly the swap
     * the owner ruled out, and a different picture-only stream at the same
     * height could be another codec's bytes entirely.
     */
    fun refreshPick(streams: List<TubeStream>, itag: Int, height: Int): TubeStream? {
        streams.firstOrNull { it.itag == itag && it.playable }?.let { return it }
        if (height <= 0) return null
        return streams.firstOrNull { it.isMuxed && it.playable && it.height == height }
    }
}
