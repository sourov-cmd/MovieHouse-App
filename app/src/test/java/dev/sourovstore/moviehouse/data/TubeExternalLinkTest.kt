package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** YouTube links tapped outside the app name their MH Tube target. */
class TubeExternalLinkTest {

    @Test
    fun `watch shorts live embed and short links open the video`() {
        val video = TubeExternalTarget.Video("dQw4w9WgXcQ")
        assertEquals(video, TubeExternalLink.parse(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"))
        assertEquals(video, TubeExternalLink.parse(
            "https://m.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals(video, TubeExternalLink.parse(
            "https://youtube.com/live/dQw4w9WgXcQ?si=abc"))
        assertEquals(video, TubeExternalLink.parse(
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertEquals(video, TubeExternalLink.parse(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(video, TubeExternalLink.parse(
            "https://youtu.be/dQw4w9WgXcQ?si=abc"))
    }

    @Test
    fun `playlist and channel links open their pages`() {
        assertEquals(
            TubeExternalTarget.Playlist("PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"),
            TubeExternalLink.parse(
                "https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"),
        )
        assertEquals(
            TubeExternalTarget.Channel("UCxxxxxxxxxxxxxxxxxxxxxx"),
            TubeExternalLink.parse(
                "https://www.youtube.com/channel/UCxxxxxxxxxxxxxxxxxxxxxx"),
        )
    }

    @Test
    fun `post and handle links open their doors`() {
        assertEquals(
            TubeExternalTarget.Post("Ugkx1234567890"),
            TubeExternalLink.parse(
                "https://www.youtube.com/post/Ugkx1234567890",
            ),
        )
        assertEquals(
            TubeExternalTarget.ChannelUrl(
                "https://www.youtube.com/@somehandle",
            ),
            TubeExternalLink.parse("https://www.youtube.com/@somehandle"),
        )
    }

    fun `anything else is not followed`() {
        assertNull(TubeExternalLink.parse(null))
        assertNull(TubeExternalLink.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(TubeExternalLink.parse("https://www.youtube.com/watch"))
        assertNull(TubeExternalLink.parse("moviehouse://t/123"))
    }
}
