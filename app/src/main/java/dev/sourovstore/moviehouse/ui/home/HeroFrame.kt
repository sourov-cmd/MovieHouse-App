package dev.sourovstore.moviehouse.ui.home

/**
 * THE BILLBOARD'S GEOMETRY, IN ONE PLACE A TEST CAN READ
 * =============================================================================
 * THE OWNER, 2026-09-20: *“হিরো আর্ট কেটে যাচ্ছে … কনফার্ম করবেন সার্চ বক্স আর ক্যাটাগরি ট্যাবগুলো
 * হিরো আর্টের উপর পড়ে না”*.
 *
 * Two numbers decide both complaints, and both are measured off his own screenshots of the
 * original at 720x1560 on a 360x780dp screen:
 *
 *  - [ART_AR] — their billboard artwork is EXACTLY 16:9. Every image on their banner shelf
 *    measured 1920x1080, 1280x720 or 3840x2160, and the band they draw it in is 405 px =
 *    202.5 dp = 360 x 202.5 dp, which is 16:9 to the pixel. Ours was a 302 dp slot for the
 *    same picture: AR 1.19 against 1.78, which kept only 67.1% of the width and cut 16.5% off
 *    each side. That is the crop he kept reporting.
 *  - [TOP_STRIP_DP] — the bar and the tab strip are drawn over the page, and their own
 *    artwork begins BELOW them; the band above it is a smooth ground, not artwork. So this is
 *    the clearance the billboard starts under, and it is why the clock, the search box and
 *    the tabs are always readable on our page too.
 */
internal object HeroFrame {
    /** Their billboard shape: every banner image measured 16:9. */
    const val ART_AR = 16f / 9f

    /**
     * The bar and the tab strip's own drawn height on a 360 dp-wide screen: the top bar is
     * 6 + 34 + 6 dp, the strip's labels and underline add about 32 dp. The artwork starts
     * below this, never behind it.
     */
    const val TOP_STRIP_DP = 78f

    /**
     * The fraction of an artwork's own width that survives inside a slot of [slotAr].
     *
     * A slot that is not as wide as the artwork (a lower aspect ratio) crops the sides to
     * fill: what is kept is the slot's shape over the artwork's. The 302 dp slot measured
     * against 16:9 artwork gave 1.192 / 1.7777 = 0.671, which is the 16.5% a side he saw
     * thrown away; a slot of the artwork's own shape keeps all of it.
     */
    fun keptWidth(artAr: Float = ART_AR, slotAr: Float = ART_AR): Float =
        if (slotAr >= artAr) 1f else slotAr / artAr
}
