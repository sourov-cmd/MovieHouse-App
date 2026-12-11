package dev.sourovstore.moviehouse.ui.player

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.Window
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * "Fill the screen" — কালো পট্টি (black bars) সরানো।
 * =============================================================================
 * অনেক ফাইলেই কালো পট্টি ছবির *ভেতরেই* এনকোড করা থাকে: ২.৩৯:১ ছবিকে ১৬:৯ ফ্রেমে
 * বসিয়ে দেওয়া হয়, তাই প্লেয়ার যতই "fit" করুক, উপরে-নিচে কালো থেকেই যায়।
 * ফাইলের aspect ratio দেখে এটা বোঝা যায় না — ছবির পিক্সেল দেখতে হয়।
 *
 * তাই চলতি ছবির কয়েকটা ফ্রেম SurfaceView থেকে ছোট করে (160 px চওড়া) কপি করে
 * নেওয়া হয়, luma মেপে দেখা হয় কোন সারি/কলাম পুরো কালো, আর সেখান থেকে আসল ছবির
 * আয়তক্ষেত্র (ContentRect) বের করা হয়। কয়েকটা ফ্রেমের মিলিত (union) ফলাফল নিয়ে
 * ছবিকে ঠিক ততটুকুই বড় করা হয় যাতে কালো অংশ পর্দার বাইরে চলে যায় — ছবির কোনো
 * অংশ কখনো কাটা পড়ে না (এই কারণেই দুই দিকের মধ্যে min নেওয়া হয়)।
 *
 * এখানকার হিসাবের সব ফাংশন pure, তাই ইউনিট টেস্টেই ১০০% যাচাই করা যায়;
 * শুধু [sampleContentRect]-এ আসল ফ্রেম কপি হয়।
 */

/** ছবির ভেতরে আসল (কালো নয়) অংশ, ০..১ ভগ্নাংশে। */
data class ContentRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** One black-bar rectangle around the picture, in stage pixels (Ambient mode). */
data class AmbientBarRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * The bar rectangles the Ambient wash may paint: everything in the stage the
 * picture itself does not cover. The wash is drawn OVER the picture's surface
 * but clipped to exactly these rectangles (2026-12-11), because the probe
 * proved the wash bitmap bright while the bars read pure black when it was
 * drawn under the picture — some layer between the wash and the window ate
 * it. Clipped to the bars, the picture's own pixels are never touched, so
 * the player design is unchanged; a picture covering the whole stage (zoom,
 * stretch, bars removed) leaves no rectangle and no wash is drawn at all.
 * [panX]/[panY] shift the picture's centre, as graphicsLayer translation does.
 */
fun ambientBarRects(
    boxW: Float, boxH: Float, picW: Float, picH: Float,
    panX: Float = 0f, panY: Float = 0f,
): List<AmbientBarRect> {
    if (boxW <= 1f || boxH <= 1f || picW <= 0f || picH <= 0f) return emptyList()
    if (!boxW.isFinite() || !boxH.isFinite() || !picW.isFinite() || !picH.isFinite()) return emptyList()
    val picLeft = ((boxW - picW) / 2f + panX).coerceIn(0f, boxW)
    val picRight = ((boxW + picW) / 2f + panX).coerceIn(0f, boxW)
    val picTop = ((boxH - picH) / 2f + panY).coerceIn(0f, boxH)
    val picBottom = ((boxH + picH) / 2f + panY).coerceIn(0f, boxH)
    val rects = mutableListOf<AmbientBarRect>()
    if (picLeft > 1f) rects += AmbientBarRect(0f, 0f, picLeft, boxH)
    if (boxW - picRight > 1f) rects += AmbientBarRect(picRight, 0f, boxW, boxH)
    if (picTop > 1f && picRight - picLeft > 1f) rects += AmbientBarRect(picLeft, 0f, picRight, picTop)
    if (boxH - picBottom > 1f && picRight - picLeft > 1f) {
        rects += AmbientBarRect(picLeft, picBottom, picRight, boxH)
    }
    return rects
}

/** ছবিকে কতটুকু বড় ও কোন দিকে সরাতে হবে। scale = 1 মানে কিছুই করার নেই। */
data class PictureTransform(val scale: Float, val panX: Float, val panY: Float) {
    companion object { val NONE = PictureTransform(1f, 0f, 0f) }
}

