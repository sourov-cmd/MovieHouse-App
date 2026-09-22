package dev.sourovstore.moviehouse.ui.downloads

/**
 * THE SHEET SITS UNDER THE VIDEO, NEVER OVER IT (owner, 2026-09-22)
 * =============================================================================
 * *"যদি ধরেন কোনো সিরিজের অনেক Episode আছে সেক্ষেত্রে আপনি যেভাবে বানিয়েছেন এভাবে মনে হয় ভিডিও যে
 * চলতেছে ডাউনলোডের ওই সেকশনটা দিয়ে মনে হয় ঢেকে যাবে, আপনি [reference] এর মতো করতে পারেন না যেনো ভিডিওর
 * স্ক্রিনের উপর কখনোই যাবে না সবসময় ভিডিওর স্ক্রিনের নিচ থেকে মানে লাগা-লাগি ভাবে থাকবে কিন্তু ভিডিও
 * স্ক্রিনের উপর না গিয়ে পার্ফেক্টভাবে থাকবে আর অনেক বেশি হলে স্ক্রোল করা যাবে"*
 *
 * He is describing what the reference app does, and his first video shows it: the sheet's top edge
 * touches the bottom edge of the player and the season scrolls inside it. Ours was a bottom sheet
 * of a FIXED 74% of the screen height, a number with no relationship to the player at all — on a
 * short screen it climbs over the picture, and that is what he saw coming.
 *
 * So the top of the sheet is computed from where the player really ends. The watch page pins the
 * picture at the top: `topInset` of system inset, then an `InlineStage` that is the full width at
 * 16:9 ([dev.sourovstore.moviehouse.ui.player.InlineStage]). That bottom edge, in dp, is
 * `topInset + width * 9 / 16` — arithmetic on the layout's own numbers, not a guess.
 *
 * One guard: on a very short or landscape screen the docked sheet could be left too small to use,
 * so it never gets less than [MIN_SHEET_DP], in which case it overlaps the player's lower part
 * rather than becoming unusable. Everything here is pure so the arithmetic is a test, not a claim.
 */
object SheetDock {

    /** The least usable height for the sheet: header + resources card + a row or two + footer. */
    const val MIN_SHEET_DP = 300f

    /** 16:9 is the shape the page's picture slot is declared with. */
    const val PLAYER_ASPECT = 16f / 9f

    /** Where the pinned player's bottom edge is, in dp from the top of the window. */
    fun playerBottomDp(topInsetDp: Float, screenWidthDp: Float): Float =
        topInsetDp + screenWidthDp / PLAYER_ASPECT

    /**
     * The sheet's top padding: right under the player when there is room for a usable sheet, and
     * as low as the screen allows when there is not. Never negative.
     */
    fun topDp(topInsetDp: Float, screenWidthDp: Float, screenHeightDp: Float): Float {
        val bottom = playerBottomDp(topInsetDp, screenWidthDp)
        val most = (screenHeightDp - MIN_SHEET_DP).coerceAtLeast(0f)
        return bottom.coerceIn(0f, most)
    }

    /**
     * The same clamp for a player bottom that was MEASURED rather than computed.
     *
     * The watch page reports where its picture really ended (`onGloballyPositioned`), which is the
     * truth on any screen, with any inset, in any orientation; [topDp] stays as the fallback for
     * the first frame, before a measurement exists.
     */
    fun clampTopDp(measuredBottomDp: Float, screenHeightDp: Float): Float =
        measuredBottomDp.coerceIn(0f, (screenHeightDp - MIN_SHEET_DP).coerceAtLeast(0f))

    /** What is left for the sheet itself once it is docked — its real height, in dp. */
    fun heightDp(topInsetDp: Float, screenWidthDp: Float, screenHeightDp: Float): Float =
        (screenHeightDp - topDp(topInsetDp, screenWidthDp, screenHeightDp)).coerceAtLeast(0f)
}
