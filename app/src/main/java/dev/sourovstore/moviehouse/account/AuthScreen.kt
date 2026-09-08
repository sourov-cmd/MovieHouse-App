package dev.sourovstore.moviehouse.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * সাইন-আপ / সাইন-ইন / পাসওয়ার্ড ভুলে যাওয়া — সব একটাই পর্দা।
 * =============================================================================
 * মালিকের নিয়ম হুবহু:
 *   • প্রথমে শুধু ইমেইল। সার্ভারই বলে দেয় এরপর কী — তাই Sign Up / Sign In আলাদা
 *     বোতামের দরকার নেই।
 *   • নতুন হলে: পাসওয়ার্ড + কনফার্ম পাসওয়ার্ড (চোখের আইকনে দেখা/লুকানো, লাইভ
 *     নিয়মের টিক, শক্তির বার, মিল হচ্ছে কি না) → তারপর ইমেইলের ৬ ডিজিটের কোড।
 *   • পাসওয়ার্ড আগেই বসানো থাকলে: শুধু পাসওয়ার্ড, কনফার্ম নয়, কোনো মেইলও নয়।
 *   • পুরনো ইউজার (পাসওয়ার্ড নেই): শুধু পাসওয়ার্ড বসাবে — **কোনো মেইল যাবে না**।
 *   • Forgot password আছে।
 *   • Skip নেই — অ্যাকাউন্ট ছাড়া ভেতরে ঢোকা যায় না।
 * সব লেখা ইংরেজিতে।
 */
internal enum class AuthStage { EMAIL, CREATE, LOGIN, SET, CODE, RESET }

