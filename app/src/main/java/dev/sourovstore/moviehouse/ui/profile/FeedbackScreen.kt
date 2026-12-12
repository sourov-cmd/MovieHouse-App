package dev.sourovstore.moviehouse.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconCheck
import dev.sourovstore.moviehouse.ui.common.IconPlus
import dev.sourovstore.moviehouse.ui.common.IconStar
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/*
 * FEEDBACK (owner design round, 2026-12-02)
 * ---------------------------------------------------------------------------------------
 * The viewer's own words, straight to the team: a category, a star rating, a message,
 * and a screenshot when words are not enough. It lives permanently in My Space, and
 * the player asks for it — rationed (see Settings.feedbackPromptAt): once after a
 * first real watch, then at most once a month. Submissions land on the account
 * service (/v1/feedback), where the admin panel reads them with the sender, the
 * category, the rating and the phone's own facts attached by the call itself.
 *
 * The screenshot is shrunk on the phone before it travels (at most 1280 px wide,
 * JPEG) — a full-size gallery image would cost the viewer megabytes to say what a
 * small one says.
 */
private val CATEGORIES = listOf(
    "Playback problem", "Download", "Subtitles", "Audio", "Picture quality", "Suggestion", "Other",
)

@Composable
fun FeedbackScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf<String?>(null) }
    var rating by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    var imageB64 by remember { mutableStateOf<String?>(null) }
    var imageBusy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        imageBusy = true
        scope.launch {
            imageB64 = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1280) sample *= 2
                    val bmp = BitmapFactory.decodeByteArray(
                        bytes, 0, bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample },
                    ) ?: return@runCatching null
                    var quality = 70
                    var out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    while (out.size() > 600_000 && quality > 30) {
                        quality -= 20
                        out = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    }
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }.getOrNull()
            }
            imageBusy = false
        }
    }

    if (sent) {
        Column(
            Modifier.fillMaxSize().background(MhBg).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(MhRed),
                contentAlignment = Alignment.Center,
            ) { IconCheck(30.dp, Color.White) }
            Spacer(Modifier.height(18.dp))
            Text("Thank you", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Your words reached the team.",
                color = MhTextSecondary, fontSize = 14.sp,
            )
            Spacer(Modifier.height(26.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(MhCard)
                    .clickable { onBack() }
                    .padding(horizontal = 26.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Done", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().background(MhBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 8.dp, bottom = bottomInset + 24.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MhCard).clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) { IconBack(20.dp) }
                Spacer(Modifier.width(12.dp))
                Text("Feedback", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "What went well, what went wrong — it all goes straight to the team.",
                color = MhTextSecondary, fontSize = 13.5.sp, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(20.dp))
            Text("What is it about?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CATEGORIES.forEach { c ->
                    val on = category == c
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (on) MhRed else MhCard)
                            .clickable { category = c }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            c, color = Color.White, fontSize = 13.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("How was it, overall?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (star in 1..5) {
                    Box(
                        Modifier.size(38.dp).clickable { rating = star },
                        contentAlignment = Alignment.Center,
                    ) {
                        IconStar(
                            26.dp,
                            if (star <= rating) Color(0xFFF5C518) else Color.White.copy(alpha = 0.25f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Tell us more", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 120.dp)
                    .clip(RoundedCornerShape(10.dp)).background(MhCard)
                    .padding(14.dp),
            ) {
                if (message.isEmpty()) {
                    Text(
                        "The film, the episode, what happened on screen…",
                        color = MhTextSecondary, fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = message,
                    onValueChange = { message = it.take(2500) },
                    textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // The cap is shown, not silent (owner, fix round 3): the field
            // stops at exactly what the server keeps — 2,500 characters — and
            // the count below says where the writer stands, so nothing they
            // wrote can be cut on the way without them seeing it happen.
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 2.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    "${message.length} / 2500",
                    color = if (message.length >= 2500) MhRed else MhTextSecondary,
                    fontSize = 11.5.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MhCard)
                    .clickable(enabled = !imageBusy) { if (imageB64 == null) picker.launch("image/*") }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconPlus(17.dp, Color.White)
                Spacer(Modifier.width(10.dp))
                Text(
                    when {
                        imageBusy -> "Preparing the picture…"
                        imageB64 != null -> "Screenshot attached"
                        else -> "Add a screenshot"
                    },
                    color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                if (imageB64 != null) {
                    val bmp = remember(imageB64) {
                        runCatching {
                            val bytes = Base64.decode(imageB64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    }
                    var big by remember { mutableStateOf(false) }
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), null,
                            Modifier.size(44.dp).clip(RoundedCornerShape(6.dp))
                                .clickable { big = true },
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        if (big) Dialog(onDismissRequest = { big = false }) {
                            Image(
                                bmp.asImageBitmap(), null,
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { big = false },
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    Text(
                        "Remove",
                        color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { imageB64 = null }.padding(4.dp),
                    )
                }
            }
            if (error != null) {
                Spacer(Modifier.height(14.dp))
                Text(error.orEmpty(), color = MhRed, fontSize = 13.sp)
            }
            Spacer(Modifier.height(22.dp))
            val canSend = category != null && (message.isNotBlank() || rating > 0) && !sending
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(if (canSend) MhRed else MhCard)
                    .clickable(enabled = canSend) {
                        sending = true
                        error = null
                        scope.launch {
                            val body = JSONObject()
                                .put("category", category)
                                .put("rating", rating)
                                .put("message", message.trim())
                                .put("image", imageB64 ?: JSONObject.NULL)
                                .put("appVersion", BuildConfig.VERSION_NAME)
                                .put("versionCode", BuildConfig.VERSION_CODE)
                                .put("model", (android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL).trim())
                                .put("android", android.os.Build.VERSION.SDK_INT)
                                .toString()
                            val answer = runCatching { Account.call("/v1/feedback", body) }
                                .getOrNull().orEmpty()
                            sending = false
                            if (answer.contains("\"ok\":true")) {
                                // Just written: the rationed asking starts its month from here.
                                Settings.updateFeedbackPromptAt(System.currentTimeMillis())
                                sent = true
                            } else {
                                error = "Could not send. Check your connection and try again."
                            }
                        }
                    }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (sending) "Sending…" else "Send feedback",
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Sent with your account name, app version and phone model, so the team can follow up.",
                color = MhTextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp,
            )
        }
    }
}
