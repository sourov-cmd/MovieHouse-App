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
 *
 * IT ALSO SILENCED A TITLE HE HAD JUST TAPPED (owner, 2026-09-27)
 * -----------------------------------------------------------------------------
 * *“PIP থাকা অবস্থায় ভিডিও পাল্টানো যেতে হবে যা বর্তমানে যায় না মানে PIP থাকা অবস্থায় অন্য
 * ভিডিও চালু করলে PIP বন্ধ হয়ে ভিডিও চালু হবে এরকমটাইতো স্বাভাবিক তাই না বলেন.”*
 *
 * He is right, and the rule above was too wide to tell the two apart. Both cases are "a page
 * comes forward while the window is up"; the difference is WHO asked. A page arriving because
 * the viewer pressed Back was not asked for and must stay quiet. A page the viewer walked
 * FORWARD to — tapped a poster, a For-you card, a search result — is the viewer choosing a new
 * film, and the window steps aside for it, exactly as it does when they tap Play on the page.
 *
 * [openedByViewer] is that one bit, and only the shell can know it, because only the shell
 * knows whether this page was pushed or uncovered.
 */
internal fun pageMayAutoPlay(
    floatingLive: Boolean,
    floatingId: Int?,
    pageId: Int,
    openedByViewer: Boolean = false,
): Boolean = openedByViewer || !floatingLive || floatingId == null || floatingId == pageId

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
 * the page comes forward and the host is already playing THIS page's title, the film is already
 * here with the audio the viewer left it on; the page adopts that stream instead of starting a
 * new one.
 *
 * IT STILL REVERTED, AND THESE TWO CONDITIONS WERE WHY (owner, 2026-09-27)
 * -----------------------------------------------------------------------------
 * *“ছোটো পর্দা থেকে কোনো Audio পরিবর্তন করে বড় পর্দায় যাইতেছি তারপর যখন বড় পর্দা থেকে ছোটো পর্দা
 * করতেছি তখন দেখি কি আগে যেটা দিয়ে ভিডিও চালু হয়েছিলো সেটাই আবার এসেছি … জোর করে পরিবর্তন করে
 * দেওয়া হচ্ছে কেনো এর ফলে মনে হয় লোডিংও নিচ্ছে.”*
 *
 * The test used to carry two conditions that have nothing to do with the question:
 *
 *   `handoffMatchesTitle` — a note with a SIXTY SECOND life. Watch the full screen for longer
 *      than a minute, come back, and the note has expired: the page decided the running film was
 *      not its own and re-resolved the title's opening edition. The audio reverts, and the
 *      re-resolve is the loading he feels.
 *   `alreadyChecked` — this effect is keyed on `episodeRuntime` and `subjectKey` among others,
 *      and both of those arrive LATE, from the detail refetch. The second firing therefore had
 *      `alreadyChecked = true`, fell straight through to `startHere()`, and restarted a film that
 *      was playing perfectly — with the edition the page remembered, not the one on screen.
 *
 * The only question that matters is whether the host is holding exactly what this page is showing,
 * and that is now the whole test: same type, same title, same season, same episode. An episode
 * the viewer taps has a different number, so it still starts; a page merely coming forward, or
 * recomposing because a runtime arrived, never restarts anything.
 *
 * AND THEN IT SWALLOWED A LANGUAGE THE VIEWER HAD JUST ASKED FOR (owner, 2026-09-28)
 * -----------------------------------------------------------------------------
 * *“ছোটো পর্দার ক্ষেত্রে আবার Audio পরিবর্তন করলে কাজ হয় না এটা কেমন কথা?”*
 *
 * Measured on the lab handset the same day, `Don't Be Shy [Hindi]` → `English dub` picked from
 * the small screen's language sheet: the page's title, its chip and its line all became English
 * and **not one `host.prepare` was logged in the 32 s that followed** — the Hindi stream ran
 * straight through, 1:54:06 to 1:55:36, without a break. The label moved and the film did not.
 *
 * Because a language edition is a DIFFERENT FILE of the same title, season and episode, and the
 * four questions above cannot tell two editions apart. The page set its new subject, the effect
 * re-fired on it, and this test said "the host already has what you are showing" — which was
 * true of the title and false of the language.
 *
 * So one more question, and it is the same "who asked" that [pageMayAutoPlay] turns on: a page
 * that has ASKED for an edition ([askedSubjectId], set only by a finger on the language row)
 * adopts the running stream only when the stream IS that edition. A page that has asked for
 * nothing — the ordinary case, including every return from the full screen — adopts exactly as
 * before, which is what keeps the audio the viewer chose in the full screen from being reverted
 * by a page coming forward (the 2026-09-22 measurement above).
 */
