package dev.sourovstore.moviehouse.ui.nav

import dev.sourovstore.moviehouse.data.Card

/**
 * অ্যাপের পর্দা এবং "কোন পর্দা লগইন ছাড়া দেখা যায়" — এই একটাই নিয়ম।
 * =============================================================================
 * মালিকের নিয়ম: অ্যাকাউন্ট বাধ্যতামূলক। সাইন-আউট করার পর অ্যাপের কিছুই চলবে না।
 *
 * আগে নিয়মটা শুধু অ্যাপ চালুর সময় একবার দেখা হতো (`if (Account.signedIn) Shell
 * else Intro`)। তাই ভেতর থেকে সাইন-আউট করলে টোকেন মুছে যেত, কিন্তু পর্দা সেই
 * Shell-এই থাকত — ইউজার লগআউট করেও ব্রাউজ ও প্লে করে যেতে পারত। এখন নিয়মটা
 * ডেটার অংশ: প্রতিটি পর্দা নিজেই বলে দেয় তার সেশন লাগে কি না, আর [gatedStack]
 * সেশন চলে গেলে স্ট্যাক ফেলে দিয়ে সাইন-ইন পর্দায় ফেরায়।
 *
 * নতুন পর্দা যোগ করলে [ALL]-এ যোগ করতে হয়, নইলে টেস্ট ফেল করে — তাই কেউ ভুলে
 * একটা পর্দা পাহারার বাইরে রেখে দিতে পারবে না।
 */
internal sealed interface Screen {

    /** সাইন-ইন ছাড়া এই পর্দা দেখা যাবে কি না। ডিফল্ট: লাগবে। */
    val requiresSession: Boolean get() = true

    data object Intro : Screen {
        override val requiresSession = false
    }

    data object Welcome : Screen {
        override val requiresSession = false
    }

    /** অ্যাকাউন্ট বাধ্যতামূলক — এই পর্দা পার না হয়ে ভেতরে ঢোকা যায় না */
    data object Auth : Screen {
        override val requiresSession = false
    }

    /**
     * My Space, the front door (owner, 2026-12-10 — see ui.mode.MySpaceScreen):
     * the animated branded screen behind the My Space tab and after a fresh
     * sign-in — MovieHouse and MH Tube rise onto it, MovieHouse raises the
     * profiles. It needs a session, so a sign-out collapses it back to Auth
     * like every other inside screen.
     */
    data object MySpace : Screen

    /**
     * A profile's own intro (owner, 2026-12-10): entering a profile plays
     * the MovieHouse ident in full — never skippable — as if a fresh app
     * opened under that profile, then lands in the shell.
     */
    data object ProfileIntro : Screen

    /**
     * The MH Tube intro (owner, 2026-12-10 — queue step 2, see ui.mode.MhTubeIntroScreen):
     * plays only when entering MH Tube, right after the picker, before the Tube
     * home. It needs a session, so a sign-out collapses it back to Auth like
     * every other inside screen.
     */
    data object MhTubeIntro : Screen

    /**
     * The MH Tube home (owner, 2026-12-10 — queue step 3, see ui.mode.MhTubeShell):
     * its own scaffold and bottom navigation in Flow's arrangement, with empty
     * states until the innertube client (step 4) fills the tabs. It needs a
     * session, so a sign-out collapses it back to Auth like every other inside
     * screen. The intro lands here; the picker never lands here directly.
     */
    data object MhTubeShell : Screen

    /**
     * MH Tube's onboarding (owner, 2026-12-10 — Flow parity, night queue 1,
     * see ui.mode.MhTubeOnboarding): the topics step and the notifications
     * step on the first entry into MH Tube, after its intro; [editing] is
     * the same topics step opened later from the Tube settings. It needs a
     * session, so a sign-out collapses it back to Auth like every other
     * inside screen.
     */
    data class MhTubeOnboarding(val editing: Boolean = false) : Screen

    /**
     * One MH Tube video playing (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeWatch): the player call + related videos, on the
     * innertube client. It needs a session, so a sign-out collapses it back
     * to Auth like every other inside screen. Opened from a Home feed row or
     * from a related row; Back walks back through the videos to the shell.
     *
     * [startPositionMs] is where the player opens — 0 for a plain open, a
     * note's moment when the watch page is opened from the Notes screen
     * (sixteenth screen); the player seeks there on the first load only,
     * a quality change afterwards keeps the position it had reached.
     */
    data class MhTubeWatch(
        val videoId: String,
        val title: String = "",
        val startPositionMs: Long = 0,
        val initialPlayedSeconds: Long = 0,
    ) : Screen

