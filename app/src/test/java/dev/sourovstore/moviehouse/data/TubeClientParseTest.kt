package dev.sourovstore.moviehouse.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The innertube parse layer, checked against answers shaped like the live
 * API's. These are canned fragments in YouTube's own response shapes — not
 * live calls (this VM has no Android SDK and CI dispatch is out of bounds
 * for the build runs) — so they pin the walkers: a renderer YouTube adds
 * tomorrow must be skipped, never take the feed down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeClientParseTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun obj(raw: String) = json.parseToJsonElement(raw).jsonObject

    @Test
    fun `home feed parses video rows, live badges and the continuation token`() {
        val feed = TubeClient.parseHome(obj(HOME_JSON))
        assertEquals(2, feed?.items?.size)
        val first = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("abc123", first.videoId)
        assertEquals("First video", first.title)
        assertEquals("Some Channel", first.channelName)
        assertEquals("UCxxxx", first.channelId)
        // Thumbnails arrive smallest-first; the largest URL wins.
        assertEquals("https://i.ytimg.com/vi/abc123/mqdefault.jpg", first.thumbnailUrl)
        assertEquals("12:34", first.durationText)
        assertEquals("1.2M views", first.viewCountText)
        assertEquals("2 days ago", first.publishedText)
        assertFalse(first.isLive)
        // The channel avatar beside the title: largest thumbnail wins.
        assertEquals("https://yt3.example/avatar-large.jpg", first.channelAvatarUrl)

        val live = (feed?.items?.get(1) as TubeFeedItem.Video).video
        assertTrue(live.isLive)
        assertNull(live.durationText)
        // A row with no avatar renderer carries none — the row draws the initial.
        assertNull(live.channelAvatarUrl)
        assertEquals("CONT_TOKEN_1", feed?.continuation)
    }

    @Test
    fun `home feed parses a Shorts shelf of reel items`() {
        val feed = TubeClient.parseHome(obj(HOME_SHORTS_JSON))
        assertEquals(3, feed?.items?.size)
        val first = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("sh1", first.videoId)
        assertEquals("Short one", first.title)
        assertEquals("500K views", first.viewCountText)
        assertTrue(first.isShort)
        assertFalse(first.isLive)
        val second = (feed?.items?.get(1) as TubeFeedItem.Video).video
        assertEquals("sh2", second.videoId)
        assertTrue(second.isShort)
        val plain = (feed?.items?.get(2) as TubeFeedItem.Video).video
        assertEquals("abc123", plain.videoId)
        assertFalse(plain.isShort)
        assertEquals("SHORTS_TOKEN", feed?.continuation)
    }

    @Test
    fun `shorts lockup view model parses from its overlay`() {
        val feed = TubeClient.parseHome(obj(HOME_LOCKUP_JSON))
        assertEquals(1, feed?.items?.size)
        val short = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("sh9", short.videoId)
        assertEquals("Lockup short", short.title)
        assertEquals("2.1M views", short.viewCountText)
        assertEquals("https://i.ytimg.com/vi/sh9/oar2.jpg", short.thumbnailUrl)
        assertTrue(short.isShort)
    }

    @Test
    fun `video lockup view model parses with its channel avatar`() {
        val feed = TubeClient.parseHome(obj(HOME_VIDEO_LOCKUP_JSON))
        // Video + live video + playlist + channel stand; the unknown
        // kind between them is skipped, never fatal.
        assertEquals(4, feed?.items?.size)
        val first = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("lk1", first.videoId)
        assertEquals("Lockup video", first.title)
        assertEquals("Lockup Channel", first.channelName)
        // The channel id stands behind the avatar's tap, not the byline.
        assertEquals("UClockup", first.channelId)
        assertEquals("https://yt3.example/lockup-avatar.jpg", first.channelAvatarUrl)
        // Poster sources arrive smallest-first; the largest wins.
        assertEquals("https://i.ytimg.com/vi/lk1/mqdefault.jpg", first.thumbnailUrl)
        assertEquals("21:51", first.durationText)
        assertEquals("342K", first.viewCountText)
        assertEquals("18h ago", first.publishedText)
        assertFalse(first.isLive)
        assertFalse(first.isShort)

        val live = (feed?.items?.get(1) as TubeFeedItem.Video).video
        assertTrue(live.isLive)
        // A live row's badge is not a length and its age part is not a
        // published time.
        assertNull(live.durationText)
        assertNull(live.publishedText)
        assertEquals("1.2K watching", live.viewCountText)

        val playlist = (feed?.items?.get(2) as TubeFeedItem.Playlist).playlist
        assertEquals("PLlockup", playlist.playlistId)
        assertEquals("12 videos", playlist.videoCountText)
        // A Mix lockup: the poster stands under the collection
        // thumbnail, YouTube's own "Mix" badge on it, the artists as
        // the byline, and the "View full playlist" link left out of
        // the details the card prints.
        assertEquals("https://x/pl.jpg", playlist.thumbnailUrl)
        assertEquals("Mix", playlist.badgeText)
        assertEquals("Mix", tubePlaylistBadgeText(playlist))
        // The feed card badge prints the Mix word; the count line
        // is the count YouTube itself sent in the details.
        assertEquals("Mix", tubePlaylistThumbnailBadgeText(playlist))
        assertEquals("12 videos", tubePlaylistCountText(playlist))
        assertEquals("Lockup Channel", playlist.channelName)
        assertEquals("12 videos", playlist.detailsText)

        val channel = (feed?.items?.get(3) as TubeFeedItem.Channel).channel
        assertEquals("UCchanlockup", channel.channelId)
        assertEquals("10K subscribers", channel.subscriberText)
    }

    @Test
    fun `reel chain parses entries, drops ads and reads the bare token`() {
        val page = TubeClient.parseShortsSequence(obj(REEL_CHAIN_JSON))
        // Two real shorts; the ad creative between them is dropped here,
        // where it can still be told apart.
        assertEquals(listOf("rc1", "rc2"), page.shorts.map { it.videoId })
        val first = page.shorts[0]
        assertTrue(first.isShort)
        assertFalse(first.isLive)
        // A chain entry carries a poster and nothing else: title and
        // channel stay empty for the player call to fill in.
        assertEquals("", first.title)
        assertEquals("", first.channelName)
        assertNull(first.channelId)
        assertEquals("https://i.ytimg.com/vi/rc1/oar2.jpg", first.thumbnailUrl)
        assertEquals("REEL_TOKEN_1", page.continuation)
    }

    @Test
    fun `reel chain reads the wrapped token and skips repeats and id-less entries`() {
        val page = TubeClient.parseShortsSequence(obj(REEL_CHAIN_WRAPPED_JSON))
        assertEquals(listOf("rc3"), page.shorts.map { it.videoId })
        assertEquals("REEL_TOKEN_2", page.continuation)
        // No entries and no token is the chain really ending.
        val end = TubeClient.parseShortsSequence(obj("{}"))
        assertTrue(end.shorts.isEmpty())
        assertNull(end.continuation)
    }

    @Test
    fun `search parses a video, a channel and a playlist`() {
        val result = TubeClient.parseSearch(obj(SEARCH_JSON))
        assertEquals(3, result?.items?.size)
        val video = (result?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("s1", video.videoId)
        val channel = (result?.items?.get(1) as TubeFeedItem.Channel).channel
        assertEquals("UCch", channel.channelId)
        assertEquals("A Channel", channel.name)
        assertEquals("10K subscribers", channel.subscriberText)
        val playlist = (result?.items?.get(2) as TubeFeedItem.Playlist).playlist
        assertEquals("PLzz", playlist.playlistId)
        assertEquals("12 videos", playlist.videoCountText)
        assertNull(result?.continuation)
        assertNull(result?.correction)
    }

    @Test
    fun `search reads the spelling correction both ways`() {
        fun page(renderer: String) = obj(
            """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":
            {"sectionListRenderer":{"contents":[{"itemSectionRenderer":
            {"contents":[$renderer]}}]}}}}}""",
        )
        val showing = TubeClient.parseSearch(
            page(
                """{"showingResultsForRenderer":{
                "correctedQuery":{"runs":[{"text":"movie "},
                {"text":"house","italics":true}]},
                "correctedQueryEndpoint":{"searchEndpoint":{"query":"movie house"}},
                "originalQueryEndpoint":{"searchEndpoint":{"query":"movi hous"}}}}""",
            ),
        )?.correction
        assertEquals(TubeSearchCorrection.Kind.SHOWING, showing?.kind)
        assertEquals("movie house", showing?.correctedQuery)
        assertEquals("movi hous", showing?.originalQuery)
        assertEquals(listOf(false, true), showing?.runs?.map { it.changed })

        val mean = TubeClient.parseSearch(
            page(
                """{"didYouMeanRenderer":{
                "correctedQuery":{"runs":[{"text":"movie house","italics":"true"}]},
                "correctedQueryEndpoint":{"searchEndpoint":{"query":"movie house"}}}}""",
            ),
        )?.correction
        assertEquals(TubeSearchCorrection.Kind.DID_YOU_MEAN, mean?.kind)
        assertEquals("movie house", mean?.correctedQuery)
        assertNull(mean?.originalQuery)
        assertEquals(listOf(true), mean?.runs?.map { it.changed })
    }

    @Test
    fun `search folds the latest strip into the channel and keeps other strips`() {
        fun video(id: String) =
            """{"videoRenderer":{"videoId":"$id","title":{"simpleText":"V $id"}}}"""
        val page = obj(
            """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":
            {"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
            {"channelRenderer":{"channelId":"UChero","title":{"simpleText":"Hero"},
             "subscriberCountText":{"simpleText":"@hero"},
             "videoCountText":{"simpleText":"1M subscribers"},
             "ownerBadges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED"}}]}},
            {"shelfRenderer":{"title":{"simpleText":"Latest from Hero"},
             "content":{"horizontalListRenderer":{"items":[${video("l1")},${video("l2")}]}}}},
            {"shelfRenderer":{"title":{"simpleText":"More uploads"},
             "content":{"verticalListRenderer":{"collapsedItemCount":"2",
             "items":[${video("m1")},${video("m2")},${video("m3")}]}}}},
            {"reelShelfRenderer":{"title":{"simpleText":"Shorts"},
             "items":[{"reelItemRenderer":{"videoId":"sh1",
             "headline":{"simpleText":"A short"}}}]}},
            {"shelfRenderer":{"title":{"simpleText":"Posts"},
             "content":{"horizontalListRenderer":{"items":[
             {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
             "postId":"Ugkx1","authorText":{"runs":[{"text":"Hero"}]},
             "contentText":{"runs":[{"text":"Hello"}]},
             "publishedTimeText":{"simpleText":"2 days ago"}}}}}]}}}}
            ]}}]}}}}}""",
        )
        val items = TubeClient.parseSearch(page)?.items.orEmpty()
        assertEquals(4, items.size)
        val hero = items[0] as TubeFeedItem.Channel
        assertEquals("@hero", hero.channel.handle)
        assertEquals("1M subscribers", hero.channel.subscriberText)
        assertNull(hero.channel.videoCountText)
        assertTrue(hero.channel.isVerified)
        assertEquals("Latest from Hero", hero.latestTitle)
        assertEquals(listOf("l1", "l2"), hero.latestVideos.map { it.videoId })
        val uploads = items[1] as TubeFeedItem.Shelf
        assertEquals(TubeShelfKind.VIDEOS, uploads.kind)
        assertEquals(2, uploads.collapsedItemCount)
        assertEquals(3, uploads.videos.size)
        val shorts = items[2] as TubeFeedItem.Shelf
        assertEquals(TubeShelfKind.SHORTS, shorts.kind)
        assertEquals("sh1", shorts.videos.single().videoId)
        val posts = items[3] as TubeFeedItem.Shelf
        assertEquals(TubeShelfKind.POSTS, posts.kind)
        assertEquals("Ugkx1", posts.posts.single().id)
        assertEquals("Hello", posts.posts.single().text)
        // Every strip key is its own, even under one shared title.
        assertEquals(3, items.filterIsInstance<TubeFeedItem.Shelf>()
            .map { it.id }.toSet().size)
    }

    @Test
    fun `player parses formats, adaptive formats and ciphered streams`() {
        val playback = TubeClient.parsePlayer(obj(PLAYER_JSON))
        assertEquals("abc123", playback?.videoId)
        assertEquals("First video", playback?.title)
        assertEquals(754L, playback?.lengthSeconds)
        // The poster's thumbnails arrive smallest-first; the largest wins.
        assertEquals("https://i.ytimg.com/vi/abc123/hqdefault.jpg", playback?.thumbnailUrl)
        assertEquals(4, playback?.streams?.size)
        // Only the plain-URL streams are openable as-is.
        assertEquals(2, playback?.videoStreams?.size)
        assertEquals(1, playback?.audioStreams?.size)
        val ciphered = playback?.streams?.first { it.itag == 136 }
        assertFalse(ciphered?.playable ?: true)
        assertEquals("720p", ciphered?.qualityLabel)
        assertTrue(ciphered?.cipher?.startsWith("s=") == true)
        // Only the `formats` entry is muxed (picture + sound together); the
        // adaptive entries are picture-only or sound-only.
        assertTrue(playback?.streams?.first { it.itag == 18 }?.isMuxed == true)
        assertFalse(playback?.streams?.first { it.itag == 137 }?.isMuxed == true)
        assertEquals(18, playback?.bestMuxed?.itag)
        assertEquals(137, playback?.bestVideoOnly?.itag)
        assertEquals(140, playback?.bestAudio?.itag)
        // Caption tracks: the named one and the auto-generated one; the
        // address-less and language-less rows are skipped, not fatal.
        assertEquals(2, playback?.captions?.size)
        val english = playback?.captions?.first { !it.isAutoGenerated }
        assertEquals("en", english?.languageCode)
        assertEquals("English", english?.label)
        // The timed-text address is asked for WebVTT, never doubled.
        assertEquals("https://example.com/timedtext?lang=en&fmt=vtt", english?.vttUrl())
        val auto = playback?.captions?.first { it.isAutoGenerated }
        assertEquals("English (auto-generated)", auto?.label)
        assertEquals("https://example.com/timedtext?fmt=vtt&lang=en", auto?.vttUrl())
    }

    @Test
    fun `player keeps the SABR session a web answer carries`() {
        val playback = TubeClient.parsePlayer(obj(PLAYER_SABR_JSON))
        assertEquals("https://example.com/sabr", playback?.sabrStreamingUrl)
        assertEquals("dXN0cmVhbWVy", playback?.ustreamerConfig)
        val video = playback?.streams?.first { it.itag == 248 }
        assertEquals(1700000000000000L, video?.lastModified)
        assertEquals(754000L, video?.approxDurationMs)
        val audio = playback?.streams?.first { it.itag == 251 }
        assertEquals("eHRhZ3M=", audio?.xtags)
        // No token bound yet: parse alone is not a session.
        assertFalse(playback?.hasSabrSession ?: true)
        assertTrue(
            playback?.copy(
                sabrPoToken = "token",
                sabrVisitorData = "visitor",
            )?.hasSabrSession == true,
        )
        // An ordinary upload carries no SABR endpoint.
        val upload = TubeClient.parsePlayer(obj(PLAYER_JSON))
        assertNull(upload?.sabrStreamingUrl)
        assertNull(upload?.ustreamerConfig)
    }

    @Test
    fun `player parses the live manifest and live-now truth`() {
        val live = TubeClient.parsePlayer(obj(PLAYER_LIVE_JSON))
        assertTrue(live?.isLive == true)
        assertTrue(live?.isLiveNow == true)
        assertEquals("https://example.com/live.m3u8", live?.hlsManifestUrl)
        // A finished stream: live content, but not live now and no
        // manifest — its recording plays its files like any upload.
        val finished = TubeClient.parsePlayer(obj(PLAYER_FINISHED_LIVE_JSON))
        assertTrue(finished?.isLive == true)
        assertFalse(finished?.isLiveNow == true)
        assertNull(finished?.hlsManifestUrl)
        assertEquals(18, finished?.bestMuxed?.itag)
        // Live now by the broadcast details alone, manifest absent:
        // the player call asks IOS for the manifest in this shape.
        val noManifest = TubeClient.parsePlayer(obj(PLAYER_LIVE_NO_MANIFEST_JSON))
        assertTrue(noManifest?.isLiveNow == true)
        assertNull(noManifest?.hlsManifestUrl)
        // An ordinary upload is none of these.
        val upload = TubeClient.parsePlayer(obj(PLAYER_JSON))
        assertFalse(upload?.isLiveNow == true)
        assertNull(upload?.hlsManifestUrl)
    }

    @Test
    fun `player answers that cannot play come back null`() {
        val playback = TubeClient.parsePlayer(obj(PLAYER_ERROR_JSON))
        assertNull(playback)
    }

    @Test
    fun `watch next parses related videos and the continuation token`() {
        val next = TubeClient.parseNext(obj(NEXT_JSON))
        assertEquals(1, next?.related?.size)
        assertEquals("rel1", next?.related?.get(0)?.videoId)
        assertEquals("NEXT_TOKEN", next?.continuation)
    }

    @Test
    fun `watch next keeps playlists and the Shorts shelf as collections in place`() {
        val next = TubeClient.parseNext(obj(NEXT_COLLECTIONS_JSON))
        // Only plain videos stand in the related list autoplay walks.
        assertEquals(listOf("rel1", "rel2"), next?.related?.map { it.videoId })
        val collections = next?.collections.orEmpty()
        assertEquals(2, collections.size)
        val playlist = collections[0] as TubeRelatedCollection.PlaylistCard
        assertEquals(1, playlist.position)
        assertEquals("PLmix1", playlist.playlist.playlistId)
        // The older playlist shape sends a bare count; the badge words
        // it as a count, as Flow's known-count fallback does.
        assertEquals("25 videos", tubePlaylistBadgeText(playlist.playlist))
        // The feed card prints the bare count on the cover and the
        // worded count as its metadata line.
        assertEquals("25", tubePlaylistThumbnailBadgeText(playlist.playlist))
        assertEquals("25 videos", tubePlaylistCountText(playlist.playlist))
        val shelf = collections[1] as TubeRelatedCollection.ShortsShelf
        assertEquals(1, shelf.position)
        assertEquals(listOf("short1"), shelf.shorts.map { it.videoId })
    }

    @Test
    fun `watch next parses the like count, comment count and comments token`() {
        val next = TubeClient.parseNext(obj(NEXT_ENGAGEMENT_JSON))
        assertEquals(1, next?.related?.size)
        // The related token pages related videos; the comments token is
        // read only from the comments section, never from that column.
        assertEquals("NEXT_TOKEN", next?.continuation)
        assertEquals("1.2K", next?.likeCountText)
        assertEquals("1,234", next?.commentCountText)
        assertEquals("COMMENTS_TOKEN", next?.commentsContinuation)
    }

    @Test
    fun `watch next reads the older like button shape too`() {
        val next = TubeClient.parseNext(obj(NEXT_LIKE_RENDERER_JSON))
        assertEquals("345", next?.likeCountText)
        // No comments section in this answer: no token is invented.
        assertNull(next?.commentsContinuation)
    }

    @Test
    fun `watch next parses the live chat seed and replay flag`() {
        val next = TubeClient.parseNext(obj(NEXT_LIVE_CHAT_JSON))
        assertEquals("CHAT_SEED", next?.liveChatContinuation)
        assertTrue(next?.liveChatIsReplay == true)
        // An ordinary answer carries no seed, and none is invented.
        val plain = TubeClient.parseNext(obj(NEXT_JSON))
        assertNull(plain?.liveChatContinuation)
        assertFalse(plain?.liveChatIsReplay == true)
    }

    @Test
    fun `watch next parses the attributed description and its video span`() {
        val next = TubeClient.parseNext(obj(NEXT_ATTRIBUTED_JSON), "own1")
        val rich = next?.descriptionAttributed
        assertEquals(
            "Intro\n\u2022 Other title\u2026\nAfter",
            rich?.body,
        )
        val span = rich?.spans?.single()
        assertEquals("other1", span?.videoId)
        assertEquals(42L, span?.videoStartSeconds)
        // An answer without an attributed body invents none.
        assertNull(
            TubeClient.parseNext(obj(NEXT_JSON))?.descriptionAttributed,
        )
    }

    @Test
    fun `live chat parses text, paid and membership lines and the next token`() {
        val page = TubeClient.parseLiveChat(obj(LIVE_CHAT_JSON))
        // Three lines in the fixture; the placeholder is skipped.
        assertEquals(3, page.messages.size)
        val first = page.messages[0]
        assertEquals("m1", first.messageId)
        assertEquals("@fan", first.authorName)
        assertEquals("UCfan", first.authorChannelId)
        assertEquals("https://x/f64.jpg", first.authorAvatarUrl)
        // The emoji run stands as its shortcut text.
        assertEquals("Great stream :smile:", first.text)
        assertEquals("12:01 PM", first.timestampText)
        assertEquals(TubeChatKind.TEXT, first.kind)
        assertEquals("Moderator", first.badgeText)
        assertNull(first.offsetMs)
        val paid = page.messages[1]
        assertEquals(TubeChatKind.PAID, paid.kind)
        assertEquals("$5.00", paid.amountText)
        assertEquals("Keep it up", paid.text)
        val member = page.messages[2]
        assertEquals(TubeChatKind.MEMBERSHIP, member.kind)
        assertEquals("Welcome to Member", member.text)
        assertEquals("CHAT_PAGE_2", page.continuation)
        assertEquals(4000L, page.timeoutMs)
        assertNull(page.seekContinuation)
    }

    @Test
    fun `chat replay parses offsets, its token and the seek token`() {
        val page = TubeClient.parseLiveChat(obj(CHAT_REPLAY_JSON))
        assertEquals(2, page.messages.size)
        assertEquals(61000L, page.messages[0].offsetMs)
        assertEquals("First replay line", page.messages[0].text)
        assertEquals(125000L, page.messages[1].offsetMs)
        assertEquals("REPLAY_PAGE_2", page.continuation)
        assertEquals("SEEK_TOKEN", page.seekContinuation)
        // An answer with no chat continuation is an ended chat,
        // not an error and not a page to ask again from.
        val ended = TubeClient.parseLiveChat(obj("{}"))
        assertTrue(ended.messages.isEmpty())
        assertNull(ended.continuation)
    }

    @Test
    fun `comments parse threads, skip the broken one, and keep replies apart`() {
        val page = TubeClient.parseComments(obj(COMMENTS_JSON))
        // Two threads in the fixture; the one without text is skipped.
        assertEquals(1, page.comments.size)
        val first = page.comments[0]
        assertEquals("c1", first.commentId)
        assertEquals("@viewer", first.authorName)
        assertEquals("UCviewer", first.authorChannelId)
        // Thumbnails arrive smallest-first; the largest avatar URL wins.
        assertEquals("https://x/c88.jpg", first.authorAvatarUrl)
        assertEquals("Great video!", first.text)
        assertEquals("2 days ago", first.publishedText)
        assertEquals("56", first.likeCountText)
        assertEquals("12 replies", first.replyCountText)
        assertTrue(first.isPinned)
        assertEquals("REPLIES_TOKEN", first.repliesContinuation)
        // The page token is the list's own continuation item, not the
        // replies token nested inside the thread.
        assertEquals("COMMENTS_PAGE_2", page.continuation)
        assertEquals("1,234", page.countText)
        // The header's sort menu: Top, then Newest, matched by position.
        assertEquals(2, page.sortOptions.size)
        assertEquals("Top", page.sortOptions[0].title)
        assertEquals("SORT_TOP", page.sortOptions[0].token)
        assertTrue(page.sortOptions[0].selected)
        assertEquals("Newest", page.sortOptions[1].title)
        assertEquals("SORT_NEWEST", page.sortOptions[1].token)
        assertFalse(page.sortOptions[1].selected)
    }

    @Test
    fun `timed comments parse the sync entity order and times`() {
        val timed = TubeClient.parseTimedComments(obj(TIMED_COMMENTS_JSON))
        // Playback order from the sync entity; the welcome entry is
        // not a comment and is skipped.
        assertEquals(2, timed.size)
        assertEquals("tc1", timed[0].commentId)
        assertEquals(65_000L, timed[0].timedAtMs)
        assertEquals("At the drop", timed[0].text)
        assertEquals("tc2", timed[1].commentId)
        assertEquals(125_000L, timed[1].timedAtMs)
        assertTrue(TubeClient.parseTimedComments(obj("{}")).isEmpty())
    }

    @Test
    fun `comments join the entity payload shape by key`() {
        val page = TubeClient.parseComments(obj(COMMENTS_ENTITY_JSON))
        assertEquals(1, page.comments.size)
        val first = page.comments[0]
        assertEquals("ec1", first.commentId)
        assertEquals("@entity", first.authorName)
        assertEquals("UCent", first.authorChannelId)
        assertEquals("https://x/e.jpg", first.authorAvatarUrl)
        assertEquals("Entity comment", first.text)
        assertEquals("3 days ago", first.publishedText)
        assertEquals("42", first.likeCountText)
        assertEquals("5 replies", first.replyCountText)
        assertFalse(first.isPinned)
        assertNull(page.continuation)
    }

    @Test
    fun `comment replies parse as threads one level down with their own page token`() {
        // The replies answer is the comments shape again: threads in
        // the continuation items, then the list's own next-page token.
        val page = TubeClient.parseComments(obj(COMMENT_REPLIES_JSON))
        assertEquals(2, page.comments.size)
        assertEquals("r1", page.comments[0].commentId)
        assertEquals("@first", page.comments[0].authorName)
        assertEquals("First reply", page.comments[0].text)
        assertEquals("7", page.comments[0].likeCountText)
        assertEquals("r2", page.comments[1].commentId)
        assertEquals("Second reply", page.comments[1].text)
        // A reply carries no replies token of its own here.
        assertNull(page.comments[0].repliesContinuation)
        assertEquals("REPLIES_PAGE_2", page.continuation)
        assertNull(page.countText)
    }

    @Test
    fun `channel parses header, videos and the continuation token`() {
        val page = TubeClient.parseChannel(obj(CHANNEL_JSON))
        assertEquals("UCch1", page?.channel?.channelId)
        assertEquals("A Channel", page?.channel?.name)
        // Thumbnails arrive smallest-first; the largest avatar URL wins.
        assertEquals("https://x/a176.jpg", page?.channel?.thumbnailUrl)
        assertEquals("10K subscribers", page?.channel?.subscriberText)
        assertNull(page?.channel?.videoCountText)
        assertEquals(2, page?.videos?.size)
        val first = page?.videos?.get(0)
        assertEquals("cv1", first?.videoId)
        assertEquals("Channel video one", first?.title)
        assertEquals("8:15", first?.durationText)
        assertEquals("100K views", first?.viewCountText)
        assertEquals("1 week ago", first?.publishedText)
        assertEquals("CH_TOKEN", page?.continuation)
        // The second tab is the Posts tab: its URL ends in /community,
        // so its params are the ones the community call uses.
        assertEquals("TAB_POSTS_PARAMS", page?.postsParams)
        // The third tab is the Shorts tab: its URL ends in /shorts, so
        // the channel earns a Shorts tab with those params.
        assertEquals("TAB_SHORTS_PARAMS", page?.shortsParams)
    }

    @Test
    fun `channel shorts reads the shorts tab grid, not the videos tab`() {
        val feed = TubeClient.parseChannelShorts(obj(CHANNEL_SHORTS_JSON))
        assertEquals(1, feed?.items?.size)
        val first = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("csh1", first.videoId)
        assertEquals("Channel short one", first.title)
        assertEquals("3.4M views", first.viewCountText)
        assertEquals(true, first.isShort)
        assertEquals("CSH_TOKEN", feed?.continuation)
        // No tabs at all is a failed call, not an empty grid.
        assertNull(TubeClient.parseChannelShorts(obj("{\"contents\":{}}")))
    }

    @Test
    fun `channel search reads the selected search tab, not the videos tab`() {
        val feed = TubeClient.parseChannelSearch(obj(CHANNEL_SEARCH_JSON))
        // The Videos tab stands first with its own video; only the
        // selected Search tab's rows are the answer.
        assertEquals(2, feed?.items?.size)
        val first = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("cs1", first.videoId)
        assertEquals("Cooking rice properly", first.title)
        val playlist = (feed?.items?.get(1) as TubeFeedItem.Playlist).playlist
        assertEquals("PLrice", playlist.playlistId)
        assertEquals("CS_TOKEN", feed?.continuation)
    }

    @Test
    fun `channel search with no rows is an empty feed, and no tabs is null`() {
        val empty = TubeClient.parseChannelSearch(obj(CHANNEL_SEARCH_EMPTY_JSON))
        assertEquals(0, empty?.items?.size)
        assertNull(empty?.continuation)
        assertNull(TubeClient.parseChannelSearch(obj("{\"contents\":{}}")))
    }

    @Test
    fun `channel search continuation reads the append action shape`() {
        val feed = TubeClient.parseChannelSearch(obj(CHANNEL_SEARCH_MORE_JSON))
        assertEquals(1, feed?.items?.size)
        assertEquals("cs2", (feed?.items?.get(0) as TubeFeedItem.Video).video.videoId)
        assertEquals("CS_TOKEN_2", feed?.continuation)
        // The same shape pages any browse list, so channelMore's parser
        // reads it too.
        assertEquals("CS_TOKEN_2", TubeClient.parseBrowseContinuation(obj(CHANNEL_SEARCH_MORE_JSON))?.continuation)
    }

    @Test
    fun `community posts parse an image post, a poll post and a shared video with the continuation token`() {
        val page = TubeClient.parseCommunityPosts(obj(COMMUNITY_JSON), "Fallback Channel", "https://x/fallback.jpg")
        // Four threads in the fixture; the one without a post id is skipped.
        assertEquals(3, page.posts.size)

        val images = page.posts[0]
        assertEquals("Ugkxpost1", images.id)
        assertEquals("A Channel", images.authorName)
        assertEquals("UCch1", images.authorChannelId)
        // Thumbnails arrive smallest-first; the largest avatar URL wins.
        assertEquals("https://x/a88.jpg", images.authorAvatarUrl)
        assertEquals("Hello community!", images.text)
        val photos = images.attachment as TubePostAttachment.Images
        assertEquals(listOf("https://x/p1.jpg", "https://x/p2.jpg"), photos.urls)
        assertEquals("1.2K", images.likeCountText)
        assertEquals("45 comments", images.commentCountText)
        assertEquals("COMMENT_PARAMS_1", images.commentEndpointParams)
        assertEquals("2 days ago", images.publishedTimeText)

        val poll = page.posts[1]
        // No author thumbnail on this post: the channel's avatar stands in.
        assertEquals("https://x/fallback.jpg", poll.authorAvatarUrl)
        val pollAtt = poll.attachment as TubePostAttachment.Poll
        assertEquals(2, pollAtt.choices.size)
        assertEquals("Option A", pollAtt.choices[0].text)
        assertEquals(0.6f, pollAtt.choices[0].voteRatio)
        assertEquals("120 votes", pollAtt.choices[0].voteCountText)
        assertEquals("40%", pollAtt.choices[1].voteCountText)
        assertEquals("200 votes", pollAtt.totalVotesText)
        // The reply button's token sits behind the sign-in endpoint here.
        assertEquals("COMMENT_PARAMS_2", poll.commentEndpointParams)

        val shared = page.posts[2]
        val video = (shared.attachment as TubePostAttachment.SharedVideo).video
        assertEquals("sv1", video.videoId)
        assertEquals("Shared video", video.title)
        // No reply button on this post: no comment count, no token.
        assertEquals("", shared.commentCountText)
        assertNull(shared.commentEndpointParams)

        assertEquals("POSTS_TOKEN", page.continuation)
    }

    @Test
    fun `single post page parses the one post and no continuation token`() {
        val page = TubeClient.parseCommunityPosts(obj(POST_JSON), "", null)
        assertEquals(1, page.posts.size)
        val post = page.posts[0]
        assertEquals("Ugkxonly1", post.id)
        assertEquals("Solo Channel", post.authorName)
        assertEquals("Just this post", post.text)
        assertNull(post.attachment)
        assertNull(post.authorAvatarUrl)
        assertNull(page.continuation)
    }

    @Test
    fun `browse continuation parses the next page of a grid`() {
        val feed = TubeClient.parseBrowseContinuation(obj(CHANNEL_CONT_JSON))
        assertEquals(1, feed?.items?.size)
        val video = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("cv3", video.videoId)
        assertEquals("Channel video three", video.title)
        assertEquals("CH_TOKEN_2", feed?.continuation)
    }

    @Test
    fun `playlist parses header, videos and the continuation token`() {
        val page = TubeClient.parsePlaylist(obj(PLAYLIST_JSON), "PLzz")
        assertEquals("PLzz", page?.playlist?.playlistId)
        assertEquals("A Playlist", page?.playlist?.title)
        assertEquals("A Channel", page?.playlist?.channelName)
        assertEquals("12 videos", page?.playlist?.videoCountText)
        // The header carries no thumbnail of its own: the cover is the
        // first video's thumbnail.
        assertEquals("https://i.ytimg.com/vi/pv1/hqdefault.jpg", page?.playlist?.thumbnailUrl)
        assertEquals(2, page?.videos?.size)
        val first = page?.videos?.get(0)
        assertEquals("pv1", first?.videoId)
        assertEquals("Playlist video one", first?.title)
        assertEquals("4:30", first?.durationText)
        assertEquals("50K views", first?.viewCountText)
        assertEquals("3 months ago", first?.publishedText)
        assertEquals("PL_TOKEN", page?.continuation)
    }

    @Test
    fun `playlist continuation parses the next page of a playlist`() {
        val feed = TubeClient.parseBrowseContinuation(obj(PLAYLIST_CONT_JSON))
        assertEquals(1, feed?.items?.size)
        val video = (feed?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("pv3", video.videoId)
        assertEquals("Playlist video three", video.title)
        assertEquals("PL_TOKEN_2", feed?.continuation)
    }

    @Test
    fun `music home parses carousel and list shelves with songs`() {
        val home = TubeClient.parseMusicHome(obj(MUSIC_HOME_JSON), selfBrowseId = "FEmusic_home")
        assertEquals(2, home?.shelves?.size)
        val quick = home?.shelves?.get(0)
        // The shelf's see-all door rides on the shelf: the header More
        // button's endpoint, labelled with the shelf's own title.
        assertEquals("Quick picks", quick?.seeAll?.title)
        assertEquals("FEmusic_home", quick?.seeAll?.browseId)
        assertEquals("QUICK_PARAMS", quick?.seeAll?.params)
        assertEquals("Quick picks", quick?.title)
        assertEquals(3, quick?.songs?.size)
        val first = quick?.songs?.get(0)
        assertEquals("song1", first?.videoId)
        assertEquals("Song One", first?.title)
        assertEquals("Artist A", first?.artist)
        assertEquals("Album X", first?.album)
        assertEquals("3:45", first?.durationText)
        // The browse ids behind the names: the artist's channel, the album.
        // The watch endpoint's music config: an album track is a song.
        assertEquals(false, first?.isVideo)
        assertEquals("UCartistA", first?.artistBrowseId)
        assertEquals("MPREb_albumX", first?.albumBrowseId)
        // Thumbnails arrive smallest-first; the largest URL wins.
        assertEquals("https://i.ytimg.com/vi/song1/hqdefault.jpg", first?.thumbnailUrl)
        val second = quick?.songs?.get(1)
        assertEquals("song2", second?.videoId)
        assertEquals("Artist B", second?.artist)
        assertNull(second?.album)
        assertEquals("4:02", second?.durationText)
        // Runs with no navigation leave the browse ids null — plain text.
        assertNull(second?.artistBrowseId)
        assertNull(second?.albumBrowseId)
        // The two-row card: title, artist and length from its subtitle.
        val card = quick?.songs?.get(2)
        assertEquals("song3", card?.videoId)
        assertEquals("Card Song", card?.title)
        assertEquals("Artist C", card?.artist)
        assertNull(card?.album)
        assertEquals("2:30", card?.durationText)
        // An official music video row says so in its music config.
        assertEquals(true, card?.isVideo)
        val releases = home?.shelves?.get(1)
        assertEquals("New releases", releases?.title)
        // Its only door points back at this same page with no params:
        // no door stands, rather than one reopening the home.
        assertNull(releases?.seeAll)
        assertEquals(1, releases?.songs?.size)
        assertEquals("song4", releases?.songs?.get(0)?.videoId)
        assertEquals("MUSIC_TOKEN", home?.continuation)
    }

    @Test
    fun `music home keeps a shelf of albums playlists and artists alone`() {
        val home = TubeClient.parseMusicHome(obj(MUSIC_COLLECTIONS_JSON))
        assertEquals(1, home?.shelves?.size)
        val shelf = home?.shelves?.get(0)
        assertEquals("New releases", shelf?.title)
        assertEquals(0, shelf?.songs?.size)
        assertEquals(1, shelf?.albums?.size)
        assertEquals("MPREb_rel1", shelf?.albums?.get(0)?.browseId)
        assertEquals(1, shelf?.playlists?.size)
        assertEquals("PLmix1", shelf?.playlists?.get(0)?.playlistId)
        assertEquals(1, shelf?.artists?.size)
        assertEquals("UCstar1", shelf?.artists?.get(0)?.channelId)
    }

    @Test
    fun `music home skips a song without an id, not fatal`() {
        val home = TubeClient.parseMusicHome(obj(MUSIC_BROKEN_JSON))
        assertEquals(1, home?.shelves?.size)
        assertEquals(1, home?.shelves?.get(0)?.songs?.size)
        assertEquals("good9", home?.shelves?.get(0)?.songs?.get(0)?.videoId)
    }

    @Test
    fun `music artist parses header, songs, albums and the continuation token`() {
        val page = TubeClient.parseMusicArtist(obj(MUSIC_ARTIST_JSON), "UCartistA")
        assertEquals("UCartistA", page?.artist?.channelId)
        assertEquals("Artist A", page?.artist?.name)
        assertEquals("https://example.com/artist.jpg", page?.artist?.thumbnailUrl)
        assertEquals("1.2M subscribers", page?.artist?.subscriberText)
        assertEquals(2, page?.songs?.size)
        val hit = page?.songs?.get(0)
        assertEquals("asong1", hit?.videoId)
        assertEquals("Hit One", hit?.title)
        assertEquals("Artist A", hit?.artist)
        assertEquals("UCartistA", hit?.artistBrowseId)
        assertEquals("3:11", hit?.durationText)
        // The album card is an album, not a song: one album, no extra song.
        assertEquals(1, page?.albums?.size)
        val album = page?.albums?.get(0)
        assertEquals("MPREb_albumX", album?.browseId)
        assertEquals("Album X", album?.title)
        assertEquals("Album • 2024", album?.subtitle)
        assertEquals("https://example.com/album.jpg", album?.thumbnailUrl)
        assertEquals("ARTIST_TOKEN", page?.continuation)
        // The similar-to shelf stands as its own section: the artist
        // herself and the repeated top song are taken out, the rest
        // keeps its kinds — and none of it joined the top songs/albums.
        assertEquals(1, page?.similar?.size)
        val fans = page?.similar?.get(0)
        assertEquals("Fans might also like", fans?.title)
        assertEquals(1, fans?.artists?.size)
        assertEquals("UCartistB", fans?.artists?.get(0)?.channelId)
        assertEquals("Artist B", fans?.artists?.get(0)?.name)
        assertEquals(1, fans?.songs?.size)
        assertEquals("bsong1", fans?.songs?.get(0)?.videoId)
        assertEquals(1, fans?.playlists?.size)
        assertEquals("PLsimilar1", fans?.playlists?.get(0)?.playlistId)
        assertEquals(0, fans?.albums?.size)
        // The shelves' see-all doors stand in shelf order: Top songs and
        // Albums from their header More buttons, Singles & EPs from its
        // grid header. The Fans shelf's repeat of the Albums endpoint is
        // de-duplicated, the Videos door back to this same page with no
        // params is dropped, and the Singles card never joined the
        // albums (a grid shelf does not flatten).
        assertEquals(3, page?.seeAll?.size)
        assertEquals("Top songs", page?.seeAll?.get(0)?.title)
        assertEquals("UCartistA", page?.seeAll?.get(0)?.browseId)
        assertEquals("SONGS_PARAMS", page?.seeAll?.get(0)?.params)
        assertEquals("Albums", page?.seeAll?.get(1)?.title)
        assertEquals("ALBUMS_PARAMS", page?.seeAll?.get(1)?.params)
        assertEquals("Singles & EPs", page?.seeAll?.get(2)?.title)
        assertEquals("SINGLES_PARAMS", page?.seeAll?.get(2)?.params)
    }

    @Test
    fun `music album parses detail header, songs and the continuation token`() {
        val page = TubeClient.parseMusicAlbum(obj(MUSIC_ALBUM_JSON), "MPREb_albumX")
        assertEquals("MPREb_albumX", page?.browseId)
        assertEquals("Album X", page?.title)
        assertEquals("Artist A", page?.artistName)
        assertEquals("UCartistA", page?.artistBrowseId)
        assertEquals("2024 • 2 songs", page?.subtitle)
        assertEquals("https://example.com/album.jpg", page?.thumbnailUrl)
        assertEquals(2, page?.songs?.size)
        assertEquals("asong1", page?.songs?.get(0)?.videoId)
        assertEquals("Hit One", page?.songs?.get(0)?.title)
        assertEquals("asong2", page?.songs?.get(1)?.videoId)
        assertEquals("ALBUM_TOKEN", page?.continuation)
        // The similar-to shelf stands as its own section: this album
        // itself is taken out, and its rows never joined the tracks.
        assertEquals(1, page?.similar?.size)
        val also = page?.similar?.get(0)
        assertEquals("You might also like", also?.title)
        assertEquals(1, also?.albums?.size)
        assertEquals("MPREb_albumY", also?.albums?.get(0)?.browseId)
        assertEquals("Album Y", also?.albums?.get(0)?.title)
        assertEquals(1, also?.artists?.size)
        assertEquals("UCartistB", also?.artists?.get(0)?.channelId)
        assertEquals(0, also?.songs?.size)
        // The similar shelf's see-all door stands on the section; the
        // same browse id as this album with its own params is a real
        // door, not a door back to this page.
        assertEquals("You might also like", also?.seeAll?.title)
        assertEquals("MPREb_albumX", also?.seeAll?.browseId)
        assertEquals("ALSO_PARAMS", also?.seeAll?.params)
    }

    @Test
    fun `music shelf continuation parses the next songs and token`() {
        val (songs, token) = TubeClient.parseMusicShelfContinuation(obj(MUSIC_SHELF_CONT_JSON))
        assertEquals(1, songs.size)
        assertEquals("asong3", songs[0].videoId)
        assertEquals("Hit Three", songs[0].title)
        assertEquals("SHELF_TOKEN_2", token)
    }

    @Test
    fun `music search parses songs albums artists and the token`() {
        val result = TubeClient.parseMusicSearch(obj(MUSIC_SEARCH_JSON))
        // The top-result card shelf duplicates the first song: kept once.
        assertEquals(2, result?.songs?.size)
        val first = result?.songs?.get(0)
        assertEquals("ssong1", first?.videoId)
        assertEquals("Search Song One", first?.title)
        // The leading "Song" kind word is not the artist.
        assertEquals("Artist A", first?.artist)
        assertEquals("Album X", first?.album)
        assertEquals("3:45", first?.durationText)
        assertEquals("UCartistA", first?.artistBrowseId)
        assertEquals("MPREb_albumX", first?.albumBrowseId)
        val second = result?.songs?.get(1)
        assertEquals("ssong2", second?.videoId)
        assertEquals("Artist B", second?.artist)
        assertNull(second?.album)
        // The playlist row in the same shelf is not shown as anything.
        assertEquals(1, result?.albums?.size)
        val album = result?.albums?.get(0)
        assertEquals("MPREb_albumX", album?.browseId)
        assertEquals("Album X", album?.title)
        // The leading "Album" kind word is dropped from the subtitle.
        assertEquals("Artist A • 2024", album?.subtitle)
        assertEquals(1, result?.artists?.size)
        val artist = result?.artists?.get(0)
        assertEquals("UCartistA", artist?.channelId)
        assertEquals("Artist A", artist?.name)
        assertEquals("1.2M subscribers", artist?.subscriberText)
        assertEquals("MUSIC_SEARCH_TOKEN", result?.continuation)
    }

    @Test
    fun `music search continuation parses a shelf page of songs`() {
        val result = TubeClient.parseMusicSearch(obj(MUSIC_SEARCH_CONT_JSON))
        assertEquals(1, result?.songs?.size)
        assertEquals("ssong3", result?.songs?.get(0)?.videoId)
        assertEquals("Artist A", result?.songs?.get(0)?.artist)
        assertEquals(0, result?.albums?.size)
        assertEquals(0, result?.artists?.size)
        assertEquals("MUSIC_SEARCH_TOKEN_2", result?.continuation)
    }

@Test
    fun `music moods parses categories buttons stripes and endpoints`() {
        val categories = TubeClient.parseMusicMoods(obj(MUSIC_MOODS_JSON))
        // The empty grid and the button with no endpoint stand nowhere.
        assertEquals(2, categories?.size)
        val moods = categories?.get(0)
        assertEquals("Moods", moods?.title)
        assertEquals(2, moods?.items?.size)
        val chill = moods?.items?.get(0)
        assertEquals("Chill", chill?.title)
        assertEquals(4282731291L, chill?.stripeColor)
        assertEquals("FEmusic_moods_and_genres_category", chill?.browseId)
        assertEquals("ggMPOg1uX2NoaWxs", chill?.params)
        // A button with no stripe colour keeps a null stripe, not a faked one.
        val workout = moods?.items?.get(1)
        assertEquals("Workout", workout?.title)
        assertNull(workout?.stripeColor)
        assertNull(workout?.params)
        val genres = categories?.get(1)
        assertEquals("Genres", genres?.title)
        assertEquals("Bollywood", genres?.items?.get(0)?.title)
        // No section list at all is null (Retry), not an empty answer.
        assertNull(TubeClient.parseMusicMoods(obj("{}")))
    }

    @Test
    fun `music browse parses a mood page grouped by kind`() {
        val page = TubeClient.parseMusicBrowse(
            obj(MUSIC_BROWSE_JSON),
            selfBrowseId = "FEmusic_moods_and_genres_category",
            selfParams = "CHILL_PARAMS",
        )
        assertEquals("Chill", page?.title)
        assertEquals(2, page?.shelves?.size)
        val playlists = page?.shelves?.get(0)
        assertEquals("Playlists", playlists?.title)
        // The VL prefix comes off: the id the playlist screen opens.
        assertEquals(1, playlists?.playlists?.size)
        assertEquals("PLchill123", playlists?.playlists?.get(0)?.playlistId)
        assertEquals("Chill Mix", playlists?.playlists?.get(0)?.title)
        // The leading "Playlist" kind word is not the channel line.
        assertEquals("YouTube Music", playlists?.playlists?.get(0)?.channelName)
        // The album card in the same grid is an album, not a playlist.
        assertEquals(1, playlists?.albums?.size)
        assertEquals("MPREb_albumX", playlists?.albums?.get(0)?.browseId)
        // The grid shelf's see-all door stands on the shelf.
        assertEquals("Playlists", playlists?.seeAll?.title)
        assertEquals("PLAYLISTS_PARAMS", playlists?.seeAll?.params)
        val songs = page?.shelves?.get(1)
        assertEquals("Songs", songs?.title)
        // Its door is this very page (same id, same params): dropped.
        assertNull(songs?.seeAll)
        assertEquals(1, songs?.songs?.size)
        assertEquals("bsong1", songs?.songs?.get(0)?.videoId)
        assertEquals(1, songs?.artists?.size)
        assertEquals("UCartistA", songs?.artists?.get(0)?.channelId)
        assertEquals("MUSIC_BROWSE_TOKEN", page?.continuation)
        assertNull(TubeClient.parseMusicBrowse(obj("{}")))
    }

    @Test
    fun `music radio parses the panel songs and the next token`() {
        val page = TubeClient.parseMusicRadio(obj(MUSIC_RADIO_JSON))
        // The repeated seed row and the id-less row stand nowhere.
        assertEquals(3, page?.songs?.size)
        val seed = page?.songs?.get(0)
        assertEquals("seed1", seed?.videoId)
        assertEquals("Seed Song", seed?.title)
        assertEquals("Artist A", seed?.artist)
        assertEquals("Album X", seed?.album)
        assertEquals("UCartistA", seed?.artistBrowseId)
        assertEquals("MPREb_albumX", seed?.albumBrowseId)
        assertEquals("3:45", seed?.durationText)
        // Largest thumbnail wins, as everywhere.
        assertEquals("https://example.com/seed-large.jpg", seed?.thumbnailUrl)
        // The wrapped row reads through its primary renderer; a byline
        // ending in a year does not call the year an album.
        val wrapped = page?.songs?.get(1)
        assertEquals("radio2", wrapped?.videoId)
        assertEquals("Artist B", wrapped?.artist)
        assertNull(wrapped?.album)
        // No row id: the watch endpoint behind the tap carries it.
        assertEquals("radio3", page?.songs?.get(2)?.videoId)
        assertEquals("RADIO_TOKEN", page?.continuation)
        // No panel at all is null (could not start), not an empty radio.
        assertNull(TubeClient.parseMusicRadio(obj("{}")))
    }

    @Test
    fun `a row without an id and an unknown renderer are skipped, not fatal`() {
        val feed = TubeClient.parseHome(obj(HOME_BROKEN_JSON))
        assertEquals(1, feed?.items?.size)
        assertEquals("good1", (feed?.items?.get(0) as TubeFeedItem.Video).video.videoId)
    }

    @Test
    fun `explore parses title, sub-tabs and the selected tab's rows`() {
        val page = TubeClient.parseExplore(obj(EXPLORE_NEWS_JSON))
        assertEquals("News", page?.title)
        assertEquals(3, page?.tabs?.size)
        assertEquals("Top stories", page?.tabs?.get(0)?.title)
        assertTrue(page?.tabs?.get(0)?.selected == true)
        assertEquals("FEnews_destination", page?.tabs?.get(0)?.browseId)
        assertEquals("EgZzcG9ydHPSBwIIAg%3D%3D", page?.tabs?.get(1)?.params)
        assertFalse(page?.tabs?.get(1)?.selected == true)
        assertEquals(2, page?.items?.size)
        val first = (page?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("n1", first.videoId)
        assertEquals("Top story one", first.title)
        assertEquals("NEWS_TOKEN", page?.continuation)
    }

    @Test
    fun `explore without a selected tab or title reads the first tab`() {
        val page = TubeClient.parseExplore(obj(EXPLORE_LIVE_JSON))
        assertNull(page?.title)
        assertEquals(1, page?.tabs?.size)
        assertFalse(page?.tabs?.get(0)?.selected == true)
        assertEquals(1, page?.items?.size)
        val live = (page?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("lv1", live.videoId)
        assertTrue(live.isLive)
        assertNull(live.durationText)
        assertEquals("LIVE_TOKEN", page?.continuation)
    }

    @Test
    fun `explore reads a channel destination whose tab carries no title`() {
        // As YouTube serves the channel destinations today (measured
        // 2026-12-10): one selected tab, no title key at all — the tab
        // identifier (the browse id) stands in as its name.
        val page = TubeClient.parseExplore(obj(EXPLORE_LIVE_TODAY_JSON))
        assertNull(page?.title)
        assertEquals(1, page?.tabs?.size)
        assertEquals("UC4R8DWoMoI7CAwX8_LjQHig", page?.tabs?.get(0)?.title)
        assertTrue(page?.tabs?.get(0)?.selected == true)
        assertEquals(2, page?.items?.size)
        val live = (page?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("lv9", live.videoId)
        assertTrue(live.isLive)
        assertNull(live.durationText)
        assertEquals("LIVE_TODAY_TOKEN", page?.continuation)
    }

    @Test
    fun `explore reads bare-string tab titles`() {
        // As YouTube serves the News destination today (measured
        // 2026-12-10): the tab titles are plain strings, not
        // {"simpleText"/"runs"} objects.
        val page = TubeClient.parseExplore(obj(EXPLORE_NEWS_TODAY_JSON))
        assertEquals("News", page?.title)
        assertEquals(3, page?.tabs?.size)
        assertEquals("Top stories", page?.tabs?.get(0)?.title)
        assertTrue(page?.tabs?.get(0)?.selected == true)
        assertEquals("FEnews_destination", page?.tabs?.get(0)?.browseId)
        assertEquals("EgZ0b3Bfc3Rvcmllcw%3D%3D", page?.tabs?.get(0)?.params)
        assertEquals("Sports", page?.tabs?.get(1)?.title)
        assertFalse(page?.tabs?.get(1)?.selected == true)
        assertEquals(1, page?.items?.size)
        val first = (page?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("nt1", first.videoId)
        assertEquals("Top story today", first.title)
        assertEquals("NEWS_TODAY_TOKEN", page?.continuation)
    }

    @Test
    fun `explore collects community posts from the selected tab only`() {
        val page = TubeClient.parseExplore(obj(EXPLORE_NEWS_POSTS_JSON))
        assertEquals(1, page?.items?.size)
        // One post, once: the duplicate and the id-less post are dropped,
        // and the unselected tab's post does not leak in.
        assertEquals(1, page?.posts?.size)
        assertEquals("Ugkxnews1", page?.posts?.get(0)?.id)
        assertEquals("News Channel", page?.posts?.get(0)?.authorName)
        assertEquals("UCnews1", page?.posts?.get(0)?.authorChannelId)
        assertEquals("Breaking update", page?.posts?.get(0)?.text)
        assertEquals("NEWS_POSTS_TOKEN", page?.continuation)
        val more = TubeClient.parseBrowseContinuation(obj(EXPLORE_NEWS_POSTS_MORE_JSON))
        assertEquals(1, more?.items?.size)
        assertEquals(1, more?.posts?.size)
        assertEquals("Ugkxnews2", more?.posts?.get(0)?.id)
        assertEquals("NEWS_POSTS_TOKEN_2", more?.continuation)
    }

    @Test
    fun `explore keeps shelves with their see-all doors, selected tab only`() {
        val page = TubeClient.parseExplore(obj(EXPLORE_SHELVES_JSON))
        // Three shelves stand: the rich shelf, the playlist-door shelf and
        // the grid shelf. The empty shelf and the unselected tab's shelf
        // do not.
        assertEquals(3, page?.shelves?.size)
        val first = page?.shelves?.get(0)
        assertEquals("Trending now", first?.title)
        // The repeated row inside the shelf is dropped, once each.
        assertEquals(2, first?.items?.size)
        assertEquals("UCgaming1", first?.moreBrowseId)
        assertEquals("SHELF_PARAMS", first?.moreParams)
        val second = page?.shelves?.get(1)
        assertEquals("Full series", second?.title)
        assertEquals("VLPLseries1", second?.moreBrowseId)
        assertNull(second?.moreParams)
        val third = page?.shelves?.get(2)
        assertEquals("More to watch", third?.title)
        assertEquals(1, third?.items?.size)
        assertNull(third?.moreParams)
        // The flat rows still carry every shelf row (the repeated g1
        // included — the flat walk does not de-duplicate).
        assertEquals(5, page?.items?.size)
    }

    @Test
    fun `explore keeps the channel trailer as its own title-less shelf`() {
        val page = TubeClient.parseExplore(obj(EXPLORE_TRAILER_JSON))
        assertEquals(1, page?.shelves?.size)
        val trailer = page?.shelves?.get(0)
        assertEquals(TubeExploreShelfStyle.TRAILER, trailer?.style)
        assertNull(trailer?.title)
        assertEquals(1, trailer?.items?.size)
        val video = (trailer?.items?.get(0) as TubeFeedItem.Video).video
        assertEquals("tr1", video.videoId)
        assertEquals("Channel trailer", video.title)
        assertEquals("1.2M views", video.viewCountText)
        assertEquals("3 years ago", video.publishedText)
        // No thumbnail in the renderer: the video's standard poster.
        assertEquals("https://i.ytimg.com/vi/tr1/hqdefault.jpg", video.thumbnailUrl)
    }

    @Test
    fun `music charts parse as a music home of song shelves`() {
        val home = TubeClient.parseMusicHome(obj(MUSIC_CHARTS_JSON))
        assertEquals(1, home?.shelves?.size)
        assertEquals("Top songs", home?.shelves?.get(0)?.title)
        assertEquals(2, home?.shelves?.get(0)?.songs?.size)
        assertEquals("csong1", home?.shelves?.get(0)?.songs?.get(0)?.videoId)
        assertEquals("Chart Hit One", home?.shelves?.get(0)?.songs?.get(0)?.title)
        // The second row carries its id only in playlistItemData,
        // as a real chart row does; it must not be dropped.
        assertEquals("csong2", home?.shelves?.get(0)?.songs?.get(1)?.videoId)
        assertEquals("CHARTS_TOKEN", home?.continuation)
    }


    @Test
    fun musicDuetRowJoinsArtistsAndNeverShowsTheJoiningMark() {
        val el = Json.parseToJsonElement(
            """
            {"musicResponsiveListItemRenderer":{
              "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"duet1"}}}}}},
              "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Duet Song"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                  {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},
                  {"text":" & "},
                  {"text":"Artist B","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistB"}}},
                  {"text":" \u2022 "},{"text":"1.2M plays"}]}}}
              ]}}
            """.trimIndent(),
        )
        val song = TubeClient.parseMusicSong(el)
        assertEquals("Artist A, Artist B", song?.artist)
        assertEquals("1.2M plays", song?.album)
        assertEquals("UCartistA", song?.artistBrowseId)
    }

    private companion object {
        const val EXPLORE_NEWS_JSON = """
        {"header":{"pageHeaderRenderer":{"pageTitle":{"simpleText":"News"}}},
         "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":{"simpleText":"Top stories"},"selected":true,
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgZ0b3Bfc3Rvcmllcw%3D%3D"}},
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"videoRenderer":{
                  "videoId":"n1","title":{"runs":[{"text":"Top story one"}]},
                  "ownerText":{"runs":[{"text":"News Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/n1/hqdefault.jpg","width":168,"height":94}]},
                  "lengthText":{"simpleText":"10:00"}
                }},
                {"videoRenderer":{
                  "videoId":"n2","title":{"runs":[{"text":"Top story two"}]},
                  "ownerText":{"runs":[{"text":"News Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/n2/hqdefault.jpg","width":168,"height":94}]},
                  "lengthText":{"simpleText":"5:30"}
                }}
              ]}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEWS_TOKEN"}}}}
            ]}}
          }},
          {"tabRenderer":{
            "title":{"simpleText":"Sports"},
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgZzcG9ydHPSBwIIAg%3D%3D"}}
          }},
          {"tabRenderer":{
            "title":{"simpleText":"World"},
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgV3b3JsZA%3D%3D"}}
          }}
        ]}}}
        """

        const val EXPLORE_LIVE_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":{"simpleText":"Live"},
            "endpoint":{"browseEndpoint":{"browseId":"UC4R8DWoMoI7CAwX8_LjQHig"}},
            "content":{"richGridRenderer":{"contents":[
              {"richItemRenderer":{"content":{"videoRenderer":{
                "videoId":"lv1","title":{"runs":[{"text":"Live stream one"}]},
                "ownerText":{"runs":[{"text":"Live Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/lv1/hqdefault.jpg","width":168,"height":94}]},
                "badges":[{"metadataBadgeRenderer":{"label":"LIVE"}}],
                "viewCountText":{"simpleText":"12K watching"}
              }}}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"LIVE_TOKEN"}}}}
            ]}}
          }}
        ]}}}
        """

        const val EXPLORE_LIVE_TODAY_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "selected":true,
            "tabIdentifier":"UC4R8DWoMoI7CAwX8_LjQHig",
            "content":{"richGridRenderer":{"contents":[
              {"richItemRenderer":{"content":{"videoRenderer":{
                "videoId":"lv9","title":{"runs":[{"text":"Live stream nine"}]},
                "ownerText":{"runs":[{"text":"Live Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/lv9/hqdefault.jpg","width":168,"height":94}]},
                "badges":[{"metadataBadgeRenderer":{"label":"LIVE"}}],
                "viewCountText":{"simpleText":"3K watching"}
              }}}},
              {"richItemRenderer":{"content":{"videoRenderer":{
                "videoId":"lv8","title":{"runs":[{"text":"Live stream eight"}]},
                "ownerText":{"runs":[{"text":"Other Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/lv8/hqdefault.jpg","width":168,"height":94}]},
                "badges":[{"metadataBadgeRenderer":{"label":"LIVE"}}],
                "viewCountText":{"simpleText":"1K watching"}
              }}}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"LIVE_TODAY_TOKEN"}}}}
            ]}}
          }}
        ]}}}
        """

        const val EXPLORE_NEWS_TODAY_JSON = """
        {"header":{"pageHeaderRenderer":{"pageTitle":{"simpleText":"News"}}},
         "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":"Top stories","selected":true,
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgZ0b3Bfc3Rvcmllcw%3D%3D"}},
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"videoRenderer":{
                  "videoId":"nt1","title":{"runs":[{"text":"Top story today"}]},
                  "ownerText":{"runs":[{"text":"News Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/nt1/hqdefault.jpg","width":168,"height":94}]},
                  "lengthText":{"simpleText":"8:00"}
                }}
              ]}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEWS_TODAY_TOKEN"}}}}
            ]}}
          }},
          {"tabRenderer":{
            "title":"Sports",
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgZzcG9ydHPSBwIIAg%3D%3D"}}
          }},
          {"tabRenderer":{
            "title":"World",
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination","params":"EgV3b3JsZA%3D%3D"}}
          }}
        ]}}}
        """

        const val EXPLORE_NEWS_POSTS_JSON = """
        {"header":{"pageHeaderRenderer":{"pageTitle":{"simpleText":"News"}}},
         "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":"Top stories","selected":true,
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination"}},
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"videoRenderer":{
                  "videoId":"np1","title":{"runs":[{"text":"News video"}]},
                  "ownerText":{"runs":[{"text":"News Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/np1/hqdefault.jpg","width":168,"height":94}]},
                  "lengthText":{"simpleText":"3:00"}
                }},
                {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
                  "postId":"Ugkxnews1",
                  "authorText":{"runs":[{"text":"News Channel","navigationEndpoint":{"browseEndpoint":{"browseId":"UCnews1"}}}]},
                  "contentText":{"runs":[{"text":"Breaking update"}]},
                  "voteCount":{"simpleText":"900"},
                  "publishedTimeText":{"simpleText":"1 hour ago"}
                }}}},
                {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
                  "postId":"Ugkxnews1",
                  "authorText":{"simpleText":"News Channel"},
                  "contentText":{"runs":[{"text":"Breaking update"}]}
                }}}},
                {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
                  "contentText":{"runs":[{"text":"No id"}]}
                }}}}
              ]}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEWS_POSTS_TOKEN"}}}}
            ]}}
          }},
          {"tabRenderer":{
            "title":"Sports",
            "endpoint":{"browseEndpoint":{"browseId":"FEnews_destination"}},
            "content":{"sectionListRenderer":{"contents":[
              {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
                "postId":"Ugkxother",
                "authorText":{"simpleText":"Sports Channel"},
                "contentText":{"runs":[{"text":"Other tab post"}]}
              }}}}
            ]}}
          }}
        ]}}}
        """

        const val EXPLORE_NEWS_POSTS_MORE_JSON = """
        {"continuationContents":{"sectionListContinuation":{"contents":[
          {"itemSectionRenderer":{"contents":[
            {"videoRenderer":{
              "videoId":"np2","title":{"runs":[{"text":"More news"}]},
              "ownerText":{"runs":[{"text":"News Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/np2/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"2:00"}
            }},
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "postId":"Ugkxnews2",
              "authorText":{"simpleText":"News Channel"},
              "contentText":{"runs":[{"text":"Second update"}]}
            }}}}
          ]}},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEWS_POSTS_TOKEN_2"}}}}
        ]}}}
        """

        const val EXPLORE_SHELVES_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":"Gaming","selected":true,
            "endpoint":{"browseEndpoint":{"browseId":"UCOpNcN46UbXVtpKMrmU4Abg"}},
            "content":{"richGridRenderer":{"contents":[
              {"richSectionRenderer":{"content":{"richShelfRenderer":{
                "title":{"simpleText":"Trending now"},
                "endpoint":{"browseEndpoint":{"browseId":"UCgaming1","params":"SHELF_PARAMS"}},
                "contents":[
                  {"richItemRenderer":{"content":{"videoRenderer":{
                    "videoId":"g1","title":{"runs":[{"text":"Game one"}]},
                    "ownerText":{"runs":[{"text":"Game Channel"}]},
                    "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/g1/hqdefault.jpg","width":168,"height":94}]}
                  }}}},
                  {"richItemRenderer":{"content":{"videoRenderer":{
                    "videoId":"g1","title":{"runs":[{"text":"Game one"}]},
                    "ownerText":{"runs":[{"text":"Game Channel"}]}
                  }}}},
                  {"richItemRenderer":{"content":{"videoRenderer":{
                    "videoId":"g2","title":{"runs":[{"text":"Game two"}]},
                    "ownerText":{"runs":[{"text":"Game Channel"}]}
                  }}}}
                ]
              }}}},
              {"richSectionRenderer":{"content":{"shelfRenderer":{
                "title":{"simpleText":"Full series"},
                "endpoint":{"browseEndpoint":{"browseId":"VLPLseries1"}},
                "content":{"horizontalListRenderer":{"items":[
                  {"videoRenderer":{
                    "videoId":"g3","title":{"runs":[{"text":"Series part one"}]},
                    "ownerText":{"runs":[{"text":"Game Channel"}]}
                  }}
                ]}}
              }}}},
              {"richSectionRenderer":{"content":{"gridShelfViewModel":{
                "header":{"sectionHeaderViewModel":{"headline":{"simpleText":"More to watch"}}},
                "contents":[
                  {"richItemRenderer":{"content":{"videoRenderer":{
                    "videoId":"g4","title":{"runs":[{"text":"Grid video"}]},
                    "ownerText":{"runs":[{"text":"Game Channel"}]}
                  }}}}
                ]
              }}}},
              {"richSectionRenderer":{"content":{"richShelfRenderer":{
                "title":{"simpleText":"Empty shelf"},"contents":[]
              }}}}
            ]}}
          }},
          {"tabRenderer":{
            "title":"Other",
            "content":{"richGridRenderer":{"contents":[
              {"richSectionRenderer":{"content":{"richShelfRenderer":{
                "title":{"simpleText":"Other tab shelf"},
                "contents":[
                  {"richItemRenderer":{"content":{"videoRenderer":{
                    "videoId":"gx","title":{"runs":[{"text":"Other tab video"}]}
                  }}}}
                ]
              }}}}
            ]}}
          }}
        ]}}}
        """

        const val EXPLORE_TRAILER_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{
            "title":"Gaming","selected":true,
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"channelVideoPlayerRenderer":{
                  "videoId":"tr1",
                  "title":{"runs":[{"text":"Channel trailer"}]},
                  "viewCountText":{"simpleText":"1.2M views"},
                  "publishedTimeText":{"simpleText":"3 years ago"}
                }}
              ]}}
            ]}}
          }}
        ]}}}
        """

        const val MUSIC_CHARTS_JSON = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Top songs"}]}}},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/csong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"csong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Chart Hit One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Chart Artist"},{"text":" • "},{"text":"3:24"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "playlistItemData":{"videoId":"csong2"},
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/csong2/hqdefault.jpg","width":120,"height":120}]}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Chart Hit Two"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Chart Artist"},{"text":" • "},{"text":"2:47"}]}}}
                  ]
                }}
              ]
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CHARTS_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val MUSIC_HOME_JSON = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"Quick picks"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"FEmusic_home","params":"QUICK_PARAMS"}}}}}},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/song1/default.jpg","width":60,"height":60},
                    {"url":"https://i.ytimg.com/vi/song1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"song1","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},{"text":" • "},{"text":"Album X","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}},{"text":" • "},{"text":"3:45"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/song2/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"song2"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song Two"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist B"},{"text":" • "},{"text":"4:02"}]}}}
                  ]
                }},
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/song3/hqdefault.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Card Song"}]},
                  "subtitle":{"runs":[{"text":"Artist C"},{"text":" • "},{"text":"2:30"}]},
                  "navigationEndpoint":{"watchEndpoint":{"videoId":"song3","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_OMV"}}}}
                }}
              ]
            }},
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"New releases"}]},
              "bottomEndpoint":{"browseEndpoint":{"browseId":"FEmusic_home"}},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/song4/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"song4"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song Four"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist D"},{"text":" • "},{"text":"Album Y"},{"text":" • "},{"text":"5:10"}]}}}
                  ]
                }}
              ]
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"MUSIC_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val MUSIC_COLLECTIONS_JSON = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"New releases"}]}}},
              "contents":[
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/rel1.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Release One"}]},
                  "subtitle":{"runs":[{"text":"Album"},{"text":" • "},{"text":"Artist A"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_rel1"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/mix1.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Mix One"}]},
                  "subtitle":{"runs":[{"text":"Playlist"},{"text":" • "},{"text":"YouTube Music"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"VLPLmix1"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/star1.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Star One"}]},
                  "subtitle":{"runs":[{"text":"Artist"},{"text":" • "},{"text":"2M subscribers"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCstar1"}}
                }}
              ]
            }}
          ]}}}}
        ]}}}
        """

        const val MUSIC_BROKEN_JSON = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Mixed shelf"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"No id here"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/good9/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"good9"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Good song"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Good Artist"}]}}}
                  ]
                }}
              ]
            }}
          ]}}}}
        ]}}}
        """

        const val MUSIC_ARTIST_JSON = """
        {"header":{"musicImmersiveHeaderRenderer":{
          "title":{"runs":[{"text":"Artist A"}]},
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://example.com/artist.jpg","width":120,"height":120}]}}},
          "subscriptionButton":{"subscribeButtonRenderer":{"subscriberCountText":{"runs":[{"text":"1.2M subscribers"}]}}}
        }},"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"Top songs"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA","params":"SONGS_PARAMS"}}}}}},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/asong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"asong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hit One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},{"text":" • "},{"text":"3:11"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/asong2/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"asong2"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hit Two"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A"},{"text":" • "},{"text":"4:05"}]}}}
                  ]
                }}
              ]
            }},
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"Albums"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA","params":"ALBUMS_PARAMS"}}}}}},
              "contents":[
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/album.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Album X"}]},
                  "subtitle":{"runs":[{"text":"Album • 2024"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}
                }}
              ]
            }},
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"Fans might also like"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA","params":"ALBUMS_PARAMS"}}}}}},
              "contents":[
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/artistb.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Artist B"}]},
                  "subtitle":{"runs":[{"text":"Artist"},{"text":" \u2022 "},{"text":"900K subscribers"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistB"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Artist A"}]},
                  "subtitle":{"runs":[{"text":"Artist"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Hit One"}]},
                  "subtitle":{"runs":[{"text":"Artist A"}]},
                  "navigationEndpoint":{"watchEndpoint":{"videoId":"asong1"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"B Song"}]},
                  "subtitle":{"runs":[{"text":"Artist B"}]},
                  "navigationEndpoint":{"watchEndpoint":{"videoId":"bsong1"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Similar Mix"}]},
                  "subtitle":{"runs":[{"text":"Playlist"},{"text":" \u2022 "},{"text":"YouTube Music"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"VLPLsimilar1"}}
                }}
              ]
            }},
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{
                "title":{"runs":[{"text":"Singles & EPs"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA","params":"SINGLES_PARAMS"}}}}}},
              "items":[
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Single One"}]},
                  "subtitle":{"runs":[{"text":"Single \u2022 2025"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_single1"}}
                }}
              ]
            }},
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"Videos"}]}}},
              "bottomEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}},
              "items":[]
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"ARTIST_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val MUSIC_ALBUM_JSON = """
        {"header":{"musicDetailHeaderRenderer":{
          "title":{"runs":[{"text":"Album X"}]},
          "subtitle":{"runs":[
            {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},
            {"text":" • "},{"text":"2024"},{"text":" • "},{"text":"2 songs"}]},
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://example.com/album.jpg","width":120,"height":120}]}}}
        }},"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Songs"}]},
              "bottomEndpoint":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category","params":"CHILL_PARAMS"}},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/asong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"asong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hit One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A"},{"text":" • "},{"text":"3:11"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/asong2/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"asong2"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hit Two"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A"},{"text":" • "},{"text":"4:05"}]}}}
                  ]
                }}
              ],
              "continuations":[{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"ALBUM_TOKEN"}}}}]
            }},
            {"musicCarouselShelfRenderer":{
              "header":{"musicCarouselShelfBasicHeaderRenderer":{
                "title":{"runs":[{"text":"You might also like"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX","params":"ALSO_PARAMS"}}}}}},
              "contents":[
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/albumy.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Album Y"}]},
                  "subtitle":{"runs":[{"text":"Album \u2022 2023"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumY"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Album X"}]},
                  "subtitle":{"runs":[{"text":"Album \u2022 2024"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "title":{"runs":[{"text":"Artist B"}]},
                  "subtitle":{"runs":[{"text":"Artist"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistB"}}
                }}
              ]
            }}
          ]}}}}
        ]}}}
        """

        const val MUSIC_SHELF_CONT_JSON = """
        {"continuationContents":{"musicShelfContinuation":{
          "contents":[
            {"musicResponsiveListItemRenderer":{
              "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                {"url":"https://i.ytimg.com/vi/asong3/hqdefault.jpg","width":120,"height":120}]}}},
              "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"asong3"}}}}}},
              "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Hit Three"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                  {"text":"Artist A"},{"text":" • "},{"text":"2:58"}]}}}
              ]
            }}
          ],
          "continuations":[{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"SHELF_TOKEN_2"}}}}]
        }}}
        """

        const val MUSIC_SEARCH_JSON = """
        {"contents":{"tabbedSearchResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicCardShelfRenderer":{
              "title":{"runs":[{"text":"Search Song One"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/ssong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"ssong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Search Song One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Song"},{"text":" • "},
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},{"text":" • "},
                      {"text":"Album X","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}},{"text":" • "},
                      {"text":"3:45"}]}}}
                  ]
                }}
              ]
            }},
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Songs"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/ssong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"ssong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Search Song One"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Song"},{"text":" • "},
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},{"text":" • "},
                      {"text":"Album X","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}},{"text":" • "},
                      {"text":"3:45"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/ssong2/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"ssong2"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Search Song Two"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Song"},{"text":" • "},{"text":"Artist B"},{"text":" • "},{"text":"4:02"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"VLPLplaylist1"}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"A playlist"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Playlist"},{"text":" • "},{"text":"Artist A"}]}}}
                  ]
                }}
              ]
            }},
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Albums"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/album.jpg","width":120,"height":120}]}}},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Album X"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Album"},{"text":" • "},{"text":"Artist A"},{"text":" • "},{"text":"2024"}]}}}
                  ]
                }}
              ]
            }},
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Artists"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/artist.jpg","width":120,"height":120}]}}},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist A"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist"},{"text":" • "},{"text":"1.2M subscribers"}]}}}
                  ]
                }}
              ]
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"MUSIC_SEARCH_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val MUSIC_SEARCH_CONT_JSON = """
        {"continuationContents":{"musicShelfContinuation":{
          "contents":[
            {"musicResponsiveListItemRenderer":{
              "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                {"url":"https://i.ytimg.com/vi/ssong3/hqdefault.jpg","width":120,"height":120}]}}},
              "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"ssong3"}}}}}},
              "flexColumns":[
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Search Song Three"}]}}},
                {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                  {"text":"Song"},{"text":" • "},{"text":"Artist A"},{"text":" • "},{"text":"2:58"}]}}}
              ]
            }}
          ],
          "continuations":[{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"MUSIC_SEARCH_TOKEN_2"}}}}]
        }}}
        """

const val MUSIC_MOODS_JSON = """
        {"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"Moods"}]}}},
              "items":[
                {"musicNavigationButtonRenderer":{
                  "buttonText":{"runs":[{"text":"Chill"}]},
                  "solid":{"leftStripeColor":4282731291},
                  "clickCommand":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category","params":"ggMPOg1uX2NoaWxs"}}
                }},
                {"musicNavigationButtonRenderer":{
                  "buttonText":{"runs":[{"text":"Workout"}]},
                  "clickCommand":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category"}}
                }},
                {"musicNavigationButtonRenderer":{
                  "buttonText":{"runs":[{"text":"Nowhere"}]}
                }}
              ]
            }},
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"Genres"}]}}},
              "items":[
                {"musicNavigationButtonRenderer":{
                  "buttonText":{"runs":[{"text":"Bollywood"}]},
                  "solid":{"leftStripeColor":4294967295},
                  "clickCommand":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category","params":"ggMPOg1uX2JvbGx5"}}
                }}
              ]
            }},
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{"title":{"runs":[{"text":"Empty"}]}}},
              "items":[]
            }}
          ]}}}}
        ]}}}
        """

        const val MUSIC_BROWSE_JSON = """
        {"header":{"musicHeaderRenderer":{"title":{"runs":[{"text":"Chill"}]}}},
         "contents":{"singleColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"gridRenderer":{
              "header":{"gridHeaderRenderer":{
                "title":{"runs":[{"text":"Playlists"}]},
                "moreContentButton":{"buttonRenderer":{"text":{"runs":[{"text":"More"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"FEmusic_moods_and_genres_category","params":"PLAYLISTS_PARAMS"}}}}}},
              "items":[
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/chillmix.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Chill Mix"}]},
                  "subtitle":{"runs":[{"text":"Playlist"},{"text":" • "},{"text":"YouTube Music"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"VLPLchill123"}}
                }},
                {"musicTwoRowItemRenderer":{
                  "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/album.jpg","width":120,"height":120}]}}},
                  "title":{"runs":[{"text":"Album X"}]},
                  "subtitle":{"runs":[{"text":"Album"},{"text":" • "},{"text":"2024"}]},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}
                }}
              ]
            }},
            {"musicShelfRenderer":{
              "title":{"runs":[{"text":"Songs"}]},
              "contents":[
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://i.ytimg.com/vi/bsong1/hqdefault.jpg","width":120,"height":120}]}}},
                  "overlay":{"musicItemThumbnailOverlayRenderer":{"content":{
                    "musicPlayButtonRenderer":{"playNavigationEndpoint":{"watchEndpoint":{"videoId":"bsong1"}}}}}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Browse Song"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},{"text":" • "},{"text":"3:01"}]}}}
                  ]
                }},
                {"musicResponsiveListItemRenderer":{
                  "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
                    {"url":"https://example.com/artist.jpg","width":120,"height":120}]}}},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}},
                  "flexColumns":[
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist A"}]}}},
                    {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[
                      {"text":"Artist"},{"text":" • "},{"text":"1.2M subscribers"}]}}}
                  ]
                }}
              ]
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"MUSIC_BROWSE_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val MUSIC_RADIO_JSON = """
        {"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{
          "watchNextTabbedResultsRenderer":{"tabs":[
            {"tabRenderer":{"content":{"musicQueueRenderer":{"content":{
              "playlistPanelRenderer":{
                "contents":[
                  {"playlistPanelVideoRenderer":{
                    "videoId":"seed1","selected":true,
                    "title":{"runs":[{"text":"Seed Song"}]},
                    "longBylineText":{"runs":[
                      {"text":"Artist A","navigationEndpoint":{"browseEndpoint":{"browseId":"UCartistA"}}},
                      {"text":" • "},
                      {"text":"Album X","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_albumX"}}},
                      {"text":" • "},{"text":"2024"}]},
                    "lengthText":{"runs":[{"text":"3:45"}]},
                    "thumbnail":{"thumbnails":[
                      {"url":"https://example.com/seed-small.jpg","width":60,"height":60},
                      {"url":"https://example.com/seed-large.jpg","width":544,"height":544}]}
                  }},
                  {"playlistPanelVideoWrapperRenderer":{"primaryRenderer":{
                    "playlistPanelVideoRenderer":{
                      "videoId":"radio2",
                      "title":{"runs":[{"text":"Similar Two"}]},
                      "longBylineText":{"runs":[
                        {"text":"Artist B"},{"text":" • "},{"text":"2023"}]},
                      "lengthText":{"runs":[{"text":"4:01"}]},
                      "thumbnail":{"thumbnails":[
                        {"url":"https://example.com/radio2.jpg","width":120,"height":120}]}
                    }}}},
                  {"playlistPanelVideoRenderer":{
                    "title":{"runs":[{"text":"Similar Three"}]},
                    "longBylineText":{"runs":[{"text":"Artist C"}]},
                    "navigationEndpoint":{"watchEndpoint":{"videoId":"radio3"}}
                  }},
                  {"playlistPanelVideoRenderer":{
                    "videoId":"seed1",
                    "title":{"runs":[{"text":"Seed Song again"}]}
                  }},
                  {"playlistPanelVideoRenderer":{
                    "title":{"runs":[{"text":"No id anywhere"}]}
                  }}
                ],
                "continuations":[
                  {"nextRadioContinuationData":{"continuation":"RADIO_TOKEN"}}
                ]
              }
            }}}}}
          ]}}}}}
        """

        const val HOME_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"abc123","title":{"runs":[{"text":"First video"}]},
              "ownerText":{"runs":[{"text":"Some Channel","navigationEndpoint":{"browseEndpoint":{"browseId":"UCxxxx"}}}]},
              "thumbnail":{"thumbnails":[
                {"url":"https://i.ytimg.com/vi/abc123/hqdefault.jpg","width":168,"height":94},
                {"url":"https://i.ytimg.com/vi/abc123/mqdefault.jpg","width":320,"height":180}]},
              "lengthText":{"simpleText":"12:34"},
              "viewCountText":{"simpleText":"1.2M views"},
              "publishedTimeText":{"simpleText":"2 days ago"},
              "channelThumbnailSupportedRenderers":{"channelThumbnailWithLinkRenderer":{
                "thumbnail":{"thumbnails":[
                  {"url":"https://yt3.example/avatar-small.jpg","width":68,"height":68},
                  {"url":"https://yt3.example/avatar-large.jpg","width":136,"height":136}]},
                "navigationEndpoint":{"browseEndpoint":{"browseId":"UCxxxx"}}}}
            }}}},
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"live1","title":{"runs":[{"text":"Live now"}]},
              "ownerText":{"runs":[{"text":"Live Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/live1/hqdefault.jpg","width":168,"height":94}]},
              "badges":[{"metadataBadgeRenderer":{"label":"LIVE"}}],
              "viewCountText":{"simpleText":"3.4K watching"}
            }}}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CONT_TOKEN_1"}}}}
          ]}}}}
        ]}}}
        """

        const val HOME_SHORTS_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richSectionRenderer":{"content":{"reelShelfRenderer":{"items":[
              {"reelItemRenderer":{
                "videoId":"sh1","headline":{"runs":[{"text":"Short one"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/sh1/oar2.jpg","width":210,"height":372}]},
                "viewCountText":{"simpleText":"500K views"}
              }},
              {"reelItemRenderer":{
                "videoId":"sh2","headline":{"runs":[{"text":"Short two"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/sh2/oar2.jpg","width":210,"height":372}]},
                "viewCountText":{"simpleText":"80K views"}
              }}
            ]}}}},
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"abc123","title":{"runs":[{"text":"First video"}]},
              "ownerText":{"runs":[{"text":"Some Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/abc123/hqdefault.jpg","width":168,"height":94}]}
            }}}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"SHORTS_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val HOME_LOCKUP_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"shortsLockupViewModel":{
              "onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"sh9"}}},
              "overlayMetadata":{
                "primaryText":{"content":"Lockup short"},
                "secondaryText":{"content":"2.1M views"}
              },
              "thumbnailViewModel":{"thumbnailViewModel":{"image":{"thumbnails":[
                {"url":"https://i.ytimg.com/vi/sh9/oar2.jpg","width":210,"height":372}]}}}
            }}}}
          ]}}}}
        ]}}}
        """

        const val HOME_VIDEO_LOCKUP_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"lockupViewModel":{
              "contentId":"lk1","contentType":"LOCKUP_CONTENT_TYPE_VIDEO",
              "contentImage":{"thumbnailViewModel":{
                "image":{"sources":[
                  {"url":"https://i.ytimg.com/vi/lk1/hqdefault.jpg","width":168,"height":94},
                  {"url":"https://i.ytimg.com/vi/lk1/mqdefault.jpg","width":336,"height":188}]},
                "overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[
                  {"thumbnailBadgeViewModel":{"text":"21:51","badgeStyle":"THUMBNAIL_OVERLAY_BADGE_STYLE_DEFAULT"}}]}}]
              }},
              "metadata":{"lockupMetadataViewModel":{
                "title":{"content":"Lockup video"},
                "image":{"decoratedAvatarViewModel":{
                  "avatar":{"avatarViewModel":{"image":{"sources":[
                    {"url":"https://yt3.example/lockup-avatar.jpg","width":68,"height":68}]}}},
                  "rendererContext":{"commandContext":{"onTap":{"innertubeCommand":{
                    "browseEndpoint":{"browseId":"UClockup"}}}}}
                }},
                "metadata":{"contentMetadataViewModel":{"metadataRows":[
                  {"metadataParts":[{"text":{"content":"Lockup Channel"}}]},
                  {"metadataParts":[
                    {"text":{"content":"342K"},"leadingIcon":{"name":"PLAY_ARROW_OUTLINED"}},
                    {"text":{"content":"18h ago"}}]},
                  {"badges":[{"badgeViewModel":{"badgeText":"New"}}]}
                ]}}
              }}
            }}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{
              "contentId":"lk2","contentType":"LOCKUP_CONTENT_TYPE_VIDEO",
              "contentImage":{"thumbnailViewModel":{
                "image":{"sources":[{"url":"https://i.ytimg.com/vi/lk2/hqdefault.jpg","width":168,"height":94}]},
                "overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[
                  {"thumbnailBadgeViewModel":{"text":"LIVE","badgeStyle":"THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE"}}]}}]
              }},
              "metadata":{"lockupMetadataViewModel":{
                "title":{"content":"Lockup live"},
                "metadata":{"contentMetadataViewModel":{"metadataRows":[
                  {"metadataParts":[{"text":{"content":"Live Channel"}}]},
                  {"metadataParts":[
                    {"text":{"content":"1.2K watching"},"leadingIcon":{"name":"PLAY_ARROW_OUTLINED"}},
                    {"text":{"content":"Live"}}]}
                ]}}
              }}
            }}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{
              "contentId":"zz9","contentType":"LOCKUP_CONTENT_TYPE_UNKNOWN_KIND",
              "metadata":{"lockupMetadataViewModel":{"title":{"content":"Skipped"}}}
            }}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{
              "contentId":"PLlockup","contentType":"LOCKUP_CONTENT_TYPE_PLAYLIST",
              "contentImage":{"collectionThumbnailViewModel":{"primaryThumbnail":
                {"thumbnailViewModel":{"image":{"sources":[
                  {"url":"https://x/pl.jpg","width":168,"height":94}]},
                 "overlays":[{"thumbnailOverlayBadgeViewModel":{"thumbnailBadges":[
                   {"thumbnailBadgeViewModel":{"text":"Mix"}}]}}]}}}},
              "metadata":{"lockupMetadataViewModel":{
                "title":{"content":"Lockup playlist"},
                "metadata":{"contentMetadataViewModel":{"metadataRows":[
                  {"metadataParts":[{"text":{"content":"Lockup Channel"}}]},
                  {"metadataParts":[{"text":{"content":"12 videos"}}]},
                  {"metadataParts":[{"text":{"content":"View full playlist",
                    "commandRuns":[{"onTap":{"innertubeCommand":
                      {"browseEndpoint":{"browseId":"VLPLlockup"}}}}]}}]}
                ]}}
              }}
            }}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{
              "contentId":"UCchanlockup","contentType":"LOCKUP_CONTENT_TYPE_CHANNEL",
              "metadata":{"lockupMetadataViewModel":{
                "title":{"content":"Channel Lockup"},
                "metadata":{"contentMetadataViewModel":{"metadataRows":[
                  {"metadataParts":[
                    {"text":{"content":"10K subscribers"}},
                    {"text":{"content":"42 videos"}}]}
                ]}}
              }}
            }}}}
          ]}}}}
        ]}}}
        """

        const val HOME_BROKEN_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"videoRenderer":{
              "title":{"runs":[{"text":"No id here"}]}
            }}}},
            {"richItemRenderer":{"content":{"shelfRenderer":{"title":{"simpleText":"Unknown shelf"}}}}},
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"good1","title":{"runs":[{"text":"Good one"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/good1/hqdefault.jpg","width":168,"height":94}]}
            }}}}
          ]}}}}
        ]}}}
        """

        const val SEARCH_JSON = """
        {"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[
          {"itemSectionRenderer":{"contents":[
            {"videoRenderer":{
              "videoId":"s1","title":{"runs":[{"text":"Search hit"}]},
              "ownerText":{"runs":[{"text":"Search Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/s1/hqdefault.jpg","width":168,"height":94}]}
            }},
            {"channelRenderer":{
              "channelId":"UCch","title":{"simpleText":"A Channel"},
              "thumbnail":{"thumbnails":[{"url":"https://x/y.jpg","width":88,"height":88}]},
              "subscriberCountText":{"simpleText":"10K subscribers"},
              "videoCountText":{"simpleText":"42 videos"}
            }},
            {"playlistRenderer":{
              "playlistId":"PLzz","title":{"simpleText":"A Playlist"},
              "longBylineText":{"runs":[{"text":"A Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://x/p.jpg","width":168,"height":94}]},
              "videoCountText":{"simpleText":"12 videos"}
            }}
          ]}}
        ]}}}}}
        """

        const val PLAYER_JSON = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"abc123","title":"First video","author":"Some Channel",
           "channelId":"UCxxxx","lengthSeconds":"754","viewCount":"1200000","isLiveContent":false,
           "thumbnail":{"thumbnails":[
             {"url":"https://i.ytimg.com/vi/abc123/default.jpg","width":120,"height":90},
             {"url":"https://i.ytimg.com/vi/abc123/hqdefault.jpg","width":480,"height":360}]}},
         "streamingData":{
           "formats":[{"itag":18,"mimeType":"video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
             "bitrate":500000,"width":640,"height":360,"qualityLabel":"360p","url":"https://example.com/v18"}],
           "adaptiveFormats":[
             {"itag":137,"mimeType":"video/mp4; codecs=\"avc1.640028\"",
              "bitrate":4500000,"width":1920,"height":1080,"qualityLabel":"1080p","url":"https://example.com/v137"},
             {"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"",
              "bitrate":128000,"url":"https://example.com/a140"},
             {"itag":136,"mimeType":"video/mp4; codecs=\"avc1.4d401f\"",
              "bitrate":1500000,"width":1280,"height":720,"qualityLabel":"720p",
              "signatureCipher":"s=abc&sp=sig&url=https%3A%2F%2Fexample.com%2Fv136"}
           ]},
         "captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[
           {"baseUrl":"https://example.com/timedtext?lang=en","name":{"simpleText":"English"},
            "languageCode":"en"},
           {"baseUrl":"https://example.com/timedtext?fmt=srv3&lang=en",
            "name":{"runs":[{"text":"English (auto-generated)"}]},
            "languageCode":"en","kind":"asr"},
           {"name":{"simpleText":"No address"},"languageCode":"bn"},
           {"baseUrl":"https://example.com/timedtext?lang=xx",
            "name":{"simpleText":"No language"}}
         ]}}}
        """

        const val PLAYER_SABR_JSON = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"sabr1","title":"SABR video","author":"Some Channel",
           "channelId":"UCxxxx","lengthSeconds":"754","viewCount":"10","isLiveContent":false},
         "streamingData":{"serverAbrStreamingUrl":"https://example.com/sabr",
           "formats":[],"adaptiveFormats":[
             {"itag":248,"mimeType":"video/webm; codecs=\"vp9\"","bitrate":2500000,
              "width":1920,"height":1080,"qualityLabel":"1080p",
              "lastModified":"1700000000000000","approxDurationMs":"754000"},
             {"itag":251,"mimeType":"audio/webm; codecs=\"opus\"","bitrate":160000,
              "lastModified":"1700000000000001","approxDurationMs":"754000",
              "xtags":"eHRhZ3M="}]},
         "playerConfig":{"mediaCommonConfig":{"mediaUstreamerRequestConfig":
           {"videoPlaybackUstreamerConfig":"dXN0cmVhbWVy"}}}}
        """

        const val PLAYER_LIVE_JSON = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"live1","title":"Live now","author":"Some Channel",
           "channelId":"UCxxxx","lengthSeconds":"0","viewCount":"5000","isLiveContent":true},
         "streamingData":{"hlsManifestUrl":"https://example.com/live.m3u8",
           "formats":[],"adaptiveFormats":[]},
         "microformat":{"playerMicroformatRenderer":{"liveBroadcastDetails":
           {"isLiveNow":true,"startTimestamp":"2026-12-11T14:00:00+00:00"}}}}
        """

        const val PLAYER_FINISHED_LIVE_JSON = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"live2","title":"Was live","author":"Some Channel",
           "channelId":"UCxxxx","lengthSeconds":"3600","viewCount":"9000","isLiveContent":true},
         "streamingData":{
           "formats":[{"itag":18,"mimeType":"video/mp4","bitrate":500000,
             "width":640,"height":360,"qualityLabel":"360p","url":"https://example.com/v18"}],
           "adaptiveFormats":[]},
         "microformat":{"playerMicroformatRenderer":{"liveBroadcastDetails":
           {"isLiveNow":false,"startTimestamp":"2026-12-10T14:00:00+00:00",
            "endTimestamp":"2026-12-10T15:00:00+00:00"}}}}
        """

        const val PLAYER_LIVE_NO_MANIFEST_JSON = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"live3","title":"Live, no manifest","author":"Some Channel",
           "channelId":"UCxxxx","lengthSeconds":"0","viewCount":"7000","isLiveContent":true},
         "streamingData":{"formats":[],"adaptiveFormats":[]},
         "microformat":{"playerMicroformatRenderer":{"liveBroadcastDetails":
           {"isLiveNow":true}}}}
        """

        const val PLAYER_ERROR_JSON = """
        {"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm your age"},
         "videoDetails":{"videoId":"nope","title":"","author":"","lengthSeconds":"0","viewCount":"0","isLiveContent":false}}
        """

        const val NEXT_JSON = """
        {"contents":{"twoColumnWatchNextResults":{"secondaryResults":{"secondaryResults":{"results":[
          {"videoRenderer":{
            "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
            "ownerText":{"runs":[{"text":"Related Channel"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
            "lengthText":{"simpleText":"5:00"}
          }},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEXT_TOKEN"}}}}
        ]}}}}}
        """

        const val NEXT_ATTRIBUTED_JSON = """
        {"contents":{"twoColumnWatchNextResults":{
          "results":{"results":{"contents":[
            {"videoSecondaryInfoRenderer":{"attributedDescription":{
              "content":"Intro\n\u2022 Other title\u2026\nAfter",
              "commandRuns":[{"startIndex":6,"length":15,
                "onTap":{"innertubeCommand":{"watchEndpoint":{
                  "videoId":"other1","startTimeSeconds":"42"}}}}]
            }}}
          ]}},
          "secondaryResults":{"secondaryResults":{"results":[
            {"videoRenderer":{
              "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
              "ownerText":{"runs":[{"text":"Related Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"5:00"}
            }}
          ]}}
        }}}
        """

        const val NEXT_COLLECTIONS_JSON = """
        {"contents":{"twoColumnWatchNextResults":{"secondaryResults":{"secondaryResults":{"results":[
          {"videoRenderer":{
            "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
            "ownerText":{"runs":[{"text":"Related Channel"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
            "lengthText":{"simpleText":"5:00"}
          }},
          {"playlistRenderer":{
            "playlistId":"PLmix1","title":{"simpleText":"Mix - Related"},
            "longBylineText":{"runs":[{"text":"YouTube"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
            "videoCountText":{"runs":[{"text":"25"}]}
          }},
          {"reelShelfRenderer":{
            "title":{"simpleText":"Shorts"},
            "items":[{"reelItemRenderer":{
              "videoId":"short1","headline":{"simpleText":"A short"},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/short1/oar2.jpg","width":270,"height":480}]},
              "viewCountText":{"simpleText":"1K views"}
            }}]
          }},
          {"videoRenderer":{
            "videoId":"rel2","title":{"runs":[{"text":"Related two"}]},
            "ownerText":{"runs":[{"text":"Related Channel"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel2/hqdefault.jpg","width":168,"height":94}]},
            "lengthText":{"simpleText":"6:00"}
          }}
        ]}}}}}
        """

        const val NEXT_ENGAGEMENT_JSON = """
        {"contents":{"twoColumnWatchNextResults":{
          "results":{"results":{"contents":[
            {"videoPrimaryInfoRenderer":{"videoActions":{"menuRenderer":{"topLevelButtons":[
              {"segmentedLikeDislikeButtonViewModel":{
                "likeButtonViewModel":{"likeButtonViewModel":{"toggleButtonViewModel":{
                  "defaultButtonViewModel":{"buttonViewModel":{"title":"1.2K"}},
                  "toggledButtonViewModel":{"buttonViewModel":{"title":"1.2K"}}
                }}},
                "dislikeButtonViewModel":{"dislikeButtonViewModel":{"toggleButtonViewModel":{
                  "defaultButtonViewModel":{"buttonViewModel":{"title":""}}
                }}}
              }}
            ]}}}},
            {"itemSectionRenderer":{"targetId":"comments-section","contents":[
              {"commentsHeaderRenderer":{"countText":{"runs":[{"text":"1,234"}]}}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"COMMENTS_TOKEN"}}}}
            ]}}
          ]}},
          "secondaryResults":{"secondaryResults":{"results":[
            {"videoRenderer":{
              "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
              "ownerText":{"runs":[{"text":"Related Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"5:00"}
            }},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEXT_TOKEN"}}}}
          ]}}
        }}}
        """

        const val NEXT_LIKE_RENDERER_JSON = """
        {"contents":{"twoColumnWatchNextResults":{
          "results":{"results":{"contents":[
            {"videoPrimaryInfoRenderer":{"videoActions":{"menuRenderer":{"topLevelButtons":[
              {"segmentedLikeDislikeButtonRenderer":{
                "likeButton":{"toggleButtonRenderer":{"defaultText":{"simpleText":"345"}}},
                "dislikeButton":{"toggleButtonRenderer":{"defaultText":{"simpleText":""}}}
              }}
            ]}}}}
          ]}},
          "secondaryResults":{"secondaryResults":{"results":[
            {"videoRenderer":{
              "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
              "ownerText":{"runs":[{"text":"Related Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"5:00"}
            }}
          ]}}
        }}}
        """

        const val COMMENTS_JSON = """
        {"onResponseReceivedEndpoints":[{"appendContinuationItemsAction":{"continuationItems":[
          {"commentsHeaderRenderer":{"countText":{"runs":[{"text":"1,234"}]},
            "sortMenu":{"sortFilterSubMenuRenderer":{"subMenuItems":[
              {"title":{"runs":[{"text":"Top"}]},"selected":true,
               "serviceEndpoint":{"continuationCommand":{"token":"SORT_TOP"}}},
              {"title":{"runs":[{"text":"Newest"}]},"selected":false,
               "serviceEndpoint":{"continuationCommand":{"token":"SORT_NEWEST"}}}
            ]}}}},
          {"commentThreadRenderer":{
            "comment":{"commentRenderer":{
              "commentId":"c1",
              "authorText":{"runs":[{"text":"@viewer","navigationEndpoint":{"browseEndpoint":{"browseId":"UCviewer"}}}]},
              "authorThumbnail":{"thumbnails":[
                {"url":"https://x/c48.jpg","width":48,"height":48},
                {"url":"https://x/c88.jpg","width":88,"height":88}]},
              "publishedTimeText":{"runs":[{"text":"2 days ago"}]},
              "contentText":{"runs":[{"text":"Great video!"}]},
              "voteCount":{"simpleText":"56"},
              "pinnedCommentBadge":{"pinnedCommentBadgeRenderer":{}}
            }},
            "replies":{"commentRepliesRenderer":{
              "viewReplies":{"buttonRenderer":{"text":{"runs":[{"text":"12 replies"}]}}},
              "contents":[
                {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"REPLIES_TOKEN"}}}}
              ]
            }}
          }},
          {"commentThreadRenderer":{"comment":{"commentRenderer":{
            "commentId":"broken","authorText":{"simpleText":"@nobody"}
          }}}},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"COMMENTS_PAGE_2"}}}}
        ]}}]}
        """

        const val COMMENTS_ENTITY_JSON = """
        {"frameworkUpdates":{"entityBatchUpdate":{"mutations":[
          {"payload":{"commentEntityPayload":{
            "key":"k1",
            "properties":{"commentId":"ec1","content":{"content":"Entity comment"},
              "publishedTime":"3 days ago","isPinned":false},
            "author":{"displayName":"@entity","channelId":"UCent",
              "avatarThumbnailUrl":"https://x/e.jpg"},
            "toolbar":{"likeCountNotliked":"42","replyCount":"5 replies"}
          }}}
        ]}},
        "onResponseReceivedEndpoints":[{"reloadContinuationItemsCommand":{"continuationItems":[
          {"commentThreadRenderer":{"commentViewModel":{"commentViewModel":{"commentKey":"k1"}}}}
        ]}}]}
        """

        const val TIMED_COMMENTS_JSON = """
        {"frameworkUpdates":{"entityBatchUpdate":{"mutations":[
          {"payload":{"commentEntityPayload":{
            "key":"tk1",
            "properties":{"commentId":"tc1","content":{"content":"At the drop"},
              "publishedTime":"1 day ago","isPinned":false},
            "author":{"displayName":"@timed","channelId":"UCtimed",
              "avatarThumbnailUrl":"https://x/t.jpg"},
            "toolbar":{"likeCountNotliked":"9","replyCount":""}
          }}},
          {"payload":{"commentEntityPayload":{
            "key":"tk2",
            "properties":{"commentId":"tc2","content":{"content":"Later still"},
              "publishedTime":"2 days ago","isPinned":false},
            "author":{"displayName":"@later","channelId":"UClater",
              "avatarThumbnailUrl":"https://x/l.jpg"},
            "toolbar":{"likeCountNotliked":"3","replyCount":""}
          }}},
          {"payload":{"timedMarkersListSyncEntity":{
            "timedListData":{"sections":[
              {"timedSyncDataList":[
                {"syncItemId":"timed_comments_welcome_sync_id","videoTimeMs":"0"},
                {"syncItemId":"tc1","videoTimeMs":"65000"},
                {"syncItemId":"tc2","videoTimeMs":"125000"}
              ]}
            ]}
          }}}
        ]}}}
        """

        const val COMMENT_REPLIES_JSON = """
        {"onResponseReceivedEndpoints":[{"appendContinuationItemsAction":{"continuationItems":[
          {"commentThreadRenderer":{"comment":{"commentRenderer":{
            "commentId":"r1",
            "authorText":{"runs":[{"text":"@first","navigationEndpoint":{"browseEndpoint":{"browseId":"UCfirst"}}}]},
            "authorThumbnail":{"thumbnails":[{"url":"https://x/r48.jpg","width":48,"height":48}]},
            "publishedTimeText":{"runs":[{"text":"1 day ago"}]},
            "contentText":{"runs":[{"text":"First reply"}]},
            "voteCount":{"simpleText":"7"}
          }}}},
          {"commentThreadRenderer":{"comment":{"commentRenderer":{
            "commentId":"r2",
            "authorText":{"simpleText":"@second"},
            "publishedTimeText":{"simpleText":"12 hours ago"},
            "contentText":{"simpleText":"Second reply"}
          }}}},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"REPLIES_PAGE_2"}}}}
        ]}}]}
        """

        const val CHANNEL_JSON = """
        {"metadata":{"channelMetadataRenderer":{
          "externalId":"UCch1","title":"A Channel",
          "avatar":{"thumbnails":[
            {"url":"https://x/a88.jpg","width":88,"height":88},
            {"url":"https://x/a176.jpg","width":176,"height":176}]}
        }},
        "header":{"c4TabbedHeaderRenderer":{
          "avatar":{"thumbnails":[{"url":"https://x/a88.jpg","width":88,"height":88}]},
          "subscriberCountText":{"simpleText":"10K subscribers"}
        }},
        "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"cv1","title":{"runs":[{"text":"Channel video one"}]},
              "ownerText":{"runs":[{"text":"A Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/cv1/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"8:15"},
              "viewCountText":{"simpleText":"100K views"},
              "publishedTimeText":{"simpleText":"1 week ago"}
            }}}},
            {"richItemRenderer":{"content":{"videoRenderer":{
              "videoId":"cv2","title":{"runs":[{"text":"Channel video two"}]},
              "ownerText":{"runs":[{"text":"A Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/cv2/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"3:20"}
            }}}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CH_TOKEN"}}}}
          ]}}}},
          {"tabRenderer":{
            "title":{"simpleText":"Community"},
            "endpoint":{
              "browseEndpoint":{"browseId":"UCch1","params":"TAB_POSTS_PARAMS"},
              "commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/community"}}
            },
            "content":{"sectionListRenderer":{"contents":[]}}
          }},
          {"tabRenderer":{
            "title":{"simpleText":"Shorts"},
            "endpoint":{
              "browseEndpoint":{"browseId":"UCch1","params":"TAB_SHORTS_PARAMS"},
              "commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/shorts"}}
            },
            "content":{"richGridRenderer":{"contents":[]}}
          }}
        ]}}}
        """

        const val CHANNEL_SHORTS_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"title":{"simpleText":"Videos"},
            "endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/videos"}}},
            "content":{"richGridRenderer":{"contents":[
              {"richItemRenderer":{"content":{"videoRenderer":{
                "videoId":"notThis","title":{"runs":[{"text":"Latest upload"}]}
              }}}}
            ]}}}},
          {"tabRenderer":{"title":{"simpleText":"Shorts"},"selected":true,
            "endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/shorts"}}},
            "content":{"richGridRenderer":{"contents":[
              {"richItemRenderer":{"content":{"shortsLockupViewModel":{
                "onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"csh1"}}},
                "overlayMetadata":{
                  "primaryText":{"content":"Channel short one"},
                  "secondaryText":{"content":"3.4M views"}
                },
                "thumbnailViewModel":{"thumbnailViewModel":{"image":{"thumbnails":[
                  {"url":"https://i.ytimg.com/vi/csh1/oar2.jpg","width":210,"height":372}]}}}
              }}}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CSH_TOKEN"}}}}
            ]}}}}
        ]}}}
        """

        const val CHANNEL_SEARCH_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"title":{"simpleText":"Videos"},
            "endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/videos"}}},
            "content":{"richGridRenderer":{"contents":[
              {"richItemRenderer":{"content":{"videoRenderer":{
                "videoId":"notThis","title":{"runs":[{"text":"Latest upload"}]}
              }}}}
            ]}}}},
          {"expandableTabRenderer":{"title":{"simpleText":"Search"},"selected":true,
            "endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/search?query=rice"}}},
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"videoRenderer":{
                  "videoId":"cs1","title":{"runs":[{"text":"Cooking rice properly"}]},
                  "ownerText":{"runs":[{"text":"A Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/cs1/hqdefault.jpg","width":168,"height":94}]},
                  "lengthText":{"simpleText":"6:40"},
                  "viewCountText":{"simpleText":"20K views"},
                  "publishedTimeText":{"simpleText":"2 weeks ago"}
                }},
                {"playlistRenderer":{
                  "playlistId":"PLrice","title":{"simpleText":"Rice recipes"},
                  "longBylineText":{"runs":[{"text":"A Channel"}]},
                  "thumbnail":{"thumbnails":[{"url":"https://x/pl.jpg","width":168,"height":94}]},
                  "videoCountText":{"simpleText":"9 videos"}
                }}
              ]}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CS_TOKEN"}}}}
            ]}}}}
        ]}}}
        """

        const val CHANNEL_SEARCH_EMPTY_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"title":{"simpleText":"Search"},"selected":true,
            "endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/channel/UCch1/search?query=zzz"}}},
            "content":{"sectionListRenderer":{"contents":[
              {"itemSectionRenderer":{"contents":[
                {"messageRenderer":{"text":{"simpleText":"No results found"}}}
              ]}}
            ]}}}}
        ]}}}
        """

        const val CHANNEL_SEARCH_MORE_JSON = """
        {"onResponseReceivedEndpoints":[
          {"appendContinuationItemsAction":{"continuationItems":[
            {"itemSectionRenderer":{"contents":[
              {"videoRenderer":{
                "videoId":"cs2","title":{"runs":[{"text":"Rice pudding"}]},
                "ownerText":{"runs":[{"text":"A Channel"}]},
                "lengthText":{"simpleText":"4:05"}
              }}
            ]}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CS_TOKEN_2"}}}}
          ]}}
        ]}
        """

        const val COMMUNITY_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "postId":"Ugkxpost1",
              "authorText":{"runs":[{"text":"A Channel","navigationEndpoint":{"browseEndpoint":{"browseId":"UCch1"}}}]},
              "authorThumbnail":{"thumbnails":[
                {"url":"https://x/a48.jpg","width":48,"height":48},
                {"url":"https://x/a88.jpg","width":88,"height":88}]},
              "contentText":{"runs":[{"text":"Hello community!"}]},
              "backstageAttachment":{"postMultiImageRenderer":{"images":[
                {"backstageImageRenderer":{"image":{"thumbnails":[
                  {"url":"https://x/p1s.jpg","width":320,"height":180},
                  {"url":"https://x/p1.jpg","width":1280,"height":720}]}}},
                {"backstageImageRenderer":{"image":{"thumbnails":[
                  {"url":"https://x/p2.jpg","width":1280,"height":720}]}}}
              ]}},
              "voteCount":{"simpleText":"1.2K"},
              "actionButtons":{"commentActionButtonsRenderer":{"replyButton":{"buttonRenderer":{
                "text":{"simpleText":"45 comments"},
                "navigationEndpoint":{"browseEndpoint":{"params":"COMMENT_PARAMS_1"}}
              }}}},
              "publishedTimeText":{"simpleText":"2 days ago"}
            }}}},
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "postId":"Ugkxpost2",
              "authorText":{"simpleText":"A Channel"},
              "contentText":{"runs":[{"text":"Which one?"}]},
              "backstageAttachment":{"pollRenderer":{
                "choices":[
                  {"text":{"simpleText":"Option A"},"voteRatioIfSelected":0.6,"numVotes":{"simpleText":"120 votes"}},
                  {"text":{"simpleText":"Option B"},"voteRatioIfSelected":0.4,"votePercentageIfSelected":{"simpleText":"40%"}}
                ],
                "totalVotes":{"simpleText":"200 votes"}
              }},
              "voteCount":{"simpleText":"300"},
              "actionButtons":{"commentActionButtonsRenderer":{"replyButton":{"buttonRenderer":{
                "text":{"simpleText":"10 comments"},
                "navigationEndpoint":{"signInEndpoint":{"nextEndpoint":{"browseEndpoint":{"params":"COMMENT_PARAMS_2"}}}}
              }}}},
              "publishedTimeText":{"simpleText":"5 days ago"}
            }}}},
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "postId":"Ugkxpost3",
              "authorText":{"simpleText":"A Channel"},
              "contentText":{"runs":[{"text":"Watch this"}]},
              "backstageAttachment":{"videoRenderer":{
                "videoId":"sv1","title":{"runs":[{"text":"Shared video"}]},
                "ownerText":{"runs":[{"text":"A Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/sv1/hqdefault.jpg","width":168,"height":94}]},
                "lengthText":{"simpleText":"4:30"},
                "viewCountText":{"simpleText":"50K views"},
                "publishedTimeText":{"simpleText":"3 months ago"}
              }},
              "voteCount":{"simpleText":"800"},
              "publishedTimeText":{"simpleText":"1 week ago"}
            }}}},
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "contentText":{"runs":[{"text":"No id here"}]}
            }}}},
            {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"POSTS_TOKEN"}}}}
          ]}}}}
        ]}}}
        """

        const val POST_JSON = """
        {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"backstagePostThreadRenderer":{"post":{"backstagePostRenderer":{
              "postId":"Ugkxonly1",
              "authorText":{"simpleText":"Solo Channel"},
              "contentText":{"runs":[{"text":"Just this post"}]},
              "voteCount":{"simpleText":"5"},
              "publishedTimeText":{"simpleText":"1 hour ago"}
            }}}}
          ]}}}}
        ]}}}
        """

        const val PLAYLIST_JSON = """
        {"header":{"playlistHeaderRenderer":{
          "title":{"simpleText":"A Playlist"},
          "byline":{"runs":[{"text":"A Channel"}]},
          "numVideosText":{"simpleText":"12 videos"}
        }},
        "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"itemSectionRenderer":{"contents":[
              {"playlistVideoRenderer":{
                "videoId":"pv1","title":{"runs":[{"text":"Playlist video one"}]},
                "shortBylineText":{"runs":[{"text":"A Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/pv1/hqdefault.jpg","width":168,"height":94}]},
                "lengthText":{"simpleText":"4:30"},
                "videoInfo":{"runs":[{"text":"50K views"},{"text":" • "},{"text":"3 months ago"}]}
              }},
              {"playlistVideoRenderer":{
                "videoId":"pv2","title":{"runs":[{"text":"Playlist video two"}]},
                "shortBylineText":{"runs":[{"text":"A Channel"}]},
                "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/pv2/hqdefault.jpg","width":168,"height":94}]},
                "lengthText":{"simpleText":"2:10"}
              }},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"PL_TOKEN"}}}}
            ]}}
          ]}}}}
        ]}}}
        """

        const val PLAYLIST_CONT_JSON = """
        {"continuationContents":{"playlistVideoListContinuation":{"contents":[
          {"playlistVideoRenderer":{
            "videoId":"pv3","title":{"runs":[{"text":"Playlist video three"}]},
            "shortBylineText":{"runs":[{"text":"A Channel"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/pv3/hqdefault.jpg","width":168,"height":94}]},
            "lengthText":{"simpleText":"6:00"}
          }},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"PL_TOKEN_2"}}}}
        ]}}}
        """

        const val NEXT_LIVE_CHAT_JSON = """
        {"contents":{"twoColumnWatchNextResults":{
          "conversationBar":{"liveChatRenderer":{
            "continuations":[{"reloadContinuationData":{"continuation":"CHAT_SEED"}}],
            "isReplay":true
          }},
          "secondaryResults":{"secondaryResults":{"results":[
            {"videoRenderer":{
              "videoId":"rel1","title":{"runs":[{"text":"Related one"}]},
              "ownerText":{"runs":[{"text":"Related Channel"}]},
              "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/rel1/hqdefault.jpg","width":168,"height":94}]},
              "lengthText":{"simpleText":"5:00"}
            }}
          ]}}
        }}}
        """

        const val LIVE_CHAT_JSON = """
        {"continuationContents":{"liveChatContinuation":{
          "continuations":[{"timedContinuationData":{"continuation":"CHAT_PAGE_2","timeoutMs":4000}}],
          "actions":[
            {"addChatItemAction":{"item":{"liveChatTextMessageRenderer":{
              "id":"m1",
              "authorName":{"simpleText":"@fan"},
              "authorExternalChannelId":"UCfan",
              "authorPhoto":{"thumbnails":[
                {"url":"https://x/f32.jpg","width":32,"height":32},
                {"url":"https://x/f64.jpg","width":64,"height":64}]},
              "timestampText":{"simpleText":"12:01 PM"},
              "authorBadges":[{"liveChatAuthorBadgeRenderer":{"tooltip":"Moderator"}}],
              "message":{"runs":[
                {"text":"Great stream "},
                {"emoji":{"emojiId":"smile","shortcuts":[":smile:"]}}
              ]}
            }}}},
            {"addChatItemAction":{"item":{"liveChatPaidMessageRenderer":{
              "id":"m2",
              "authorName":{"simpleText":"@giver"},
              "purchaseAmountText":{"simpleText":"$5.00"},
              "message":{"runs":[{"text":"Keep it up"}]}
            }}}},
            {"addChatItemAction":{"item":{"liveChatMembershipItemRenderer":{
              "id":"m3",
              "authorName":{"simpleText":"@new"},
              "headerSubtext":{"runs":[{"text":"Welcome to Member"}]}
            }}}},
            {"addChatItemAction":{"item":{"liveChatPlaceholderItemRenderer":{"id":"ph1"}}}}
          ]
        }}}
        """

        const val CHAT_REPLAY_JSON = """
        {"continuationContents":{"liveChatContinuation":{
          "continuations":[
            {"liveChatReplayContinuationData":{"continuation":"REPLAY_PAGE_2"}},
            {"playerSeekContinuationData":{"continuation":"SEEK_TOKEN"}}
          ],
          "actions":[
            {"replayChatItemAction":{"videoOffsetTimeMsec":"61000","actions":[
              {"addChatItemAction":{"item":{"liveChatTextMessageRenderer":{
                "id":"r1","authorName":{"simpleText":"@early"},
                "message":{"runs":[{"text":"First replay line"}]}
              }}}}
            ]}},
            {"replayChatItemAction":{"videoOffsetTimeMsec":"125000","actions":[
              {"addChatItemAction":{"item":{"liveChatTextMessageRenderer":{
                "id":"r2","authorName":{"simpleText":"@later"},
                "message":{"runs":[{"text":"Second replay line"}]}
              }}}}
            ]}}
          ]
        }}}
        """

        const val REEL_CHAIN_JSON = """
        {"entries":[
          {"command":{"reelWatchEndpoint":{
            "videoId":"rc1",
            "thumbnail":{"thumbnails":[
              {"url":"https://i.ytimg.com/vi/rc1/oardefault.jpg","width":270,"height":480},
              {"url":"https://i.ytimg.com/vi/rc1/oar2.jpg","width":405,"height":720}]}
          }}},
          {"command":{"reelWatchEndpoint":{
            "videoId":"ad1","videoType":"REEL_VIDEO_TYPE_AD",
            "adClientParams":{"isAd":true}
          }}},
          {"command":{"reelWatchEndpoint":{"videoId":"rc2"}}}
        ],"continuation":"REEL_TOKEN_1"}
        """

        const val REEL_CHAIN_WRAPPED_JSON = """
        {"entries":[
          {"command":{"reelWatchEndpoint":{"videoId":"rc3"}}},
          {"command":{"reelWatchEndpoint":{"videoId":"rc3"}}},
          {"command":{"reelWatchEndpoint":{}}},
          {"command":{}}
        ],"continuationEndpoint":{"reelWatchSequenceEndpoint":{"sequenceParams":"REEL_TOKEN_2"}}}
        """

        const val CHANNEL_CONT_JSON = """
        {"continuationContents":{"richGridContinuation":{"contents":[
          {"richItemRenderer":{"content":{"videoRenderer":{
            "videoId":"cv3","title":{"runs":[{"text":"Channel video three"}]},
            "ownerText":{"runs":[{"text":"A Channel"}]},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/cv3/hqdefault.jpg","width":168,"height":94}]},
            "lengthText":{"simpleText":"6:00"}
          }}}},
          {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"CH_TOKEN_2"}}}}
        ]}}}
        """
    }
}
