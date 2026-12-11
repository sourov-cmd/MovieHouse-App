package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.sourovstore.moviehouse.data.TubeLanDirection
import dev.sourovstore.moviehouse.data.TubeLanHandshake
import dev.sourovstore.moviehouse.data.TubeLanHello
import dev.sourovstore.moviehouse.data.TubeLanPairing
import dev.sourovstore.moviehouse.data.TubeLanSession
import dev.sourovstore.moviehouse.data.TubeLanSync
import dev.sourovstore.moviehouse.data.TubePlayOn
import dev.sourovstore.moviehouse.data.TubePlayOnCommand
import dev.sourovstore.moviehouse.data.TubePlayOnRemote
import dev.sourovstore.moviehouse.data.TubePlayOnReply
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * MH TUBE — PLAYON REMOTE CONTROL (owner, 2026-12-11 — night queue 1,
 * PlayOn remote control)
 * =============================================================================
 * The driving half of Play on, on the Sync pairing's sealed session
 * ([TubePlayOnRemote] holds the wire rules):
 *
 * RECEIVER ([TubePlayOnReceiver] + its section at the bottom of the Sync
 * screen): this device shows a one-time code; the other device scans it
 * from its Play on sheet; both screens show the same check code; this
 * device's viewer taps Allow; then the other device opens videos here
 * and drives play / pause / seek. The receiver is a screen-level object,
 * not tied to the Sync screen's composition, because honouring an Open
 * navigates to the watch page — the session must survive leaving the
 * screen that started it. It ends on Disconnect here, on the
 * controller's Bye, or when the controller goes quiet.
 *
 * CONTROLLER ([TubePlayOnController], inside the Play on sheet): scan or
 * paste the receiver's code, check the code matches, connect, and once
 * the other viewer allows, this video opens there at the place this
 * sheet captured; the controls then drive it, showing only the state
 * the other device reports back. Closing the sheet disconnects — the
 * video there keeps playing.
 *
 * Commands act on the watch page's own player through
 * [TubeBackgroundPlay]'s registration, the same handle the lock screen
 * drives — never a second player. Cast is not this: the owner ordered
 * Cast removed on 2026-12-03 and it stays removed.
 */

private const val PLAYON_MAX_LINE_BYTES = 64 * 1024
private const val PLAYON_WAIT_MS = 3 * 60 * 1000L

private fun playOnDeviceName(): String =
    (Build.MANUFACTURER + " " + Build.MODEL).trim().take(40)
        .ifBlank { "This device" }

/**
 * The playing device's end of a PlayOn session. One session at a time;
 * [openRequest] is how an Open reaches navigation — MainActivity
 * consumes it once and pushes the watch page, the widget request's
 * shape.
 */
object TubePlayOnReceiver {

    enum class Phase { IDLE, WAITING, CONFIRM, CONNECTED, FAILED }

    /** A video the controller asked this device to open. */
    data class OpenRequest(val videoId: String, val title: String, val positionMs: Long)

    var phase by mutableStateOf(Phase.IDLE)
        private set
    var pairing by mutableStateOf<TubeLanPairing?>(null)
        private set
    var peerName by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var openRequest by mutableStateOf<OpenRequest?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var cancelled = false
    @Volatile private var server: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var consent: CompletableDeferred<Boolean>? = null
    @Volatile private var generation = 0

    /** The last video opened for the controller, for honest state. */
    @Volatile private var lastOpen: OpenRequest? = null

