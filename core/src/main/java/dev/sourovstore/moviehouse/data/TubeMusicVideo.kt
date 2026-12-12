package dev.sourovstore.moviehouse.data

/**
 * The answer to "what is this song's official video": the video row
 * itself, a plain none (the search answered and held no official
 * video of this song), or a failure (the search itself did not come
 * back). The full player's Song/Video switch says which of the three
 * happened instead of folding a failure into "no video".
 */
sealed interface TubeMusicVideoLookup {
    data class Found(val video: TubeSong) : TubeMusicVideoLookup
    data object None : TubeMusicVideoLookup
    data object Failed : TubeMusicVideoLookup
}

/**
 * Picks a song's official music video out of a Music search, in our
 * own code. A signed-out answer carries no song-to-video link of
 * YouTube's own, so the match is strict: a row YouTube itself calls a
 * video ([TubeSong.isVideo]), by the same artist, under the same
 * title once the artist's name and the "official video" tail come
 * off, never a live take, remix, cover or static "official audio"
 * upload, and a length a video of this song could plausibly have.
 * Anything looser would show some other recording's picture over the
 * song, which is worse than the poster.
 */
object TubeMusicVideoMatch {

    // An upload of the same title in one of these forms is a different
    // recording, or no video at all. A word the song's own title
    // already carries does not disqualify its video.
    private val OTHER_VERSIONS = listOf(
        "live", "remix", "cover", "karaoke", "instrumental",
        "sped up", "slowed", "reverb", "acoustic", "teaser", "trailer",
        "nightcore", "extended", "audio", "visualizer", "visualiser",
        "behind the scenes", "lyrics", "lyric video", "dance practice",
    )

    // Tails an official upload adds to the song's title.
    private val VIDEO_TAILS = listOf(
        "official music video", "official video", "music video",
        "official mv", "mv", "official",
    )

    /** The first candidate that is [song]'s official video, or null. */
    fun pick(song: TubeSong, candidates: List<TubeSong>): TubeSong? =
        candidates.firstOrNull { isOfficialVideoOf(song, it) }

    fun isOfficialVideoOf(song: TubeSong, candidate: TubeSong): Boolean {
        if (!candidate.isVideo) return false
        if (candidate.videoId == song.videoId) return song.isVideo
        if (!sameArtist(song, candidate)) return false
        if (videoTitleKey(candidate) != TubeArtworkMatch.titleKey(song.title)) return false
        val songWords = " ${words(song.title)} "
        val candidateWords = " ${words(candidate.title)} "
        if (OTHER_VERSIONS.any { " $it " in candidateWords && " $it " !in songWords }) {
            return false
        }
        return plausibleLength(
            TubeArtworkMatch.durationSeconds(song.durationText),
            TubeArtworkMatch.durationSeconds(candidate.durationText),
        )
    }

    /**
     * A video row's title as a match key: the artist's name off the
     * front ("Artist - Song"), the official-video tail off the end,
     * then the artwork match's own title key (brackets and featured
     * tails off, plain words).
     */
    fun videoTitleKey(candidate: TubeSong): String {
        var title = candidate.title.trim()
        val artist = TubeArtworkMatch.firstArtist(candidate.artist)
        for (sep in listOf(" - ", " – ", " — ", ": ")) {
            val at = title.indexOf(sep)
            if (at > 0 && TubeArtworkMatch.artistKey(title.substring(0, at)) ==
                TubeArtworkMatch.artistKey(artist)
            ) {
                title = title.substring(at + sep.length).trim()
                break
            }
        }
        var key = words(TubeArtworkMatch.baseTitle(title))
        for (tail in VIDEO_TAILS) {
            if (key == tail) break
            if (key.endsWith(" $tail")) {
                key = key.removeSuffix(" $tail").trim()
                break
            }
        }
        return key
    }

    private fun sameArtist(song: TubeSong, candidate: TubeSong): Boolean {
        val mine = song.artistBrowseId?.takeIf { it.isNotBlank() }
        val theirs = candidate.artistBrowseId?.takeIf { it.isNotBlank() }
        if (mine != null && theirs != null) return mine == theirs
        val myKey = TubeArtworkMatch.artistKey(song.artist)
        val theirKey = TubeArtworkMatch.artistKey(candidate.artist)
        return myKey.isNotEmpty() && myKey == theirKey
    }

    // An intro or outro makes a video longer than its song, but not
    // twice as long and never half. An unknown length on either side
    // leaves the length out of the judgement.
    private fun plausibleLength(songSeconds: Int, videoSeconds: Int): Boolean {
        if (songSeconds <= 0 || videoSeconds <= 0) return true
        return videoSeconds * 2 >= songSeconds &&
            videoSeconds <= songSeconds * 2 + MAX_EXTRA_SECONDS
    }

    private fun words(text: String): String =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private const val MAX_EXTRA_SECONDS = 60
}
