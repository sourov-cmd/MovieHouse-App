package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Home mixes' pure rules: taste from this phone only, nothing invented. */
class TubeHomeMixesTest {

    private fun watched(channel: String, at: Long) =
        TubeHistoryEntry(
            videoId = "v$at",
            title = "Video $at",
            channelName = channel,
            thumbnailUrl = null,
            watchedAt = at,
        )

    @Test
    fun `a fresh phone gets no mixes`() {
        assertTrue(TubeHomeMixes.build(emptyList(), emptyList()).isEmpty())
        // One passing watch is not a taste either.
        assertTrue(
            TubeHomeMixes.build(listOf(watched("Alpha", 1L)), emptyList()).isEmpty(),
        )
    }

    @Test
    fun `a channel watched twice earns its mix, case folded`() {
        val mixes = TubeHomeMixes.build(
            history = listOf(watched("Alpha", 3L), watched("alpha", 2L)),
            followedNames = emptyList(),
        )
        assertEquals(1, mixes.size)
        assertEquals("Alpha Mix", mixes[0].label)
        assertEquals("Alpha", mixes[0].query)
    }

    @Test
    fun `your mix stands first over the top watched channels`() {
        val mixes = TubeHomeMixes.build(
            history = listOf(
                watched("Beta", 5L),
                watched("Alpha", 4L),
                watched("Beta", 3L),
                watched("Alpha", 2L),
                watched("Gamma", 1L),
            ),
            followedNames = listOf("Delta"),
        )
        assertEquals("Your Mix", mixes[0].label)
        // Beta and Alpha tie on watches; Beta was watched newest.
        // Delta is followed but never watched, so it is not in the mix.
        assertEquals("Beta OR Alpha", mixes[0].query)
        assertEquals(
            listOf("Your Mix", "Beta Mix", "Alpha Mix", "Delta Mix"),
            mixes.map { it.label },
        )
    }

    @Test
    fun `a spread of single watches still makes your mix`() {
        val mixes = TubeHomeMixes.build(
            history = listOf(
                watched("Alpha", 3L),
                watched("Beta", 2L),
                watched("Gamma", 1L),
            ),
            followedNames = emptyList(),
        )
        assertEquals(1, mixes.size)
        assertEquals("Alpha OR Beta OR Gamma", mixes[0].query)
    }

    @Test
    fun `a followed channel earns a mix and outranks a passing watch`() {
        val mixes = TubeHomeMixes.build(
            history = listOf(watched("Alpha", 2L), watched("Alpha", 1L)),
            followedNames = listOf("Beta", "  ", "beta"),
        )
        // Beta followed (weight 2) ties Alpha's two watches; the
        // watched channel stands first, and the duplicate follow and
        // the blank name make no extra chips.
        assertEquals(listOf("Alpha Mix", "Beta Mix"), mixes.map { it.label })
    }

    @Test
    fun `stated interests count as taste beside watches`() {
        // One watch plus one "I want more like this" earns the mix;
        // two marks alone earn it too; one mark alone does not.
        val mixes = TubeHomeMixes.build(
            history = listOf(watched("Alpha", 1L)),
            followedNames = emptyList(),
            interestedCounts = mapOf("alpha" to 1, "Beta" to 2, "Gamma" to 1),
        )
        assertEquals(listOf("Alpha Mix", "Beta Mix"), mixes.map { it.label })
    }

    @Test
    fun `mixes are capped and blank channels never stand`() {
        val history = mutableListOf<TubeHistoryEntry>()
        var at = 100L
        listOf("A", "B", "C", "D", "E", "").forEach { channel ->
            repeat(2) { history += watched(channel, at--) }
        }
        val mixes = TubeHomeMixes.build(history, emptyList())
        assertEquals(4, mixes.size)
        assertEquals("Your Mix", mixes[0].label)
        assertTrue(mixes.none { it.label.isBlank() || it.query.isBlank() })
    }
}
