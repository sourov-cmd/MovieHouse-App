package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.account.DeviceInfo
import dev.sourovstore.moviehouse.account.VerifyResult
import dev.sourovstore.moviehouse.tv.R
import kotlinx.coroutines.launch

private enum class Stage { PHONE, EMAIL, PASSWORD, DEVICES }

/**
 * SIGN IN ON THE TV (v1.2) — with the phone first, e-mail and password second.
 * ======================================================================================
 * The big TV apps never make anyone type an e-mail and a password with a remote. The first
 * thing this page shows is a QR code and a short code: the phone's camera opens the link page
 * (account.sourovstore.dev/link), where the viewer signs in — or CREATES an account, or
 * resets a forgotten password — with the phone's own keyboard, and this TV signs itself in
 * the moment that is done (Account.linkStart / linkPoll). The session is this TV's own
 * device slot, exactly as if the password had been typed here.
 *
 * E-mail and password on the remote stay one button away, the same endpoints and the same
 * device slots as the phone (the TV takes one slot).
 */
@Composable
fun LoginScreen(onSignedIn: () -> Unit) {
    var stage by remember { mutableStateOf(Stage.PHONE) }
    var mail by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var devices by remember { mutableStateOf<List<DeviceInfo>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val fieldFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }

    fun handle(r: VerifyResult) {
        busy = false
        when {
            r.ok && Account.signedIn -> onSignedIn()
            r.errorCode == "device_limit" || r.error == "device_limit" -> {
                devices = r.deviceList; stage = Stage.DEVICES
                error = "This account is already on ${r.maxDevices ?: devices.size} devices. Remove one to sign in on this TV."
            }
            r.errorCode == "bad_password" -> error = "Wrong password." + (r.left?.let { " $it tries left." } ?: "")
            r.errorCode == "too_many_attempts" -> error = "Too many tries. Wait a few minutes and try again."
            r.errorCode == "no_password" || r.errorCode == "otp_required" ->
                error = "Finish setting up this account in the MovieHouse phone app (set a password), then sign in here."
            r.error == "network" -> error = "No connection. Check the internet and try again."
            else -> error = "Could not sign in (" + (r.errorCode ?: r.error ?: "unknown") + ")."
        }
    }

    fun submit() {
        if (busy) return
        error = null
        when (stage) {
            Stage.EMAIL -> {
                val m = mail.trim()
                if (!m.contains('@') || !m.contains('.')) { error = "Enter your e-mail address."; return }
                busy = true
                scope.launch {
                    val r = Account.start(m)
                    busy = false
                    when {
                        r.ok && r.next == "password" -> { stage = Stage.PASSWORD; pw = "" }
                        r.ok && (r.next == "set" || r.next == "create") ->
                            error = if (r.next == "create") "No MovieHouse account uses this e-mail. Go back and scan the code with your phone to create one."
                            else "This account has no password yet. Go back and scan the code with your phone to set one."
                        r.error == "network" -> error = "No connection. Check the internet and try again."
                        else -> error = r.message ?: "Could not continue (" + (r.errorCode ?: r.error ?: "unknown") + ")."
                    }
                }
            }
            Stage.PASSWORD -> {
                if (pw.isEmpty()) { error = "Enter your password."; return }
                busy = true
                scope.launch { handle(Account.passwordLogin(mail.trim(), pw)) }
            }
            Stage.DEVICES, Stage.PHONE -> Unit
        }
    }

    androidx.activity.compose.BackHandler(enabled = stage != Stage.PHONE) {
        error = null; stage = if (stage == Stage.EMAIL) Stage.PHONE else Stage.EMAIL
    }
    if (stage == Stage.PHONE) {
        PhoneSignIn(onSignedIn = onSignedIn, onUseEmail = { error = null; stage = Stage.EMAIL })
        return
    }
    Box(Modifier.fillMaxSize().background(Mh.Bg), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.mh_glyph), "MovieHouse", Modifier.height(56.dp))
            Text(
                when (stage) { Stage.EMAIL, Stage.PHONE -> "Sign in to MovieHouse"; Stage.PASSWORD -> "Enter your password"; Stage.DEVICES -> "Too many devices" },
                style = MaterialTheme.typography.headlineMedium,
            )
            if (stage == Stage.EMAIL) Text(
                "Use the same e-mail and password as the MovieHouse phone app. Your list and history come with you.",
                style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            when (stage) {
                Stage.EMAIL, Stage.PASSWORD -> {
                    if (stage == Stage.PASSWORD) Text(mail.trim(), style = MaterialTheme.typography.bodyMedium)
                    Field(
                        value = if (stage == Stage.EMAIL) mail else pw,
                        onChange = { if (stage == Stage.EMAIL) mail = it.take(120) else pw = it.take(128) },
                        hint = if (stage == Stage.EMAIL) "E-mail" else "Password",
                        password = stage == Stage.PASSWORD,
                        modifier = Modifier.focusRequester(fieldFocus).focusProperties { down = submitFocus },
                        onDone = { submit() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MhButton(if (busy) "Please wait…" else if (stage == Stage.EMAIL) "Continue" else "Sign in", primary = true, modifier = Modifier.focusRequester(submitFocus)) { submit() }
                        if (stage == Stage.PASSWORD) MhButton("Change e-mail") { stage = Stage.EMAIL; error = null }
                        if (stage == Stage.EMAIL) MhButton("Sign in with your phone", TvIcons.Phone) { stage = Stage.PHONE; error = null }
                    }
                }
                Stage.PHONE -> Unit
                Stage.DEVICES -> {
                    LazyColumn(Modifier.height(260.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(devices, key = { it.id }) { d ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(d.name + "  (" + d.platform + ")", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                MhButton("Remove") {
                                    busy = true
                                    scope.launch {
                                        val rel = Account.releaseDevice(mail.trim(), pw, d.id)
                                        if (rel.ok) handle(Account.passwordLogin(mail.trim(), pw))
                                        else { busy = false; error = "Could not remove that device (" + (rel.errorCode ?: rel.error) + ")." }
                                    }
                                }
                            }
                        }
                    }
                    MhButton("Back") { stage = Stage.PASSWORD; error = null }
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF8A8A)) }
        }
    }
    LaunchedEffect(stage) { if (stage == Stage.EMAIL || stage == Stage.PASSWORD) fieldFocus.focusSoon() }
}