    /**
     * One MH Tube channel (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeChannel): header + videos, on the innertube client.
     * It needs a session, so a sign-out collapses it back to Auth like
     * every other inside screen. Opened from a channel row (Home feed,
     * search) or a watch page's channel name; Back returns to where it
     * came from.
     */
    data class MhTubeChannel(val channelId: String, val name: String = "") : Screen

    /**
     * One MH Tube community post (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubePost): the post from its /post/ link id, on the
     * innertube client. It needs a session, so a sign-out collapses it
     * back to Auth like every other inside screen. Opened from a post in
     * a channel's Community tab; Back returns to where it came from.
     */
    data class MhTubePost(val postId: String) : Screen

    /**
     * One MH Tube playlist (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubePlaylist): header + numbered videos, on the innertube
     * client. It needs a session, so a sign-out collapses it back to Auth
     * like every other inside screen. Opened from a playlist row (Home
     * feed, search); Back returns to where it came from.
     */
    data class MhTubePlaylist(val playlistId: String, val title: String = "") : Screen

    /**
     * One of the viewer's own local playlists (owner, 2026-12-10 — queue
     * step 5, see ui.mode.MhTubeLocalPlaylist): the saved videos, numbered
     * in the order they were added, on the local store — NOT a YouTube
     * playlist. It needs a session, so a sign-out collapses it back to
     * Auth like every other inside screen. Opened from the Library tab;
     * Back returns to where it came from.
     */
    data class MhTubeLocalPlaylist(val playlistId: String, val name: String = "") : Screen

    /**
     * One MH Tube music artist (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeMusicArtist): header + Top songs + Albums, on the
     * innertube client as WEB_REMIX. It needs a session, so a sign-out
     * collapses it back to Auth like every other inside screen. Opened
     * from an artist name in a song row (Music tab, album page); Back
     * returns to where it came from.
     */
    data class MhTubeMusicArtist(val browseId: String, val name: String = "") : Screen

    /**
     * One MH Tube music album (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeMusicArtist): header + the songs in track order, on
     * the innertube client as WEB_REMIX. It needs a session, so a sign-out
     * collapses it back to Auth like every other inside screen. Opened
     * from an album name in a song row or an album card on an artist page;
     * Back returns to where it came from.
     */
    data class MhTubeMusicAlbum(val browseId: String, val title: String = "") : Screen

    /**
     * MH Tube's Moods & genres (2026-12-12 — Music PART re-audit, see
     * ui.mode.MhTubeMusicMoods): the categories of mood/genre buttons as
     * WEB_REMIX. It needs a session, so a sign-out collapses it back to
     * Auth like every other inside screen. Opened from the Music tab's
     * Moods & genres door; a button pushes its browse page on top; Back
     * returns to the shell.
     */
    data object MhTubeMusicMoods : Screen

    /**
     * One MH Tube music browse page (2026-12-12 — Music PART re-audit, see
     * ui.mode.MhTubeMusicMoods): a mood button's shelves of songs, albums,
     * artists and playlists as WEB_REMIX. The params are the button's own,
     * from the Moods answer. It needs a session, so a sign-out collapses
     * it back to Auth like every other inside screen. Back returns to
     * Moods & genres.
     */
    data class MhTubeMusicBrowse(
        val browseId: String,
        val params: String = "",
        val title: String = "",
    ) : Screen

    /**
     * MH Tube's settings (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeSettings): the mode's own sectioned settings — playback,
     * history & privacy, about. It needs a session, so a sign-out collapses
     * it back to Auth like every other inside screen. Opened from the gear
     * in the shell's top bar; Back returns to the shell.
     */
    data object MhTubeSettings : Screen

    /**
     * MH Tube's categories (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeCategories): YouTube's Explore destinations — Live,
     * Gaming, Music, News, Sports, Learning, Fashion — on the innertube
     * client. It needs a session, so a sign-out collapses it back to Auth
     * like every other inside screen. Opened from the grid button in the
     * shell's top bar; Back returns to the shell.
     */
    data object MhTubeCategories : Screen

