package dev.sourovstore.moviehouse.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The name of the extra catalogue is never shown to a viewer. The owner's instruction on
 * 2026-09-12 was exactly that: "কথাও moviebox লেখা দেখানো যাবে না."
 *
 * The risk is not malice, it is convenience: a shelf title or an empty-state line typed in
 * a hurry ("Nothing on MovieBox right now") ships that word to every phone. So every string
 * literal in the UI tree is read here, and the word may not appear in one. Code may still
 * name it — classes, comments, ids like `mb-anime` and the provider label the resolver
 * builds are not strings a viewer reads — which is why only quoted text is checked.
 */
class NoSourceNameInUiTest {

    private val banned = listOf("moviebox", "movie box", "movie-box", "aoneroom", "hakunaymatata")

    /** Every double-quoted literal in a file, with escaped quotes respected. */
    private fun literals(text: String): List<String> =
        Regex(""""((?:\\.|[^"\\])*)"""").findAll(text).map { it.groupValues[1] }.toList()

    @Test
    fun `no ui string names the extra catalogue`() {
        val root = File("src/main/java/dev/sourovstore/moviehouse/ui")
        assertTrue("ui tree not found from ${File(".").absolutePath}", root.isDirectory)
        val found = mutableListOf<String>()
        // Every tree that can put text on a screen: the phone's ui, the shared module's ui
        // helpers, and the whole TV app (2026-10-01). A missing tree is a failure, not a pass.
        val trees = listOf(root, File("../core/src/main/java/dev/sourovstore/moviehouse/ui"), File("../tv/src/main/java"))
        trees.forEach { assertTrue("tree not found: ${it.path}", it.isDirectory) }
        trees.asSequence().flatMap { it.walkTopDown() }.filter { it.isFile && it.extension == "kt" }.forEach { f ->
            literals(f.readText()).forEach { lit ->
                val low = lit.lowercase()
                banned.filter { low.contains(it) }.forEach { found += "${f.name}: \"$lit\"" }
            }
        }
        assertTrue("the source name reaches the screen:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun `no rail title in the fallback recipe names it either`() {
        val f = File("../core/src/main/java/dev/sourovstore/moviehouse/data/MovieBoxClient.kt")
        assertTrue(f.isFile)
        val titles = Regex("""Rail\("[^"]+",\s*"([^"]+)"""").findAll(f.readText()).map { it.groupValues[1] }
        assertTrue("fallback rails exist", titles.count() > 0)
        titles.forEach { t ->
            assertTrue("rail title shows the source name: $t", banned.none { t.lowercase().contains(it) })
        }
    }
}
