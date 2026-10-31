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
 *   • প্রতিটা ধাপ **আলাদা পাতায়**, কখনো এক পাতায় দুটো কাজ নয় (v8-এ ঠিক করা):
 *       নতুন হলে       →  পাসওয়ার্ড + কনফার্ম  →  ইমেইলের কোড
 *       পুরনো, অচেনা ফোন →  পাসওয়ার্ড + কনফার্ম  →  ইমেইলের কোড
 *       পাসওয়ার্ড ভুলে গেলে →  ইমেইলের কোড      →  নতুন পাসওয়ার্ড + কনফার্ম
 *   • পাসওয়ার্ড আগেই বসানো থাকলে: শুধু পাসওয়ার্ড, কনফার্ম নয়, কোনো মেইলও নয়।
 *   • পুরনো ইউজার নিজের চেনা ফোনে: শুধু পাসওয়ার্ড বসাবে — **কোনো মেইল যাবে না**।
 *   • প্রতিটা বোতাম শর্ত পূরণ না হওয়া পর্যন্ত নিষ্ক্রিয় (পাসওয়ার্ডের নিয়ম, দুটো
 *     পাসওয়ার্ডের মিল, কোড ঠিক ৬ ডিজিট) — মালিকের স্পষ্ট নির্দেশ।
 *   • ডিভাইস কোটা ভরে গেলে এই পর্দা থেকেই একটা ফোন সরানো যায়, নইলে ইউজার
 *     নিজের অ্যাকাউন্টেই ঢুকতে পারত না (v7-এ ঠিক এটাই হয়েছিল)।
 *   • Skip নেই — অ্যাকাউন্ট ছাড়া ভেতরে ঢোকা যায় না।
 * সব লেখা ইংরেজিতে।
 */
internal enum class AuthStage {
    EMAIL,        // ইমেইল
    CREATE,       // নতুন: পাসওয়ার্ড + কনফার্ম
    LOGIN,        // পাসওয়ার্ড দিয়ে ঢোকা
    SET,          // পুরনো ইউজার: পাসওয়ার্ড + কনফার্ম
    CODE,         // সাইন-আপের কোড
    SET_CODE,     // পাসওয়ার্ড বসানোর কোড (অচেনা ফোন)
    RESET_CODE,   // ভুলে যাওয়া: আগে কোড
    RESET_PW,     // ...তারপর নতুন পাসওয়ার্ড
    DEVICES,      // কোটা ভরা — একটা ফোন সরান
}

