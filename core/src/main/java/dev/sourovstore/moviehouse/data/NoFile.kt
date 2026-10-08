package dev.sourovstore.moviehouse.data

/**
 * AN EPISODE THE LIBRARY SKIPPED IS NOT A NETWORK FAULT (owner, 2026-10-08)
 * =============================================================================
 * Measured on the live app: "Bigg Boss [Hindi] S1-S19", season 1 — MovieBox's season-info
 * says 46 episodes, its 1080 rung lists 43, and episode 1 answers with no stream at all
 * while episode 2 plays at once. The viewer read "Could not reach MovieHouse" twice and
 * went looking for a fault in their connection.
 *
 * The existing checks cover a season that does not exist and an episode past `maxEp`.
 * This one covers the hole inside a season: the phone is online, MovieBox itself answers
 * (its detail call returns an answer for the subject), the season is one it lists, the
 * episode is within its count — and still there is no file. That is the library's own
 * gap, and it is said as such. Null when any of those is not known, so the caller's
 * older wording stands and nothing is ever claimed on a guess.
 */
object NoFile {
    suspend fun episodeMessage(isSeries: Boolean, subjectId: String?, season: Int?, episode: Int?): String? {
        if (!isSeries || subjectId.isNullOrBlank() || season == null || episode == null) return null
        if (!Connectivity.online) return null
        val maxEp = MbAvailability.maxEpOf(subjectId, season) ?: return null
        if (episode > maxEp) return null
        // Proof that MovieBox can be reached right now; a null answer means it cannot.
        runCatching { MovieBoxClient.hasFile(subjectId) }.getOrNull() ?: return null
        val next = if (episode < maxEp) " Try episode ${episode + 1}." else ""
        return "Episode $episode isn't in the library yet.$next"
    }
}
