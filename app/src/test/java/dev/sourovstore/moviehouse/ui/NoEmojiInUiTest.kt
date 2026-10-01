package dev.sourovstore.moviehouse.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app shows no emoji. Anywhere.
 *
 * This is easy to break by accident rather than by choice: U+25B6 and U+25C0 read as
 * plain triangles in an editor, but Android's emoji font claims them, so a "▶" typed
 * into a player overlay ships as a colour emoji on a handset. That happened once and
 * was reported from a real screen. Arrows are drawn as shapes now
 * (`ui/common/TriangleGlyph`), and this test keeps a character from creeping back in.
 *
 * The ranges below are the blocks Android's emoji font takes over. Ordinary
 * typography — em dash, bullet, ellipsis, "→" in a comment — stays allowed.
 */
class NoEmojiInUiTest {

    private val emojiRanges = listOf(
        0x1F000..0x1FAFF, // pictographs, faces, symbols
        0x2600..0x27BF,   // misc symbols and dingbats
        0x2B00..0x2BFF,   // arrows and stars that render as emoji
        0x25A0..0x25FF,   // geometric shapes: the triangles that caused the bug
        0x2194..0x21AA,   // the arrow codepoints with emoji presentation
        0xFE0F..0xFE0F,   // the variation selector that forces emoji
        0x20E3..0x20E3,   // combining keycap
    )

    private fun offenders(text: String): List<String> {
        val bad = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (emojiRanges.any { cp in it }) bad += "U+%04X".format(cp)
            i += Character.charCount(cp)
        }
        Regex("""\\u([0-9a-fA-F]{4})""").findAll(text).forEach { m ->
            val cp = m.groupValues[1].toInt(16)
            if (emojiRanges.any { cp in it }) bad += "escape U+%04X".format(cp)
        }
        return bad
    }

    @Test
    fun `no source file carries an emoji codepoint`() {
        val root = File("src/main/java")
        assertTrue("source tree not found from ${File(".").absolutePath}", root.isDirectory)
        val found = mutableListOf<String>()
        // The shared module and the TV app are held to the same rule (2026-10-01).
        val trees = listOf(root, File("../core/src/main/java"), File("../tv/src/main/java"))
        trees.forEach { assertTrue("tree not found: ${it.path}", it.isDirectory) }
        trees.asSequence().flatMap { it.walkTopDown() }.filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val bad = offenders(f.readText())
            if (bad.isNotEmpty()) found += "${f.path}: ${bad.distinct().joinToString(", ")}"
        }
        assertTrue("emoji codepoints found:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
