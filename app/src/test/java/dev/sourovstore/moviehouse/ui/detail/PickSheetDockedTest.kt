package dev.sourovstore.moviehouse.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.downloads.SheetDock
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE SMALL SCREEN'S AUDIO AND SEASON SHEETS NEVER CLIMB OVER THE VIDEO (owner, 2026-09-23)
 * =============================================================================
 * *"আমাদের যে ছোটো পর্দার পেজের ক্ষেত্রেও যে Audio এবং Season পরিবর্তনের অপশন আছে দেখিয়েনতো সেগুলোও
 * কখনো ভিডিওর স্ক্রিনের উপর চলে যাবে নাকি যদি যায় তাহলে দয়া করে ফিক্সড করে দিয়েন"*.
 *
 * They did. [PickSheet] was a full-screen box with a scrim over the whole page and a panel whose
 * height grew with the number of options: eight seasons at 64.dp a row is over 500.dp, which on a
 * 740.dp screen with the player ending at 250.dp climbs straight over the picture. It is now docked
 * on the same measurement the download sheet uses ([SheetDock]).
 *
 * This renders it for real and asserts that nothing it draws — title, scrim or any option — starts
 * above the player's bottom edge, and that a long list scrolls inside the docked room instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h740dp-xhdpi")
class PickSheetDockedTest {

    @get:Rule val rule = createComposeRule()

    /** A phone's layout: a 400.dp-wide 16:9 picture under a 24.dp inset ends at 249.dp. */
    private val dockTop = SheetDock.topDp(topInsetDp = 24f, screenWidthDp = 400f, screenHeightDp = 740f)

    private fun sheet(count: Int) {
        rule.setContent {
            Box(Modifier.size(400.dp, 740.dp).background(Color.Black)) {
                PickSheet(
                    title = if (count == 1) "1 season" else "$count seasons",
                    options = (1..count).map { "Season " + it.toString().padStart(2, '0') },
                    selected = 0,
                    onPick = {},
                    onClose = {},
                    dockTop = dockTop.dp,
                )
            }
        }
    }

    @Test
    fun `the docked top is the player's own bottom edge, not a fraction of the screen`() {
        assertTrue(dockTop > 240f && dockTop < 260f)
    }

    @Test
    fun `eight seasons cannot push the sheet over the picture`() {
        sheet(8)
        val title = rule.onNodeWithText("8 seasons").getUnclippedBoundsInRoot()
        assertTrue("title at ${title.top} must be under ${dockTop}dp", title.top.value >= dockTop - 1f)
        val first = rule.onNodeWithText("Season 01").getUnclippedBoundsInRoot()
        assertTrue("first option at ${first.top} must be under ${dockTop}dp", first.top.value >= dockTop - 1f)
    }

    @Test
    fun `the last of eight seasons is reachable by scrolling inside the sheet`() {
        sheet(8)
        rule.onNodeWithText("Season 08").performScrollTo().assertIsDisplayed()
        val last = rule.onNodeWithText("Season 08").getUnclippedBoundsInRoot()
        assertTrue("option at ${last.top} must be under ${dockTop}dp", last.top.value >= dockTop - 1f)
    }

    @Test
    fun `a short list behaves the same way`() {
        sheet(2)
        val title = rule.onNodeWithText("2 seasons").getUnclippedBoundsInRoot()
        assertTrue(title.top.value >= dockTop - 1f)
        rule.onNodeWithText("Season 02").assertIsDisplayed()
    }
}
