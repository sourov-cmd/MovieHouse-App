package dev.sourovstore.moviehouse.data

import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * MH TUBE — PLAYON REMOTE CONTROL, THE PURE PIECE (owner, 2026-12-11 —
 * night queue 1, PlayOn remote control)
 * =============================================================================
 * The Play on sheet's first piece ([TubePlayOn]) hands a video over as a
 * link. This piece is the other half Flow's PlayOn has: driving the other
 * device — open this video there at this place, then play / pause / seek
 * it from here while it plays there.
 *
 * It rides the Sync pairing's sealed session ([TubeLanHandshake] /
 * [TubeLanSession]) but with its own pairing scheme, so a sync code can
 * never be spent as a remote code or the other way round:
 *
 * 1. The device that will PLAY (the receiver) shows a QR carrying its
 *    private IPv4 address, a fresh port, a fresh 128-bit token and its
 *    name — the same shape as the sync pairing, under
 *    [TubePlayOnRemote.SCHEME]. The code works once and runs out.
 * 2. The controlling device scans it from the watch page's Play on sheet,
 *    both screens show the same 6-digit check code
 *    ([TubeLanSync.checkCode]), and the controller only connects on its
 *    viewer's tap. An address outside the local network is refused
 *    outright, exactly as in sync.
 * 3. After the sealed handshake the receiver's viewer must Allow the
 *    control ([TubePlayOnReply.Accepted] / [TubePlayOnReply.Declined]) —
 *    nobody drives a screen its viewer did not hand over.
 * 4. Then the controller sends [TubePlayOnCommand]s and the receiver
 *    answers every one with its [TubePlayOnReply.State] — what is
 *    playing there, whether it plays, and where it stands — so the
 *    controls here never pretend at a state they have not heard.
 *
 * Every command is validated here, in pure code: a video id outside
 * YouTube's id shape, a place beyond twelve hours, or a nudge beyond an
 * hour is refused, never clamped into something the sender did not ask
 * for. Titles are capped — they are only ever shown while the video
 * loads. Flow's GPL code is not copied; only the behaviour (pair, check,
 * consent, drive) is followed, in our own code.
 */

/** One order from the controlling device to the playing device. */
sealed interface TubePlayOnCommand {
    /** Open [videoId] there, starting at [positionMs]. */
    data class Open(val videoId: String, val title: String, val positionMs: Long) :
        TubePlayOnCommand

    data object Play : TubePlayOnCommand
    data object Pause : TubePlayOnCommand

    /** Jump to an exact place. */
    data class SeekTo(val positionMs: Long) : TubePlayOnCommand

    /** Move by a signed step (the -10 s / +10 s buttons). */
    data class Nudge(val deltaMs: Long) : TubePlayOnCommand

    /** Ask where the other device stands, changing nothing. */
    data object Ping : TubePlayOnCommand

    /** The controller is done; the video there keeps playing. */
    data object Bye : TubePlayOnCommand
}

/** One answer from the playing device. */
sealed interface TubePlayOnReply {
    /** The receiver's viewer allowed the control. */
    data object Accepted : TubePlayOnReply

    /** The receiver's viewer said no; the session ends. */
    data object Declined : TubePlayOnReply

    /**
     * Where the playing device stands. [videoId] is null when nothing is
     * open there yet; [durationMs] is 0 while it is not known.
     */
    data class State(
        val videoId: String?,
        val title: String,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
    ) : TubePlayOnReply
}

object TubePlayOnRemote {
    const val SCHEME = "mhtube://playon/1"

    /** Twelve hours: past any real video, so a bigger place is refused. */
    const val MAX_POSITION_MS = 12L * 60 * 60 * 1000

    /** One nudge moves at most an hour. */
    const val MAX_NUDGE_MS = 60L * 60 * 1000

    /** The QR / pairing-code text the receiver shows. */
    fun encodePairing(pairing: TubeLanPairing): String =
        SCHEME + "?h=" + pairing.host +
            "&p=" + pairing.port +
            "&t=" + pairing.token +
            "&n=" + URLEncoder.encode(pairing.deviceName, "UTF-8")

