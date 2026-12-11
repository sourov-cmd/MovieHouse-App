package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import dev.sourovstore.moviehouse.data.TubeLanDirection
import dev.sourovstore.moviehouse.data.TubeLanHandshake
import dev.sourovstore.moviehouse.data.TubeLanHello
import dev.sourovstore.moviehouse.data.TubeLanMessage
import dev.sourovstore.moviehouse.data.TubeLanPairing
import dev.sourovstore.moviehouse.data.TubeLanSession
import dev.sourovstore.moviehouse.data.TubeLanSync
import dev.sourovstore.moviehouse.data.TubeSyncBackup
import dev.sourovstore.moviehouse.data.TubeSyncCodec
import dev.sourovstore.moviehouse.data.TubeSyncPlan
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MH TUBE — LIVE SYNC BY QR CODE (owner, 2026-12-11 — night queue 1,
 * QR/LAN sync)
 * =============================================================================
 * The live half of Sync, beside the file copy in [TubeSyncScreen]: one
 * device shows a QR code, the other scans it on the same Wi-Fi, both
 * screens show the same 6-digit check code, and the Tube lists merge
 * both ways — the guest's copy first (the host sees the consent plan
 * and taps Allow), then the host's merged copy back (the guest sees
 * its plan and taps Merge). The pairing payload, check code and the
 * sealed session are [TubeLanSync]'s; this file is the socket, the
 * camera and the steps on screen, in our own code.
 *
 * The host listens once, for three minutes, on a fresh port with a
 * fresh token, then the code is dead. Nothing is merged on either
 * device without its viewer's tap, and a declined or timed-out
 * session changes nothing. A device with no camera can paste the
 * pairing code the host copies instead of scanning.
 */

private enum class LanStep {
    IDLE,
    HOST_WAITING,
    HOST_CONFIRM,
    HOST_DONE,
    GUEST_SCAN,
    GUEST_CONFIRM_CONNECT,
    GUEST_WAITING,
    GUEST_CONFIRM_MERGE,
    GUEST_DONE,
    FAILED,
}

/** The live sockets of one session; closing them is how Cancel works. */
private class LanConn {
    @Volatile var cancelled = false
    var server: ServerSocket? = null
    var socket: Socket? = null
    var input: InputStream? = null
    var output: OutputStream? = null
    var session: TubeLanSession? = null

    fun closeAll() {
        runCatching { socket?.close() }
        runCatching { server?.close() }
        socket = null
        server = null
        input = null
        output = null
        session = null
    }
}

private const val MAX_LINE_BYTES = 16 * 1024 * 1024
private const val HOST_WAIT_MS = 3 * 60 * 1000L

