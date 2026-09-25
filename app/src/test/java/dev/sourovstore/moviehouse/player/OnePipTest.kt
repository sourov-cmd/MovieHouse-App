package dev.sourovstore.moviehouse.player

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE WINDOW INSIDE THE APP IS THE PLATFORM'S OWN WINDOW
 * =============================================================================
 * THE OWNER, 2026-09-24: *“App এর ভিতরে যে আমাদের PIP হয় এবংকি App এর বাইরের যে PIP হয় ২ টাই কি
 * আলাদা … অ্যাপের বাইরেরটাই পার্ফেক্ট ও ভালোভাবে কাজ করে”*, and 2026-09-25: *“দুইটা PIP একই ১০০%
 * থাকতে হবে মানে একটাই হতেই হবে … কোনো ai এটাকে একই করেই পারে নাই”*, with *“যে গভীর পথের কথা
 * বললেন ওইটাই করবেন”*.
 *
 * Two implementations can never be the same window: ours was a Compose box imitating a window the
 * system composites itself. The deep path is structural — the picture moves into an activity in
 * its OWN task, and Android floats its picture-in-picture window over other tasks, so that same
 * system window now floats over our own pages.
 *
 * Structure cannot be asserted by running Compose in a JVM test, so what is pinned here is the
 * structure itself: the pieces that make it work, and that they have not quietly been removed.
 * The behaviour on a handset is the owner's to confirm — the sandbox that wrote this has no
 * Android device, and this test says nothing about how it looks, only that the wiring is there.
 */
class OnePipTest {

    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val pipHost = File("src/main/java/dev/sourovstore/moviehouse/ui/player/PipHost.kt").readText()
    private val shell = File("src/main/java/dev/sourovstore/moviehouse/MainActivity.kt").readText()

    @Test
    fun `the window activity lives in its own task, which is the whole trick`() {
        assertTrue("PipHostActivity must be declared", manifest.contains(".ui.player.PipHostActivity"))
        val block = manifest.substringAfter(".ui.player.PipHostActivity").substringBefore("/>")
        // Android floats a PiP window over OTHER tasks: without its own task there is nothing to
        // float over, and the window would replace the app instead of hovering on it.
        assertTrue("taskAffinity must be empty", block.contains("android:taskAffinity=\"\""))
        assertTrue("it must be allowed into PiP", block.contains("android:supportsPictureInPicture=\"true\""))
        // Two MovieHouse cards in Recents would be the visible price of this trick.
        assertTrue("it must stay out of Recents", block.contains("android:excludeFromRecents=\"true\""))
    }

    @Test
    fun `Back asks the platform first and falls back to our own window`() {
        assertTrue("the shell must ask PipHost", shell.contains("PipHost.start(this@MainActivity"))
        // The fallback is exactly this: our Compose window is raised only when the platform
        // could not be asked.
        assertTrue("MiniWindow stays as the fallback", shell.contains("PlaybackHost.mini = !asked"))
    }

    @Test
    fun `the shell keeps drawing its pages while the window floats over them`() {
        // Before this round the shell replaced its whole UI with a bare picture whenever
        // anything of ours was in PiP. Now the window over the app belongs to another activity,
        // so the shell must key that on ITS OWN PiP state.
        assertTrue("the shell reads its own state", shell.contains("Pip.shellActive"))
        assertFalse(
            "the shell must not blank itself for the window that floats over it",
            shell.contains("if (Pip.active && PlaybackHost.live"),
        )
    }

    @Test
    fun `nothing about playback is restarted for the window`() {
        // One player for the whole app: the window attaches a surface to the film already
        // running. A second player, or an open() here, would be a reload the viewer can see.
        assertFalse("the window must not open a stream", pipHost.contains("PlaybackHost.open("))
        assertTrue("it draws the running film", pipHost.contains("PipStage()"))
    }

    @Test
    fun `expanding reopens the page and dismissing ends the film`() {
        assertTrue("expanding raises the flag the shell reads", pipHost.contains("PipHost.expand = true"))
        assertTrue("the cross ends playback", pipHost.contains("PlaybackHost.close()"))
        assertTrue("the shell reopens that page", shell.contains("LaunchedEffect(PipHost.expand)"))
    }

    @Test
    fun `a phone that cannot float a window still gets a window`() {
        assertTrue("an unsupported phone falls back", pipHost.contains("PlaybackHost.mini = true"))
        assertTrue("support is checked", pipHost.contains("Pip.supported(context)"))
    }
}
