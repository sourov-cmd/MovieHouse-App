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

/**
 * DOES A PAGE COMING FORWARD ADOPT THE RUNNING FILM, OR RE-RESOLVE IT?
 * =============================================================================
 * THE OWNER, 2026-09-22: *“Audio পরিবর্তন করে … বড় পর্দা থেকে ছোটো পর্দায় ফিরত আসলে দেখি ভিডিও
 * চালু হওয়ার সময় যে Audio টা ছিলো ঠিক সেটা দিয়েই চলতে থাকে … ছোটো পর্দায় আসলে একটু লোডিং নিয়ে
 * চালু হয় কারন এখানে Audio পরিবর্তন হওয়ায় লোডিং নিচ্ছে … ছোটো পর্দা থেকে audio পরিবর্তন করে বড়
 * পর্দায় ঢুকলে আবার Audio পরিবর্তন হয়ে যায় না তবে … ছোটো পর্দায় আসলেই যেটা দিয়ে ভিডিও চালু
 * হয়েছিলো সেই Audio দিয়েই চালু হয়”*.
 *
 * Measured cause: the detail page is the top of a one-page-at-a-time stack, so opening the full
 * screen player DISPOSES it and coming back RE-COMPOSES it from nothing. Every `remember` on the
 * page — the audio edition the viewer picked, its subject — resets to what the title opened with,
 * and the page then starts its own film again from those reset values, which re-resolves the
 * ORIGINAL edition (a different file) and so reverts the audio with a reload. Going the other way
 * (small → full screen) keeps the audio because entering the full screen borrows the running
 * player rather than re-composing the page.
 *
 * The fix does not try to carry the reset state back — it refuses the needless re-resolve. When
 * the page comes forward and the host is already playing THIS page's title (a hand-over is fresh),
 * the film is already here with the audio the viewer left it on; the page adopts that stream
 * instead of starting a new one. This runs once per composition of the page: a later episode or
 * edition the viewer taps still starts normally, because by then the page has been checked and
 * the tap is a real request, not the page re-entering the foreground.
 */
internal fun adoptsRunningStream(
    alreadyChecked: Boolean,
    handoffMatchesTitle: Boolean,
    hostLive: Boolean,
    hostId: Int?,
    pageId: Int,
): Boolean = !alreadyChecked && handoffMatchesTitle && hostLive && hostId != null && hostId == pageId

/**
 * LEAVING THE FULL SCREEN LANDS ON THE TITLE'S OWN WATCH PAGE
 * =============================================================================
 * THE OWNER, 2026-09-24: *“বড় পর্দা থেকে Phone এর Back দিয়ে বের হলে … PIP নয় কোনো প্রকারে
 * লোডিং না নিয়েই ছোটো পর্দায়েই ভিডিও চালু হবে … কিন্তু ভুলটা এইখানে বড় পর্দা থেকে Back করলে PIP
 * চালু হয় যা দেখতে আনপ্রফেশোনাল লাগে”*.
 *
 * Back out of the full screen must give the picture back to the small player, and the
 * small player lives on the title's watch page. When that page is already underneath —
 * the usual route, poster → watch page → full screen — an ordinary pop is enough and the
 * page adopts the running stream (see [adoptsRunningStream]), which is why it costs no
 * loading. When it is NOT underneath, because the full screen was opened straight from
 * Watch History over the shell, popping would land on a page with no picture at all and
 * the film had nowhere to go but the floating window. True here means: put this title's
 * watch page in the full screen's place instead of popping.
 */
internal fun backReturnsToWatchPage(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
    belowIsThisTitle: Boolean,
): Boolean = !belowIsThisTitle &&
    backShrinksToWindow(live, playingId, playingType, leavingId, leavingType)

internal fun backShrinksToWindow(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
): Boolean = live &&
    playingId != null && leavingId != null &&
    playingId == leavingId && playingType == leavingType
