package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The NewPipe subscriptions file, checked directly: only channels
 * NewPipe can open are written, the rest are counted as left out,
 * and a file that is not NewPipe's is refused.
 */
class TubeNewPipeSubsTest {

    private fun channel(id: String, name: String) = TubeChannel(
        channelId = id,
        name = name,
        thumbnailUrl = null,
        subscriberText = null,
        videoCountText = null,
    )

    @Test
    fun `export writes only openable channels and counts the rest`() {
        val export = TubeNewPipeSubs.encode(
            listOf(
                channel("UC1234567890123456789012", "Alpha"),
                channel("@beta.channel", ""),
                channel("not-a-channel", "Gamma"),
            ),
            appVersion = "1.2.73",
            appVersionInt = 1273,
        )
        assertEquals(1, export.skipped)
        assertTrue(export.json.contains("\"app_version\":\"1.2.73\""))
        assertTrue(export.json.contains("\"app_version_int\":1273"))
        assertTrue(
            export.json.contains(
                "\"url\":\"https://www.youtube.com/channel/" +
                    "UC1234567890123456789012\"",
            ),
        )
        assertTrue(
            export.json.contains(
                "\"url\":\"https://www.youtube.com/@beta.channel\"",
            ),
        )
        assertTrue(export.json.contains("\"name\":\"@beta.channel\""))
    }

    @Test
    fun `import reads ids handles and legacy links, youtube only`() {
        val entries = TubeNewPipeSubs.decode(
            """
            {"app_version":"0.27.0","app_version_int":1010,"subscriptions":[
              {"service_id":0,"url":"https://www.youtube.com/channel/UC1234567890123456789012","name":" Alpha "},
              {"service_id":0,"url":"https://youtube.com/@beta","name":"Beta"},
              {"service_id":0,"url":"https://www.youtube.com/user/oldname","name":"Old"},
              {"service_id":0,"url":"https://www.youtube.com/c/custom","name":"Custom"},
              {"service_id":1,"url":"https://www.youtube.com/channel/UC1234567890123456789012","name":"Other"},
              {"service_id":0,"url":"https://example.com/channel/UC1234567890123456789012","name":"Nope"},
              {"service_id":0,"url":"https://www.youtube.com/@beta","name":"Beta again"}
            ]}
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                TubeNewPipeEntry(
                    TubeNewPipeRef.Id("UC1234567890123456789012"), "Alpha",
                ),
                TubeNewPipeEntry(TubeNewPipeRef.Handle("beta"), "Beta"),
                TubeNewPipeEntry(
                    TubeNewPipeRef.Legacy(
                        "https://www.youtube.com/user/oldname",
                    ),
                    "Old",
                ),
                TubeNewPipeEntry(
                    TubeNewPipeRef.Legacy(
                        "https://www.youtube.com/c/custom",
                    ),
                    "Custom",
                ),
            ),
            entries,
        )
    }

    @Test
    fun `a file that is not newpipe is refused`() {
        assertNull(TubeNewPipeSubs.decode("not json"))
        assertNull(TubeNewPipeSubs.decode("""{"app":"mh_tube"}"""))
        assertNull(TubeNewPipeSubs.decode("""{"subscriptions":"no"}"""))
    }

    @Test
    fun `export then import keeps the same channels`() {
        val export = TubeNewPipeSubs.encode(
            listOf(channel("UC1234567890123456789012", "Alpha")),
            appVersion = "1.0",
            appVersionInt = 1,
        )
        val entries = TubeNewPipeSubs.decode(export.json)
        assertEquals(
            listOf(
                TubeNewPipeEntry(
                    TubeNewPipeRef.Id("UC1234567890123456789012"), "Alpha",
                ),
            ),
            entries,
        )
    }
}
