package dev.sourovstore.moviehouse.tvlink

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.account.DeviceInfo
import dev.sourovstore.moviehouse.account.MhButton
import dev.sourovstore.moviehouse.account.MhDeviceRow
import dev.sourovstore.moviehouse.account.MhField
import dev.sourovstore.moviehouse.account.authError
import dev.sourovstore.moviehouse.ui.common.Glyph
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconCheck
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhGreen
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private enum class Step { SCAN, CHECKING, CONFIRM, APPROVING, DEVICES, DONE }

/**
 * "SIGN IN ON TV" — the phone's page (see TvLink for the whole picture).
 *
 * Scan the QR on the TV with the camera here, or type the TV's code; the page names the TV and
 * asks once; the TV signs in. Arrived through a link ([initialCode] set) → straight to the
 * question. The account's device limit is answered here too, the way the sign-in page does it.
 */
@Composable
fun TvSignInScreen(initialCode: String?, topInset: Dp, bottomInset: Dp, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (initialCode.isNullOrBlank()) Step.SCAN else Step.CHECKING) }
    var code by remember { mutableStateOf(initialCode.orEmpty()) }
    var typed by remember { mutableStateOf("") }
    var tvName by remember { mutableStateOf("TV") }
    var error by remember { mutableStateOf<String?>(null) }
    var devices by remember { mutableStateOf<List<DeviceInfo>>(emptyList()) }
    var maxDevices by remember { mutableStateOf(3) }
    var busy by remember { mutableStateOf(false) }

    var camOk by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var camAsked by remember { mutableStateOf(false) }
    val askCam = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it; camAsked = true }

    fun check(c: String) {
        code = c; error = null; step = Step.CHECKING
        scope.launch {
            val r = Account.linkCheck(c)
            if (r.ok) { tvName = r.device.ifBlank { "TV" }; step = Step.CONFIRM }
            else {
                error = when (r.error) {
                    "used" -> "That TV is already signed in."
                    "network" -> "Could not reach MovieHouse. Check your connection."
                    else -> "This code has run out. Your TV shows a fresh one — scan or type that."
                }
                step = Step.SCAN
            }
        }
    }

    LaunchedEffect(Unit) {
        // Arrived through a link: ask the server about that code at once; no camera needed.
        if (!initialCode.isNullOrBlank()) check(initialCode)
        else if (!camOk) askCam.launch(Manifest.permission.CAMERA)
    }

    fun approve() {
        if (busy) return
        busy = true; error = null; step = Step.APPROVING
        scope.launch {
            val r = Account.linkApprove(code)
            busy = false
            when {
                r.ok && r.done -> { tvName = r.device.ifBlank { tvName }; step = Step.DONE }
                r.errorCode == "device_limit" -> {
                    devices = r.deviceList.map { it.copy(thisPhone = it.id == Account.deviceId) }
                    maxDevices = r.maxDevices ?: maxDevices
                    step = Step.DEVICES
                }
                r.errorCode == "link_expired" -> { error = "This code has run out. Your TV shows a fresh one — scan or type that."; step = Step.SCAN }
                r.errorCode == "link_used" -> { error = "That TV is already signed in."; step = Step.SCAN }
                r.errorCode == "unauthorized" -> { error = "Your session has ended. Sign in again, then come back here."; step = Step.SCAN }
                else -> { error = authError(r.errorCode ?: r.error, r.message, r.retryInMs, r.maxDevices); step = Step.CONFIRM }
            }
        }
    }

    // THE KEYBOARD MUST NOT COVER THE CODE (owner, 2026-10-07: "typing the TV code, I cannot see
    // what I type"). The activity is edge-to-edge, so the window does not shrink for the keyboard
    // by itself: imePadding() takes the keyboard's height off the bottom here, the page scrolls
    // in what is left, and while the keyboard is open the code field and Continue are scrolled
    // into view (the field sits under a screen-wide camera square, so it was always below the
    // keyboard before). The navigation-bar inset is part of the keyboard inset, so it is not
    // added twice while the keyboard is up.
    val scroll = rememberScrollState()
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val codeBlock = remember { BringIntoViewRequester() }
    // Keyed on the inset itself: it grows frame by frame while the keyboard slides in, and the
    // last frame is the one that has to leave the code block above it.
    LaunchedEffect(imeBottom, step) {
        if (imeBottom > 0 && step == Step.SCAN) codeBlock.bringIntoView()
    }
    Column(
        Modifier.fillMaxSize().background(MhBg).imePadding().verticalScroll(scroll)
            .padding(bottom = (if (imeBottom > 0) 16.dp else bottomInset + 32.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            Text("Sign in on TV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }

        when (step) {
            Step.SCAN -> {
                Text(
                    "Open MovieHouse on your TV. On its sign-in page there is a QR code and a short code.",
                    color = MhTextSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp),
                )
                Box(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp)).background(Color.Black),
                ) {
                    if (camOk) {
                        QrCamera(onText = { t -> TvLink.fromScan(t).takeIf { it.isNotEmpty() }?.let { if (step == Step.SCAN) check(it) } })
                        ScanFrame(Modifier.fillMaxSize())
                        Text(
                            "Point the camera at the QR code on the TV",
                            color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                                .background(Color(0x99000000), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    } else {
                        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Glyph("tv", 40.dp, MhTextDim)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (camAsked) "The camera is off for MovieHouse. You can still type the code below." else "The camera reads the QR code on your TV.",
                                color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
                            )
                            Spacer(Modifier.height(14.dp))
                            Pill("Allow camera") { askCam.launch(Manifest.permission.CAMERA) }
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF2A2B31)))
                    Text("  or type the code on the TV  ", color = MhTextDim, fontSize = 12.sp)
                    Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF2A2B31)))
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.padding(horizontal = 20.dp).bringIntoViewRequester(codeBlock)) {
                    MhField(
                        value = typed,
                        onValueChange = { v -> typed = v.uppercase().filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.take(9) },
                        label = "TV code (8 letters and numbers)",
                        keyboard = KeyboardType.Ascii,
                    )
                    Spacer(Modifier.height(12.dp))
                    MhButton("Continue", enabled = TvLink.normalize(typed).isNotEmpty()) { check(TvLink.normalize(typed)) }
                    error?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        "No MovieHouse on the phone you are holding? The same QR opens account.sourovstore.dev/link in any browser.",
                        color = MhTextDim, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                }
            }

            Step.CHECKING, Step.APPROVING -> {
                Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MhRed, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (step == Step.CHECKING) "Looking for your TV…" else "Signing in $tvName…",
                            color = MhTextSecondary, fontSize = 14.sp,
                        )
                    }
                }
            }

            Step.CONFIRM -> {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MhCard)
                            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp)).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(64.dp).clip(CircleShape).background(MhSurface), contentAlignment = Alignment.Center) {
                            Glyph("tv", 30.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(tvName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(6.dp))
                        Text("Code " + code.take(4) + " " + code.drop(4), color = MhTextDim, fontSize = 12.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(18.dp))
                        Text("Sign in this TV as", color = MhTextSecondary, fontSize = 13.sp)
                        Text(Account.email ?: "", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Your list, history and where you stopped will be on that TV too. The TV takes one of your account's device slots.",
                            color = MhTextDim, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        MhButton("Yes, sign in on this TV", enabled = !busy) { approve() }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Not my TV",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { error = null; typed = ""; step = Step.SCAN }.padding(10.dp),
                        )
                    }
                    error?.let {
                        Spacer(Modifier.height(14.dp))
                        Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }

            Step.DEVICES -> {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text("Too many devices", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Your account is already on $maxDevices devices. Remove one and $tvName signs in right after.",
                        color = MhTextSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    devices.forEach { d ->
                        MhDeviceRow(d, enabled = !busy && !d.thisPhone) {
                            busy = true; error = null
                            scope.launch {
                                val r = Account.revokeDevice(d.id)
                                busy = false
                                if (r.ok) { devices = devices.filterNot { it.id == d.id }; approve() }
                                else error = authError(r.errorCode ?: r.error, null, r.retryInMs)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Cancel",
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { error = null; step = Step.CONFIRM }.padding(10.dp),
                    )
                }
            }

            Step.DONE -> {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(84.dp).clip(CircleShape).background(MhGreen.copy(alpha = 0.15f)).border(2.dp, MhGreen, CircleShape), contentAlignment = Alignment.Center) {
                        IconCheck(40.dp, MhGreen)
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("$tvName is signed in", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Look at your TV — it is in already. You can put the phone down.",
                        color = MhTextSecondary, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(28.dp))
                    MhButton("Done") { onBack() }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp)).background(MhRed).clickable { onClick() }.padding(horizontal = 18.dp, vertical = 10.dp),
    ) { Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
}

/** Four red corners around the middle of the picture: where to hold the QR. */
@Composable
private fun ScanFrame(modifier: Modifier) {
    Canvas(modifier.padding(44.dp)) {
        val l = size.minDimension * 0.16f
        val w = 5f
        val c = listOf(
            Offset(0f, 0f) to listOf(Offset(l, 0f), Offset(0f, l)),
            Offset(size.width, 0f) to listOf(Offset(size.width - l, 0f), Offset(size.width, l)),
            Offset(0f, size.height) to listOf(Offset(l, size.height), Offset(0f, size.height - l)),
            Offset(size.width, size.height) to listOf(Offset(size.width - l, size.height), Offset(size.width, size.height - l)),
        )
        for ((corner, ends) in c) for (e in ends) drawLine(MhRed, corner, e, strokeWidth = w, cap = StrokeCap.Round)
    }
}

/**
 * The camera, reading QR codes: CameraX preview + one analysis stream, decoded by zxing (the
 * same library the TV draws the code with). Every QR's text goes to [onText]; TvLink.fromScan
 * decides whether it is ours. Unbound when the page leaves.
 */
@Composable
private fun QrCamera(onText: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
        }
        var last = ""
        var lastAt = 0L
        val main = ContextCompat.getMainExecutor(ctx)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { img ->
                val text = decode(reader, img)
                img.close()
                if (text != null) {
                    val now = System.currentTimeMillis()
                    // The same code is seen 30 times a second while the phone is held up: once is enough.
                    if (text != last || now - lastAt > 2_500) {
                        last = text; lastAt = now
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

/** One frame → the QR's text, or null. Only the luminance plane is read; rotation does not matter to a QR. */
internal fun decode(reader: MultiFormatReader, img: ImageProxy): String? {
    val plane = img.planes.firstOrNull() ?: return null
    val buf = plane.buffer
    buf.rewind()
    val data = ByteArray(buf.remaining())
    buf.get(data)
    return decodeLuminance(reader, data, plane.rowStride, img.width, img.height)
}

/**
 * The luminance bytes of one frame (rows may be padded to [rowStride]) → the QR's text, or null.
 * Kept apart from the camera so a test can feed it a drawn QR (TvLinkTest).
 */
internal fun decodeLuminance(reader: MultiFormatReader, data: ByteArray, rowStride: Int, width: Int, height: Int): String? {
    return try {
        if (rowStride <= 0) return null
        val rows = (data.size / rowStride).coerceAtMost(height)
        if (rows <= 0) return null
        val source = PlanarYUVLuminanceSource(data, rowStride, rows, 0, 0, width.coerceAtMost(rowStride), rows, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }
}