internal fun adoptsRunningStream(
    hostLive: Boolean,
    hostType: String?,
    hostId: Int?,
    hostSeason: Int?,
    hostEpisode: Int?,
    pageType: String,
    pageId: Int,
    pageSeason: Int?,
    pageEpisode: Int?,
    /** The subject the running stream belongs to, when the host knows it. */
    hostSubjectId: String? = null,
    /** The edition this page's viewer asked for with their finger, or null. */
    askedSubjectId: String? = null,
): Boolean {
    val sameWork = hostLive && hostId != null && hostId == pageId && hostType == pageType &&
        hostSeason == pageSeason && hostEpisode == pageEpisode
    if (!sameWork) return false
    // An edition the viewer asked for and is not getting is the one reason to re-resolve a
    // title the host is already playing.
    if (askedSubjectId != null && askedSubjectId.isNotBlank() &&
        !hostSubjectId.isNullOrBlank() && askedSubjectId != hostSubjectId
    ) {
        return false
    }
    return true
}

/**
 * NOTHING FOLLOWS THE VIEWER OUT BEFORE IT HAS STARTED (owner, 2026-09-25)
 * =============================================================================
 * *“Moviebox এর মতো ভিডিও শুরু না হওয়া অবধি যেনো কখনোই Back করলে PIP ও চালু না হয় এবংকি ভিতরে
 * ভিতরে ভিডিও না চলে … বের হয়ে গেলেও … একটু অপেক্ষা করলে ভিডিও ভিতরে ভিতরে চালু হয়ে ভিডিওর সাউন্ড
 * পাওয়া যায়”*.
 *
 * He is right on both halves, and they are one fault. A film became [live] the moment a
 * server was CHOSEN — before a single frame had been decoded — so Back at that moment
 * opened a floating window over a black rectangle, and the playback the window was holding
 * went on resolving and then started playing with no picture anywhere: sound out of a page
 * the viewer had already left.
 *
 * A window is for a film that is running. [started] is the player reaching READY — the first
 * frame — and until then Back is an ordinary Back, and the shell ends the playback rather
 * than leaving it to start behind the viewer's back (see MainActivity.pop).
 */
internal fun backShrinksToWindow(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
    started: Boolean = true,
): Boolean = live && started &&
    playingId != null && leavingId != null &&
    playingId == leavingId && playingType == leavingType

/**
 * BACK FROM THE FULL SCREEN IS NOT A FLOATING WINDOW (owner, 2026-09-25)
 * =============================================================================
 * *“বড় পর্দা থেকে Phone এর Back দিয়ে বের হলে … PIP নয় কোনো প্রকারে লোডিং না নিয়েই ছোটো পর্দায়েই
 * ভিডিও চালু হবে আর বড় পর্দা থেকে Home দিয়ে বের হলে বাইরেই PIP চালু হবে … কিন্তু ভুলটা এইখানে বড়
 * পর্দা থেকে Back করলে PIP চালু হয় যা দেখতে আনপ্রফেশোনাল লাগে”*.
 *
 * Measured in his own recording of 1.2.25: full screen at 30:59, Back, and the film is in
 * the small floating window over the title page. The shell treated `Screen.Play` exactly
 * like `Screen.Detail` — both “hold the live stream”, so both shrank into the window.
 *
 * They are not the same page. `Screen.Detail` is the title's page and Back leaves the title
 * altogether, which is where a window belongs. `Screen.Play` sits ON TOP of that page, so
 * Back from it lands on the page the film is already playing in: the small player, with the
 * same player and the same surface, so there is nothing to load and nothing to shrink.
 */
internal fun backFromFullscreenReturnsToPage(
    live: Boolean,
    playingId: Int?,
    playingType: String?,
    leavingId: Int?,
    leavingType: String?,
): Boolean = live && playingId != null && leavingId != null &&
    playingId == leavingId && playingType == leavingType
