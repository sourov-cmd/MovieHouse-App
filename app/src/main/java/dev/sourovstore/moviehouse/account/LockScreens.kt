package dev.sourovstore.moviehouse.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * তালা খোলার পর্দা — পাসওয়ার্ড দিয়ে এই ফোনে ফেরা, কোনো মেইল ছাড়াই।
 * সব লেখা ইংরেজিতে, ইউজারের ভাষায়; কোনো কোড বা টেকনিক্যাল শব্দ নয়।
 */
@Composable
fun UnlockScreen(topInset: Dp, onUnlocked: () -> Unit, onUseEmailCode: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun tryUnlock() {
        if (password.isEmpty()) return
        busy = true; error = null
        scope.launch {
            // চাবি বানাতে কিছুটা সময় লাগে (ইচ্ছে করেই), তাই মূল থ্রেড আটকে রাখা হয় না।
            val payload = withContext(Dispatchers.Default) { AppLock.unlock(password) }
            busy = false
            if (payload != null) {
                Account.restoreSession(payload)
                onUnlocked()
            } else {
                password = ""
                error = if (AppLock.hasPassword) {
                    "That password doesn't match. ${AppLock.failsLeft} tries left."
                } else {
                    "Too many wrong tries. Sign in with an email code instead."
                }
                if (!AppLock.hasPassword) onUseEmailCode()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = topInset + 60.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 44.dp)
        Spacer(Modifier.height(34.dp))
        Text("Welcome back", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            AppLock.lockedEmail?.let { "Enter your password to continue as $it." }
                ?: "Enter your password to continue.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(26.dp))
        MhPasswordField(password, { password = it; error = null }, "Password")
        Spacer(Modifier.height(16.dp))
        MhButton(if (busy) "Checking…" else "Continue", enabled = !busy && password.isNotEmpty()) { tryUnlock() }
        Spacer(Modifier.height(16.dp))
        Text(
            "Forgot your password?",
            color = Color.White, fontSize = 13.sp,
            modifier = Modifier.clickable(enabled = !busy) {
                AppLock.forget()
                onUseEmailCode()
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "We'll email you a 6-digit code instead, and you can set a new password after that.",
            color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
        )
        if (error != null) {
            Spacer(Modifier.height(18.dp))
            Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/**
 * পাসওয়ার্ড বসানোর পর্দা। সাইন-ইনের ঠিক পরে একবার দেখানো হয় (এড়িয়ে যাওয়া যায়),
 * আর সেটিংস থেকে যখন খুশি।
 *
 * লেখাগুলো ঠিক যা সত্যি তাই বলে: এই পাসওয়ার্ড এই ফোনে দ্রুত ঢোকার জন্য।
 */
@Composable
fun SetPasswordScreen(topInset: Dp, onDone: () -> Unit, onSkip: (() -> Unit)? = null) {
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val changing = AppLock.hasPassword

    fun save() {
        if (pw1.length < LockRules.MIN_PASSWORD) {
            error = "Use at least ${LockRules.MIN_PASSWORD} characters."; return
        }
        if (pw1 != pw2) { error = "The two passwords don't match."; return }
        val token = Account.token
        val mail = Account.email
        if (token == null || mail == null) { error = "Sign in first, then set your password."; return }
        busy = true; error = null
        scope.launch {
            val ok = withContext(Dispatchers.Default) {
                AppLock.setPassword(pw1, token, mail, System.currentTimeMillis() + 89L * 24 * 3600 * 1000)
            }
            busy = false
            if (ok) onDone() else error = "Could not save your password. Please try again."
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = topInset + 50.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 38.dp)
        Spacer(Modifier.height(30.dp))
        Text(
            if (changing) "Change your password" else "Set a password",
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Next time you open MovieHouse on this phone, your password gets you straight in — " +
                "no waiting for an email code. Email codes still work whenever you need them.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(24.dp))
        MhPasswordField(pw1, { pw1 = it; error = null }, "New password")
        Spacer(Modifier.height(12.dp))
        MhPasswordField(pw2, { pw2 = it; error = null }, "Repeat password")
        Spacer(Modifier.height(16.dp))
        MhButton(if (busy) "Saving…" else "Save password", enabled = !busy) { save() }
        if (onSkip != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Not now", color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !busy) { onSkip() },
            )
        }
        if (error != null) {
            Spacer(Modifier.height(18.dp))
            Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(26.dp))
        Text(
            "Your password never leaves this phone. It unlocks the sign-in that is already " +
                "stored here, so on a new phone you sign in with an email code first.",
            color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
        )
    }
}

@Composable
internal fun MhPasswordField(value: String, onValueChange: (String) -> Unit, label: String) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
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
