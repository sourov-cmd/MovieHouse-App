package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfGroupsTest {
    private fun ep(id: String, show: Int, s: Int, e: Int, mb: String = "") =
        id to DownloadMeta(title = "Show$show", type = "tv", tmdbId = show, mbId = mb, season = s, episode = e)
    private fun film(id: String, tmdb: Int) = id to DownloadMeta(title = "Film$tmdb", type = "movie", tmdbId = tmdb)

    private fun run(vararg xs: Pair<String, DownloadMeta?>) = ShelfGroups.group(xs.toList()) { it.second }

    @Test fun episodesOfOneShowBecomeOneFolderInEpisodeOrder() {
        val out = run(ep("a", 7, 1, 3), film("f", 1), ep("b", 7, 1, 1), ep("c", 7, 2, 1))
        assertEquals(2, out.size)
        val folder = out[0] as ShelfEntry.Folder
        assertEquals(listOf("b", "a", "c"), folder.episodes.map { it.first })
        assertTrue(out[1] is ShelfEntry.Single)
    }

    @Test fun aSingleEpisodeStaysARow() {
        val out = run(ep("a", 7, 1, 1), film("f", 1))
        assertTrue(out.all { it is ShelfEntry.Single })
    }

    @Test fun twoShowsTwoFoldersAndNothingLost() {
        val out = run(ep("a", 7, 1, 1), ep("x", 9, 1, 1), ep("b", 7, 1, 2), ep("y", 9, 1, 2), film("f", 1), "z" to null)
        assertEquals(4, out.size)
        val count = out.sumOf { if (it is ShelfEntry.Folder) it.episodes.size else 1 }
        assertEquals(6, count)
    }

    @Test fun movieBoxIdWinsOverAPlaceholderTmdbId() {
        val out = run(ep("a", -5, 1, 1, mb = "mb1"), ep("b", -8, 1, 2, mb = "mb1"))
        assertEquals(1, out.size)
    }

    @Test fun headings() {
        assertEquals("S1 E3", ShelfGroups.episodeHeading(DownloadMeta(type = "tv", season = 1, episode = 3)))
        assertEquals("S1 E3 · Pilot", ShelfGroups.episodeHeading(DownloadMeta(type = "tv", season = 1, episode = 3, episodeTitle = "Pilot")))
        assertEquals("2 episodes  ·  Season 1", ShelfGroups.folderSummary(listOf(DownloadMeta(season = 1), DownloadMeta(season = 1))))
    }
}
