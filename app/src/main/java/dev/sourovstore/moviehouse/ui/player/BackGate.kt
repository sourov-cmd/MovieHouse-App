package dev.sourovstore.moviehouse.ui.player

/**
 * DOES BACK SHRINK THIS FILM INTO THE WINDOW, OR WALK BACK A PAGE?
 * =============================================================================
 * THE OWNER, 2026-09-20: *“একটার পর একটা লম্বা ভিডিও খুলে Back দিলে PiP আসে না — আগের ছোটো পর্দার
 * ভিডিওগুলো একটার পর একটা ফিরে আসে”*.
 *
 * The answer used to be read from the full screen player's hand-over flag, and that flag is
 * raised when the full screen player takes the picture and lowered only on the two paths that
 * hand it back. Open a second film, come home another way, and the flag was still raised, so
 * every later Back believed the full screen player owned the picture and walked the stack down
 * through the earlier watch pages instead of shrinking the film.
 *
 * The question is not who owned the picture once — it is whether the page leaving the top of
 * the stack is the page that has the live stream. That is what this decides, and nothing else
 * about it depends on state that can go stale.
 */
/**
 * MAY THIS PAGE START ITS OWN FILM THE MOMENT IT COMES FORWARD?
 * =============================================================================
 * THE OWNER, 2026-09-21: *“একটা ভিডিও চালু করার পর আবার আরেকটা চালু করে Back দিলে আবার আগের
 * ভিডিওতে ফিরে যায় … এভাবে চলতেই থাকে”*.
 *
 * Measured cause: the page opens its own stream by itself as soon as it is composed, and Back
 * brings the page he came from forward — so the page underneath started ITS film again, which
 * took the picture away from the floating window and put the PREVIOUS video back on screen.
 * Back again did the same one page further down, which is the loop he described.
 *
 * The rule: once a film is live in the floating window, the page beneath it is a page of
 * posters and starts nothing until the viewer asks for it by tapping that page's own play
 * control. A page that already owns the live film is unaffected, which is what keeps a
 * re-entry into its own page from restarting anything.
 */
internal fun pageMayAutoPlay(
    floatingLive: Boolean,
    floatingId: Int?,
    pageId: Int,
): Boolean = !floatingLive || floatingId == null || floatingId == pageId

internal fun backShrinksToWindow(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
): Boolean = live &&
    playingId != null && leavingId != null &&
    playingId == leavingId && playingType == leavingType
