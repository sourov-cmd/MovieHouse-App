package dev.sourovstore.moviehouse.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.launch

/**
 * পাসওয়ার্ড বসানো / বদলানো — ইতিমধ্যেই সাইন-ইন করা ইউজারের জন্য।
 * =============================================================================
 * মালিকের নিয়ম: যাঁরা আগে থেকেই অ্যাপে লগইন করা আছেন (পাসওয়ার্ড ছাড়া), তাঁরা
 * অ্যাপ খুললেই পাসওয়ার্ড বসানোর কথা পাবেন এবং **না বসানো পর্যন্ত অ্যাপ চালাতে
 * পারবেন না**। কেউ লগআউট হয় না, একটাও মেইল খরচ হয় না — সার্ভার চলতি সেশনটাকেই
 * প্রমাণ ধরে।
 *
 * v8-এ চেহারা বদলেছে: লগইন থাকা অবস্থায় এটা আর **পুরো পাতা নয়** — যে যেখানে
 * ছিল সেখানেই থাকে, পেছনের পর্দা ঝাপসা হয়ে যায় আর তার উপরে একটা পপ-আপ ওঠে
 * ([SetPasswordDialog])। সেটিংস থেকে পাসওয়ার্ড বদলাতে গেলে আগের মতোই পুরো পাতা
 * ([SetPasswordScreen])।
 */

/* ------------------------------------------------------------------ form */
/**
 * ঘরগুলো, নিয়মের টিক, শক্তির বার আর সেভ বোতাম — পাতা ও পপ-আপ দুই জায়গাতেই এটাই।
 * এক জায়গায় লেখা, তাই দুই চেহারার নিয়ম কখনো আলাদা হয়ে যায় না।
 */
@Composable
private fun SetPasswordForm(
    mandatory: Boolean,
    onDone: () -> Unit,
    onBack: (() -> Unit)?,
) {
    val changing = Account.hasPassword
    var current by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun save() {
        busy = true; error = null
        scope.launch {
            val r = Account.setMyPassword(pw, if (changing) current else null)
            busy = false
            when {
                r.ok -> onDone()
                r.errorCode == "bad_password" -> error = "Your current password is not right."
                r.errorCode == "unauthorized" -> error = "Your session ended. Please sign in again."
                else -> error = authError(r.errorCode ?: r.error, null, r.retryInMs)
            }
        }
    }

    if (changing) {
        MhPasswordField(current, { current = it; error = null }, "Current password", show, { show = !show })
        Spacer(Modifier.height(12.dp))
    }
    MhPasswordField(pw, { pw = it; error = null }, if (changing) "New password" else "Password", show, { show = !show })
    Spacer(Modifier.height(10.dp))
    MhStrengthBar(pw)
    Spacer(Modifier.height(12.dp))
    MhPasswordField(pw2, { pw2 = it; error = null }, "Confirm password", show, { show = !show })
    Spacer(Modifier.height(10.dp))
    MhMatchLine(pw, pw2)
    Spacer(Modifier.height(14.dp))
    MhRuleList(pw)
    Spacer(Modifier.height(18.dp))
    /* শর্ত পূরণ না হলে বোতাম নিষ্ক্রিয় — নিয়ম, মিল, আর (বদলানোর সময়) আগের পাসওয়ার্ড */
    MhButton(
        if (busy) "Saving…" else if (mandatory) "Save and continue" else "Save password",
        enabled = !busy && PasswordRules.ok(pw) && PasswordRules.matches(pw, pw2) &&
            (!changing || current.isNotEmpty()),
    ) { save() }

    if (error != null) {
        Spacer(Modifier.height(16.dp))
        Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
    }

    if (!mandatory && onBack != null) {
        Spacer(Modifier.height(16.dp))
        Text(
            "Back",
            color = MhTextSecondary, fontSize = 13.sp,
            modifier = Modifier.clickable(enabled = !busy) { onBack() },
        )
    }
    if (mandatory) {
        Spacer(Modifier.height(16.dp))
        Text(
            "Sign out instead",
            color = MhTextDim, fontSize = 12.sp,
            modifier = Modifier.clickable(enabled = !busy) { scope.launch { Account.signOut() } },
        )
    }
}

/* ------------------------------------------------------------- full page */
@Composable
fun SetPasswordScreen(
    topInset: Dp,
    mandatory: Boolean,
    onDone: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val changing = Account.hasPassword
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = topInset + 46.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MhLogo(height = 40.dp)
        Spacer(Modifier.height(28.dp))
        Text(
            if (changing) "Change your password" else "Set your password",
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (changing) "Enter your current password, then choose a new one."
            else
                "MovieHouse now signs you in with your email and a password. " +
                    "Choose one now for ${Account.email ?: "your account"} — after this you will never wait for an email code again.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp,
        )
        Spacer(Modifier.height(22.dp))
        SetPasswordForm(mandatory = mandatory, onDone = onDone, onBack = onBack)
        Spacer(Modifier.height(24.dp))
        Text(
            "Your password is stored only as an unreadable fingerprint on our server — " +
                "nobody, not even us, can read it back.",
            color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 16.sp,
        )
    }
}

/* ----------------------------------------------------------------- popup */
/**
 * লগইন থাকা অবস্থায় যেটা দেখা যায়: পেছনের পর্দা ঝাপসা, তার উপরে এই পপ-আপ।
 * বাইরে চাপ দিয়ে বা back চেপে বন্ধ করা যায় না — পাসওয়ার্ড বসানোর আগে অ্যাপ চলবে না।
 */
@Composable
fun SetPasswordDialog(onDone: () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(14.dp))
                .background(MhSurface)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MhLogo(height = 30.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "Set your password",
                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "MovieHouse now signs you in with your email and a password. Choose one for " +
                    "${Account.email ?: "your account"} to keep watching — you stay signed in and no email is sent.",
                color = MhTextSecondary, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(18.dp))
            SetPasswordForm(mandatory = true, onDone = onDone, onBack = null)
        }
    }
}