    /**
     * Reads a scanned PlayOn pairing back. Null for anything that is not
     * ours (a sync code included), carries a short token, a privileged
     * port, or an address outside the local network.
     */
    fun decodePairing(text: String): TubeLanPairing? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("$SCHEME?")) return null
        val fields = trimmed.substring(SCHEME.length + 1)
            .split('&')
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) null else part.substring(0, eq) to part.substring(eq + 1)
            }
            .toMap()
        val host = fields["h"]?.takeIf { TubeLanSync.isLocalIpv4(it) } ?: return null
        val port = fields["p"]?.toIntOrNull()?.takeIf { it in 1024..65535 } ?: return null
        val token = fields["t"]?.lowercase()
            ?.takeIf { it.length == 32 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
            ?: return null
        val name = fields["n"]?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull()
        }?.take(40)?.ifBlank { null } ?: "Another device"
        return TubeLanPairing(host, port, token, name)
    }

    /** A video id the receiver may follow, or null — YouTube's id shape. */
    fun videoIdFor(raw: String?): String? = TubeWidgetRules.videoIdFor(raw)

    private fun place(raw: Long?): Long? =
        raw?.takeIf { it in 0..MAX_POSITION_MS }

    fun encodeCommand(command: TubePlayOnCommand): String = buildJsonObject {
        when (command) {
            is TubePlayOnCommand.Open -> {
                put("type", "open")
                put("videoId", command.videoId)
                put("title", command.title.take(200))
                put("positionMs", command.positionMs)
            }
            TubePlayOnCommand.Play -> put("type", "play")
            TubePlayOnCommand.Pause -> put("type", "pause")
            is TubePlayOnCommand.SeekTo -> {
                put("type", "seek")
                put("positionMs", command.positionMs)
            }
            is TubePlayOnCommand.Nudge -> {
                put("type", "nudge")
                put("deltaMs", command.deltaMs)
            }
            TubePlayOnCommand.Ping -> put("type", "ping")
            TubePlayOnCommand.Bye -> put("type", "bye")
        }
    }.toString()

    /** Null for anything malformed or outside the bands above. */
    fun decodeCommand(text: String): TubePlayOnCommand? {
        val root = parseObject(text) ?: return null
        return when (root.str("type")) {
            "open" -> {
                val id = videoIdFor(root.str("videoId")) ?: return null
                val at = place(root.long("positionMs")) ?: return null
                TubePlayOnCommand.Open(id, root.str("title")?.take(200).orEmpty(), at)
            }
            "play" -> TubePlayOnCommand.Play
            "pause" -> TubePlayOnCommand.Pause
            "seek" -> place(root.long("positionMs"))
                ?.let { TubePlayOnCommand.SeekTo(it) }
            "nudge" -> root.long("deltaMs")
                ?.takeIf { it in -MAX_NUDGE_MS..MAX_NUDGE_MS && it != 0L }
                ?.let { TubePlayOnCommand.Nudge(it) }
            "ping" -> TubePlayOnCommand.Ping
            "bye" -> TubePlayOnCommand.Bye
            else -> null
        }
    }

    fun encodeReply(reply: TubePlayOnReply): String = buildJsonObject {
        when (reply) {
            TubePlayOnReply.Accepted -> put("type", "accepted")
            TubePlayOnReply.Declined -> put("type", "declined")
            is TubePlayOnReply.State -> {
                put("type", "state")
                reply.videoId?.let { put("videoId", it) }
                put("title", reply.title.take(200))
                put("playing", reply.playing)
                put("positionMs", reply.positionMs)
                put("durationMs", reply.durationMs)
            }
        }
    }.toString()

    fun decodeReply(text: String): TubePlayOnReply? {
        val root = parseObject(text) ?: return null
        return when (root.str("type")) {
            "accepted" -> TubePlayOnReply.Accepted
            "declined" -> TubePlayOnReply.Declined
            "state" -> TubePlayOnReply.State(
                videoId = videoIdFor(root.str("videoId")),
                title = root.str("title")?.take(200).orEmpty(),
                playing = (root["playing"] as? JsonPrimitive)?.content == "true",
                positionMs = place(root.long("positionMs")) ?: 0L,
                durationMs = place(root.long("durationMs")) ?: 0L,
            )
            else -> null
        }
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.content

    private fun JsonObject.long(key: String): Long? =
        (get(key) as? JsonPrimitive)?.longOrNull
}