    fun start() {
        stop()
        cancelled = false
        error = null
        peerName = ""
        lastOpen = null
        val name = playOnDeviceName()
        phase = Phase.WAITING
        val gen = ++generation
        job = scope.launch {
            try {
                val ip = lanIpv4()
                    ?: throw IOException("No Wi-Fi address on this device.")
                val listening = ServerSocket(0)
                server = listening
                val own = TubeLanPairing(ip, listening.localPort, TubeLanSync.newToken(), name)
                withContext(Dispatchers.Main) { pairing = own }
                listening.soTimeout = 1000
                val deadline = System.currentTimeMillis() + PLAYON_WAIT_MS
                var client: Socket? = null
                while (client == null) {
                    if (cancelled) return@launch
                    if (System.currentTimeMillis() > deadline) {
                        throw IOException("The code ran out. Show a fresh one.")
                    }
                    client = try {
                        listening.accept()
                    } catch (e: SocketTimeoutException) {
                        null
                    }
                }
                socket = client
                runCatching { listening.close() }
                client.soTimeout = 60_000
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()
                val hello = readLineLimited(input, PLAYON_MAX_LINE_BYTES)
                    ?.let { TubeLanSync.decodeHello(it) }
                    ?: throw IOException("The other device did not answer properly.")
                val handshake = TubeLanHandshake(own.token, TubeLanDirection.HOST)
                writeLine(
                    output,
                    TubeLanSync.encodeHello(TubeLanHello(name, handshake.publicKeyHex)),
                )
                val session = handshake.complete(hello.publicKeyHex)
                    ?: throw IOException("The other device did not answer properly.")
                // Nobody drives this screen until its viewer allows it.
                val decision = CompletableDeferred<Boolean>()
                consent = decision
                withContext(Dispatchers.Main) {
                    peerName = hello.deviceName
                    phase = Phase.CONFIRM
                }
                val allowed = withTimeoutOrNull(PLAYON_WAIT_MS) { decision.await() }
                    ?: false
                if (cancelled) return@launch
                writeLine(
                    output,
                    session.seal(
                        TubePlayOnRemote.encodeReply(
                            if (allowed) {
                                TubePlayOnReply.Accepted
                            } else {
                                TubePlayOnReply.Declined
                            },
                        ),
                    ),
                )
                if (!allowed) {
                    closeSockets()
                    withContext(Dispatchers.Main) {
                        pairing = null
                        phase = Phase.IDLE
                    }
                    return@launch
                }
                withContext(Dispatchers.Main) { phase = Phase.CONNECTED }
                // The controller pings every second; a long silence is a
                // device that went away, and the session ends with it.
                client.soTimeout = 45_000
                serve(input, output, session)
                closeSockets()
                if (!cancelled && gen == generation) {
                    withContext(Dispatchers.Main) {
                        pairing = null
                        phase = Phase.IDLE
                    }
                }
            } catch (e: Exception) {
                closeSockets()
                if (!cancelled && gen == generation) {
                    withContext(Dispatchers.Main) {
                        error = e.message?.takeIf { it.isNotBlank() }
                            ?: "PlayOn remote control ended."
                        pairing = null
                        phase = Phase.FAILED
                    }
                }
            }
        }
    }

    /** The command loop: apply each order, answer with the real state. */
    private suspend fun serve(input: InputStream, output: OutputStream, session: TubeLanSession) {
        while (!cancelled) {
            val sealed = readLineLimited(input, PLAYON_MAX_LINE_BYTES) ?: return
            val command = session.open(sealed)
                ?.let { TubePlayOnRemote.decodeCommand(it) }
                ?: throw IOException(
                    "That device did not have this code. Nothing was changed.",
                )
            if (command is TubePlayOnCommand.Bye) return
            val state = withContext(Dispatchers.Main) { apply(command) }
            writeLine(output, session.seal(TubePlayOnRemote.encodeReply(state)))
        }
    }

    /** Main thread only: the player lives there. */
    private fun apply(command: TubePlayOnCommand): TubePlayOnReply.State {
        val player = TubeBackgroundPlay.player
        when (command) {
            is TubePlayOnCommand.Open -> {
                val request = OpenRequest(command.videoId, command.title, command.positionMs)
                lastOpen = request
                if (player != null &&
                    TubeBackgroundPlay.nowPlaying?.videoId == command.videoId
                ) {
                    // Already open here: jump to the place and play.
                    runCatching {
                        player.seekTo(command.positionMs)
                        player.play()
                    }
                } else {
                    openRequest = request
                }
            }
            TubePlayOnCommand.Play -> runCatching { player?.play() }
            TubePlayOnCommand.Pause -> runCatching { player?.pause() }
            is TubePlayOnCommand.SeekTo -> runCatching { player?.seekTo(command.positionMs) }
            is TubePlayOnCommand.Nudge -> runCatching {
                if (player != null) {
                    val d = player.duration
                    val to = (player.currentPosition + command.deltaMs).coerceAtLeast(0L)
                    player.seekTo(if (d > 0) to.coerceAtMost(d - 1_000) else to)
                }
            }
            TubePlayOnCommand.Ping, TubePlayOnCommand.Bye -> Unit
        }
        return currentState()
    }