/**
 * The QR + code page. Gets a code, shows it, asks every few seconds, renews it when it runs out.
 *
 * ONE LIVE CODE PER TV (owner, 2026-10-04): a code is alive only while this page is on the
 * screen. Leaving it — "Use e-mail and password", Back, Home, the TV going to sleep — cancels
 * the code on the server at once (Account.linkCancel), and coming back draws a fresh one. The
 * server also drops a TV's older codes whenever it asks for a new one. Before, every code lived
 * its full ten minutes wherever the TV went (measured live, 2026-10-05).
 */
@Composable
private fun PhoneSignIn(onSignedIn: () -> Unit, onUseEmail: () -> Unit) {
    var link by remember { mutableStateOf<dev.sourovstore.moviehouse.account.LinkStart?>(null) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var round by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val emailFr = remember { FocusRequester() }
    // On screen = the activity is started. Home or sleep stops it; the loop below ends and the
    // code is cancelled; ON_START runs the loop again with a new code.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var onScreen by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) }
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> onScreen = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> onScreen = false
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(round, onScreen) {
        if (!onScreen) { link = null; return@LaunchedEffect }
        var current: dev.sourovstore.moviehouse.account.LinkStart? = null
        try {
            while (true) {
                val s = Account.linkStart()
                if (!s.ok || s.code.isBlank() || s.poll.isBlank()) {
                    link = null; current = null
                    trouble = if (s.error == "network") "No connection. Check the internet; trying again." else "Could not get a code right now; trying again."
                    kotlinx.coroutines.delay(6_000)
                    continue
                }
                trouble = null
                link = s; current = s
                val until = android.os.SystemClock.elapsedRealtime() + (s.expiresIn.coerceIn(60, 1800) - 5) * 1000L
                var expired = false
                while (!expired && android.os.SystemClock.elapsedRealtime() < until) {
                    kotlinx.coroutines.delay(s.interval.coerceIn(2, 10) * 1000L)
                    val p = Account.linkPoll(s.code, s.poll)
                    when {
                        p.ok && p.status == "done" && Account.signedIn -> { current = null; onSignedIn(); return@LaunchedEffect }
                        p.error == "expired" || p.error == "not_found" -> expired = true
                    }
                }
                current = null
            }
        } finally {
            // The page is leaving (or the TV went away) with a code still alive: kill it now.
            val c = current
            if (c != null && !Account.signedIn) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { Account.linkCancel(c.code, c.poll) }
            }
        }
    }
    PhoneSignInPage(link = link, trouble = trouble, emailFocus = emailFr, onUseEmail = onUseEmail)
    LaunchedEffect(Unit) { emailFr.focusSoon() }
}

/**
 * The QR + code page's picture, with nothing live in it (the code loop is in [PhoneSignIn]), so
 * the layout can be drawn in a test at any screen size.
 *
 * FITS EVERY TV (owner's photo, 2026-10-07): on his set the page ran taller than the screen —
 * logo at the top edge, code box at the bottom edge, and "Use e-mail and password" below the
 * picture altogether (it still had focus, so OK on the remote opened it blind). Boxes that
 * report a high density or a large font leave far fewer dp than the 540 this was drawn for.
 * Now: shorter steps, smaller gaps, the left column scrolls (the focused button is always
 * brought into view), and the QR shrinks with the height instead of the text wrapping.
 */
