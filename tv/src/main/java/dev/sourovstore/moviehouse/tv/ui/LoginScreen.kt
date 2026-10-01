package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.account.DeviceInfo
import dev.sourovstore.moviehouse.account.VerifyResult
import dev.sourovstore.moviehouse.tv.R
import kotlinx.coroutines.launch

private enum class Stage { EMAIL, PASSWORD, DEVICES }

/**
 * SIGN IN ON THE TV — e-mail, then password, with the system keyboard.
 *
 * The same account endpoints and the same device slots as the phone (the TV takes one slot).
 * Creating an account or setting a first password needs an e-mail code, which is far easier on
 * a phone, so the TV sends those viewers to the phone app instead of a 6-step form on a remote.
 * (A QR / code pairing sign-in is planned and needs a small server addition.)
 */
@Composable
fun LoginScreen(onSignedIn: () -> Unit) {
    var stage by remember { mutableStateOf(Stage.EMAIL) }
    var mail by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var devices by remember { mutableStateOf<List<DeviceInfo>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val fieldFocus = remember { FocusRequester() }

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
                            error = if (r.next == "create") "No MovieHouse account uses this e-mail. Create one in the MovieHouse phone app, then sign in here."
                            else "This account has no password yet. Set one in the MovieHouse phone app, then sign in here."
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
            Stage.DEVICES -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(Mh.Bg), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.mh_glyph), "MovieHouse", Modifier.height(56.dp))
            Text(
                when (stage) { Stage.EMAIL -> "Sign in to MovieHouse"; Stage.PASSWORD -> "Enter your password"; Stage.DEVICES -> "Too many devices" },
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
                        modifier = Modifier.focusRequester(fieldFocus),
                        onDone = { submit() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MhButton(if (busy) "Please wait…" else if (stage == Stage.EMAIL) "Continue" else "Sign in", primary = true) { submit() }
                        if (stage == Stage.PASSWORD) MhButton("Change e-mail") { stage = Stage.EMAIL; error = null }
                    }
                }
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
    LaunchedEffect(stage) { fieldFocus.focusSoon() }
}

@Composable
private fun Field(
    value: String, onChange: (String) -> Unit, hint: String, password: Boolean,
    modifier: Modifier = Modifier, onDone: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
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
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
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
