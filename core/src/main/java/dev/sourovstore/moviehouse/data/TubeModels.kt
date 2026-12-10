package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — the shapes the innertube client hands to the screens.
 * =============================================================================
 * Plain data only, no parsing and no network here: [TubeClient] fills these
 * from YouTube's inner API (youtubei/v1) answers. Every field is nullable or
 * defaulted where YouTube sometimes leaves it out, so a renderer missing one
 * field never takes the whole feed down with it.
 */
data class TubeVideo(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String?,
    val thumbnailUrl: String?,
    val durationText: String?,
    val viewCountText: String?,
    val publishedText: String?,
    val isLive: Boolean = false,
    val isShort: Boolean = false,
)

data class TubeChannel(
    val channelId: String,
    val name: String,
    val thumbnailUrl: String?,
    val subscriberText: String?,
    val videoCountText: String?,
)

data class TubePlaylist(
    val playlistId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val videoCountText: String?,
)

/** One row of a feed: a video, a channel, or a playlist — nothing else yet. */
sealed interface TubeFeedItem {
    data class Video(val video: TubeVideo) : TubeFeedItem
    data class Channel(val channel: TubeChannel) : TubeFeedItem
    data class Playlist(val playlist: TubePlaylist) : TubeFeedItem
}

/** A page of a feed, with the token for the next page (null = no more pages). */
data class TubeFeed(
    val items: List<TubeFeedItem>,
    val continuation: String?,
    /**
     * True when this page came from the Explore-destination fallback
     * ([TubeClient.homeFeed]), not from FEwhat_to_watch — its token is a
     * browse continuation, so the next page is [TubeClient.channelMore],
     * not [TubeClient.homeFeed]. False on every other page.
     */
    val fallback: Boolean = false,
)

data class TubeSearchResult(
    val items: List<TubeFeedItem>,
    val continuation: String?,
)

/** One stream from the player answer: a plain URL the player can open as-is. */
data class TubeStream(
    val itag: Int,
    val mimeType: String,
    val qualityLabel: String?,
    val bitrate: Int,
    val width: Int,
    val height: Int,
    val url: String?,
    /**
     * Present when the URL arrives ciphered instead of plain
     * (signatureCipher). The player cannot open such a stream yet — the
     * decipher step lands only if the player client ever stops giving plain
     * URLs, which the ANDROID_VR identity is chosen to avoid.
     */
    val cipher: String?,
    val isAudioOnly: Boolean,
    /**
     * True when this stream came from the player answer's `formats` list: a
     * muxed file with picture AND sound together, so the player can open it
     * alone. An adaptive stream is picture-only (or sound-only) and needs its
     * partner merged in — the watch page does that only when no muxed stream
     * is playable, because a muxed file is the one that just plays.
     */
    val isMuxed: Boolean = false,
) {
    /** A stream the player can open as-is, with no deciphering step. */
    val playable: Boolean get() = !url.isNullOrBlank()
}

/** Everything the watch page needs to start playback of one video. */
data class TubePlayback(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String?,
    val lengthSeconds: Long,
    val viewCount: Long,
    val isLive: Boolean,
    val streams: List<TubeStream>,
    /** The video's own poster, from videoDetails — what the History row shows. */
    val thumbnailUrl: String? = null,
) {
    val videoStreams: List<TubeStream> get() = streams.filter { !it.isAudioOnly && it.playable }
    val audioStreams: List<TubeStream> get() = streams.filter { it.isAudioOnly && it.playable }
    /** Muxed (picture + sound) streams, best picture first — what the player opens alone. */
    val muxedStreams: List<TubeStream> get() = videoStreams.filter { it.isMuxed }
    val bestMuxed: TubeStream? get() = muxedStreams.maxByOrNull { it.height }
    /** Picture-only adaptive streams, best picture first — played merged with [bestAudio]. */
    val bestVideoOnly: TubeStream? get() = videoStreams.filter { !it.isMuxed }.maxByOrNull { it.height }
    val bestAudio: TubeStream? get() = audioStreams.maxByOrNull { it.bitrate }
}

/** The watch page's remainder: related videos, with the token for more. */
data class TubeWatchNext(
    val related: List<TubeVideo>,
    val continuation: String?,
)

/** A channel's header, its videos, and the token for the next page. */
data class TubeChannelPage(
    val channel: TubeChannel,
    val videos: List<TubeVideo>,
    val continuation: String?,
    /**
     * The Posts tab's own browse params, when the channel answer published
     * them (the tab's URL ends in /community or /posts — resolved from the
     * URL, never the title, which arrives in the request locale). The
     * community call uses these; without them it falls back to the usual
     * posts params. Null when the channel publishes no Posts tab at all.
     */
    val postsParams: String? = null,
)

/** A playlist's header, its videos, and the token for the next page. */
data class TubePlaylistPage(
    val playlist: TubePlaylist,
    val videos: List<TubeVideo>,
    val continuation: String?,
)