    /** Main thread only. */
    private fun currentState(): TubePlayOnReply.State {
        val player = TubeBackgroundPlay.player
        val now = TubeBackgroundPlay.nowPlaying
        if (player != null && now != null) {
            return TubePlayOnReply.State(
                videoId = now.videoId,
                title = now.title,
                playing = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
            )
        }
        val pending = lastOpen
        return TubePlayOnReply.State(
            videoId = pending?.videoId,
            title = pending?.title.orEmpty(),
            playing = false,
            positionMs = pending?.positionMs ?: 0L,
            durationMs = 0L,
        )
    }

    fun allow() {
        consent?.complete(true)
    }

    fun decline() {
        consent?.complete(false)
    }

    fun stop() {
        cancelled = true
        consent?.complete(false)
        consent = null
        job?.cancel()
        job = null
        closeSockets()
        pairing = null
        peerName = ""
        if (phase != Phase.FAILED) phase = Phase.IDLE
    }

    private fun closeSockets() {
        runCatching { socket?.close() }
        runCatching { server?.close() }
        socket = null
        server = null
    }
}

/**
 * The receiver's controls, at the bottom of the Sync screen: show the
 * code, allow or refuse the controller, disconnect. The session itself
 * lives in [TubePlayOnReceiver], so leaving this screen (which an Open
 * does, to the watch page) does not end it.
 */
