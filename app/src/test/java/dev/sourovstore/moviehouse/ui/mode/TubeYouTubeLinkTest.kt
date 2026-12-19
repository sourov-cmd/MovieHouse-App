package dev.sourovstore.moviehouse.ui.mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pasted links open what they name, the way Flow reads them. */
class TubeYouTubeLinkTest {

    @Test fun `post link opens the post`() {
        assertEquals(
            TubeYouTubeLink.Post("UgkxAbCdEfGh1234"),
            TubeYouTubeLink.parse("https://www.youtube.com/post/UgkxAbCdEfGh1234"),
        )
    }

    @Test fun `album browse link opens the album`() {
        assertEquals(
            TubeYouTubeLink.Album("MPREb_abc123XYZ"),
            TubeYouTubeLink.parse("https://music.youtube.com/browse/MPREb_abc123XYZ"),
        )
    }

    @Test fun `music playlist and album playlist are music`() {
        assertEquals(
            TubeYouTubeLink.Playlist("PLabc123XYZ", isMusic = true),
            TubeYouTubeLink.parse("https://music.youtube.com/playlist?list=PLabc123XYZ"),
        )
        assertEquals(
            TubeYouTubeLink.Playlist("OLAK5uy_abc123", isMusic = true),
            TubeYouTubeLink.parse("https://www.youtube.com/playlist?list=OLAK5uy_abc123"),
        )
    }

    @Test fun `music watch link is a music video with its list`() {
        assertEquals(
            TubeYouTubeLink.Video(
                "dQw4w9WgXcQ", isShort = false, isMusic = true,
                playlistId = "PLabc123XYZ",
            ),
            TubeYouTubeLink.parse(
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc123XYZ",
            ),
        )
        assertEquals("PLabc123XYZ", tubeMusicLinkQueueId("PLabc123XYZ"))
        assertEquals("RDAMVMdQw4w9WgXcQ", tubeMusicLinkQueueId("RDAMVMdQw4w9WgXcQ"))
        assertNull(tubeMusicLinkQueueId("LL"))
        assertNull(tubeMusicLinkQueueId("WL"))
        assertNull(tubeMusicLinkQueueId("LM"))
        assertNull(tubeMusicLinkQueueId(null))
    }

    @Test fun `watch link list is the queue unless account or mix`() {
        assertEquals(
            TubeYouTubeLink.Video(
                "dQw4w9WgXcQ", isShort = false, isMusic = false,
                playlistId = "PLabc123XYZ",
            ),
            TubeYouTubeLink.parse(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabc123XYZ",
            ),
        )
        assertEquals("PLabc123XYZ", tubeWatchLinkQueueId("PLabc123XYZ"))
        assertEquals("RDCLAK5uy_abc", tubeWatchLinkQueueId("RDCLAK5uy_abc"))
        assertNull(tubeWatchLinkQueueId("RDdQw4w9WgXcQ"))
        assertNull(tubeWatchLinkQueueId("LL"))
        assertNull(tubeWatchLinkQueueId("WL"))
        assertNull(tubeWatchLinkQueueId("LM"))
        assertNull(tubeWatchLinkQueueId(null))
    }

    @Test fun `front-end links name the same video`() {
        assertEquals(
            TubeYouTubeLink.Video("dQw4w9WgXcQ", isShort = false),
            TubeYouTubeLink.parse("https://piped.video/watch?v=dQw4w9WgXcQ"),
        )
        assertEquals(
            TubeYouTubeLink.Video("dQw4w9WgXcQ", isShort = true),
            TubeYouTubeLink.parse("https://yewtu.be/shorts/dQw4w9WgXcQ"),
        )
    }

    @Test fun `share message around a link still finds it`() {
        assertEquals(
            TubeYouTubeLink.Video("dQw4w9WgXcQ", isShort = false),
            TubeYouTubeLink.parse("watch this https://youtu.be/dQw4w9WgXcQ."),
        )
    }

    @Test fun `mix stands unsupported`() {
        assertEquals(
            TubeYouTubeLink.Unsupported,
            TubeYouTubeLink.parse("https://www.youtube.com/playlist?list=RDdQw4w9WgXcQ"),
        )
    }

    @Test fun `account lists open this phone's lists`() {
        assertEquals(
            TubeYouTubeLink.Playlist("LL", isMusic = false),
            TubeYouTubeLink.parse("https://www.youtube.com/playlist?list=LL"),
        )
        assertEquals(
            TubeYouTubeLink.Playlist("WL", isMusic = false),
            TubeYouTubeLink.parse("https://www.youtube.com/playlist?list=WL"),
        )
        assertEquals(
            TubeAccountList.LIKED_VIDEOS, tubeAccountListDestination("LL"),
        )
        assertEquals(
            TubeAccountList.WATCH_LATER, tubeAccountListDestination("WL"),
        )
        assertEquals(
            TubeAccountList.LIKED_MUSIC, tubeAccountListDestination("LM"),
        )
        assertNull(tubeAccountListDestination("PLabc123XYZ"))
    }

    @Test fun `words and unknown pages stay words`() {
        assertNull(TubeYouTubeLink.parse("lofi beats to study"))
        assertNull(TubeYouTubeLink.parse("https://www.youtube.com/feed/subscriptions"))
        assertNull(TubeYouTubeLink.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
    }
}