@Composable
fun AuthScreen(topInset: androidx.compose.ui.unit.Dp, onSignedIn: () -> Unit) {
    /**
     * ফিরে আসা ইউজার (v13)। কোড চাওয়ার পর অ্যাপ বন্ধ করে ইমেইল দেখতে গেলে আগে
     * সব হারিয়ে যেত আর আরেকটা মেইল খরচ হতো। এখন ঐ ধাপটাই ফিরে আসে — কোনো নতুন
     * কোড পাঠানো হয় না, আগের কোডটাই কাজে লাগে।
     *   CODE / RESET_CODE  → সোজা কোডের ঘরে (পাসওয়ার্ড সার্ভারে আগেই আছে)
     *   SET_CODE           → পাসওয়ার্ডের পাতায়, কারণ পাসওয়ার্ড ও কোড একসাথে যায়;
     *                        Continue চাপলে **মেইল ছাড়াই** কোডের ঘরে নামে
     */
    val resumed = remember { PendingCode.load() }
    var email by remember { mutableStateOf(resumed?.email ?: "") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var codeAlreadySent by remember { mutableStateOf(resumed?.stage == AuthStage.SET_CODE.name) }
    var stage by remember {
        mutableStateOf(
            when (resumed?.stage) {
                AuthStage.CODE.name -> AuthStage.CODE
                AuthStage.RESET_CODE.name -> AuthStage.RESET_CODE
                AuthStage.SET_CODE.name -> AuthStage.SET
                else -> AuthStage.EMAIL
            }
        )
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    /* absolute instant the temporary block lifts; 0 = no countdown */
    var retryAt by remember { mutableLongStateOf(0L) }
    var retryLeft by remember { mutableIntStateOf(0) }
    var devices by remember { mutableStateOf<List<DeviceInfo>>(emptyList()) }
    var maxDevices by remember { mutableIntStateOf(3) }
    /* কোটা ছাড়ানোর পর কোন কাজে ফিরতে হবে — লগইন না পাসওয়ার্ড বসানো */
    var afterDevices by remember { mutableStateOf(AuthStage.LOGIN) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cooldown) { if (cooldown > 0) { delay(1000); cooldown -= 1 } }

    /* the live countdown: recompute from the absolute instant, so it stays right even if the
     * device sleeps or the composition restarts */
    LaunchedEffect(retryAt) {
        while (retryAt > 0L) {
            val left = ((retryAt - System.currentTimeMillis()) / 1000L).toInt()
            retryLeft = left.coerceAtLeast(0)
            if (left <= 0) { retryAt = 0L; break }
            delay(1000)
        }
    }

    /* ফিরে আসার সময় সত্যি কথাটা বলা, আর "Resend" ঘড়িটা যেখানে ছিল সেখান থেকেই */
    LaunchedEffect(Unit) {
        if (resumed != null && stage != AuthStage.EMAIL) {
            cooldown = CodeGuard.waitSeconds(resumed.email)
            info = when {
                stage == AuthStage.SET ->
                    "We already emailed a code to ${resumed.email}. Type your password again and the code comes next — no new email is sent."
                resumed.fresh ->
                    "You were here already — the code we emailed to ${resumed.email} still works. No new email was sent."
                else ->
                    "That code has probably expired by now. Try it, or ask for a new one below."
            }
        }
    }

    fun clearMsg() { error = null; info = null; retryAt = 0L }

    /**
     * 2026-10-31 (owner): a temporary block must never look like the user's fault. The server now
     * sends `retryInMs` (and `retryAtMs`) for signups_closed / mail_unavailable / rate limits, so
     * instead of a dead sentence the screen keeps a real clock and ticks it down every second.
     */
    fun setErr(code: String?, message: String? = null, retryInMs: Long = 0, maxDevices: Int? = null) {
        error = authError(code, message, retryInMs, maxDevices)
        retryAt = if (retryInMs > 0) System.currentTimeMillis() + retryInMs else 0L
    }

    /** device_limit এলে তালিকার পর্দা দেখাও — আর কোনো পথ ইউজারের হাতে নেই */
    fun handleLimit(r: VerifyResult, back: AuthStage): Boolean {
        if (r.errorCode != "device_limit" && r.error != "device_limit") return false
        devices = r.deviceList
        maxDevices = r.maxDevices ?: 3
        afterDevices = back
        stage = AuthStage.DEVICES
        info = null
        error = if (devices.isEmpty())
            "This account is already on ${r.maxDevices ?: 3} devices. Sign out on one of them and try again."
        else null
        return true
    }

    /**
     * The server saw a misspelt big provider (gamil.com, gmail.co …): the code would never arrive.
     * The field is corrected for them and they are told so; one more tap on Continue goes on.
     */
    fun typoFix(suggestion: String) {
        email = suggestion
        error = "Did you mean $suggestion? We corrected it — tap Continue."
    }

    /* ---------------------------------------------------------------- ধাপ ১ */
    fun continueWithEmail() {
        val mail = email.trim()
        if (!MhEmail.looksReal(mail)) { error = "Enter a valid email address."; return }
        if (resumed != null && !mail.equals(resumed.email, ignoreCase = true)) {
            PendingCode.clear(); codeAlreadySent = false
        }
        busy = true; clearMsg()
        scope.launch {
            val r = Account.start(mail)
            busy = false
            pw = ""; pw2 = ""; code = ""
            when {
                r.ok && r.next == "password" -> stage = AuthStage.LOGIN
                r.ok && r.next == "set" -> stage = AuthStage.SET
                r.ok && r.next == "create" -> stage = AuthStage.CREATE
                !r.suggestion.isNullOrBlank() -> typoFix(r.suggestion.orEmpty())
                else -> setErr(r.errorCode ?: r.error, r.message)
            }
        }
    }

    /* --------------------------------------------------- নতুন অ্যাকাউন্ট (create) */
    fun createAccount() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.signUp(email, pw)
            busy = false
            when {
                r.ok -> {
                    stage = AuthStage.CODE
                    code = ""
                    PendingCode.save(email, AuthStage.CODE.name)
                    info = "We emailed a 6-digit code to ${email.trim()}."
                    cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
                }
                !r.suggestion.isNullOrBlank() -> { stage = AuthStage.EMAIL; typoFix(r.suggestion.orEmpty()) }
                r.errorCode == "email_taken" -> {
                    stage = AuthStage.LOGIN
                    pw = ""; pw2 = ""
                    info = "This email already has an account — enter its password."
                }
                else -> setErr(r.errorCode ?: r.error, r.message, r.retryInMs)
            }
        }
    }

    /* ------------------------------------------------------- পাসওয়ার্ড দিয়ে ঢোকা */
    fun signIn() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.passwordLogin(email, pw)
            busy = false
            when {
                r.ok -> { PendingCode.clear(); onSignedIn() }
                handleLimit(r, AuthStage.LOGIN) -> {}
                r.errorCode == "no_password" -> { stage = AuthStage.SET; pw = ""; pw2 = ""; info = "Set a password for this account to continue." }
                r.errorCode == "otp_required" -> { stage = AuthStage.CREATE; info = "Finish creating your account first." }
                r.errorCode == "bad_password" ->
                    error = "That password is not right." + (r.left?.let { " $it tries left." } ?: "")
                else -> setErr(r.errorCode ?: r.error, r.message, r.retryInMs, r.maxDevices)
            }
        }
    }

    /* ------------------------------- পুরনো ইউজার পাসওয়ার্ড বসায় (মেইল ছাড়াই) */
    fun setForLegacy(withCode: String? = null) {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.setPasswordFor(email, pw, withCode)
            when {
                r.ok -> { busy = false; PendingCode.clear(); onSignedIn() }
                handleLimit(r, AuthStage.SET) -> busy = false
                /* এই ফোনটা ঐ অ্যাকাউন্টের চেনা ফোন নয় — এখন (পাসওয়ার্ড লেখা শেষ
                   হওয়ার পরেই) কোড পাঠিয়ে আলাদা পাতায় সেটা চাওয়া হয়। */
                r.errorCode == "otp_required" -> {
                    val sent = Account.setPasswordCode(email)
                    busy = false
                    if (sent.ok) {
                        stage = AuthStage.SET_CODE
                        code = ""
                        codeAlreadySent = true
                        PendingCode.save(email, AuthStage.SET_CODE.name)
                        info = "This phone is new for that account, so we emailed a 6-digit code to ${email.trim()} to be safe."
                        cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
                    } else setErr(sent.errorCode ?: sent.error, null, sent.retryInMs)
                }
                r.errorCode == "wrong_code" -> {
                    busy = false
                    error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                }
                r.errorCode == "has_password" -> { busy = false; stage = AuthStage.LOGIN; pw = ""; pw2 = ""; info = "This account already has a password." }
                else -> { busy = false; setErr(r.errorCode ?: r.error, r.message, r.retryInMs, r.maxDevices) }
            }
        }
    }

    /* ------------------------------------------------------------ ইমেইলের কোড */
    fun submitCode() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.verify(email, code)
            busy = false
            when {
                r.ok -> { PendingCode.clear(); onSignedIn() }
                handleLimit(r, AuthStage.CODE) -> {}
                r.errorCode == "wrong_code" ->
                    error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                else -> setErr(r.errorCode ?: r.error, r.message, r.retryInMs, r.maxDevices)
            }
        }
    }

    fun resend(kind: AuthStage) {
        val wait = CodeGuard.waitSeconds(email)
        if (wait > 0) {
            cooldown = wait
            error = "Please wait ${LadderRules.humanWait(wait)} before asking for another code."
            return
        }
        busy = true; clearMsg()
        scope.launch {
            val r = when (kind) {
                AuthStage.SET_CODE -> Account.setPasswordCode(email)
                AuthStage.RESET_CODE -> Account.forgotPassword(email)
                else -> SimpleResult(ok = Account.requestCode(email).ok)
            }
            busy = false
            if (r.ok) {
                info = "A new code is on its way."
                PendingCode.save(email, kind.name)
                cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
            } else setErr(r.errorCode ?: r.error, r.message, r.retryInMs)
        }
    }

    /* ------------------------------------ ভুলে যাওয়া: আগে কোড, তারপর পাসওয়ার্ড */
    fun startForgot() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.forgotPassword(email)
            busy = false
            if (r.ok) {
                stage = AuthStage.RESET_CODE
                pw = ""; pw2 = ""; code = ""
                PendingCode.save(email, AuthStage.RESET_CODE.name)
                info = "We emailed a 6-digit code to ${email.trim()}."
                cooldown = CodeGuard.waitSeconds(email).coerceAtLeast(1)
            } else setErr(r.errorCode ?: r.error, r.message, r.retryInMs)
        }
    }

    /** কোডটা আগে যাচাই — কোড খরচ হয় না, তাই পরের পাতায় সেটাই আবার চলে */
    fun checkResetCode() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.checkCode(email, code, "reset")
            busy = false
            when {
                r.ok -> { stage = AuthStage.RESET_PW; pw = ""; pw2 = "" }
                r.errorCode == "wrong_code" -> error = "That code doesn't match. Check the newest email."
                else -> setErr(r.errorCode ?: r.error, r.message, r.retryInMs)
            }
        }
    }

    fun submitReset() {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.resetPassword(email, code, pw)
            busy = false
            when {
                r.ok -> { PendingCode.clear(); onSignedIn() }
                handleLimit(r, AuthStage.RESET_PW) -> {}
                r.errorCode == "wrong_code" -> {
                    stage = AuthStage.RESET_CODE
                    error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                }
                else -> setErr(r.errorCode ?: r.error, r.message, r.retryInMs, r.maxDevices)
            }
        }
    }

    /* ------------------------------------------- কোটা ভরা: একটা ফোন সরিয়ে দেওয়া */
    fun release(dev: DeviceInfo) {
        busy = true; clearMsg()
        scope.launch {
            val r = Account.releaseDevice(email, pw, dev.id)
            busy = false
            if (r.ok) {
                devices = devices.filterNot { it.id == dev.id }
                info = "Removed. You can sign in on this phone now."
                stage = afterDevices
            } else setErr(r.errorCode ?: r.error, r.message, r.retryInMs)
        }
    }

    /* ------------------------------------------------------------------- UI */
    val title = when (stage) {
        AuthStage.EMAIL -> "Sign in or create your account"
        AuthStage.CREATE -> "Choose a password"
        AuthStage.LOGIN -> "Welcome back"
        AuthStage.SET -> "Set your password"
        AuthStage.CODE -> "Enter your code"
        AuthStage.SET_CODE -> "Confirm it's you"
        AuthStage.RESET_CODE -> "Enter your code"
        AuthStage.RESET_PW -> "Choose a new password"
        AuthStage.DEVICES -> "Too many devices"
    }
    val subtitle = when (stage) {
        AuthStage.EMAIL -> "Type your email. We'll take you to the right step — no password to guess, nothing to pick."
        AuthStage.CREATE -> "Your account is ${email.trim()}. Pick a password you'll remember — we'll email one code next to confirm it's really you."
        AuthStage.LOGIN -> "Signing in as ${email.trim()}."
        AuthStage.SET -> "You already have an account (${email.trim()}). Set a password once and you'll never wait for an email code again."
        AuthStage.CODE -> "We sent a 6-digit code to ${email.trim()}. It expires in 10 minutes."
        AuthStage.SET_CODE -> "Enter the 6-digit code we emailed to ${email.trim()}, and your new password is saved."
        AuthStage.RESET_CODE -> "Enter the 6-digit code we emailed to ${email.trim()}. You'll choose the new password on the next step."
        AuthStage.RESET_PW -> "Code accepted. Now choose the new password for ${email.trim()}."
        AuthStage.DEVICES -> "Your plan allows $maxDevices devices and they are all in use. Remove the one you no longer sign in on."
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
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
                MhButton(
                    if (busy) "Checking…" else "Continue",
                    enabled = !busy && MhEmail.looksReal(email),
                ) { continueWithEmail() }
            }

            AuthStage.LOGIN -> {
                MhPasswordField(pw, { pw = it; clearMsg() }, "Password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(16.dp))
                MhButton(if (busy) "Signing in…" else "Sign in", enabled = !busy && pw.isNotEmpty()) { signIn() }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Forgot your password?",
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = !busy) { startForgot() },
                )
            }

            /* একই তিনটে ঘর — নতুন অ্যাকাউন্ট, পুরনো ইউজারের সেট, আর রিসেট */
            AuthStage.CREATE, AuthStage.SET, AuthStage.RESET_PW -> {
                val isReset = stage == AuthStage.RESET_PW
                MhPasswordField(pw, { pw = it; clearMsg() }, if (isReset) "New password" else "Password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhStrengthBar(pw)
                Spacer(Modifier.height(12.dp))
                MhPasswordField(pw2, { pw2 = it; clearMsg() }, if (isReset) "Confirm new password" else "Confirm password", showPw, { showPw = !showPw })
                Spacer(Modifier.height(10.dp))
                MhMatchLine(pw, pw2)
                Spacer(Modifier.height(14.dp))
                MhRuleList(pw)
                Spacer(Modifier.height(18.dp))
                /* শর্ত পূরণ না হলে বোতাম নিষ্ক্রিয় — কোনো ধাপে ব্যতিক্রম নেই */
                val ready = PasswordRules.ok(pw) && PasswordRules.matches(pw, pw2)
                MhButton(
                    when {
                        busy && stage == AuthStage.CREATE -> "Creating…"
                        busy -> "Saving…"
                        stage == AuthStage.CREATE -> "Continue"
                        isReset -> "Save and sign in"
                        else -> "Continue"
                    },
                    enabled = !busy && ready,
                ) {
                    when (stage) {
                        AuthStage.CREATE -> createAccount()
                        // আগের কোডটা এখনো ইউজারের ইনবক্সে — নতুন মেইল নয়,
                        // সোজা কোডের ঘরে।
                        AuthStage.SET -> if (codeAlreadySent) {
                            clearMsg(); code = ""; stage = AuthStage.SET_CODE
                        } else setForLegacy()
                        else -> submitReset()
                    }
                }
            }

            AuthStage.CODE, AuthStage.SET_CODE, AuthStage.RESET_CODE -> {
                MhField(
                    code,
                    { if (it.length <= 6 && it.all { c -> c.isDigit() }) { code = it; clearMsg() } },
                    "6-digit code", KeyboardType.NumberPassword,
                )
                Spacer(Modifier.height(16.dp))
                MhButton(
                    when {
                        busy -> "Checking…"
                        stage == AuthStage.RESET_CODE -> "Continue"
                        stage == AuthStage.SET_CODE -> "Save password and sign in"
                        else -> "Confirm and sign in"
                    },
                    // ঠিক ৬ ডিজিট না হলে বোতাম নিষ্ক্রিয়
                    enabled = !busy && code.length == 6,
                ) {
                    when (stage) {
                        AuthStage.CODE -> submitCode()
                        AuthStage.SET_CODE -> setForLegacy(code)
                        else -> checkResetCode()
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    if (cooldown > 0) "Resend code in ${LadderRules.humanWait(cooldown)}" else "Resend code",
                    color = if (cooldown > 0) MhTextDim else Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable(enabled = cooldown == 0 && !busy) { resend(stage) },
                )
            }

            AuthStage.DEVICES -> {
                devices.forEach { d ->
                    MhDeviceRow(d, enabled = !busy) { release(d) }
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Removing a device only signs it out. Your downloads, list and progress stay on your account.",
                    color = MhTextDim, fontSize = 11.5.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
                )
                Spacer(Modifier.height(16.dp))
                MhButton("Back", enabled = !busy) { stage = afterDevices; clearMsg() }
            }
        }

        if (stage != AuthStage.EMAIL) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Use a different email",
                color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !busy) {
                    PendingCode.clear(); codeAlreadySent = false
                    stage = AuthStage.EMAIL; pw = ""; pw2 = ""; code = ""; devices = emptyList(); clearMsg()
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
            /* the live clock — only for a temporary block, never for a real mistake, and not when
             * the sentence already carries the wait (rate limits say "Try again in …") */
            if (retryAt > 0L && error?.contains("Try again in") != true) {
                Spacer(Modifier.height(6.dp))
                RetryCountdown(retryLeft)
            }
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
 * ইমেইল দেখতে সত্যি লাগে কি না — বোতাম কখন সক্রিয় হবে, সেটার একমাত্র নিয়ম।
 * ডোমেইনে একাধিক অংশ থাকতেই পারে (`mail.co.uk`), তাই শুধু একটাই ডট ধরে নেওয়া
 * যাবে না — ঐ ভুলে আসল ঠিকানা লিখেও বোতাম নিষ্ক্রিয় থাকত।
 */
internal object MhEmail {
    private val RE = Regex("^[^@\\s]+@[^@\\s]+\\.[A-Za-z]{2,}$")
    fun looksReal(mail: String): Boolean = RE.matches(mail.trim())
}

/** কোটা ভরে গেলে যে সারিগুলো দেখানো হয় — নাম, শেষ কবে চলেছে, আর সরানোর বোতাম */
@Composable
internal fun MhDeviceRow(d: DeviceInfo, enabled: Boolean, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MhSurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                d.name + if (d.thisPhone) " (this phone)" else "",
                color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                "Last used " + LadderRules.humanAgo(d.lastSeen) +
                    (d.appVersion?.let { " · app build $it" } ?: ""),
                color = MhTextDim, fontSize = 11.5.sp,
            )
        }
        Text(
            "Remove",
            color = if (enabled) MhRed else MhTextDim,
            fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(enabled = enabled) { onRemove() },
        )
    }
}