@Composable
fun AuthScreen(topInset: androidx.compose.ui.unit.Dp, onSignedIn: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(AuthStage.EMAIL) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown -= 1 } }

    fun clearMsg() { error = null; info = null }

    /* ---------------------------------------------------------------- ধাপ ১ */
    fun continueWithEmail() {
        val mail = email.trim()
        if (!mail.contains("@") || mail.length < 6) { error = "Enter a valid email address."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.start(mail)
            busy = false
            pw = ""; pw2 = ""; code = ""
            when {
                r.ok && r.next == "password" -> stage = AuthStage.LOGIN
                r.ok && r.next == "set" -> stage = AuthStage.SET
                r.ok && r.next == "create" -> stage = AuthStage.CREATE
                else -> error = authError(r.errorCode ?: r.error, r.message)
            }
        }
    }

    /* --------------------------------------------------- নতুন অ্যাকাউন্ট (create) */
    fun createAccount() {
        if (!PasswordRules.ok(pw)) { error = "Your password does not meet the rules yet."; return }
        if (pw != pw2) { error = "Both passwords are not the same."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.signUp(email, pw)
            busy = false
            when {
                r.ok -> {
                    stage = AuthStage.CODE
                    info = "We emailed a 6-digit code to ${email.trim()}."
                    cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
                }
                r.errorCode == "email_taken" -> {
                    stage = AuthStage.LOGIN
                    info = "This email already has an account — enter its password."
                }
                else -> error = authError(r.errorCode ?: r.error, null, r.retryInMs)
            }
        }
    }

    /* ------------------------------------------------------- পাসওয়ার্ড দিয়ে ঢোকা */
    fun signIn() {
        if (pw.isEmpty()) { error = "Enter your password."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.passwordLogin(email, pw)
            busy = false
            when {
                r.ok -> onSignedIn()
                r.errorCode == "no_password" -> { stage = AuthStage.SET; info = "Set a password for this account to continue." }
                r.errorCode == "otp_required" -> { stage = AuthStage.CREATE; info = "Finish creating your account first." }
                r.errorCode == "bad_password" ->
                    error = "That password is not right." + (r.left?.let { " $it tries left." } ?: "")
                else -> error = authError(r.errorCode ?: r.error, null, r.retryInMs, r.maxDevices)
            }
        }
    }

    /* ------------------------------- পুরনো ইউজার পাসওয়ার্ড বসায় (মেইল ছাড়াই) */
    fun setForLegacy() {
        if (!PasswordRules.ok(pw)) { error = "Your password does not meet the rules yet."; return }
        if (pw != pw2) { error = "Both passwords are not the same."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.setPasswordFor(email, pw)
            when {
                r.ok -> { busy = false; onSignedIn() }
                // এই ফোনটা ঐ অ্যাকাউন্টের চেনা ফোন নয় — তখন একটা কোড লাগে
                r.errorCode == "otp_required" -> {
                    val sent = Account.forgotPassword(email)
                    busy = false
                    if (sent.ok) {
                        stage = AuthStage.RESET
                        info = "This phone is new for that account, so we emailed a 6-digit code to be safe."
                        cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
                    } else error = authError(sent.errorCode ?: sent.error, null, sent.retryInMs)
                }
                r.errorCode == "has_password" -> { busy = false; stage = AuthStage.LOGIN; info = "This account already has a password." }
                else -> { busy = false; error = authError(r.errorCode ?: r.error, null, r.retryInMs, r.maxDevices) }
            }
        }
    }

    /* ------------------------------------------------------------ ইমেইলের কোড */
    fun submitCode() {
        if (code.trim().length != 6) { error = "Enter the 6-digit code from your email."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.verify(email, code)
            busy = false
            when {
                r.ok -> onSignedIn()
                r.errorCode == "wrong_code" ->
                    error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                else -> error = authError(r.errorCode ?: r.error, null, r.retryInMs, r.maxDevices)
            }
        }
    }

    fun resendCode() {
        val wait = CodeGuard.waitSeconds(email)
        if (wait > 0) {
            cooldown = wait
            error = "Please wait ${LadderRules.humanWait(wait)} before asking for another code."
            return
        }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.requestCode(email)
            busy = false
            if (r.ok) {
                info = "A new code is on its way."
                cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
            } else error = authError(r.errorCode ?: r.error, null, r.retryInMs)
        }
    }

    fun startForgot() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.forgotPassword(email)
            busy = false
            if (r.ok) {
                stage = AuthStage.RESET
                pw = ""; pw2 = ""; code = ""
                info = "We emailed a 6-digit code to ${email.trim()}. Enter it and choose a new password."
                cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
            } else error = authError(r.errorCode ?: r.error, null, r.retryInMs)
        }
    }

    fun submitReset() {
        if (code.trim().length != 6) { error = "Enter the 6-digit code from your email."; return }
        if (!PasswordRules.ok(pw)) { error = "Your new password does not meet the rules yet."; return }
        if (pw != pw2) { error = "Both passwords are not the same."; return }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.resetPassword(email, code, pw)
            busy = false
            when {
                r.ok -> onSignedIn()
                r.errorCode == "wrong_code" ->
                    error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                else -> error = authError(r.errorCode ?: r.error, null, r.retryInMs, r.maxDevices)
            }
        }
    }

    /* ------------------------------------------------------------------- UI */
    val title = when (stage) {
        AuthStage.EMAIL -> "Sign in or create your account"
        AuthStage.CREATE -> "Choose a password"
        AuthStage.LOGIN -> "Welcome back"
        AuthStage.SET -> "Set your password"
        AuthStage.CODE -> "Enter your code"
        AuthStage.RESET -> "Choose a new password"
    }
    val subtitle = when (stage) {
        AuthStage.EMAIL -> "Type your email. We'll take you to the right step — no password to guess, nothing to pick."
        AuthStage.CREATE -> "Your account is ${email.trim()}. Pick a password you'll remember, then we'll email one code to confirm it's really you."
        AuthStage.LOGIN -> "Signing in as ${email.trim()}."
        AuthStage.SET -> "You already have an account (${email.trim()}). Set a password once and you'll never wait for an email code again. No email is sent for this."
        AuthStage.CODE -> "We sent a 6-digit code to ${email.trim()}. It expires in 10 minutes."
        AuthStage.RESET -> "Enter the code we emailed to ${email.trim()}, then choose a new password."
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = topInset + 52.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 44.dp)
        Spacer(Modifier.height(30.dp))
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(subtitle, color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
        Spacer(Modifier.height(24.dp))

        when (stage) {
            AuthStage.EMAIL -> {
                MhField(email, { email = it; clearMsg() }, "Email address", KeyboardType.Email)
                Spacer(Modifier.height(16.dp))
                MhButton(if (busy) "Checking…" else "Continue", enabled = !busy) { continueWithEmail() }
            }

            AuthStage.LOGIN -> {
                MhPasswordField(pw, { pw = it; clearMsg() }, "Password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(16.dp))
                MhButton(if (busy) "Signing in…" else "Sign in", enabled = !busy) { signIn() }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Forgot your password?",
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = !busy) { startForgot() },
                )
            }

            AuthStage.CREATE, AuthStage.SET -> {
                MhPasswordField(pw, { pw = it; clearMsg() }, "Password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhStrengthBar(pw)
                Spacer(Modifier.height(12.dp))
                MhPasswordField(pw2, { pw2 = it; clearMsg() }, "Confirm password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhMatchLine(pw, pw2)
                Spacer(Modifier.height(14.dp))
                MhRuleList(pw)
                Spacer(Modifier.height(18.dp))
                val ready = PasswordRules.ok(pw) && PasswordRules.matches(pw, pw2)
                MhButton(
                    when {
                        busy && stage == AuthStage.CREATE -> "Creating…"
                        busy -> "Saving…"
                        stage == AuthStage.CREATE -> "Create account"
                        else -> "Save password and continue"
                    },
                    enabled = !busy && ready,
                ) { if (stage == AuthStage.CREATE) createAccount() else setForLegacy() }
            }

            AuthStage.CODE -> {
                MhField(
                    code,
                    { if (it.length <= 6 && it.all { c -> c.isDigit() }) { code = it; clearMsg() } },
                    "6-digit code", KeyboardType.NumberPassword,
                )
                Spacer(Modifier.height(16.dp))
                MhButton(if (busy) "Checking…" else "Confirm and sign in", enabled = !busy) { submitCode() }
                Spacer(Modifier.height(14.dp))
                Text(
                    if (cooldown > 0) "Resend code in ${LadderRules.humanWait(cooldown)}" else "Resend code",
                    color = if (cooldown > 0) MhTextDim else Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = cooldown == 0 && !busy) { resendCode() },
                )
            }

            AuthStage.RESET -> {
                MhField(
                    code,
                    { if (it.length <= 6 && it.all { c -> c.isDigit() }) { code = it; clearMsg() } },
                    "6-digit code", KeyboardType.NumberPassword,
                )
                Spacer(Modifier.height(12.dp))
                MhPasswordField(pw, { pw = it; clearMsg() }, "New password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhStrengthBar(pw)
                Spacer(Modifier.height(12.dp))
                MhPasswordField(pw2, { pw2 = it; clearMsg() }, "Confirm new password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhMatchLine(pw, pw2)
                Spacer(Modifier.height(14.dp))
                MhRuleList(pw)
                Spacer(Modifier.height(18.dp))
                MhButton(
                    if (busy) "Saving…" else "Save and sign in",
                    enabled = !busy && PasswordRules.ok(pw) && PasswordRules.matches(pw, pw2) && code.length == 6,
                ) { submitReset() }
                Spacer(Modifier.height(14.dp))
                Text(
                    if (cooldown > 0) "Resend code in ${LadderRules.humanWait(cooldown)}" else "Resend code",
                    color = if (cooldown > 0) MhTextDim else Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = cooldown == 0 && !busy) { startForgot() },
                )
            }
        }

        if (stage != AuthStage.EMAIL) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Use a different email",
                color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !busy) {
                    stage = AuthStage.EMAIL; pw = ""; pw2 = ""; code = ""; clearMsg()
                },
            )
        }

        if (info != null) {
            Spacer(Modifier.height(18.dp))
            Text(info!!, color = MhTextSecondary, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        }
        if (error != null) {
            Spacer(Modifier.height(18.dp))
            Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        }

        Spacer(Modifier.height(28.dp))
        Text(
            "An account keeps your downloads, your list and your progress tied to you — " +
                "and it is what stops other people from using MovieHouse in your name.",
            color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
        )
    }
}

