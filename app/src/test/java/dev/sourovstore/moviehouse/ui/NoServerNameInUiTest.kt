package dev.sourovstore.moviehouse.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NO SERVER IS EVER NAMED, NUMBERED OR BADGED ON SCREEN
 * =============================================================================
 * THE OWNER, 2026-09-25: *“Moviebox এওতো সার্ভার দেখায় না আমরাও না দেখাই কি বলেন?”* and *“চলেন
 * তাহলে আমরাও Moviebox এর মতো শুধু কোয়ালিটি দেখাবো সার্ভার নয়”*.
 *
 * What used to reach the screen: a `Server 4 · VIP` pill in the full screen player, a whole
 * “Servers, best first” sheet listing `provider · VIP · 1080p · DASH · 340ms · answered`, the
 * same server name and a claimed height on every audio row, and the machine's name under a
 * download. It was also information nobody could act on: measured 2026-09-25, one title
 * answered with 26 sources in the morning and 12 at midday, and `Server 1` was a different
 * machine in each list.
 *
 * Choosing between copies is the app's own job now, done silently. This test reads the UI tree
 * and fails if any string a viewer can see puts a server back on screen. Code may still say
 * `provider` — that is the field the race orders by, not a sentence anybody reads.
 */
class NoServerNameInUiTest {

    /** Every double-quoted literal in a file, with escaped quotes respected. */
    private fun literals(text: String): List<String> =
        Regex(""""((?:\\.|[^"\\])*)"""").findAll(text).map { it.groupValues[1] }.toList()

    private val uiTree = File("src/main/java/dev/sourovstore/moviehouse/ui")

    @Test
    fun `no ui string names a server or badges one`() {
        assertTrue("ui tree not found from ${File(".").absolutePath}", uiTree.isDirectory)
        // “Server”/“Servers” as a word, and the badge that marked the catalogue's own copies.
        val banned = listOf(
            Regex("""\bservers?\b""", RegexOption.IGNORE_CASE),
            Regex("""\bVIP\b"""),
        )
        val found = mutableListOf<String>()
        uiTree.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            literals(f.readText()).forEach { lit ->
                if (banned.any { it.containsMatchIn(lit) }) found += "${f.name}: \"$lit\""
            }
        }
        assertTrue("a server reaches the screen:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun `the player has no servers sheet and no server pill`() {
        val player = File("src/main/java/dev/sourovstore/moviehouse/ui/player/PlayerScreen.kt").readText()
        assertFalse("the SERVERS sheet is back", player.contains("Sheet.SERVERS"))
        assertFalse("the VIP badge is back", player.contains("vipLabel"))
        // An audio row is the language and nothing else.
        assertFalse(
            "a server name is back on the audio rows",
            player.contains("""row.label + "  ·  " + row.provider"""),
        )
    }

    @Test
    fun `the source model no longer carries a badge for the screen`() {
        val models = File("src/main/java/dev/sourovstore/moviehouse/data/Models.kt").readText()
        assertFalse("PlaySource.vipLabel is back", Regex("""val\s+vipLabel""").containsMatchIn(models))
    }
}