/**
 * সার্ভারের `errorCode` → ইউজার যা পড়ে।
 * =============================================================================
 * সতর্কতা: এখানে যা লেখা নেই, সেটা "Could not reach MovieHouse" হয়ে যায় — ঠিক এই
 * ফাঁদেই v6 পড়েছিল: সার্ভার `code_expired` পাঠাত, অ্যাপ `expired` খুঁজত, তাই
 * প্রতিটা বৈধ ভুল "নেট নেই" হয়ে দেখা দিত। নতুন কোনো error যোগ করলে এখানেও
 * তার বাক্য যোগ করতে হবে।
 */
internal fun authError(code: String?, message: String? = null, retryInMs: Long = 0, maxDevices: Int? = null): String {
    val wait = if (retryInMs > 0) " Try again in ${LadderRules.humanWait((retryInMs / 1000).toInt().coerceAtLeast(1))}." else ""
    return when (code) {
        "bad_email", "invalid_email" -> "Enter a valid email address."
        "disposable_email", "disposable" -> "Temporary email addresses are not allowed."
        "weak_password" -> "Your password does not meet the rules yet."
        "bad_password" -> "That password is not right."
        "no_password" -> "This account has no password yet. Set one to continue."
        "no_account" -> "We don't have an account for that email. Check the spelling."
        "email_taken" -> "This email already has an account — enter its password."
        "wrong_code", "bad_code" -> "That code doesn't match."
        "code_expired", "expired" -> "That code has expired. Ask for a new one."
        "too_many_attempts" -> "Too many wrong tries.$wait"
        "too_soon", "cooldown" -> "Please wait a moment before asking for a new code.$wait"
        "rate_limited", "rate_limited_ip", "too_many" -> "Too many attempts from here.$wait"
        "signup_limit_ip" -> "Too many new accounts from this connection today."
        "device_limit" -> "This account is already on ${maxDevices ?: 3} devices. Remove one to continue."
        "banned" -> "This account has been suspended."
        "signups_closed" -> message?.ifBlank { null } ?: "New sign-ups are paused for a short while. Please try again later."
        "maintenance" -> message?.ifBlank { null } ?: "MovieHouse is under maintenance. Please try again shortly."
        /* 2026-10-31: this code had no branch at all, so an empty Brevo quota fell through to
         * "Could not reach MovieHouse. Check your connection." — the app blamed the user's network
         * for our own mail outage. It is a temporary system limit, and it says so. */
        "mail_unavailable" -> "Email delivery is paused for a short while. Please try again later."
        "mail_failed" -> "We could not send the email. Please try again in a minute."
        "otp_required" -> "For safety we need to email you a code first."
        else -> "Could not reach MovieHouse. Check your connection."
    }
}

/**
 * 2026-10-31 (owner): the live clock under a temporary block. Kept as its own composable so the
 * screenshot test can draw it at a real size — the owner asked to SEE the countdown, not to be told
 * it exists.
 */
@Composable
internal fun RetryCountdown(secondsLeft: Int) {
    Text(
        "Available again in " + LadderRules.humanWait(secondsLeft.coerceAtLeast(1)),
        color = MhTextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center,
    )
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
        Text(text, color = if (enabled) Color.White else MhTextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
