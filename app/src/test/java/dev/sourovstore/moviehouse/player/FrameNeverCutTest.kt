package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.ContentRect
import dev.sourovstore.moviehouse.ui.player.PictureFit
import dev.sourovstore.moviehouse.ui.player.autoFill
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ছবির ফ্রেম কখনো কাটে না — এটাই এখানে প্রমাণ করা হয়।
 * =============================================================================
 * মালিকের প্রশ্ন, ২০২৬-০৯-১৫: *"এখানে মনে হয় এখন ভিডিও স্ক্রিনে Fit করতে গিয়ে ভিডিওর
 * ফ্রেম চারদিকের যেকোনো দিকে কেটে যাচ্ছে মনে হয় আমার ধারণা ঠিক না ভুল একটু দেখিয়েন তো"*।
 *
 * উত্তরটা অনুমান নয়, মাপা: Fit অবস্থায় "Fill the screen" শুধু ফাইলের ভেতরে এনকোড করা
 * কালো পট্টিকে পর্দার বাইরে ঠেলে দেয়, আর তার হিসাব দুই দিকের `min` নেয় — তাই আসল ছবির
 * এক পিক্সেলও পর্দার বাইরে যায় না।
 *
 * এই টেস্ট ৬ রকম পর্দা × ৭ রকম ভিডিও অনুপাত × ১১ রকম ContentRect = ৪৬২টা সমন্বয়ে
 * রূপান্তরের পরে আসল ছবির চার কিনারা পর্দার ভেতরেই আছে কি না তা যাচাই করে। একটাতেও
 * কাটলে টেস্ট ফেল করবে, তাই ভবিষ্যতে কেউ হিসাব বদলালে সেটা এখানেই ধরা পড়বে।
 *
 * (Zoom ও Crop-এ দর্শক নিজেই কাটতে বলেছেন, তাই সেখানে এই হিসাব চলেই না — নিচের
 * শেষ টেস্টে সেটাও যাচাই করা আছে।)
 */
class FrameNeverCutTest {

    private val screens = listOf(16f / 9f, 18f / 9f, 19.5f / 9f, 20f / 9f, 4f / 3f, 9f / 16f)
    private val videos = listOf(2.39f, 2.0f, 1.85f, 16f / 9f, 4f / 3f, 1.0f, 0.5625f)
    private val rects = listOf(
        ContentRect(0f, 0f, 1f, 1f),              // কোনো পট্টি নেই
        ContentRect(0f, 0.12f, 1f, 0.88f),        // উপরে-নিচে পট্টি (letterbox)
        ContentRect(0f, 0.25f, 1f, 0.75f),        // ২.৩৯:১ ছবি ১৬:৯ ফাইলে
        ContentRect(0.125f, 0f, 0.875f, 1f),      // দুই পাশে পট্টি (pillarbox)
        ContentRect(0f, 0.2f, 1f, 1f),            // শুধু উপরে
        ContentRect(0f, 0f, 1f, 0.8f),            // শুধু নিচে
        ContentRect(0.2f, 0.2f, 1f, 1f),          // এক কোণে সরানো ছবি
        ContentRect(0.05f, 0.3f, 0.95f, 0.7f),    // চারদিকেই পট্টি
        ContentRect(0.3f, 0.3f, 0.7f, 0.7f),      // ছোট ছবি, মোটা পট্টি
        ContentRect(0f, 0f, 0.6f, 0.6f),          // উপরের-বাঁ কোণে
        ContentRect(0.4f, 0f, 1f, 1f),            // ডান দিকের অর্ধেক
    )

    /** রূপান্তরের পরে আসল ছবির কিনারাগুলো পর্দার বাইরে গেল কি না। */
    private fun cutSides(rect: ContentRect, picW: Float, picH: Float, boxW: Float, boxH: Float): List<String> {
        val t = autoFill(rect, PictureFit.FIT, picW, picH, boxW, boxH)
        val xL = (rect.left - 0.5f) * picW * t.scale + t.panX
        val xR = (rect.right - 0.5f) * picW * t.scale + t.panX
        val yT = (rect.top - 0.5f) * picH * t.scale + t.panY
        val yB = (rect.bottom - 0.5f) * picH * t.scale + t.panY
        val eps = 0.75f                            // এক পিক্সেলের নিচে গোলমাল ধরা হয় না
        val out = mutableListOf<String>()
        if (xL < -boxW / 2f - eps) out += "left"
        if (xR > boxW / 2f + eps) out += "right"
        if (yT < -boxH / 2f - eps) out += "top"
        if (yB > boxH / 2f + eps) out += "bottom"
        return out
    }

    @Test
    fun `fill screen never cuts the picture, on any screen with any file`() {
        var checked = 0
        for (screen in screens) {
            val boxW = 1080f
            val boxH = 1080f / screen
            for (video in videos) {
                val wide = video >= screen
                val picW = if (wide) boxW else boxH * video
                val picH = if (wide) boxW / video else boxH
                for (rect in rects) {
                    checked++
                    val cut = cutSides(rect, picW, picH, boxW, boxH)
                    assertTrue(
                        "screen $screen file $video rect $rect cut $cut",
                        cut.isEmpty(),
                    )
                }
            }
        }
        assertTrue("swept $checked combinations", checked == screens.size * videos.size * rects.size)
    }

    @Test
    fun `zoom and crop are the viewer's own choice, so the maths stays out of them`() {
        val rect = ContentRect(0f, 0.25f, 1f, 0.75f)
        for (fit in listOf(PictureFit.ZOOM, PictureFit.CROP)) {
            val t = autoFill(rect, fit, 1080f, 608f, 1080f, 2400f)
            assertTrue("$fit must not be touched", t.scale == 1f && t.panX == 0f && t.panY == 0f)
        }
    }
}