    /**
     * MH Tube's notifications (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeNotifications): new uploads from the followed channels,
     * grouped by channel — a local list, since MH Tube signs into no
     * YouTube account and there is no visitor notification feed to call.
     * It needs a session, so a sign-out collapses it back to Auth like
     * every other inside screen. Opened from the bell in the shell's top
     * bar; Back returns to the shell.
     */
    data object MhTubeNotifications : Screen

    /**
     * MH Tube's notes (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeNotes): the viewer's own notes about a video or a
     * channel — a local list, since MH Tube signs into no YouTube account
     * and there is no visitor notes feed to call. It needs a session, so a
     * sign-out collapses it back to Auth like every other inside screen.
     * Opened from the Notes section of the Library tab; a moment tap
     * pushes the watch page at that position. Back returns to the shell.
     */
    data object MhTubeNotes : Screen

    /**
     * MH Tube's recap (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeRecap): what the viewer actually watched and listened
     * to, folded from the local watch-time ledger — a local summary, since
     * MH Tube signs into no YouTube account and there is no visitor recap
     * to call. It needs a session, so a sign-out collapses it back to Auth
     * like every other inside screen. Opened from the Recap section of the
     * Library tab; a video row pushes the watch page. Back returns to the
     * shell.
     */
    data object MhTubeRecap : Screen

    /**
     * MH Tube's equalizer (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeEqualizer): the phone's own equalizer on the Tube
     * players' sound — the device's preset names, and the viewer's own
     * mix as faders. It needs a session, so a sign-out collapses it back
     * to Auth like every other inside screen. Opened from the Tube's
     * settings and from the watch page's EQ button; Back returns to the
     * opener.
     */
    data object MhTubeEqualizer : Screen

    /**
     * MH Tube's sync (owner, 2026-12-10 — queue step 5, see
     * ui.mode.MhTubeSync): a copy of this device's Tube lists — follows,
     * liked Shorts, history, playlists, notes, watch-time sessions — as
     * one file, sent through the share sheet and merged in from the file
     * picker. It needs a session, so a sign-out collapses it back to Auth
     * like every other inside screen. Opened from the Tube's settings;
     * Back returns to the shell.
     */
    data object MhTubeSync : Screen

    /**
     * MH Tube's music recognition (owner, 2026-12-10 — night queue 1, see
     * ui.mode.MhTubeRecognition): the phone listens through the microphone
     * and the recognised songs are kept in a local history. It needs a
     * session, so a sign-out collapses it back to Auth like every other
     * inside screen. Opened from the microphone in the Music tab; Back
     * returns to the shell.
     */
    data object MhTubeRecognition : Screen

    /** নতুন কী আছে + সাপোর্ট লিংক। লগইনের আগেও দেখা যায়, ভেতরে কিছুই ফাঁস হয় না। */
    data object WhatsNewPage : Screen {
        override val requiresSession = false
    }

    /** শুধু অ্যাডমিনদের চোখে পড়ে, সার্ভারই ঠিক করে কে অ্যাডমিন */
    data object Admin : Screen

    /** পাসওয়ার্ড বসানো/বদলানো — সাইন-ইন থাকতেই হবে, কারণ তালার ভেতরে সেশনটাই ঢোকে। */
    data object SetPassword : Screen

    data object Shell : Screen
    data object Notifications : Screen
    data object SettingsPage : Screen
    data object History : Screen

    /** The viewer's own words to the team (owner design round, 2026-12-02 — see FeedbackScreen). */
    data object Feedback : Screen

    /** The account's own list (owner, 2026-09-29 — see MyList). */
    data object MyListPage : Screen

    /** MovieHouse on every other screen — TV, web, desktop (owner, 2026-10-03; see Platforms). */
    data object PlatformsPage : Screen

    /** Sign the TV in from this phone — scan its QR or type its code (owner, 2026-10-05; see TvLink). */
    data class TvSignIn(val code: String? = null) : Screen

    /** One platform's titles from the MovieHouse Library — opened from the Home's logo row (owner, 2026-10-08). */
    data class LibraryBrowse(val ott: String, val name: String, val logo: String? = null) : Screen

    /** The Live hub: sports today, TV in the same place when it comes (owner, 2026-11-18). */
    data object LiveHub : Screen

    /** One live event playing: its own links file, its display name, its sport and its badge art. */
    data class LiveWatch(
        val links: String,
        val title: String,
        val sub: String = "",
        val logo: String? = null,
        val startUtc: Long = 0,
        val endUtc: Long = 0,
    ) : Screen