/** এই luma বা তার কম হলে পিক্সেলটাকে কালো ধরা হয় (JPEG-এর হালকা ময়লা সহ্য করার জন্য 22)। */
const val BAR_BLACK_LUMA = 22

/** নমুনার অর্ধেকের কমই যদি "ছবি" হয় তবে নমুনাটা বিশ্বাস করা হয় না (ফেড-টু-ব্ল্যাক দৃশ্য)। */
const val BAR_MIN_CONTENT = 0.5f

/** এতটুকু জুড়েই ছবি থাকলে সরানোর কিছু নেই। */
const val BAR_FULL_FRAME = 0.985f

/** ছবি সর্বোচ্চ আড়াই গুণ — এর বেশি হলে ভুল সনাক্তকরণে ছবি নষ্ট হতে পারে। */
const val BAR_MAX_SCALE = 2.5f

/** একটা নয়, এতগুলো ফ্রেম একমত হলেই ছবি সরানো হয়। */
const val BAR_MIN_SAMPLES = 3

/** এর চেয়ে বেশি বড় করা হলেই বলা হবে "Black bars removed"। */
const val BAR_ACTIVE_SCALE = 1.02f

/** নমুনার প্রস্থ (পিক্সেল)। উচ্চতা ছবির অনুপাতে, 64..160 এর মধ্যে। */
const val BAR_SAMPLE_WIDTH = 160

/**
 * ARGB পিক্সেল থেকে luma (0..255)। Rec.601 ভরের পূর্ণসংখ্যা রূপ: 77/150/29 ≫ 8,
 * ভাসমান-বিন্দুর কাজ ছাড়াই — প্রতি সেকেন্ডে ২৫,৬০০ পিক্সেল দেখা হয়।
 */
fun lumaOf(pixels: IntArray): IntArray {
    val out = IntArray(pixels.size)
    for (i in pixels.indices) {
        val p = pixels[i]
        out[i] = (((p shr 16) and 255) * 77 + (((p shr 8) and 255) * 150) + ((p and 255) * 29)) shr 8
    }
    return out
}

/**
 * এক ফ্রেমের luma থেকে আসল ছবির আয়তক্ষেত্র। কালো পট্টি না থাকলে পুরো ফ্রেমই ফেরত আসে,
 * আর পুরো ফ্রেম কালো (বা ছবি অর্ধেকের কম) হলে null — মানে "এই নমুনা গোনা হবে না"।
 */
fun contentRect(luma: IntArray, w: Int, h: Int): ContentRect? {
    if (w <= 8 || h <= 8 || luma.size < w * h) return null

    var top = 0
    while (top < h && rowDark(luma, w, top)) top++
    if (top >= h) return null                       // পুরো ফ্রেম কালো

    var bottom = h - 1
    while (bottom > top && rowDark(luma, w, bottom)) bottom--

    var left = 0
    while (left < w && colDark(luma, w, h, left)) left++
    if (left >= w) return null

    var right = w - 1
    while (right > left && colDark(luma, w, h, right)) right--

    val cw = (right - left + 1).toFloat() / w
    val ch = (bottom - top + 1).toFloat() / h
    if (cw < BAR_MIN_CONTENT || ch < BAR_MIN_CONTENT) return null

    return ContentRect(left.toFloat() / w, top.toFloat() / h, (right + 1).toFloat() / w, (bottom + 1).toFloat() / h)
}

private fun rowDark(luma: IntArray, w: Int, row: Int): Boolean {
    val base = row * w
    for (x in 0 until w) if (luma[base + x] > BAR_BLACK_LUMA) return false
    return true
}

private fun colDark(luma: IntArray, w: Int, h: Int, col: Int): Boolean {
    for (y in 0 until h) if (luma[y * w + col] > BAR_BLACK_LUMA) return false
    return true
}

/**
 * কয়েকটা নমুনার মিলিত আয়তক্ষেত্র — সবচেয়ে বড়টি। একটা দৃশ্যে ছবির কিনারা কালো হলেও
 * অন্য দৃশ্যে সেটা ছবি; union নেওয়ায় কখনো বেশি কাটা পড়ে না।
 */