@Composable
internal fun TubeLanSyncSection() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val conn = remember { LanConn() }

    var step by remember { mutableStateOf(LanStep.IDLE) }
    var pairing by remember { mutableStateOf<TubeLanPairing?>(null) }
    var peerName by remember { mutableStateOf("") }
    var incoming by remember { mutableStateOf<TubeSyncBackup?>(null) }
    var plan by remember { mutableStateOf<TubeSyncPlan?>(null) }
    var applied by remember { mutableStateOf<TubeSyncPlan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pasteText by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    val hostQr = remember(pairing) {
        pairing?.let { qrBitmap(TubeLanSync.encodePairing(it)) }
    }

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
        onDispose {
            conn.cancelled = true
            conn.closeAll()
        }
    }

    fun fail(message: String) {
        conn.closeAll()
        error = message
        step = LanStep.FAILED
    }

    fun reset() {
        conn.cancelled = true
        conn.closeAll()
        conn.cancelled = false
        pairing = null
        peerName = ""
        incoming = null
        plan = null
        applied = null
        error = null
        copied = false
        step = LanStep.IDLE
    }

    fun deviceName(): String =
        (Build.MANUFACTURER + " " + Build.MODEL).trim().take(40)
            .ifBlank { "This device" }

    // ---- Host: show the QR, take one connection, confirm, send back. ----

    fun startHost() {
        reset()
        val name = deviceName()
        scope.launch(Dispatchers.IO) {
            try {
                val ip = lanIpv4()
                    ?: throw IOException("No Wi-Fi address on this device.")
                val server = ServerSocket(0)
                conn.server = server
                val own = TubeLanPairing(ip, server.localPort, TubeLanSync.newToken(), name)
                withContext(Dispatchers.Main) {
                    pairing = own
                    step = LanStep.HOST_WAITING
                }
                server.soTimeout = 1000
                val deadline = System.currentTimeMillis() + HOST_WAIT_MS
                var client: Socket? = null
                while (client == null) {
                    if (conn.cancelled) return@launch
                    if (System.currentTimeMillis() > deadline) {
                        throw IOException("The code ran out. Show a fresh one.")
                    }
                    client = try {
                        server.accept()
                    } catch (e: SocketTimeoutException) {
                        null
                    }
                }
                conn.socket = client
                runCatching { server.close() }
                client.soTimeout = 60_000
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()
                conn.input = input
                conn.output = output
                val hello = readLineLimited(input)
                    ?.let { TubeLanSync.decodeHello(it) }
                    ?: throw IOException("The other device did not answer properly.")
                val handshake = TubeLanHandshake(own.token, TubeLanDirection.HOST)
                writeLine(
                    output,
                    TubeLanSync.encodeHello(TubeLanHello(name, handshake.publicKeyHex)),
                )
                val session = handshake.complete(hello.publicKeyHex)
                    ?: throw IOException("The other device did not answer properly.")
                conn.session = session
                val sealed = readLineLimited(input)
                    ?: throw IOException("The other device went away.")
                val message = session.open(sealed)
                    ?.let { TubeLanSync.decodeMessage(it) }
                    ?: throw IOException(
                        "That device did not have this code. Nothing was changed.",
                    )
                val backup = (message as? TubeLanMessage.Backup)
                    ?.let { TubeSyncCodec.decode(it.backupJson) }
                    ?: throw IOException("The other device sent nothing to merge.")
                withContext(Dispatchers.Main) {
                    peerName = hello.deviceName
                    incoming = backup
                    plan = TubeSyncCodec.plan(backup, TubeSyncCodec.snapshot())
                    step = LanStep.HOST_CONFIRM
                }
            } catch (e: Exception) {
                if (!conn.cancelled) {
                    withContext(Dispatchers.Main) {
                        fail(
                            e.message?.takeIf { it.isNotBlank() }
                                ?: "Live sync did not finish. Nothing was changed.",
                        )
                    }
                }
            }
        }
    }

    fun hostAllow() {
        val backup = incoming ?: return
        scope.launch(Dispatchers.IO) {
            try {
                val done = withContext(Dispatchers.Main) {
                    TubeSyncCodec.apply(backup)
                }
                val merged = withContext(Dispatchers.Main) {
                    TubeSyncCodec.encode(TubeSyncCodec.snapshot())
                }
                val session = conn.session ?: throw IOException("The session ended.")
                val output = conn.output ?: throw IOException("The session ended.")
                writeLine(
                    output,
                    session.seal(TubeLanSync.encodeBackupMessage(merged)),
                )
                conn.closeAll()
                withContext(Dispatchers.Main) {
                    applied = done
                    incoming = null
                    plan = null
                    step = LanStep.HOST_DONE
                }
            } catch (e: Exception) {
                if (!conn.cancelled) {
                    withContext(Dispatchers.Main) {
                        fail(
                            "Merged on this device, but the copy back did not " +
                                "reach the other device. Run live sync again " +
                                "to finish it there.",
                        )
                    }
                }
            }
        }
    }

    fun hostDecline() {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val session = conn.session
                val output = conn.output
                if (session != null && output != null) {
                    writeLine(output, session.seal(TubeLanSync.encodeDeclinedMessage()))
                }
            }
            conn.closeAll()
            withContext(Dispatchers.Main) { reset() }
        }
    }

    // ---- Guest: scan, check the code, send, confirm the copy back. ----

    fun scanned(text: String) {
        if (step != LanStep.GUEST_SCAN) return
        val found = TubeLanSync.decodePairing(text)
        if (found == null) {
            error = "That is not an MH Tube sync code."
            return
        }
        error = null
        pairing = found
        peerName = found.deviceName
        step = LanStep.GUEST_CONFIRM_CONNECT
    }

    fun guestConnect() {
        val target = pairing ?: return
        val name = deviceName()
        val myBackupJson = TubeSyncCodec.encode(TubeSyncCodec.snapshot())
        step = LanStep.GUEST_WAITING
        scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket()
                conn.socket = socket
                socket.connect(InetSocketAddress(target.host, target.port), 10_000)
                socket.soTimeout = 60_000
                val input = BufferedInputStream(socket.getInputStream())
                val output = socket.getOutputStream()
                conn.input = input
                conn.output = output
                val handshake = TubeLanHandshake(target.token, TubeLanDirection.GUEST)
                writeLine(
                    output,
                    TubeLanSync.encodeHello(TubeLanHello(name, handshake.publicKeyHex)),
                )
                val hello = readLineLimited(input)
                    ?.let { TubeLanSync.decodeHello(it) }
                    ?: throw IOException("The other device did not answer properly.")
                val session = handshake.complete(hello.publicKeyHex)
                    ?: throw IOException("The other device did not answer properly.")
                conn.session = session
                writeLine(
                    output,
                    session.seal(TubeLanSync.encodeBackupMessage(myBackupJson)),
                )
                // The other viewer is reading the consent plan now.
                socket.soTimeout = 190_000
                val sealed = readLineLimited(input)
                    ?: throw IOException("The other device went away.")
                val message = session.open(sealed)
                    ?.let { TubeLanSync.decodeMessage(it) }
                    ?: throw IOException("The other device did not answer properly.")
                conn.closeAll()
                when (message) {
                    is TubeLanMessage.Declined -> withContext(Dispatchers.Main) {
                        fail("The other device said no. Nothing was changed.")
                    }
                    is TubeLanMessage.Backup -> {
                        val backup = TubeSyncCodec.decode(message.backupJson)
                            ?: throw IOException("The other device sent nothing to merge.")
                        withContext(Dispatchers.Main) {
                            peerName = hello.deviceName
                            incoming = backup
                            plan = TubeSyncCodec.plan(backup, TubeSyncCodec.snapshot())
                            step = LanStep.GUEST_CONFIRM_MERGE
                        }
                    }
                }
            } catch (e: Exception) {
                if (!conn.cancelled) {
                    withContext(Dispatchers.Main) {
                        fail(
                            e.message?.takeIf { it.isNotBlank() }
                                ?: "Live sync did not finish. Nothing was changed.",
                        )
                    }
                }
            }
        }
    }

    // ---- The steps on screen. ----

    TubeSyncSection("Live sync by QR code")
    Text(
        text = "Two devices on the same Wi-Fi, no file to send: one shows " +
            "a code, the other scans it, and the lists merge both ways. " +
            "Nothing changes on either device until its viewer allows it.",
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )

    when (step) {
        LanStep.IDLE, LanStep.FAILED -> {
            error?.let {
                Text(
                    text = it,
                    color = Color(0xFFFF6B6B),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            TubeSyncButton(
                text = "Show a code on this device",
                enabled = true,
                onTap = { startHost() },
            )
            TubeSyncButton(
                text = "Scan the other device's code",
                enabled = true,
                onTap = {
                    reset()
                    step = LanStep.GUEST_SCAN
                    if (!camOk) askCam.launch(Manifest.permission.CAMERA)
                },
            )
        }

        LanStep.HOST_WAITING -> {
            val own = pairing
            if (own == null) {
                CircularProgressIndicator(
                    color = MhTubeAccent,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                )
            } else {
                val codeText = TubeLanSync.encodePairing(own)
                val qr = hostQr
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
                                contentDescription = "QR code for live sync",
                                modifier = Modifier.size(208.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(
                        text = "On the other device, open Sync and scan this code.",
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
            TubeSyncButton(text = "Cancel", enabled = true, onTap = { reset() })
        }

        LanStep.HOST_CONFIRM -> {
            Text(
                text = "$peerName wants to sync. Check code " +
                    (pairing?.let { TubeLanSync.checkCode(it.token) } ?: "") +
                    " must match on both screens.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val shownPlan = plan
            if (shownPlan == null || shownPlan.isEmpty) {
                Text(
                    text = "Nothing new for this device — allowing still " +
                        "sends your lists back to $peerName.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    text = "This would add to this device:",
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                )
                TubeSyncPlanRows(shownPlan)
            }
            TubeSyncButton(
                text = "Allow and sync both ways",
                enabled = true,
                onTap = { hostAllow() },
            )
            TubeSyncButton(text = "Say no", enabled = true, onTap = { hostDecline() })
        }

        LanStep.HOST_DONE, LanStep.GUEST_DONE -> {
            Text(
                text = "Synced with $peerName.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            applied?.let { TubeSyncPlanRows(it) }
            TubeSyncButton(text = "Done", enabled = true, onTap = { reset() })
        }

        LanStep.GUEST_SCAN -> {
            if (camOk) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MhCard),
                ) {
                    TubeQrCamera(onText = { scanned(it) })
                }
                Text(
                    text = "Point the camera at the code on the other device.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    text = if (camAsked) {
                        "The camera is off for MovieHouse. Paste the pairing " +
                            "code from the other device instead."
                    } else {
                        "The camera reads the sync code on the other device."
                    },
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (!camAsked) {
                    TubeSyncButton(
                        text = "Allow camera",
                        enabled = true,
                        onTap = { askCam.launch(Manifest.permission.CAMERA) },
                    )
                }
            }
            error?.let {
                Text(
                    text = it,
                    color = Color(0xFFFF6B6B),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Text(
                text = "No camera? Paste the pairing code:",
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MhTextDim, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (pasteText.isEmpty()) {
                    Text(
                        text = "mhtube://sync/1?...",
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
            TubeSyncButton(
                text = "Use pasted code",
                enabled = pasteText.isNotBlank(),
                onTap = { scanned(pasteText) },
            )
            TubeSyncButton(text = "Cancel", enabled = true, onTap = { reset() })
        }

        LanStep.GUEST_CONFIRM_CONNECT -> {
            val target = pairing
            Text(
                text = "Sync with $peerName on this Wi-Fi?",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (target != null) {
                Text(
                    text = "Check code",
                    color = MhTextDim,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Text(
                    text = TubeLanSync.checkCode(target.token),
                    color = MhTextPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Text(
                    text = "Both screens must show this same code. Your lists " +
                        "go to that device only, sealed for it, and nothing " +
                        "here changes until you allow the copy back.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            TubeSyncButton(
                text = "Connect and sync",
                enabled = target != null,
                onTap = { guestConnect() },
            )
            TubeSyncButton(text = "Cancel", enabled = true, onTap = { reset() })
        }

        LanStep.GUEST_WAITING -> {
            CircularProgressIndicator(
                color = MhTubeAccent,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
            Text(
                text = "Waiting for $peerName to allow the sync...",
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            TubeSyncButton(text = "Cancel", enabled = true, onTap = { reset() })
        }

        LanStep.GUEST_CONFIRM_MERGE -> {
            Text(
                text = "$peerName sent its lists back.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val shownPlan = plan
            if (shownPlan == null || shownPlan.isEmpty) {
                Text(
                    text = "Nothing new — this device already has everything " +
                        "from $peerName.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                TubeSyncButton(
                    text = "Finish",
                    enabled = true,
                    onTap = {
                        applied = shownPlan
                        step = LanStep.GUEST_DONE
                    },
                )
            } else {
                Text(
                    text = "This would add to this device:",
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                )
                TubeSyncPlanRows(shownPlan)
                TubeSyncButton(
                    text = "Merge into this device",
                    enabled = true,
                    onTap = {
                        val backup = incoming
                        if (backup != null) {
                            applied = TubeSyncCodec.apply(backup)
                        }
                        incoming = null
                        plan = null
                        step = LanStep.GUEST_DONE
                    },
                )
                TubeSyncButton(
                    text = "Not now",
                    enabled = true,
                    onTap = { reset() },
                )
            }
        }
    }
}

/** This device's address on the Wi-Fi — a private IPv4, or null off Wi-Fi. */
internal fun lanIpv4(): String? {
    val addresses = mutableListOf<String>()
    val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }
        .getOrNull() ?: return null
    for (iface in java.util.Collections.list(interfaces)) {
        if (!iface.isUp || iface.isLoopback) continue
        for (address in java.util.Collections.list(iface.inetAddresses)) {
            if (address is Inet4Address && address.isSiteLocalAddress) {
                address.hostAddress?.let { addresses.add(it) }
            }
        }
    }
    // Home Wi-Fi first: 192.168, then 10, then 172.16-31, link-local last.
    return addresses.minByOrNull { ip ->
        when {
            ip.startsWith("192.168.") -> 0
            ip.startsWith("10.") -> 1
            ip.startsWith("172.") -> 2
            else -> 3
        }
    }
}

internal fun writeLine(output: OutputStream, line: String) {
    output.write((line + "\n").toByteArray(Charsets.UTF_8))
    output.flush()
}

/**
 * One newline-ended line, capped — a backup is a few megabytes at most,
 * and a stranger on the Wi-Fi must not be able to pour endless bytes
 * into the app while it waits.
 */
internal fun readLineLimited(input: InputStream, maxBytes: Int = MAX_LINE_BYTES): String? {
    val out = ByteArrayOutputStream()
    while (true) {
        val b = input.read()
        if (b == -1) return null
        if (b == '\n'.code) break
        out.write(b)
        if (out.size() > maxBytes) {
            throw IOException("The other device sent too much. Nothing was changed.")
        }
    }
    return String(out.toByteArray(), Charsets.UTF_8).trim()
}

/**
 * The camera reading sync QR codes: CameraX preview + one analysis
 * stream decoded by zxing — the same arrangement as the TV sign-in
 * scan, written for this screen. Unbound when the step leaves.
 */
@Composable
internal fun TubeQrCamera(onText: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                ),
            )
        }
        var last = ""
        var lastAt = 0L
        val main = ContextCompat.getMainExecutor(context)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build()
                .also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { img ->
                val text = decodeQrFrame(reader, img)
                img.close()
                if (text != null) {
                    val now = System.currentTimeMillis()
                    if (text != last || now - lastAt > 2_500) {
                        last = text
                        lastAt = now
                        main.execute { onText(text) }
                    }
                }
            }
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, main)
        onDispose {
            runCatching { provider?.unbindAll() }
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

/** One camera frame to the QR's text, or null. Only luminance is read. */
private fun decodeQrFrame(reader: MultiFormatReader, img: ImageProxy): String? {
    val plane = img.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    buffer.rewind()
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    return try {
        val rowStride = plane.rowStride
        if (rowStride <= 0) return null
        val rows = (data.size / rowStride).coerceAtMost(img.height)
        if (rows <= 0) return null
        val source = PlanarYUVLuminanceSource(
            data,
            rowStride,
            rows,
            0,
            0,
            img.width.coerceAtMost(rowStride),
            rows,
            false,
        )
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }
}
