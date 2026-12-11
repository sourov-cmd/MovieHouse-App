package dev.sourovstore.moviehouse.ui.mode

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import dev.sourovstore.moviehouse.data.TubePlayOn
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — PLAY ON ANOTHER DEVICE (owner, 2026-12-10 — queue step 5,
 * play-on screen, first piece)
 * =============================================================================
 * The watch page's Play on button opens this sheet: a QR code of the
 * video's watch link at the place the viewer has reached ([TubePlayOn]),
 * to scan with the other device's camera, plus Share link and Copy link
 * for the devices a camera cannot reach. The position is the one captured
 * when the button was tapped, so the code does not change under the
 * scanner while this phone keeps playing.
 *
 * Driving the other device (play/pause/seek on that screen) is the
 * "Control another device" path below ([TubePlayOnController], night
 * queue 1): it pairs with the code that device shows in its Sync screen
 * and drives it over the sealed session, with that viewer's Allow. Cast
 * is not this either: the owner ordered Cast removed on 2026-12-03 and
 * it stays removed.
 */
@Composable
fun TubePlayOnSheet(
    videoId: String,
    title: String,
    positionMs: Long,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val url = remember(videoId, positionMs) { TubePlayOn.watchUrl(videoId, positionMs) }
    val qr = remember(url) { qrBitmap(url) }
    var copied by remember(url) { mutableStateOf(false) }
    var controlling by remember(videoId) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Play on another device",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                color = MhTextSecondary,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (controlling) {
                TubePlayOnController(
                    videoId = videoId,
                    title = title,
                    positionMs = positionMs,
                    onClose = onDismiss,
                )
            } else if (qr != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(12.dp),
                ) {
                    Image(
                        bitmap = qr.asImageBitmap(),
                        contentDescription = "QR code for this video",
                        modifier = Modifier.size(208.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (positionMs >= 1000) {
                        "Scan with the other device's camera — it starts at " +
                            TubePlayOn.formatPosition(positionMs) + "."
                    } else {
                        "Scan with the other device's camera to open this video there."
                    },
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            } else {
                // The code could not be drawn on this phone: the link
                // itself is shown, so Share and Copy still hand it over.
                Text(
                    text = url,
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
            if (!controlling) {
            Spacer(Modifier.height(16.dp))
            Row {
                Button(
                    onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, url)
                        }
                        context.startActivity(Intent.createChooser(share, "Share link"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Share link", color = Color.White, fontSize = 14.sp)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(url))
                        copied = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                ) {
                    Text(
                        text = if (copied) "Copied" else "Copy link",
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                    )
                }
            }
            }
            if (!controlling) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { controlling = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                ) {
                    Text("Control another device", color = Color.White, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "The other device shows a PlayOn code in its " +
                        "Sync screen; scanning it plays this video there " +
                        "and drives it from here.",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onDismiss) {
                    Text("Close", color = MhTextPrimary, fontSize = 14.sp)
                }
            }
        }
    }
}

/**
 * The link as a QR bitmap, drawn by zxing (already in the app for the TV
 * sign-in scan). Null when the encoder refuses — the sheet then shows the
 * link as text instead of a broken picture.
 */
internal fun qrBitmap(url: String): Bitmap? = try {
    val matrix = QRCodeWriter().encode(
        url,
        BarcodeFormat.QR_CODE,
        512,
        512,
        mapOf(EncodeHintType.MARGIN to 1),
    )
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] =
                if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
    }
    Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
} catch (e: Exception) {
    null
}
