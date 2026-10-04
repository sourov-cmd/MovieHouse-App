package dev.sourovstore.moviehouse.player

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.ui.player.SkipBurstFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE DOUBLE-TAP BURST STAYS INSIDE THE PICTURE (owner, 2026-10-03)
 * -----------------------------------------------------------------------------------------
 * *"ছোটো পর্দায় যখন ডাবল ট্যাব করে করে কেটে দেখা হয় এখানে যে এনিমেশনটা দেখায় সেটা ছোটো পর্দার
 * ভিডিও স্ক্রিন পার হয়েও যায়"*. The page under the small player is laid out exactly as the
 * title page is: a 16:9 slot with the burst in it, and a page of a different colour under it.
 * Every pixel below the slot must still be that colour at the burst's brightest moment.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkipBurstClippedTest {

    private val page = Color(0xFF123456)

    private fun shoot(name: String, side: Int): Pair<String, Int> {
        val out = "build/screenshots/$name.png"
        var slotPx = 0
        captureRoboImage(out) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            slotPx = with(density) { (360.dp * 9f / 16f).roundToPx() }
            Column(Modifier.size(360.dp, 640.dp).background(page)) {
                // The player's slot, as Stages draws it: 16:9, black, the burst over it.
                Box(Modifier.fillMaxWidth().height(360.dp * 9f / 16f).background(Color.Black)) {
                    SkipBurstFrame(side = side, seconds = 20, p = 0.30f)
                }
            }
        }
        return out to slotPx
    }

    private fun check(side: Int) {
        val (out, slot) = shoot(if (side < 0) "skip_burst_left" else "skip_burst_right", side)
        val img = BitmapFactory.decodeFile(File(out).absolutePath)
        check(img != null) { "no screenshot was written to $out" }
        // 1. The burst did draw inside the slot (the half-moon lightens the band's edge).
        val bandX = if (side < 0) img.width / 10 else img.width - img.width / 10
        val inside = img.getPixel(bandX, slot / 2)
        assertTrue("burst not drawn inside the slot", (inside and 0xFFFFFF) != 0)
        // 2. Nothing leaked below the slot: every row from the slot's bottom edge down is the page colour.
        val want = android.graphics.Color.rgb(0x12, 0x34, 0x56)
        var leaked = 0
        for (y in slot until img.height step 2) for (x in 0 until img.width step 2) {
            if (img.getPixel(x, y) != want) leaked++
        }
        assertEquals("pixels below the player changed by the burst", 0, leaked)
    }

    @Test fun rightSideBurstStaysInThePicture() = check(+1)
    @Test fun leftSideBurstStaysInThePicture() = check(-1)
}
