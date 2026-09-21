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

    /**
     * A TAB'S OWN BANNER SHAPE, AND THE CAROUSEL THAT SITS ON IT
     * =========================================================================
     * THE OWNER, 2026-09-21: *“ShortTV ট্যাবের হিরো পোস্টারগুলো Moviebox এর মত হতে হবে”*, with a
     * screenshot of our tab and a screen recording of theirs.
     *
     * Measured inside their own app (the tab API, live, every tab):
     *
     *   tab  0 Home     14 slides, every one 1920x1080 / 1280x720 / 3840x2160  -> AR 1.778
     *   tab  2 Movie    10 slides, 1280x720 … 3840x2160                       -> AR 1.778
     *   tab  5 TV       12 slides, 1280x720 … 3840x2160                       -> AR 1.778
     *   tab 13 ShortTV  10 slides, NINE of them 1080x1080 and one 1024x1024    -> AR 1.000
     *
     * So theirs is not one shape: the ShortTV tab publishes SQUARE artwork while every other
     * tab publishes 16:9. This app drew every tab through [ART_AR] = 16:9, which is why the
     * owner's square ShortTV poster came back with its top and bottom cut off — 720 x 405 of
     * a 720 x 720 picture.
     *
     * The band therefore takes the SHAPE OF THE ARTWORK THE TAB ACTUALLY PUBLISHES, read off
     * the width and height their own answer carries, and the card is drawn as a centred card
     * with its neighbours showing at the edges — the carousel their recording shows.
     */
    /** Their ShortTV tab's banner shape, and the fallback whenever a size is missing or wild. */
    const val SQUARE_AR = 1f

    /** The narrowest and widest banner shape that can be believed from an answer. */
    private const val AR_MIN = 0.6f
    private const val AR_MAX = 2.4f

    /**
     * The shape to draw one banner at, from the size their answer gives it.
     *
     * Pure, so the real sizes measured above are pinned by a test rather than hoped for. A
     * missing or implausible size is not a reason to invent one: it falls back to the 16:9
     * every non-ShortTV tab measured.
     */
    fun artArFrom(width: Int, height: Int, fallback: Float = ART_AR): Float {
        if (width <= 0 || height <= 0) return fallback
        val ar = width.toFloat() / height.toFloat()
        return if (ar in AR_MIN..AR_MAX) ar else fallback
    }

    /**
     * The one shape a whole band is drawn at, out of the shapes its slides carry.
     *
     * A band cannot change height on every tick without the page jumping under the viewer, and
     * on their own tabs it never has to: ShortTV's ten slides all measured 1:1 and every other
     * tab's measured 16:9. The majority shape is that band's shape, and ties go to the first.
     */
    fun bandArOf(shapes: List<Float>, fallback: Float = ART_AR): Float {
        if (shapes.isEmpty()) return fallback
        val counts = LinkedHashMap<Int, Int>()
        for (a in shapes) {
            val key = Math.round(a * 1000f)
            counts[key] = (counts[key] ?: 0) + 1
        }
        val best = counts.entries.maxByOrNull { it.value } ?: return fallback
        return best.key / 1000f
    }

    /**
     * Their ShortTV card is a centred card with both neighbours peeking, not a full-bleed
     * picture: measured off his recording at 720 px wide, the card is about 600 px = 83% of
     * the screen, so each side shows about 60 px of the next one.
     */
    const val CARD_WIDTH_FRACTION = 0.83f

    /** The gutter one side of the centred card, in dp, for a given screen width. */
    fun peekDp(screenWidthDp: Float, cardFraction: Float = CARD_WIDTH_FRACTION): Float {
        val f = cardFraction.coerceIn(0.5f, 1f)
        return screenWidthDp * (1f - f) / 2f
    }

    /** The card's own width in dp inside that gutter. */
    fun cardWidthDp(screenWidthDp: Float, cardFraction: Float = CARD_WIDTH_FRACTION): Float =
        screenWidthDp - peekDp(screenWidthDp, cardFraction) * 2f
}