    /** Privacy Policy / Terms of Use / Copyright, the site's own text read in the app (SiteDocs). */
    data class Legal(val page: dev.sourovstore.moviehouse.data.SiteDocs.Page) : Screen

    /** [mbCard] is set only for a title that exists in MovieBox's catalogue and not
     *  in TMDB's, where there is no /v1/title to ask and the card itself is the data. */
    data class Detail(
        val type: String,
        val id: Int,
        val mbCard: Card? = null,
        /**
         * Where a series page should start — set only by Continue watching and Watch history
         * (owner, 2026-09-30: those rows opened the full screen player straight away, with no
         * small picture and no floating window, unlike every other way into a title). The row
         * now opens the title's own page on its episode, and the small player picks the film
         * up at the saved second (PlaybackHost reads Settings.loadProgress when nothing else
         * asks for a position). Null everywhere else: the page's usual first episode.
         */
        val startSeason: Int? = null,
        val startEpisode: Int? = null,
    ) : Screen

    /** ফোনে সেভ করা একটা ফাইল চালানো — নেটওয়ার্ক ছাড়াই, ডাউনলোডের নিজের id দিয়ে। */
    data class PlayOffline(val downloadId: String, val title: String) : Screen

    /**
     * A download's own watch page: the small picture on top, like every other film
     * (owner, 2026-09-29 — see PlaybackHost.openOffline). [PlayOffline] is its full screen.
     */
    data class OfflineWatch(val downloadId: String, val title: String = "") : Screen

    data class Play(
        val type: String,
        val id: Int,
        val season: Int?,
        val episode: Int?,
        val title: String,
        /**
         * The extra catalogue's own id for this title, when that is where it came from.
         * It travels with the screen because the resume position is keyed on it: a local
         * numeric id is ours to invent, and one invented id must never carry another
         * title's position (see Settings.progressKey).
         */
        val mbId: String? = null,
    ) : Screen

    companion object {
        /** প্রতিটি পর্দার একটা করে নমুনা — পাহারার টেস্ট এটার উপরেই দাঁড়িয়ে আছে। */
        val ALL: List<Screen>
            get() = listOf(
                Intro, Welcome, Auth, WhatsNewPage, Admin, SetPassword, Shell, Notifications,
                SettingsPage, History, Feedback, MyListPage, PlatformsPage, TvSignIn(), LibraryBrowse("chorki", "Chorki"),
                Legal(dev.sourovstore.moviehouse.data.SiteDocs.Page.PRIVACY),
                LiveHub, LiveWatch("pro/x.txt", "A vs B", "Cricket"),
                Detail("movie", 1), Play("movie", 1, null, null, ""),
                PlayOffline("mh:movie:1:0:0:480:def", ""), OfflineWatch("mh:movie:1:0:0:480:def"),
                MySpace, ProfileIntro, MhTubeIntro, MhTubeShell, MhTubeWatch("abc123"), MhTubeChannel("UCxxxx"),
                MhTubePost("UgkxXXXX"), MhTubePlaylist("PLxxxx"), MhTubeLocalPlaylist("lp_xxxx"),
                MhTubeMusicArtist("UCxxxx"), MhTubeMusicAlbum("MPREb_xxxx"),
                MhTubeMusicMoods, MhTubeMusicBrowse("FEmusic_moods_and_genres_category", "params", "Chill"),
                MhTubeSettings, MhTubeCategories, MhTubeNotifications,
                MhTubeNotes, MhTubeRecap, MhTubeEqualizer, MhTubeSync, MhTubeOnboarding(), MhTubeRecognition,
            )

        /** লগইন ছাড়া যে পর্দাগুলো দেখা যায় — ঠিক এই চারটে, এর বেশি একটাও নয়। */
        val PUBLIC: Set<Screen> = setOf(Intro, Welcome, Auth, WhatsNewPage)
    }
}

/**
 * সেশন চলে গেলে স্ট্যাক কী হওয়া উচিত।
 *
 * সাইন-ইন থাকলে স্ট্যাক অপরিবর্তিত। না থাকলে — স্ট্যাকে পাহারা-লাগা একটা পর্দাও
 * থাকলে পুরো স্ট্যাক ফেলে দিয়ে শুধু সাইন-ইন পর্দা রাখা হয়, যাতে back চেপে ভেতরে
 * ফিরে আসার পথও না থাকে।
 */