/**
 * One song on the Music tab: a video id (every YouTube Music song is a
 * video under the skin), its title, the artist, the album when the row
 * carries one, a square poster and the length. The row's second line is
 * free text from YouTube, so artist/album/duration are parsed out of it
 * defensively — a row missing one field still shows with the rest.
 *
 * [artistBrowseId] / [albumBrowseId] are the browse ids behind the artist
 * and album names (a UC… channel id, an MPREb_… album id) when the row
 * carries them — null when the row's runs have no navigation, so the names
 * are just text and open nothing.
 */
data class TubeSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationText: String?,
    val artistBrowseId: String? = null,
    val albumBrowseId: String? = null,
)

/** One shelf of the Music home: a title ("Quick picks", "New releases"…) and its songs. */
data class TubeMusicShelf(
    val title: String,
    val songs: List<TubeSong>,
)

/** The Music home: its shelves, with the token for more shelves (null = no more). */
data class TubeMusicHome(
    val shelves: List<TubeMusicShelf>,
    val continuation: String?,
)

/**
 * One album as a two-row card (an artist page's Albums shelf): the browse
 * id behind the card (MPREb_…), its title, the subtitle line
 * ("Album • 2024") and a square poster. The card opens the album page —
 * it is not a song, so it carries no video id.
 */
data class TubeMusicAlbumCard(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
)

/** An artist's page: the header, the top songs, the albums, and the token for more. */
data class TubeMusicArtistPage(
    val artist: TubeChannel,
    val songs: List<TubeSong>,
    val albums: List<TubeMusicAlbumCard>,
    val continuation: String?,
)

/**
 * An album's page: its title, the artist (name + browse id, so the header
 * opens the artist page), the subtitle line ("2024 • 12 songs"), the
 * poster, the songs in track order, and the token for more.
 */
data class TubeMusicAlbumPage(
    val browseId: String,
    val title: String,
    val artistName: String,
    val artistBrowseId: String?,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<TubeSong>,
    val continuation: String?,
)

/**
 * One tab of an Explore destination's answer (the News destination's
 * "Top stories" / "Sports" / "World" row): the title, the browse id and
 * params behind the tap — both come from the response, so a token rotation
 * cannot strand a tab — and whether YouTube marks it selected. A tab with
 * no browse id re-browses the destination itself with the tab's params.
 */
data class TubeExploreTab(
    val title: String,
    val browseId: String?,
    val params: String?,
    val selected: Boolean = false,
)

/**
 * One Explore destination's landing page: the title YouTube gives it
 * (null when it gives none — Sports carries a carousel header instead of
 * a page title, so the screen then uses the destination's own name), the
 * tabs the answer publishes, the flat rows of the selected tab, and the
 * token for the next page.
 */
data class TubeExplorePage(
    val title: String?,
    val tabs: List<TubeExploreTab>,
    val items: List<TubeFeedItem>,
    val continuation: String?,
)

/** One choice of a community poll: its text, its share of the votes when YouTube gives one, and its own count text when it gives that instead. */
data class TubePollChoice(
    val text: String,
    val voteRatio: Float?,
    val voteCountText: String?,
    /** The picture of an image poll's choice; null in a text poll. */
    val imageUrl: String?,
)

/**
 * What a community post carries besides its text: several photos (a
 * single-image post is a one-photo gallery, not a separate layout), a
 * poll (shown, never voted on — MH Tube signs into no YouTube account),
 * or a shared video / playlist, which opens its own screen. Null when the
 * attachment is a shape we do not show.
 */
sealed interface TubePostAttachment {
    data class Images(val urls: List<String>) : TubePostAttachment
    data class Poll(val choices: List<TubePollChoice>, val totalVotesText: String?) : TubePostAttachment
    data class SharedVideo(val video: TubeVideo) : TubePostAttachment
    data class SharedPlaylist(val playlist: TubePlaylist) : TubePostAttachment
}

/**
 * One community post: its id (the Ugkx… id behind a /post/ link), the
 * author, the text, the attachment, and the counts YouTube prints. The
 * like count is a display string only — there is no YouTube-side like to
 * make without an account. [commentEndpointParams] is the token the
 * comments call will need when the watch page's comments work lands; the
 * comments themselves are not parsed yet.
 */
data class TubeCommunityPost(
    val id: String,
    val authorName: String,
    val authorChannelId: String?,
    val authorAvatarUrl: String?,
    val text: String,
    val attachment: TubePostAttachment?,
    val likeCountText: String,
    val commentCountText: String,
    val commentEndpointParams: String?,
    val publishedTimeText: String,
)

/** A page of a channel's community posts, with the token for the next page (null = no more pages). */
data class TubeCommunityPage(
    val posts: List<TubeCommunityPost>,
    val continuation: String?,
)
