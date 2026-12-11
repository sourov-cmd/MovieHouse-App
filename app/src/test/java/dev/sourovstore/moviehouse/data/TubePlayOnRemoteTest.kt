package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The PlayOn remote-control wire rules, checked directly — no Android,
 * no socket: the pairing payload, the command/reply codecs and their
 * refusal bands are pure, so the tests run on the plain JUnit runner.
 * The socket, camera and player around them are proved live.
 */
class TubePlayOnRemoteTest {

    private val token = "0123456789abcdef0123456789abcdef"

    @Test
    fun `a PlayOn pairing round-trips through the QR text`() {
        val pairing = TubeLanPairing("192.168.1.20", 51234, token, "Pixel 8 Pro")
        assertEquals(
            pairing,
            TubePlayOnRemote.decodePairing(TubePlayOnRemote.encodePairing(pairing)),
        )
    }

    @Test
    fun `a sync code is not a PlayOn code and the other way round`() {
        val pairing = TubeLanPairing("192.168.1.20", 51234, token, "Phone")
        assertNull(TubePlayOnRemote.decodePairing(TubeLanSync.encodePairing(pairing)))
        assertNull(TubeLanSync.decodePairing(TubePlayOnRemote.encodePairing(pairing)))
    }

    @Test
    fun `a pairing outside the local network or broken is refused`() {
        assertNull(
            TubePlayOnRemote.decodePairing(
                "mhtube://playon/1?h=8.8.8.8&p=51234&t=$token&n=Phone",
            ),
        )
        assertNull(
            TubePlayOnRemote.decodePairing(
                "mhtube://playon/1?h=192.168.1.20&p=80&t=$token&n=Phone",
            ),
        )
        assertNull(
            TubePlayOnRemote.decodePairing(
                "mhtube://playon/1?h=192.168.1.20&p=51234&t=short&n=Phone",
            ),
        )
        assertNull(TubePlayOnRemote.decodePairing("https://example.com/playon"))
        assertNull(TubePlayOnRemote.decodePairing(""))
    }

    @Test
    fun `every command round-trips`() {
        val commands = listOf(
            TubePlayOnCommand.Open("abc123XYZ-_", "A title", 754_000),
            TubePlayOnCommand.Play,
            TubePlayOnCommand.Pause,
            TubePlayOnCommand.SeekTo(60_000),
            TubePlayOnCommand.Nudge(-10_000),
            TubePlayOnCommand.Nudge(10_000),
            TubePlayOnCommand.Ping,
            TubePlayOnCommand.Bye,
        )
        for (command in commands) {
            assertEquals(
                command,
                TubePlayOnRemote.decodeCommand(TubePlayOnRemote.encodeCommand(command)),
            )
        }
    }

    @Test
    fun `commands outside the bands are refused, not clamped`() {
        // A video id outside YouTube's shape.
        assertNull(
            TubePlayOnRemote.decodeCommand(
                """{"type":"open","videoId":"a b!","title":"x","positionMs":0}""",
            ),
        )
        assertNull(
            TubePlayOnRemote.decodeCommand(
                """{"type":"open","videoId":"abc","title":"x","positionMs":0}""",
            ),
        )
        // A place past twelve hours, and a negative one.
        assertNull(
            TubePlayOnRemote.decodeCommand(
                """{"type":"seek","positionMs":${TubePlayOnRemote.MAX_POSITION_MS + 1}}""",
            ),
        )
        assertNull(
            TubePlayOnRemote.decodeCommand("""{"type":"seek","positionMs":-1}"""),
        )
        // A nudge past an hour, and a zero nudge.
        assertNull(
            TubePlayOnRemote.decodeCommand(
                """{"type":"nudge","deltaMs":${TubePlayOnRemote.MAX_NUDGE_MS + 1}}""",
            ),
        )
        assertNull(
            TubePlayOnRemote.decodeCommand("""{"type":"nudge","deltaMs":0}"""),
        )
        // Unknown and broken shapes.
        assertNull(TubePlayOnRemote.decodeCommand("""{"type":"volume","level":3}"""))
        assertNull(TubePlayOnRemote.decodeCommand("not json"))
        assertNull(TubePlayOnRemote.decodeCommand("""{"type":"open"}"""))
    }

    @Test
    fun `an open title is capped at two hundred characters`() {
        val decoded = TubePlayOnRemote.decodeCommand(
            TubePlayOnRemote.encodeCommand(
                TubePlayOnCommand.Open("abc123XYZ-_", "x".repeat(500), 0),
            ),
        ) as TubePlayOnCommand.Open
        assertEquals(200, decoded.title.length)
    }

    @Test
    fun `every reply round-trips`() {
        val replies = listOf(
            TubePlayOnReply.Accepted,
            TubePlayOnReply.Declined,
            TubePlayOnReply.State("abc123XYZ-_", "A title", true, 61_000, 754_000),
            TubePlayOnReply.State(null, "", false, 0, 0),
        )
        for (reply in replies) {
            assertEquals(
                reply,
                TubePlayOnRemote.decodeReply(TubePlayOnRemote.encodeReply(reply)),
            )
        }
    }

    @Test
    fun `a broken reply is refused and a bad state id reads as nothing open`() {
        assertNull(TubePlayOnRemote.decodeReply("""{"type":"maybe"}"""))
        assertNull(TubePlayOnRemote.decodeReply("not json"))
        val state = TubePlayOnRemote.decodeReply(
            """{"type":"state","videoId":"a b!","title":"x","playing":true,""" +
                """"positionMs":5,"durationMs":9}""",
        ) as TubePlayOnReply.State
        assertNull(state.videoId)
        assertEquals(true, state.playing)
    }
}