/**
 * সার্ভারের `errorCode` → ইউজার যা পড়ে।
 * =============================================================================
 * ⚠️ এখানে যা লেখা নেই, সেটা \"Could not reach MovieHouse\" হয়ে যায় — ঠিক এই
 * ফাঁদেই v6 পড়েছিল: সার্ভার `code_expired` পাঠাত, অ্যাপ `expired` খুঁজত, তাই
 * প্রতিটা বৈধ ভুল \"নেট নেই\" হয়ে দেখা দিত। নতুন কোনো error যোগ করলে এখানেও
 * তার বাক্য যোগ করতে হবে।
 */
internal fun authError(code: String?, message: String? = null, retryInMs: Long = 0, maxDevices: Int? = null): String {
    val wait = if (retryInMs > 0) " Try again in ${LadderRules.humanWait((retryInMs / 1000).toInt().coerceAtLeast(1))}." else ""
    return when (code) {
        "bad_email", "invalid_email" -> "Enter a valid email address."
        "disposable_email", "disposable" -> "Temporary email addresses are not allowed."
        "weak_password" -> "Your password does not meet the rules yet."
        "bad_password" -> "That password is not right."
        "no_account" -> "We don't have an account for that email. Check the spelling."
        "email_taken" -> "This email already has an account — enter its password."
        "wrong_code", "bad_code" -> "That code doesn't match."
        "code_expired", "expired" -> "That code has expired. Ask for a new one."
        "too_many_attempts" -> "Too many wrong tries.$wait"
        "too_soon", "cooldown" -> "Please wait a moment before asking for a new code.$wait"
        "rate_limited", "rate_limited_ip", "too_many" -> "Too many attempts from here.$wait"
        "signup_limit_ip" -> "Too many new accounts from this connection today."
        "device_limit" -> "This account is already on ${maxDevices ?: 3} devices. Remove one and try again."
        "banned" -> "This account has been suspended."
        "signups_closed" -> message?.ifBlank { null } ?: "New sign-ups are paused right now. Please try later."
        "maintenance" -> message?.ifBlank { null } ?: "MovieHouse is under maintenance. Please try again shortly."
        "mail_failed" -> "We could not send the email. Please try again in a minute."
        "otp_required" -> "For safety we need to email you a code first."
        else -> "Could not reach MovieHouse. Check your connection."
    }
}

@Composable
internal fun MhField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = MhRed,
            unfocusedBorderColor = MhTextDim,
            focusedLabelColor = MhTextSecondary,
            unfocusedLabelColor = MhTextDim,
            cursorColor = MhRed,
            focusedContainerColor = MhSurface,
            unfocusedContainerColor = MhSurface,
        ),
    )
}

@Composable
internal fun MhButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) MhRed else MhRedDark)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
