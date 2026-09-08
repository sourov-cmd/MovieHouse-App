package dev.sourovstore.moviehouse.account

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.IconCheck
import dev.sourovstore.moviehouse.ui.common.IconDot
import dev.sourovstore.moviehouse.ui.common.IconEye
import dev.sourovstore.moviehouse.ui.common.IconEyeOff
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * পাসওয়ার্ডের ঘর ও তার আশপাশের সব কিছু — চোখের আইকন, নিয়মের টিক, শক্তির বার,
 * আর \"দুটো মিলেছে কি না\"।
 *
 * মালিকের চাওয়া হুবহু: টাইপ করার সময়েই লাইভ বোঝা যাবে কোন নিয়ম পূরণ হয়েছে,
 * পাসওয়ার্ড কতটা শক্ত, আর দুই ঘরের লেখা মিলেছে কি না।
 * সব লেখা ইংরেজিতে (অ্যাপের নিয়ম)।
 */
@Composable
internal fun MhPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    show: Boolean,
    onToggleShow: () -> Unit,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= PasswordRules.MAX) onValueChange(it) },
        label = { Text(label, fontSize = 13.sp) },
        singleLine = true,
        isError = isError,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            // ছোট আইকন হলে আঙুলে ধরা যায় না, তাই ছোঁয়ার জায়গাটা ৪৪dp
            Box(
                Modifier.size(44.dp).clickable { onToggleShow() },
                contentAlignment = Alignment.Center,
            ) {
                if (show) IconEye(size = 20.dp, tint = MhTextSecondary)
                else IconEyeOff(size = 20.dp, tint = MhTextSecondary)
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = MhRed,
            unfocusedBorderColor = MhTextDim,
            errorBorderColor = MhRed,
            focusedLabelColor = MhTextSecondary,
            unfocusedLabelColor = MhTextDim,
            cursorColor = MhRed,
            focusedContainerColor = MhSurface,
            unfocusedContainerColor = MhSurface,
        ),
    )
}

/** শক্তির বার — Weak → Fair → Good → Strong। খালি থাকলে কিছুই দেখায় না। */
@Composable
internal fun MhStrengthBar(password: String) {
    val s = PasswordRules.strength(password)
    if (s == PasswordRules.Strength.EMPTY) return
    val color = when (s) {
        PasswordRules.Strength.WEAK -> MhRed
        PasswordRules.Strength.FAIR -> Color(0xFFE8A33D)
        PasswordRules.Strength.GOOD -> Color(0xFF7BC96F)
        else -> MhGreen
    }
    val width by animateFloatAsState(s.fraction, label = "pw-strength")
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MhCard),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(width)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Password strength: ${s.label}",
            color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
        )
    }
}

/** নিয়মের তালিকা — পূরণ হলে সবুজ টিক, নাহলে ধূসর বৃত্ত। */
@Composable
internal fun MhRuleList(password: String) {
    Column(Modifier.fillMaxWidth()) {
        PasswordRules.rules(password).forEach { rule ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (rule.ok) IconCheck(size = 14.dp, tint = MhGreen)
                else IconDot(size = 14.dp, tint = MhTextDim)
                Spacer(Modifier.width(9.dp))
                Text(
                    rule.label,
                    color = if (rule.ok) MhGreen else MhTextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

/** দুই ঘরের পাসওয়ার্ড মিলেছে কি না — কনফার্ম ঘরে কিছু লেখা হলেই দেখা যায়। */
@Composable
internal fun MhMatchLine(password: String, confirm: String) {
    if (confirm.isEmpty()) return
    val same = PasswordRules.matches(password, confirm)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (same) IconCheck(size = 14.dp, tint = MhGreen) else IconDot(size = 14.dp, tint = MhRed)
        Spacer(Modifier.width(9.dp))
        Text(
            if (same) "Both passwords match" else "Both passwords are not the same yet",
            color = if (same) MhGreen else MhRed,
            fontSize = 12.sp,
        )
    }
}
