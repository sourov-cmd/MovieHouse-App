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
internal fun backShrinksToWindow(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
): Boolean = live &&
    playingId != null && leavingId != null &&
    playingId == leavingId && playingType == leavingType
