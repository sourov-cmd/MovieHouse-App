package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The EPG guide's pure rules: now/next picks, progress, broken rows. */
class EpgGuideTest {

    private fun prog(title: String, start: Long, end: Long) =
        TvProgramme(title = title, startUtc = start, endUtc = end)

    private fun channel(name: String, epg: List<TvProgramme>) =
        TvChannel(name = name, epg = epg)

    @Test
    fun `now and next come from the programme spans`() {
        val ch = channel(
            "A",
            listOf(prog("Early", 0L, 0L), prog("News", 1_000L, 3_000L), prog("Film", 3_000L, 9_000L)),
        )
        // The zero-span row is broken and never counts.
        assertEquals("News", EpgGuide.nowProgramme(ch, 2_000L)?.title)
        assertEquals("Film", EpgGuide.nextProgramme(ch, 2_000L)?.title)
        assertNull(EpgGuide.nowProgramme(ch, 500L))
        assertEquals("News", EpgGuide.nextProgramme(ch, 500L)?.title)
        // At the exact end the next programme is the one on.
        assertEquals("Film", EpgGuide.nowProgramme(ch, 3_000L)?.title)
        assertNull(EpgGuide.nextProgramme(ch, 3_000L))
    }

    @Test
    fun `progress is the share of the programme already gone`() {
        val ch = channel("A", listOf(prog("News", 1_000L, 3_000L)))
        assertEquals(0.5f, EpgGuide.rows(listOf(ch), 2_000L)[0].progress, 0.001f)
        assertEquals(0f, EpgGuide.rows(listOf(ch), 500L)[0].progress, 0.001f)
    }

    @Test
    fun `an overlap shows the programme that started last`() {
        val ch = channel("A", listOf(prog("Long", 1_000L, 9_000L), prog("Late", 4_000L, 6_000L)))
        assertEquals("Late", EpgGuide.nowProgramme(ch, 5_000L)?.title)
    }

    @Test
    fun `no programme data is reported honestly`() {
        val bare = channel("Bare", emptyList())
        val blank = channel("Blank", listOf(prog("", 1_000L, 2_000L)))
        assertFalse(EpgGuide.hasAnyProgrammeInfo(listOf(bare, blank)))
        val row = EpgGuide.rows(listOf(bare), 1_500L)[0]
        assertNull(row.now)
        assertNull(row.next)
        assertFalse(row.hasProgrammeInfo)
        assertTrue(EpgGuide.hasAnyProgrammeInfo(listOf(channel("A", listOf(prog("News", 1_000L, 2_000L))))))
    }

    @Test
    fun `rows keep the channels own order`() {
        val rows = EpgGuide.rows(
            listOf(channel("Second", emptyList()), channel("First", emptyList())),
            1_000L,
        )
        assertEquals(listOf("Second", "First"), rows.map { it.channel.name })
    }
}
