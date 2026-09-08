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
 * সাইন-আপ / সাইন-ইন / "পাসওয়ার্ড ভুলে গেছি" — তিনটাই একটাই পর্দা: ইমেইলে কোড →
 * কোড দিলেই ভেতরে। সাইন-ইনের পর ইউজার চাইলে পাসওয়ার্ড বসাতে পারে ([AppLock]),
 * তখন এই ফোনে পরেরবার ফিরতে কোনো মেইল খরচ হয় না।
 * মালিকের নিয়ম অনুযায়ী অ্যাকাউন্ট বাধ্যতামূলক, তাই এই পর্দা এড়ানো যায় না।
 * সব লেখা ইংরেজিতে।
 */
@Composable
fun AuthScreen(topInset: androidx.compose.ui.unit.Dp, onSignedIn: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf(0) }            // 0 = email, 1 = code
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cooldown) {
        if (cooldown > 0) { delay(1000); cooldown -= 1 }
    }

    fun send() {
        val mail = email.trim()
        if (!mail.contains("@") || mail.length < 6) { error = "Enter a valid email address."; return }
        // প্রতিটা কোড একটা মেইল। তাই ধাপে ধাপে অপেক্ষা বাড়ে, আর সেটা অ্যাপ বন্ধ
        // করে খুললেও ভোলে না — নইলে লাগামটার কোনো মানেই থাকত না।
        val wait = CodeGuard.waitSeconds(mail)
        if (wait > 0) {
            cooldown = wait
            error = if (wait > 3600)
                "Too many codes for this email today. Try again in ${LadderRules.humanWait(wait)}, " +
                    "or use the last code we sent you."
            else "Please wait ${LadderRules.humanWait(wait)} before asking for another code."
            if (stage == 0) stage = 1
            return
        }
        busy = true; error = null
        scope.launch {
            val r = Account.requestCode(mail)
            busy = false
            when {
                r.ok -> {
                    stage = 1
                    cooldown = CodeGuard.waitSeconds(mail).coerceAtLeast(1)
                }
                r.error == "too_many" -> { error = "Too many codes requested. Try again later."; cooldown = 60 }
                r.error == "cooldown" -> { error = "Please wait a moment before asking for a new code."; cooldown = ((r.retryInMs / 1000).toInt()).coerceAtLeast(10) }
                r.error == "disposable" -> error = "Temporary email addresses are not allowed."
                r.error == "invalid_email" -> error = "Enter a valid email address."
                r.error == "signups_closed" -> error = "New sign-ups are paused right now. Please try later."
                r.error == "maintenance" -> error = "MovieHouse is under maintenance. Please try again shortly."
                else -> error = "Could not reach MovieHouse. Check your connection."
            }
        }
    }

    fun verify() {
        if (code.trim().length != 6) { error = "Enter the 6-digit code from your email."; return }
        busy = true; error = null
        scope.launch {
            val r = Account.verify(email, code)
            busy = false
            when {
                r.ok -> onSignedIn()
                r.error == "bad_code" -> error = "That code doesn't match." + (r.left?.let { " $it attempts left." } ?: "")
                r.error == "expired" -> { error = "That code has expired. Send a new one."; stage = 0 }
                r.error == "too_many_attempts" -> { error = "Too many wrong attempts. Ask for a new code."; stage = 0 }
                r.error == "device_limit" -> error = "This account is already on ${r.maxDevices ?: 3} devices. Remove one and try again."
                r.error == "banned" -> error = "This account has been suspended."
                else -> error = "Could not reach MovieHouse. Check your connection."
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = topInset + 56.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 44.dp)
        Spacer(Modifier.height(34.dp))

        Text(
            if (stage == 0) "Sign in or create your account" else "Enter your code",
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (stage == 0) "We'll email you a 6-digit code. No password to remember, nothing to forget."
            else "We sent a 6-digit code to ${email.trim()}. It expires in 10 minutes." +
                if (CodeGuard.sentCount(email) >= 2) " Each new code takes a little longer to send, so use the newest one." else "",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(26.dp))

        if (stage == 0) {
            MhField(
                value = email,
                onValueChange = { email = it; error = null },
                label = "Email address",
                keyboard = KeyboardType.Email,
            )
            Spacer(Modifier.height(16.dp))
            MhButton(if (busy) "Sending…" else "Send code", enabled = !busy) { send() }
            Spacer(Modifier.height(12.dp))
            Text(
                "After you sign in you can set a password, and then this phone won't need email codes.",
                color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
            )
        } else {
            MhField(
                value = code,
                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { code = it; error = null } },
                label = "6-digit code",
                keyboard = KeyboardType.NumberPassword,
            )
            Spacer(Modifier.height(16.dp))
            MhButton(if (busy) "Checking…" else "Sign in", enabled = !busy) { verify() }
            Spacer(Modifier.height(14.dp))
            Text(
                if (cooldown > 0) "Resend code in ${LadderRules.humanWait(cooldown)}" else "Resend code",
                color = if (cooldown > 0) MhTextDim else Color.White,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = cooldown == 0 && !busy) { send() },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Use a different email",
                color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !busy) { stage = 0; code = ""; error = null },
            )
        }

        if (error != null) {
            Spacer(Modifier.height(18.dp))
            Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = TextAlign.Center)
        }

        Spacer(Modifier.height(30.dp))
        Text(
            "An account keeps your downloads, your list and your progress tied to you — " +
                "and it is what stops other people from using MovieHouse in your name.",
            color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
        )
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
