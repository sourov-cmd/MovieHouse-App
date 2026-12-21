package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The YouTube Takeout subscriptions CSV and the LibreTube backup
 * JSON, checked directly: header skipped in any language, commas in
 * titles kept, empty rows dropped, wrong shape refused.
 */
class TubeSubsFileTest {

    @Test
    fun `youtube csv skips header and keeps commas in titles`() {
        val csv = "Channel ID,Channel URL,Channel title\n" +
            "UCaaa,https://www.youtube.com/channel/UCaaa,Alpha, Beta\n" +
            "UCbbb,https://www.youtube.com/channel/UCbbb,\"Quoted\"\n" +
            ",https://example.com,No id\n" +
            "UCccc,https://example.com,\n" +
            "UCaaa,https://www.youtube.com/channel/UCaaa,Duplicate\n"
        val channels = TubeSubsFile.decodeYouTubeCsv(csv)
        assertEquals(2, channels.size)
        assertEquals("UCaaa", channels[0].channelId)
        assertEquals("Alpha, Beta", channels[0].name)
        assertEquals("Quoted", channels[1].name)
    }

    @Test
    fun `libretube json reads id name avatar and drops empty ids`() {
        val json = """{"subscriptions":[
            {"channelId":"UCaaa","name":"Alpha","avatar":"https://img/a.jpg"},
            {"channelId":"","name":"Nobody","avatar":""},
            {"channelId":"UCbbb","name":"","avatar":""}
        ]}"""
        val channels = TubeSubsFile.decodeLibreTube(json)
        assertEquals(2, channels?.size)
        assertEquals("https://img/a.jpg", channels?.get(0)?.thumbnailUrl)
        assertEquals("", channels?.get(1)?.name)
    }

    @Test
    fun `libretube refuses a file that is not its shape`() {
        assertNull(TubeSubsFile.decodeLibreTube("""{"app_version":"1"}"""))
        assertNull(TubeSubsFile.decodeLibreTube("not json"))
    }
}
