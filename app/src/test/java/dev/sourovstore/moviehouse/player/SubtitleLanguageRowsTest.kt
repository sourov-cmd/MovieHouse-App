package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.ui.player.subtitleLanguageNative
import dev.sourovstore.moviehouse.ui.player.subtitleLanguageRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE CAPTION LIST IS LANGUAGES, WRITTEN THE WAY THEY WRITE THEMSELVES
 * =============================================================================
 * THE OWNER, 2026-09-24: *“Moviebox এ যা যা আছে ওই অনুযায়ী না করলেতো কাজ করবে না”*.
 *
 * His recording of 2026-09-25, the two panels side by side:
 *  - the reference app: `English`, `العربية`, `বাংলা`, `Français`, `Português`, `Русский`, `中文` —
 *    one row per language, each in its own script;
 *  - this app: `English · English` twice, `Spanish · Spanish`, `Czech · Czech` twice, `Norwegian`
 *    twice — one row per FILE. Measured the same day, Fight Club: 40 files, 15 languages, twelve
 *    of them Czech.
 */
class SubtitleLanguageRowsTest {

    private fun t(lang: String, label: String, url: String) =
        SubtitleTrack(language = lang, label = label, url = url)

    @Test
    fun `forty files become one row per language, commonest first`() {
        // The shape his recording showed: many Czech, several English, one Greek.
        val list = buildList {
            repeat(12) { add(t("cs", "Czech", "https://s/cs$it.srt")) }
            repeat(7) { add(t("en", "English", "https://s/en$it.srt")) }
            add(t("el", "Greek", "https://s/el.srt"))
        }
        val rows = subtitleLanguageRows(list)
        assertEquals(3, rows.size)
        assertEquals(12, rows[0].files)
        assertEquals(7, rows[1].files)
        assertEquals(1, rows[2].files)
        // Each row plays the FIRST file of its language.
        assertEquals(0, rows[0].index)
        assertEquals(12, rows[1].index)
        assertEquals(19, rows[2].index)
    }

    @Test
    fun `a language written the way it writes itself`() {
        assertEquals("বাংলা", subtitleLanguageNative("bn"))
        assertEquals("العربية", subtitleLanguageNative("ar"))
        assertEquals("English", subtitleLanguageNative("en"))
        assertEquals("Français", subtitleLanguageNative("fr"))
        assertEquals("Português", subtitleLanguageNative("pt"))
        assertEquals("Русский", subtitleLanguageNative("ru"))
        // A regional tag is still that language.
        assertEquals("Português", subtitleLanguageNative("pt-BR"))
    }

    @Test
    fun `a name we cannot translate is left readable, never a raw tag`() {
        val odd = subtitleLanguageNative("zzz")
        assertTrue("a tag is not a name: $odd", odd != "zzz")
        // The gateway's own English spellings are turned into that language's own writing —
        // "Norwegian" is written "Norsk" by the people who speak it, which is what the
        // reference app shows. What matters is that it is a name and not a tag.
        val no = subtitleLanguageNative("Norwegian")
        assertTrue("a readable name: $no", no.isNotBlank() && no.first().isUpperCase())
    }

    @Test
    fun `two spellings of one language are one row`() {
        // Measured on the gateway, 2026-09-18: one episode answered with both `Arabic` and
        // `arabic`. That must not draw two rows.
        val rows = subtitleLanguageRows(
            listOf(
                t("Arabic", "Arabic", "https://s/a1.srt"),
                t("arabic", "arabic", "https://s/a2.srt"),
            )
        )
        assertEquals(1, rows.size)
        assertEquals(2, rows[0].files)
    }

    @Test
    fun `nothing at all is no rows, not an empty row`() {
        assertTrue(subtitleLanguageRows(emptyList()).isEmpty())
    }
}
