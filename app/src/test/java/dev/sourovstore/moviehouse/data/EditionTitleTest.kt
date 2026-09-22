package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * THE `[Hindi]` / `[Tamil]` TAG FOLLOWS THE AUDIO (owner, 2026-09-22)
 * =============================================================================
 * *"এখানে Audio পরিবর্তন করলেতো এখানে টাইটেলটার পাশে দেওয়া দরকার সেটা কোন ভাষায় [Hindi], [Tamil]
 * এরকম করে কিন্তু এখানে পরিবর্তন হচ্ছে না"*
 *
 * His own video is the fixture: the page opened on `Irumudi [Hindi]`, he picked Malayalam and then
 * Tamil — the file sizes really did change (399.2MB → 421.7MB → 282.4MB) and the title kept saying
 * `[Hindi]`. The edition names below are MovieBox's own `lanName` values as this codebase has
 * measured them (`Original Audio`, `Tamil dub`, `Hindi dub`, and the bare codes their feed uses for
 * a few Latin-American dubs).
 */
class EditionTitleTest {

    private fun dub(name: String, original: Boolean = false) =
        MovieBoxMobile.Dub(subjectId = "s-$name", name = name, code = name.take(2).lowercase(), original = original)

    @Test
    fun `a dub puts its own language on the title`() {
        assertEquals("Irumudi [Tamil]", EditionTitle.display("Irumudi [Hindi]", dub("Tamil dub")))
        assertEquals("Irumudi [Malayalam]", EditionTitle.display("Irumudi [Hindi]", dub("Malayalam dub")))
        // Already a bare language name, with no "dub" on it.
        assertEquals("Neagley [Kannada]", EditionTitle.display("Neagley [Hindi]", dub("Kannada")))
    }

    @Test
    fun `original audio keeps the catalogue's own tag and never invents one`() {
        assertEquals(
            "Irumudi [Hindi]",
            EditionTitle.display("Irumudi [Hindi]", dub("Original Audio", original = true)),
        )
        // A title the catalogue tags with nothing stays untagged: the app does not guess a language.
        assertEquals("Fight Club", EditionTitle.display("Fight Club", dub("Original Audio", original = true)))
        assertNull(EditionTitle.tagFor("Original Audio", original = true))
        assertNull(EditionTitle.tagFor("", original = false))
    }

    @Test
    fun `the old tag is replaced, never stacked`() {
        // The bug would have read "Irumudi [Hindi] [Tamil]" — one tag, always.
        val out = EditionTitle.display("Irumudi [Hindi]", dub("Tamil dub"))
        assertEquals(1, out.count { it == '[' })
        assertEquals("Irumudi", EditionTitle.untagged("Irumudi [Hindi]"))
        assertEquals("Hindi", EditionTitle.tagIn("Irumudi [Hindi]"))
        assertNull(EditionTitle.tagIn("Irumudi"))
    }

    @Test
    fun `their own lowercase codes are shown as they are given, just capitalised`() {
        assertEquals("Squid Game [Ptbr]", EditionTitle.display("Squid Game", dub("ptbr")))
        assertEquals("Squid Game [Esla]", EditionTitle.display("Squid Game", dub("esla")))
    }

    @Test
    fun `no edition chosen means the title is left exactly as the catalogue wrote it`() {
        assertEquals("Neagley [Hindi]", EditionTitle.display("Neagley [Hindi]", null))
    }

    @Test
    fun `a season marker or a year in the title is not touched`() {
        assertEquals("Wednesday S2 [Tamil]", EditionTitle.display("Wednesday S2 [Hindi]", dub("Tamil dub")))
    }
}