@Composable
internal fun PhoneSignInPage(
    link: dev.sourovstore.moviehouse.account.LinkStart?,
    trouble: String?,
    emailFocus: FocusRequester,
    onUseEmail: () -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        val fullHeight = maxHeight
        val short = fullHeight < 480.dp
        // On a short screen the QR gives up room first, so the words need fewer lines.
        val qrSize = (fullHeight - (if (short) 160.dp else 120.dp)).coerceIn(160.dp, 280.dp)
        val sidePad = if (maxWidth < 800.dp) 32.dp else 64.dp
        Row(Modifier.fillMaxSize().padding(horizontal = sidePad), verticalAlignment = Alignment.CenterVertically) {
            // Scrolls only when it must; otherwise the content sits centred (heightIn = the screen).
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(end = 32.dp).verticalScroll(rememberScrollState())
                    .heightIn(min = fullHeight).padding(vertical = if (short) 12.dp else 20.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.mh_glyph), "MovieHouse", Modifier.height(28.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                    Text("MovieHouse", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(if (short) 10.dp else 16.dp))
                Text("Sign in with your phone", style = if (short) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium, color = Color.White)
                androidx.compose.foundation.layout.Spacer(Modifier.height(if (short) 8.dp else 12.dp))
                if (short) {
                    Step(1, "Scan the code with your phone, or in the MovieHouse app: Profile → Sign in on TV.")
                    Step(2, "Confirm on the phone. No app? The link opens a sign-in page.")
                } else {
                    Step(1, "Scan the code with your phone's camera, or in the MovieHouse app: Profile → Sign in on TV.")
                    Step(2, "Confirm on the phone. No app? The link opens a page to sign in or create an account.")
                }
                Step(3, "This TV signs in by itself.")
                androidx.compose.foundation.layout.Spacer(Modifier.height(if (short) 4.dp else 8.dp))
                Text(
                    if (short) "No camera? Open account.sourovstore.dev/link and enter" else "No camera? On any phone or computer open  account.sourovstore.dev/link  and enter",
                    style = MaterialTheme.typography.bodySmall, color = Mh.TextSecondary,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
                val code = link?.code.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (code.length == 8) code.take(4) + " " + code.drop(4) else if (code.isNotBlank()) code else "- - - -",
                        style = (if (short) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium).copy(letterSpacing = 5.sp), color = Color.White,
                        modifier = Modifier.background(Color(0x14FFFFFF), RoundedCornerShape(10.dp)).padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(if (short) 12.dp else 18.dp))
                MhButton("Use e-mail and password", modifier = Modifier.focusRequester(emailFocus)) { onUseEmail() }
                trouble?.let {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8A8A))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(qrSize).background(Color.White, RoundedCornerShape(18.dp)).padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val url = link?.url
                    if (url.isNullOrBlank()) Spinner(40.dp)
                    else {
                        val bmp = remember(url) { qrImage(url, 560) }
                        if (bmp != null) Image(bmp, "QR code", Modifier.fillMaxSize(), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                    }
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                Text(
                    "Works only while this page is open; renews itself.",
                    style = MaterialTheme.typography.bodySmall, color = Mh.TextDim,
                    modifier = Modifier.width(qrSize), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).background(Mh.Red, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Text(n.toString(), style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A QR code as a picture: black modules on white, one quiet module around. */
internal fun qrImage(text: String, size: Int): androidx.compose.ui.graphics.ImageBitmap? = runCatching<androidx.compose.ui.graphics.ImageBitmap> {
    val hints = mapOf(
        com.google.zxing.EncodeHintType.MARGIN to 1,
        com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
    )
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints)
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    android.graphics.Bitmap.createBitmap(px, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, hint: String, password: Boolean,
    modifier: Modifier = Modifier, onDone: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontFamily = Inter),
        cursorBrush = SolidColor(Mh.Red),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Email,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        // A text field keeps Up/Down for its own cursor, so after Back hides the keyboard the
        // remote could not leave the field to reach Continue (found on the lab TV, 2026-10-01).
        // Up/Down now move focus like everywhere else; OK opens the keyboard again.
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                val key = e.key
                val down = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown
                when (key) {
                    androidx.compose.ui.input.key.Key.DirectionDown -> { if (down) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down); true }
                    androidx.compose.ui.input.key.Key.DirectionUp -> { if (down) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up); true }
                    androidx.compose.ui.input.key.Key.DirectionCenter -> { if (!down) keyboard?.show(); true }
                    else -> false
                }
            },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth()
                    .background(if (focused) Color(0x40FFFFFF) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.titleMedium, color = Mh.TextDim)
                inner()
            }
        },
    )
}
