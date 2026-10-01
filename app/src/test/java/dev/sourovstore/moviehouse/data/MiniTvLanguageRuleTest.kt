package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * THE MINI TV LANGUAGE ROWS, AS MEASURED INSIDE MOVIEBOX (owner, 2026-09-21).
 *
 * His order: *"STOP GUESSING"* — go in and measure, never estimate. So these assertions hold
 * what their own API answered from this sandbox that morning:
 *
 *  - `classify` is the English spelling and only the English spelling: "Bengali dub" answers,
 *    while "বাংলা ডাব" and "Bangla" return 200 and are then silently ignored;
 *  - `genre: "MiniTV"` is an ENGLISH shelf — 191 of the 200 rows it answers carry corner
 *    "English", and "MiniTV" with "Bengali dub" answers nothing — so a language row must not
 *    stand on it.
 *
 * Source text is a weak proof by itself and is not offered as the whole of it: the behaviour is
 * proved on the wire by the live measurement in the release report. This stops the shape
 * drifting back. The recipe is ONE line of JSON, so every count here is a count of
 * occurrences in that text, never of lines.
 */
class MiniTvLanguageRuleTest {

    private fun read(vararg paths: String): String =
        paths.map { File(it) }.first { it.exists() }.readText()

    private val asset: String = read(
        "src/main/assets/mb_recipe.json",
        "app/src/main/assets/mb_recipe.json",
        // :core since 2026-10-01 (shared with the TV app)
        "../core/src/main/assets/mb_recipe.json",
        "core/src/main/assets/mb_recipe.json",
    )

    private val client: String = read(
        "src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
        "app/src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
        // :core since 2026-10-01 (shared with the TV app)
        "../core/src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
        "core/src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt",
    )

    private val region: String = read(
        "src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
        "app/src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
        // :core since 2026-10-01 (shared with the TV app)
        "../core/src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
        "core/src/main/java/dev/sourovstore/moviehouse/data/MbRegion.kt",
    )

    /** Every language row's own JSON object, as the single-line recipe writes it. */
    private fun languageRows(): List<String> =
        Regex("\\{[^{}]*\"id\":\"st-mini-[a-z]{2}\"[^{}]*\\}")
            .findAll(asset).map { it.value }.toList()

    @Test
    fun `every language row carries the classify spelling their server really knows`() {
        val rows = languageRows()
        assertTrue("the language rows must still be there, found ${rows.size}", rows.size >= 6)
        rows.forEach { row ->
            assertTrue(
                "a language row carries a classify their server would ignore: $row",
                Regex("\"classify\":\"[A-Za-z]+ dub\"").containsMatchIn(row),
            )
        }
        assertTrue("Bengali is one of them — the owner named it", asset.contains("\"Bengali dub\""))
    }

    @Test
    fun `no language row is built on the MiniTV genre, which is english-only`() {
        languageRows().forEach { row ->
            assertFalse(
                "this row stands on genre MiniTV, measured 191 of 200 rows English: $row",
                row.contains("\"genre\":\"MiniTV\""),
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
            Regex("fun classifyCode\\(").findAll(region).count(),
        )
    }
}
