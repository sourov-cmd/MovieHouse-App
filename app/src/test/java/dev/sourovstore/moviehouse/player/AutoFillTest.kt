package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.BAR_MAX_SCALE
import dev.sourovstore.moviehouse.ui.player.ContentRect
import dev.sourovstore.moviehouse.ui.player.PictureFit
import dev.sourovstore.moviehouse.ui.player.AmbientBarRect
import dev.sourovstore.moviehouse.ui.player.ambientBarRects
import dev.sourovstore.moviehouse.ui.player.autoFill
import dev.sourovstore.moviehouse.ui.player.barsRemoved
import dev.sourovstore.moviehouse.ui.player.contentRect
import dev.sourovstore.moviehouse.ui.player.lumaOf
import dev.sourovstore.moviehouse.ui.player.mergeContentRects
import dev.sourovstore.moviehouse.ui.player.sampleHeightFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Fill the screen" — কালো পট্টি সনাক্তকরণ ও ছবি সরানোর পুরো হিসাব।
 *
 * এখানে আসল ফ্রেমের বদলে হাতে-বানানো ফ্রেম দেওয়া হয় (letterbox, pillarbox, পুরো কালো,
 * ফেড, পুরো ছবি), কারণ হিসাবটা ফোন ছাড়াই ১০০% যাচাই করা যায় — আর সেটাই এখানে করা হচ্ছে।
 */
class AutoFillTest {

