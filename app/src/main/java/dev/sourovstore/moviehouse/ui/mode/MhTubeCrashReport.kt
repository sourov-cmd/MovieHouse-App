package dev.sourovstore.moviehouse.ui.mode

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.CrashSummary
import dev.sourovstore.moviehouse.CrashTrap
import dev.sourovstore.moviehouse.parseCrashSummary
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MH TUBE — CRASH REPORT (2026-12-11 — Flow parity, crash screen)
 * =============================================================================
 * Flow gives a crash its own report screen; MovieHouse already catches
 * every crash ([CrashTrap] writes the stack down as the process dies
 * and sends it home on the next open), but the viewer never saw any of
 * it. This page is that missing half, as a Settings sub-page: the
 * newest crash kept on this device, folded into a summary (exception,
 * message, first frame in our code, when, which thread, whether it
 * reached us), the full stack under it, and Copy / Share / Send now /
 * Clear. The trap keeps the viewer's copy after the automatic send
 * exactly so this page is not empty when they come looking.
 *
 * Honest edges: only the newest crash is kept (a newer one replaces
 * it); clearing an unsent report also drops its waiting send, and the
 * page says so before the confirming tap; nothing here can send
 * anything the trap did not already save. Our own code — Flow's
 * arrangement only, nothing copied. App UI English-only, no emojis.
 */

/** The report as plain text, for Copy and Share. Pure; the test pins it. */
internal fun tubeCrashReportText(
    crash: CrashTrap.LastCrash,
    summary: CrashSummary,
    appVersion: String,
    model: String,
    whenText: String,
): String = buildString {
    appendLine("MovieHouse crash report")
    appendLine("When: $whenText")
    if (appVersion.isNotBlank()) appendLine("App version: $appVersion")
    if (model.isNotBlank()) appendLine("Phone: $model")
    if (crash.thread.isNotBlank()) appendLine("Thread: ${crash.thread}")
    if (summary.exception.isNotBlank()) appendLine("Exception: ${summary.exception}")
    if (summary.message.isNotBlank()) appendLine("Message: ${summary.message}")
    if (summary.firstOwnFrame.isNotBlank()) {
        appendLine("First MovieHouse frame: ${summary.firstOwnFrame}")
    }
    appendLine("Sent to MovieHouse: ${if (crash.sent) "yes" else "not yet"}")
    appendLine()
    appendLine("Full stack trace:")
    append(crash.stack.trim())
}

@Composable
internal fun TubeCrashReportContent() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var crash by remember { mutableStateOf(CrashTrap.lastCrash(context)) }
    var confirmingClear by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var sendFailed by remember { mutableStateOf(false) }

    val kept = crash
    if (kept == null) {
        Text(
            text = "No crash report on this device. If the app ever closes " +
                "by itself, the newest crash is kept here so you can read " +
                "it, copy it or share it — and it is also sent to " +
                "MovieHouse by itself the next time the app opens.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        return
    }

    val summary = remember(kept.stack) { parseCrashSummary(kept.stack) }
    val whenText = remember(kept.whenMs) {
        if (kept.whenMs > 0L) {
            SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
                .format(Date(kept.whenMs))
        } else {
            "Not known"
        }
    }
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    val reportText = tubeCrashReportText(
        crash = kept,
        summary = summary,
        appVersion = appVersion,
        model = Build.MODEL ?: "",
        whenText = whenText,
    )

    Text(
        text = "The newest crash on this device. It is sent to MovieHouse " +
            "by itself; this copy stays here until you clear it or a " +
            "newer crash replaces it.",
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MhCard)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        TubeCrashSummaryRow("When", whenText)
        if (summary.exception.isNotBlank()) {
            TubeCrashSummaryRow("Exception", summary.exception)
        }
        if (summary.message.isNotBlank()) {
            TubeCrashSummaryRow("Message", summary.message)
        }
        if (summary.firstOwnFrame.isNotBlank()) {
            TubeCrashSummaryRow("First MovieHouse frame", summary.firstOwnFrame)
        }
        if (summary.causedByCount > 0) {
            TubeCrashSummaryRow(
                "Caused by",
                if (summary.causedByCount == 1) {
                    "1 deeper cause in the stack below"
                } else {
                    "${summary.causedByCount} deeper causes in the stack below"
                },
            )
        }
        if (kept.thread.isNotBlank()) {
            TubeCrashSummaryRow("Thread", kept.thread)
        }
        TubeCrashSummaryRow(
            "Sent to MovieHouse",
            if (kept.sent) "Yes" else "Not yet — it goes by itself, or send it now below",
        )
    }

    Spacer(Modifier.height(8.dp))
    TubeCrashActionRow(
        title = if (copied) "Copied" else "Copy report",
        body = "The summary and the full stack, as plain text.",
        onTap = {
            clipboard.setText(AnnotatedString(reportText))
            copied = true
        },
    )
    TubeCrashActionRow(
        title = "Share report",
        body = "Send the same text through another app.",
        onTap = {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "MovieHouse crash report")
                putExtra(Intent.EXTRA_TEXT, reportText)
            }
            context.startActivity(Intent.createChooser(share, "Share crash report"))
        },
    )
    if (!kept.sent) {
        TubeCrashActionRow(
            title = when {
                sending -> "Sending..."
                sendFailed -> "Could not send — tap to try again"
                else -> "Send now"
            },
            body = "The same send that happens by itself when the app opens.",
            onTap = {
                if (!sending) {
                    sending = true
                    sendFailed = false
                    CrashTrap.flush(context) { sent ->
                        Handler(Looper.getMainLooper()).post {
                            sending = false
                            sendFailed = !sent
                            crash = CrashTrap.lastCrash(context)
                        }
                    }
                }
            },
        )
    }
    TubeCrashActionRow(
        title = if (confirmingClear) "Tap again to clear" else "Clear report",
        body = if (kept.sent) {
            "Removes this copy from the device."
        } else {
            "Removes this copy — and its waiting send, so it will not reach MovieHouse."
        },
        onTap = {
            if (confirmingClear) {
                CrashTrap.clearLastCrash(context)
                crash = null
                confirmingClear = false
            } else {
                confirmingClear = true
            }
        },
    )

    Text(
        text = "Full stack trace",
        color = MhTextPrimary,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
    SelectionContainer {
        Text(
            text = kept.stack.trim(),
            color = MhTextSecondary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MhCard)
                .padding(12.dp),
        )
    }
}

/** One label/value line of the summary card. */
@Composable
private fun TubeCrashSummaryRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.width(150.dp),
        )
        Text(
            text = value,
            color = MhTextPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

/** One tappable action: the settings rows' own shape. */
@Composable
private fun TubeCrashActionRow(title: String, body: String, onTap: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
        Text(
            text = body,
            color = MhTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