internal fun gatedStack(signedIn: Boolean, stack: List<Screen>): List<Screen> {
    if (signedIn) return stack
    if (stack.none { it.requiresSession }) return stack
    return listOf(Screen.Auth)
}

/**
 * প্রতিটি পর্দার নিজের একটা স্থায়ী চাবি — এর উপরেই স্ক্রল-পজিশন ফেরানোর কাজ দাঁড়ানো।
 * =============================================================================
 * হোমপেজ থেকে কোনো টাইটেল খুললে Shell কম্পোজিশন থেকে সরে যায়, ফলে
 * `rememberLazyListState()`-এর ভেতরের অবস্থানটা হারিয়ে যেত আর ফিরে এসে ইউজার
 * একেবারে শুরুতে গিয়ে পড়ত (মালিকের রিপোর্ট, 2026-09-09)। এখন প্রতিটি পর্দাকে
 * `SaveableStateProvider(navKey(...))`-এর ভেতরে বসানো হয়, তাই পর্দা সরে গেলেও তার
 * অবস্থান জমা থাকে এবং ফিরে এলে হুবহু সেখান থেকেই শুরু হয়।
 *
 * একই টাইটেলের Detail বারবার খুললে একই চাবি — কারণ ইউজারের চোখে সেটা একই পাতা।
 */
internal fun navKey(s: Screen): String = when (s) {
    is Screen.Detail -> "detail:${s.type}:${s.id}"
    is Screen.Play -> "play:${s.type}:${s.id}:${s.season}:${s.episode}"
    is Screen.PlayOffline -> "offline:${s.downloadId}"
    is Screen.OfflineWatch -> "offlinepage:${s.downloadId}"
    is Screen.Legal -> "legal:${s.page.name}"
    is Screen.LibraryBrowse -> "lib:${s.ott}"
    is Screen.LiveWatch -> "livewatch:${s.links}"
    is Screen.MhTubeWatch -> "tubewatch:${s.videoId}"
    is Screen.MhTubeChannel -> "tubechannel:${s.channelId}"
    is Screen.MhTubePost -> "tubepost:${s.postId}"
    is Screen.MhTubePlaylist -> "tubeplaylist:${s.playlistId}"
    is Screen.MhTubeLocalPlaylist -> "tubelocalplaylist:${s.playlistId}"
    is Screen.MhTubeMusicArtist -> "tubemusicartist:${s.browseId}"
    is Screen.MhTubeMusicAlbum -> "tubemusicalbum:${s.browseId}"
    is Screen.MhTubeMusicBrowse -> "tubemusicbrowse:${s.browseId}:${s.params}"
    is Screen.MhTubeOnboarding -> "tubeonboarding:${s.editing}"
    else -> s::class.simpleName ?: "screen"
}

/**
 * The page a Continue watching / Watch history row opens (owner, 2026-09-30).
 * -----------------------------------------------------------------------------
 * *“Continue Watching এবংকি Watch History থেকে ভিডিও দেখতে গেলে বাকিগুলোর মতো ছোটো পর্দা
 * নেই সরাসরি বড় পর্দায় চালু হচ্ছে এবংকি এইগুলো থেকে ঢুকলে PIP দেখায় না”*. Those rows
 * used to open [Screen.Play], the full screen player, which has no small picture and no
 * floating window. They now open the title's own page like every other card: the small
 * player starts there on the row's episode, at the saved second, and Back floats it.
 *
 * A title that only the extra catalogue has travels with its subject (the row's mbId, plus
 * the path remembered for it), exactly as the player's notification reopens such a page —
 * without it the page would ask our catalogue for a local number it has never heard of.
 */
internal fun resumePage(h: dev.sourovstore.moviehouse.data.HistoryEntry): Screen.Detail {
    val card = h.mbId?.takeIf { it.isNotBlank() }?.let { mb ->
        val known = dev.sourovstore.moviehouse.data.MbRegistry.get(h.id)
        Card(
            id = h.id, type = h.type, title = h.title, poster = h.poster,
            year = known?.year, mbId = mb, mbPath = known?.detailPath,
        )
    }
    val tv = h.type == "tv"
    return Screen.Detail(
        type = h.type,
        id = h.id,
        mbCard = card,
        startSeason = if (tv) h.season else null,
        startEpisode = if (tv) h.episode else null,
    )
}
