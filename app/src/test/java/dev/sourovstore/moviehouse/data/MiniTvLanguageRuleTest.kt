package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * THE MINI TV LANGUAGE ROWS, AS MEASURED INSIDE MOVIEBOX (owner, 2026-09-21).
 *
 * His order was *"STOP GUESSING"* — go inside and measure, never estimate — so this pins what
 * their own API answered from this sandbox that morning rather than what a recipe author
 * believed:
 *
 *  - `classify` is the English spelling and only the English spelling: "Bengali dub" answers,
 *    while "বাংলা ডাব" and "Bangla" are accepted with a 200 and then silently IGNORED. That is
 *    how one language's rows came to sit under another language's name;
 *  - `genre: "MiniTV"` is an ENGLISH shelf — 191 of the 200 rows it returns carry corner
 *    "English", and "MiniTV" together with "Bengali dub" returns ZERO rows — so a language row
 *    must not be built on it.
 *
 * This reads source text, which is a weak proof on its own and is not offered as the whole of
 * it: the behaviour is proved on the wire by the live measurement in the release report. What
 * this does is stop the shape quietly drifting back.
 */
class MiniTvLanguageRuleTest {

    private fun read(vararg paths: String): String =
        paths.map { File(it) }.first { it.exists() }.readText()

    private val asset: String = read(
        "src/main/assets/mb_recipe.json",
        "app/src/main/assets/mb_recipe.json",
    )

    private val client: String = read(
        "src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
        "app/src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
    )

    private val regionFile: File = listOf(
        "src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
        "app/src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
    ).map { File(it) }.first { it.exists() }

    /** One line of the recipe per language row, in the asset's own compact shape. */
    private fun languageRows(): List<String> =
        asset.lines().filter { it.contains("\"st-mini-") }

    @Test
    fun `every language row carries the classify spelling their server really knows`() {
        val rows = languageRows()
        assertTrue("the language rows must still be there", rows.size >= 6)
        rows.forEach { line ->
            assertTrue(
                "a language row carries a classify their server would ignore: $line",
                Regex("\"classify\":\"[A-Za-z]+ dub\"").containsMatchIn(line),
            )
        }
        assertTrue("Bengali is one of them — the owner named it", asset.contains("Bengali dub"))
    }

    @Test
    fun `no language row is built on the MiniTV genre, which is english-only`() {
        languageRows().forEach { line ->
            assertFalse(
                "this row stands on genre MiniTV, measured 191 of 200 rows English: $line",
                line.contains("\"genre\":\"MiniTV\""),
            )
        }
    }

    @Test
    fun `a language shelf keeps only the language it promises`() {
        assertTrue(
            "the shelf must be filtered by its own language",
            client.contains("hits.filter { inLanguage(it, code) }"),
        )
        assertTrue(
            "and the row's own markers are what decide it",
            client.contains("hit.corner?.trim().equals(name, ignoreCase = true)"),
        )
        assertEquals(
            "the language is read from the classify value itself",
            1,
            Regex("fun classifyCode\\(").findAll(regionFile.readText()).count(),
        )
    }
}