    /** w × h ফ্রেম, যার [top]/[bottom] সারি আর [left]/[right] কলাম কালো। */
    private fun frame(
        w: Int,
        h: Int,
        top: Int = 0,
        bottom: Int = 0,
        left: Int = 0,
        right: Int = 0,
        level: Int = 200,
    ): IntArray {
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val dark = y < top || y >= h - bottom || x < left || x >= w - right
            val v = if (dark) 0 else level
            px[y * w + x] = (255 shl 24) or (v shl 16) or (v shl 8) or v
        }
        return px
    }

    private fun rect(px: IntArray, w: Int, h: Int) = contentRect(lumaOf(px), w, h)

    @Test
    fun `letterboxed frame reports only the picture`() {
        val w = 160
        val h = 90
        // ১০টি সারি উপরে, ১০টি নিচে কালো — 2.39:1 ছবিকে 16:9 ফ্রেমে বসানোর মতো
        val r = rect(frame(w, h, top = 10, bottom = 10), w, h)
        assertNotNull(r)
        assertEquals(0f, r!!.left, 0.001f)
        assertEquals(1f, r.right, 0.001f)
        assertEquals(10f / 90f, r.top, 0.001f)
        assertEquals(80f / 90f, r.bottom, 0.001f)
    }

    @Test
    fun `pillarboxed frame reports only the picture`() {
        val w = 160
        val h = 120
        val r = rect(frame(w, h, left = 20, right = 20), w, h)
        assertNotNull(r)
        assertEquals(20f / 160f, r!!.left, 0.001f)
        assertEquals(140f / 160f, r.right, 0.001f)
        assertEquals(0f, r.top, 0.001f)
        assertEquals(1f, r.bottom, 0.001f)
    }

    @Test
    fun `a frame with no bars is the whole frame`() {
        val r = rect(frame(160, 90), 160, 90)
        assertNotNull(r)
        assertEquals(1f, r!!.width, 0.001f)
        assertEquals(1f, r.height, 0.001f)
    }

    @Test
    fun `an all-black frame is not trusted`() {
        assertNull(rect(frame(160, 90, level = 0), 160, 90))
    }

    @Test
    fun `a nearly black frame is not trusted`() {
        // luma 22 পর্যন্ত কালোই ধরা হয় — খুব অন্ধকার দৃশ্যে ছবি সরানো চলবে না
        assertNull(rect(frame(160, 90, level = 20), 160, 90))
    }

    @Test
    fun `a fade leaving less than half the frame is not trusted`() {
        // ছবি ফ্রেমের ৪০% — এই নমুনা গোনা হলে ছবি অতিরিক্ত বড় হয়ে কাটা পড়ত
        assertNull(rect(frame(160, 100, top = 30, bottom = 30), 160, 100))
    }

    @Test
    fun `samples are merged to the largest picture any frame showed`() {
        val a = ContentRect(0f, 0.12f, 1f, 0.88f)
        val b = ContentRect(0.02f, 0.10f, 0.98f, 0.90f)
        val m = mergeContentRects(listOf(a, b))
        assertNotNull(m)
        assertEquals(0f, m!!.left, 0.001f)
        assertEquals(0.10f, m.top, 0.001f)
        assertEquals(1f, m.right, 0.001f)
        assertEquals(0.90f, m.bottom, 0.001f)
    }

    @Test
    fun `no samples means no transform`() {
        assertNull(mergeContentRects(emptyList()))
        val t = autoFill(null, PictureFit.FIT, 1080f, 608f, 1080f, 2400f)
        assertEquals(1f, t.scale, 0.0001f)
        assertTrue(!barsRemoved(t))
    }

    @Test
    fun `a full frame is left exactly where it is`() {
        val t = autoFill(ContentRect(0f, 0f, 1f, 1f), PictureFit.FIT, 1080f, 608f, 1080f, 2400f)
        assertEquals(1f, t.scale, 0.0001f)
        assertEquals(0f, t.panX, 0.0001f)
        assertEquals(0f, t.panY, 0.0001f)
        assertTrue(!barsRemoved(t))
    }

    @Test
    fun `letterbox in a 16 by 9 file on a tall phone grows to the screen width`() {
        // ফোনের পর্দা 1080×2340, ছবি 16:9 তাই উচ্চতায় নয় — চওড়ায় আটকে আছে: 1080×608
        // ফাইলের ভেতরেই ২৫% কালো (উপরে-নিচে ১২.৫%)
        val rect = ContentRect(0f, 0.125f, 1f, 0.875f)
        val t = autoFill(rect, PictureFit.FIT, 1080f, 608f, 1080f, 2340f)
        // চওড়া আগেই পুরো, তাই min() চওড়ার দিকটাই বেছে নেয় — ছবি কাটা পড়ে না
        assertEquals(1f, t.scale, 0.001f)
        assertEquals(0f, t.panX, 0.001f)
        assertEquals(0f, t.panY, 0.001f)
    }

    @Test
    fun `letterbox on a wide screen grows the picture and nothing is cut off`() {
        // পর্দা 2340×1080 (আড়াআড়ি), 16:9 ফাইল উচ্চতায় আটকে: 1920×1080
        val rect = ContentRect(0f, 0.125f, 1f, 0.875f)
        val t = autoFill(rect, PictureFit.FIT, 1920f, 1080f, 2340f, 1080f)
        // চওড়ায় জায়গা 2340/1920 = 1.218, উচ্চতায় 1080/(0.75×1080) = 1.333 → ছোটটা
        assertEquals(1.21875f, t.scale, 0.001f)
        assertEquals(0f, t.panX, 0.001f)
        assertEquals(0f, t.panY, 0.001f)
        assertTrue(barsRemoved(t))
        // বড় করার পরেও ছবি পর্দার ভেতরেই: কোনো দিক কাটা পড়ছে না
        assertTrue(1920f * t.scale <= 2340f + 0.5f)
        assertTrue(0.75f * 1080f * t.scale <= 1080f + 0.5f)
    }

    @Test
    fun `an off-centre picture is panned back to the middle`() {
        // নিচের দিকে ২০% কালো, উপরে কিছুই নেই — ছবির কেন্দ্র উপরে সরে গেছে
        val rect = ContentRect(0f, 0f, 1f, 0.8f)
        val t = autoFill(rect, PictureFit.FIT, 1920f, 1080f, 2340f, 1080f)
        // কেন্দ্র 0.4, ফ্রেমের কেন্দ্র 0.5 → ছবি নিচের দিকে সরাতে হবে (ধনাত্মক panY)
        assertTrue(t.panY > 0f)
        assertEquals(0f, t.panX, 0.001f)
        // চাওয়া হয়েছিল 131 px, কিন্তু বড় করার পর ছবির যতটুকু পর্দার বাইরে আছে
        // ততটুকুই সরানো যায় — নাহলে উপরে ফাঁকা কালো জায়গা বেরিয়ে পড়ত
        val room = (1080f * t.scale - 1080f) / 2f
        assertEquals(room, t.panY, 0.5f)
        assertTrue(t.panY < (0.5f - 0.4f) * 1080f * t.scale)
    }

    @Test
    fun `a dark edge on one side never shifts the picture and leaves a gap`() {
        // আসল স্ক্রিনশটে ডান দিকের কয়েকটা পিক্সেল কালো ছিল — তখন বড় না করেও ছবি
        // সরিয়ে দিলে বাঁ দিকে ফাঁকা জায়গা দেখা যেত। এখন সরানোই হয় না।
        val rect = ContentRect(0f, 0f, 0.975f, 1f)
        val t = autoFill(rect, PictureFit.FIT, 2340f, 1080f, 2340f, 1080f)
        assertEquals(1f, t.scale, 0.0001f)
        assertEquals(0f, t.panX, 0.0001f)
        assertEquals(0f, t.panY, 0.0001f)
        assertTrue(!barsRemoved(t))
    }

    @Test
    fun `the picture always covers the screen after the bars are removed`() {
        // যেকোনো পট্টির মাপে: ছবি বড় করার পরেও পর্দার কোনো কোণে ফাঁকা থাকে না
        for (bar in listOf(0.02f, 0.06f, 0.1f, 0.125f, 0.2f)) {
            for (side in listOf(0f, 0.01f, 0.05f)) {
                val rect = ContentRect(side, bar, 1f - side, 1f - bar)
                val picW = 1920f
                val picH = 1080f
                val boxW = 2340f
                val boxH = 1080f
                val t = autoFill(rect, PictureFit.FIT, picW, picH, boxW, boxH)
                val halfW = picW * t.scale / 2f
                val halfH = picH * t.scale / 2f
                // ছবির বাঁ কিনারা পর্দার বাঁ কিনারার বাইরে (বা ঠিক গায়ে), ডানদিকেও তাই
                assertTrue("bar=$bar side=$side", -halfW + t.panX <= -boxW / 2f + 0.01f || halfW < boxW / 2f)
                assertTrue("bar=$bar side=$side", halfH + t.panY >= boxH / 2f - 0.01f || halfH < boxH / 2f)
            }
        }
    }

    @Test
    fun `zoom and crop are the viewer's own choice and are never touched`() {
        val rect = ContentRect(0f, 0.125f, 1f, 0.875f)
        for (fit in listOf(PictureFit.ZOOM, PictureFit.CROP)) {
            val t = autoFill(rect, fit, 1920f, 1080f, 2340f, 1080f)
            assertEquals("fit=$fit", 1f, t.scale, 0.0001f)
        }
    }

    @Test
    fun `growth is capped so a mis-read can never blow the picture up`() {
        // অর্ধেক ফ্রেম ছবি আর পর্দা তিন গুণ বড়: হিসাবে ৬ গুণ চাইলেও সীমা টেনে ধরে
        val rect = ContentRect(0.25f, 0.25f, 0.75f, 0.75f)
        val t = autoFill(rect, PictureFit.FIT, 1080f, 1080f, 3240f, 3240f)
        assertEquals(BAR_MAX_SCALE, t.scale, 0.0001f)
    }

    @Test
    fun `a zero sized surface is ignored`() {
        val rect = ContentRect(0f, 0.125f, 1f, 0.875f)
        assertEquals(1f, autoFill(rect, PictureFit.FIT, 0f, 0f, 1080f, 2340f).scale, 0.0001f)
        assertEquals(1f, autoFill(rect, PictureFit.FIT, 1080f, 608f, 0f, 0f).scale, 0.0001f)
    }

    @Test
    fun `sample height keeps the shape of the surface inside safe limits`() {
        assertEquals(90, sampleHeightFor(1920, 1080))
        assertEquals(160, sampleHeightFor(1080, 2340))   // লম্বা পর্দাতেও ১৬০ পিক্সেলের বেশি নয়
        assertEquals(64, sampleHeightFor(2340, 500))     // খুব চ্যাপ্টা হলেও ৬৪ এর কম নয়
    }

    @Test
    fun `luma follows the picture, not the colour`() {
        val white = intArrayOf((255 shl 24) or 0xFFFFFF)
        val black = intArrayOf(255 shl 24)
        val red = intArrayOf((255 shl 24) or (255 shl 16))
        assertEquals(255, lumaOf(white)[0])
        assertEquals(0, lumaOf(black)[0])
        // গাঢ় লাল কালো নয় — এটাকে পট্টি ধরা যাবে না
        assertTrue(lumaOf(red)[0] > 22)
    }

    @Test
    fun `ambient wash paints only the side bars of a 16-9 film on a wider screen`() {
        // 2340x1080 stage, 1920x1080 picture centred: 210px bars each side.
        assertEquals(
            listOf(
                AmbientBarRect(0f, 0f, 210f, 1080f),
                AmbientBarRect(2130f, 0f, 2340f, 1080f),
            ),
            ambientBarRects(2340f, 1080f, 1920f, 1080f),
        )
    }

    @Test
    fun `ambient wash paints only the top and bottom bars of a wide film`() {
        // 1920x1080 stage, 1920x800 picture centred: 140px bars top and bottom.
        assertEquals(
            listOf(
                AmbientBarRect(0f, 0f, 1920f, 140f),
                AmbientBarRect(0f, 940f, 1920f, 1080f),
            ),
            ambientBarRects(1920f, 1080f, 1920f, 800f),
        )
    }

    @Test
    fun `ambient wash paints nothing when the picture covers the stage`() {
        assertTrue(ambientBarRects(1920f, 1080f, 1920f, 1080f).isEmpty())
        // Zoomed past the edges: still nothing, never over the picture.
        assertTrue(ambientBarRects(1920f, 1080f, 2400f, 1350f).isEmpty())
        assertTrue(ambientBarRects(0f, 1080f, 1920f, 1080f).isEmpty())
        assertTrue(ambientBarRects(1920f, 1080f, Float.NaN, 1080f).isEmpty())
    }

    @Test
    fun `ambient bars follow a panned picture`() {
        // Picture pushed 100px right: left bar grows, right bar shrinks.
        assertEquals(
            listOf(
                AmbientBarRect(0f, 0f, 310f, 1080f),
                AmbientBarRect(2230f, 0f, 2340f, 1080f),
            ),
            ambientBarRects(2340f, 1080f, 1920f, 1080f, panX = 100f),
        )
    }
}