fun mergeContentRects(samples: List<ContentRect>): ContentRect? {
    if (samples.isEmpty()) return null
    var l = 1f; var t = 1f; var r = 0f; var b = 0f
    for (s in samples) {
        if (s.left < l) l = s.left
        if (s.top < t) t = s.top
        if (s.right > r) r = s.right
        if (s.bottom > b) b = s.bottom
    }
    return ContentRect(l, t, r, b)
}

/**
 * ছবিকে কতটুকু বড় করে কোথায় সরাতে হবে।
 *
 * [picW]/[picH] = পর্দায় আঁকা ছবির মাপ, [boxW]/[boxH] = পর্দার (কন্টেইনারের) মাপ —
 * দুটোই একই এককে (পিক্সেলে দিলে pan-ও পিক্সেলে আসে, তাই graphicsLayer-এ সরাসরি বসে)।
 *
 * শুধু Fit অবস্থাতেই কাজ করে: Zoom/Crop-এ দর্শক নিজেই ঠিক করেছেন, তাই হাত দেওয়া হয় না।
 */
fun autoFill(
    rect: ContentRect?,
    fit: PictureFit,
    picW: Float,
    picH: Float,
    boxW: Float,
    boxH: Float,
): PictureTransform {
    if (fit != PictureFit.FIT || rect == null) return PictureTransform.NONE
    if (rect.width > BAR_FULL_FRAME && rect.height > BAR_FULL_FRAME) return PictureTransform.NONE
    if (picW <= 0f || picH <= 0f || boxW <= 0f || boxH <= 0f) return PictureTransform.NONE

    val contentW = rect.width * picW
    val contentH = rect.height * picH
    if (contentW <= 0f || contentH <= 0f) return PictureTransform.NONE

    // দুই দিকের মধ্যে ছোটটা — এতে ছবির কোনো দিক পর্দার বাইরে যায় না, কিছুই কাটা পড়ে না।
    val scale = min(boxW / contentW, boxH / contentH).coerceIn(1f, BAR_MAX_SCALE)

    // পট্টি এক দিকে বেশি থাকলে ছবিকে একটু সরাতে হয়। কিন্তু বড় করার ফলে যতটুকু ছবি
    // পর্দার বাইরে গেছে, তার বেশি সরানো যাবে না — নাহলে উল্টো দিকে ফাঁকা জায়গা বেরিয়ে
    // পড়ত। (আসল v4-এ এই সীমা ছিল না, তাই কিনারা কালো এমন ফাইলে ছবি নড়ে যেত।)
    val roomX = ((picW * scale - boxW) / 2f).coerceAtLeast(0f)
    val roomY = ((picH * scale - boxH) / 2f).coerceAtLeast(0f)
    val centerX = ((rect.left + rect.right) / 2f - 0.5f) * picW
    val centerY = ((rect.top + rect.bottom) / 2f - 0.5f) * picH
    return PictureTransform(
        scale,
        (-centerX * scale).coerceIn(-roomX, roomX),
        (-centerY * scale).coerceIn(-roomY, roomY),
    )
}

/** ছবি সত্যিই সরানো হয়েছে কি না — এই অবস্থাতেই দর্শককে "Black bars removed" দেখানো হয়। */
fun barsRemoved(t: PictureTransform): Boolean = t.scale > BAR_ACTIVE_SCALE

/** নমুনার উচ্চতা: ছবির অনুপাত রেখে, তবে 64..160 এর মধ্যে। */
fun sampleHeightFor(viewW: Int, viewH: Int): Int =
    ((viewH * BAR_SAMPLE_WIDTH.toFloat()) / viewW).toInt().coerceIn(64, BAR_SAMPLE_WIDTH)

/**
 * চলতি ছবির একটা ফ্রেম কপি করে তার ContentRect ফেরত দেয়। কপি না হলে (DRM, surface
 * এখনো তৈরি নয়, মেমোরি নেই) null — কখনো ছুঁড়ে ফেলে না, তাই প্লেব্যাক থামে না।
 */