@Composable
internal fun TubePlayOnReceiverSection() {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val receiver = TubePlayOnReceiver
    val receiverCode = receiver.pairing?.let { TubePlayOnRemote.encodePairing(it) }
    val receiverQr = remember(receiverCode) { receiverCode?.let { qrBitmap(it) } }

    TubeSyncSection("PlayOn remote control")
    Text(
        text = "Let another device play here: show a code, scan it from " +
            "that device's Play on sheet on the same Wi-Fi, and allow it " +
            "here. It can then open videos on this device and drive " +
            "play, pause and seek until either side disconnects.",
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
    when (receiver.phase) {
        TubePlayOnReceiver.Phase.IDLE, TubePlayOnReceiver.Phase.FAILED -> {
            receiver.error?.let {
                Text(
                    text = it,
                    color = Color(0xFFFF6B6B),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            TubeSyncButton(
                text = "Show a PlayOn code on this device",
                enabled = true,
                onTap = {
                    copied = false
                    receiver.start()
                },
            )
        }
        TubePlayOnReceiver.Phase.WAITING -> {
            val own = receiver.pairing
            if (own == null) {
                CircularProgressIndicator(
                    color = MhTubeAccent,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                )
            } else {
                val codeText = TubePlayOnRemote.encodePairing(own)
                val qr = receiverQr
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (qr != null) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .padding(12.dp),
                        ) {
                            Image(
                                bitmap = qr.asImageBitmap(),
                                contentDescription = "QR code for PlayOn remote control",
                                modifier = Modifier.size(208.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(
                        text = "On the other device, open Play on and scan this code.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Check code",
                        color = MhTextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = TubeLanSync.checkCode(own.token),
                        color = MhTextPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Both screens must show this same code. " +
                            "This code works once and runs out in three minutes.",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(codeText))
                            copied = true
                        },
                    ) {
                        Text(
                            text = if (copied) "Pairing code copied" else "Copy pairing code",
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
            TubeSyncButton(text = "Cancel", enabled = true, onTap = { receiver.stop() })
        }
        TubePlayOnReceiver.Phase.CONFIRM -> {
            Text(
                text = "${receiver.peerName} wants to play videos on this " +
                    "device and control them. Check code " +
                    (receiver.pairing?.let { TubeLanSync.checkCode(it.token) } ?: "") +
                    " must match on both screens.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            TubeSyncButton(
                text = "Allow remote control",
                enabled = true,
                onTap = { receiver.allow() },
            )
            TubeSyncButton(text = "Say no", enabled = true, onTap = { receiver.decline() })
        }
        TubePlayOnReceiver.Phase.CONNECTED -> {
            Text(
                text = "${receiver.peerName} is controlling playback on this device.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            TubeSyncButton(
                text = "Disconnect remote control",
                enabled = true,
                onTap = { receiver.stop() },
            )
        }
    }
}

private enum class PlayOnStep { SCAN, CONFIRM, CONNECTING, CONTROL, FAILED }

/** The controller's live socket; closing it is how Disconnect works. */
private class PlayOnConn {
    @Volatile var cancelled = false
    var socket: Socket? = null
    var output: OutputStream? = null
    var session: TubeLanSession? = null
    private val writeLock = Any()

    fun send(command: TubePlayOnCommand) {
        val out = output ?: return
        val sealed = session?.seal(TubePlayOnRemote.encodeCommand(command)) ?: return
        synchronized(writeLock) { writeLine(out, sealed) }
    }

    fun closeAll() {
        runCatching { socket?.close() }
        socket = null
        output = null
        session = null
    }
}

/**
 * The controller, inside the Play on sheet: scan the playing device's
 * code, confirm the check code, connect, and drive it. The video opens
 * there as soon as its viewer allows; the state shown is only ever what
 * that device reported back.
 */
@Composable
internal fun TubePlayOnController(
    videoId: String,
    title: String,
    positionMs: Long,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val conn = remember { PlayOnConn() }

    var step by remember { mutableStateOf(PlayOnStep.SCAN) }
    var pairing by remember { mutableStateOf<TubeLanPairing?>(null) }
    var peerName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pasteText by remember { mutableStateOf("") }
    var remote by remember { mutableStateOf<TubePlayOnReply.State?>(null) }
    var seekDrag by remember { mutableStateOf<Float?>(null) }

    var camOk by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var camAsked by remember { mutableStateOf(false) }
    val askCam = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        camOk = granted
        camAsked = true
    }

    DisposableEffect(Unit) {
        if (!camOk) askCam.launch(Manifest.permission.CAMERA)
        onDispose {
            conn.cancelled = true
            // Best effort: say goodbye, then close. The video there
            // keeps playing either way.
            Thread {
                runCatching { conn.send(TubePlayOnCommand.Bye) }
                conn.closeAll()
            }.start()
        }
    }

    fun fail(message: String) {
        conn.closeAll()
        error = message
        step = PlayOnStep.FAILED
    }

    fun scanned(text: String) {
        if (step != PlayOnStep.SCAN) return
        val found = TubePlayOnRemote.decodePairing(text)
        if (found == null) {
            error = "That is not an MH Tube PlayOn code."
            return
        }
        error = null
        pairing = found
        peerName = found.deviceName
        step = PlayOnStep.CONFIRM
    }

    fun send(command: TubePlayOnCommand) {
        scope.launch(Dispatchers.IO) {
            runCatching { conn.send(command) }
        }
    }

    fun connect() {
        val target = pairing ?: return
        val name = playOnDeviceName()
        step = PlayOnStep.CONNECTING
        scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket()
                conn.socket = socket
                socket.connect(InetSocketAddress(target.host, target.port), 10_000)
                // The other viewer is deciding now.
                socket.soTimeout = 190_000
                val input = BufferedInputStream(socket.getInputStream())
                conn.output = socket.getOutputStream()
                val handshake = TubeLanHandshake(target.token, TubeLanDirection.GUEST)
                writeLine(
                    conn.output!!,
                    TubeLanSync.encodeHello(TubeLanHello(name, handshake.publicKeyHex)),
                )
                val hello = readLineLimited(input, PLAYON_MAX_LINE_BYTES)
                    ?.let { TubeLanSync.decodeHello(it) }
                    ?: throw IOException("The other device did not answer properly.")
                val session = handshake.complete(hello.publicKeyHex)
                    ?: throw IOException("The other device did not answer properly.")
                conn.session = session
                val sealed = readLineLimited(input, PLAYON_MAX_LINE_BYTES)
                    ?: throw IOException("The other device went away.")
                val reply = session.open(sealed)
                    ?.let { TubePlayOnRemote.decodeReply(it) }
                    ?: throw IOException(
                        "That device did not have this code. Nothing was changed.",
                    )
                if (reply is TubePlayOnReply.Declined) {
                    throw IOException("The other device said no.")
                }
                if (reply !is TubePlayOnReply.Accepted) {
                    throw IOException("The other device did not answer properly.")
                }
                socket.soTimeout = 45_000
                withContext(Dispatchers.Main) {
                    peerName = hello.deviceName
                    step = PlayOnStep.CONTROL
                }
                conn.send(
                    TubePlayOnCommand.Open(videoId, title, positionMs.coerceAtLeast(0L)),
                )
                // Keep the shown state honest: ask every second, and
                // read every answer the other device sends.
                launch {
                    while (!conn.cancelled) {
                        delay(1000)
                        runCatching { conn.send(TubePlayOnCommand.Ping) }
                    }
                }
                while (!conn.cancelled) {
                    val line = readLineLimited(input, PLAYON_MAX_LINE_BYTES)
                        ?: throw IOException("The other device disconnected.")
                    val state = session.open(line)
                        ?.let { TubePlayOnRemote.decodeReply(it) }
                        as? TubePlayOnReply.State
                        ?: throw IOException("The other device did not answer properly.")
                    withContext(Dispatchers.Main) { remote = state }
                }
            } catch (e: Exception) {
                if (!conn.cancelled) {
                    withContext(Dispatchers.Main) {
                        fail(
                            e.message?.takeIf { it.isNotBlank() }
                                ?: "Remote control ended.",
                        )
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (step) {
            PlayOnStep.SCAN -> {
                if (camOk) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MhCard),
                    ) {
                        TubeQrCamera(onText = { scanned(it) })
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Point the camera at the PlayOn code on the " +
                            "other device (Settings, Sync, PlayOn remote control).",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = if (camAsked) {
                            "The camera is off for MovieHouse. Paste the " +
                                "pairing code from the other device instead."
                        } else {
                            "The camera reads the PlayOn code on the other device."
                        },
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    if (!camAsked) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { askCam.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MhTubeAccent,
                            ),
                        ) {
                            Text("Allow camera", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = it,
                        color = Color(0xFFFF6B6B),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "No camera? Paste the pairing code:",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MhTextDim, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (pasteText.isEmpty()) {
                        Text(
                            text = "mhtube://playon/1?...",
                            color = MhTextDim,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = pasteText,
                        onValueChange = { pasteText = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MhTextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { scanned(pasteText) },
                    enabled = pasteText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Use pasted code", color = Color.White, fontSize = 14.sp)
                }
            }
            PlayOnStep.CONFIRM -> {
                val target = pairing
                Text(
                    text = "Play this video on $peerName and control it from here?",
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                if (target != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Check code",
                        color = MhTextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = TubeLanSync.checkCode(target.token),
                        color = MhTextPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Both screens must show this same code. " +
                            "The other viewer still has to allow it there.",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { connect() },
                    enabled = target != null,
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Connect and play there", color = Color.White, fontSize = 14.sp)
                }
            }
            PlayOnStep.CONNECTING -> {
                CircularProgressIndicator(color = MhTubeAccent)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Waiting for $peerName to allow remote control...",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
            PlayOnStep.CONTROL -> {
                val state = remote
                Text(
                    text = "Playing on $peerName",
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state?.title?.ifBlank { title } ?: title,
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        state == null -> "Opening there..."
                        state.playing -> "Playing"
                        state.durationMs > 0 -> "Paused"
                        else -> "Loading there..."
                    },
                    color = MhTextDim,
                    fontSize = 13.sp,
                )
                val durationMs = state?.durationMs ?: 0L
                val shownMs = (seekDrag?.toLong() ?: (state?.positionMs ?: positionMs))
                    .let { if (durationMs > 0) it.coerceIn(0L, durationMs) else it }
                Slider(
                    value = shownMs.toFloat(),
                    onValueChange = { seekDrag = it },
                    onValueChangeFinished = {
                        seekDrag?.let { send(TubePlayOnCommand.SeekTo(it.toLong())) }
                        seekDrag = null
                    },
                    valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                    enabled = durationMs > 0,
                    colors = SliderDefaults.colors(
                        thumbColor = MhTubeAccent,
                        activeTrackColor = MhTubeAccent,
                        inactiveTrackColor = MhCard,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = TubePlayOn.formatPosition(shownMs),
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = TubePlayOn.formatPosition(durationMs),
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { send(TubePlayOnCommand.Nudge(-10_000)) },
                        colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                    ) {
                        Text("-10s", color = MhTextPrimary, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            send(
                                if (state?.playing == true) {
                                    TubePlayOnCommand.Pause
                                } else {
                                    TubePlayOnCommand.Play
                                },
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MhTubeAccent,
                        ),
                    ) {
                        Text(
                            text = if (state?.playing == true) "Pause" else "Play",
                            color = Color.White,
                            fontSize = 14.sp,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { send(TubePlayOnCommand.Nudge(10_000)) },
                        colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                    ) {
                        Text("+10s", color = MhTextPrimary, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Closing this disconnects — the video keeps " +
                        "playing on $peerName.",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
            PlayOnStep.FAILED -> {
                Text(
                    text = error ?: "Remote control ended.",
                    color = Color(0xFFFF6B6B),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        error = null
                        pairing = null
                        remote = null
                        step = PlayOnStep.SCAN
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Try again", color = Color.White, fontSize = 14.sp)
                }
            }
        }
        TextButton(onClick = onClose) {
            Text("Close", color = MhTextPrimary, fontSize = 14.sp)
        }
    }
}