suspend fun sampleContentRect(view: SurfaceView): ContentRect? {
    val vw = view.width
    val vh = view.height
    if (vw < 64 || vh < 64) return null
    if (!view.holder.surface.isValid) return null

    val sw = BAR_SAMPLE_WIDTH
    val sh = sampleHeightFor(vw, vh)
    val bmp = runCatching { Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null

    val copied = suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                view,
                bmp,
                { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                Handler(Looper.getMainLooper()),
            )
        } catch (t: Throwable) {
            if (cont.isActive) cont.resume(false)
        }
    }
    if (!copied) { bmp.recycle(); return null }

    val px = IntArray(sw * sh)
    val read = runCatching { bmp.getPixels(px, 0, sw, 0, 0, sw, sh) }.isSuccess
    bmp.recycle()
    if (!read) return null

    return contentRect(lumaOf(px), sw, sh)
}

/**
 * The playing frame itself, copied tiny, for the Ambient mode wash (owner, fix
 * round 4). The wash used to come from the title's BlurHash — but the home
 * feed's cards carry no hash at all (measured live 2026-12-04: 210 titles,
 * zero blur fields), so for every title opened from Home the bars had no
 * source and stayed black. The frame is the one source that always exists:
 * copied at 48px and scaled down once more, it is all blur by the time it is
 * stretched over the stage — the same trick YouTube's ambient mode plays.
 * The caller owns the bitmap and recycles it when it is replaced. Null when
 * the copy fails (DRM, surface not ready) — the caller keeps its last frame.
 */
/** The average colour of a bitmap, sampled on a grid (ambient probe v2). */
fun averageColour(bmp: Bitmap): Triple<Int, Int, Int> {
    var r = 0L; var g = 0L; var b = 0L; var n = 0
    val stepX = (bmp.width / 12).coerceAtLeast(1)
    val stepY = (bmp.height / 12).coerceAtLeast(1)
    var x = 0
    while (x < bmp.width) {
        var y = 0
        while (y < bmp.height) {
            val px = bmp.getPixel(x, y)
            r += android.graphics.Color.red(px); g += android.graphics.Color.green(px); b += android.graphics.Color.blue(px)
            n += 1
            y += stepY
        }
        x += stepX
    }
    if (n == 0) return Triple(0, 0, 0)
    return Triple((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

/**
 * A strip of the WINDOW's own pixels (ambient probe v2, 2026-12-04): the
 * probe's first round proved the wash is produced and drawn; this reads the
 * final composited pixels in a chosen rectangle, which is the one thing the
 * viewer actually sees. (A playing SurfaceView's own area reads as its
 * surface, not the window's — the bar and page regions this is aimed at are
 * the app's own drawing, which the window copy carries faithfully.)
 */
suspend fun sampleWindowStrip(window: Window, rect: Rect): Bitmap? {
    if (Build.VERSION.SDK_INT < 28) return null
    if (rect.width() < 8 || rect.height() < 8) return null
    val bmp = runCatching { Bitmap.createBitmap(rect.width(), rect.height(), Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
    val copied = suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                window,
                rect,
                bmp,
                { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                Handler(Looper.getMainLooper()),
            )
        } catch (t: Throwable) {
            if (cont.isActive) cont.resume(false)
        }
    }
    if (!copied) { bmp.recycle(); return null }
    return bmp
}

/** The last PixelCopy result [sampleFrameBitmap] saw (ambient probe, 2026-12-04):
 * PixelCopy.SUCCESS is 0; -1 means the copy was never attempted (surface too
 * small or invalid); -2 means the request itself threw. */
@Volatile var lastFrameCopyResult: Int = -99

suspend fun sampleFrameBitmap(view: SurfaceView): Bitmap? {
    val vw = view.width
    val vh = view.height
    if (vw < 64 || vh < 64) { lastFrameCopyResult = -1; return null }
    if (!view.holder.surface.isValid) { lastFrameCopyResult = -1; return null }

    val sw = 48
    val sh = ((vh.toFloat() / vw) * sw).toInt().coerceIn(12, 48)
    val bmp = runCatching { Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null

    val copied = suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                view,
                bmp,
                { result -> lastFrameCopyResult = result; if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) },
                Handler(Looper.getMainLooper()),
            )
        } catch (t: Throwable) {
            lastFrameCopyResult = -2
            if (cont.isActive) cont.resume(false)
        }
    }
    if (!copied) { bmp.recycle(); return null }

    // One more halving: drawn back at stage size, the double scale is the blur.
    val small = runCatching { Bitmap.createScaledBitmap(bmp, sw / 2, sh / 2, true) }.getOrNull()
    if (small != null && small !== bmp) { bmp.recycle(); return small }
    return bmp
}
