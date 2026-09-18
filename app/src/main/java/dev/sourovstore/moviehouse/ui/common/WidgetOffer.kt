package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * The one-time invitation to put MovieHouse on the home screen.
 *
 * Asked for by the owner on 2026-09-18, after the reference app offered him its widget on
 * first open: “আমরাও Widget এর সিস্টেমটা দেখাতে চাই আমাদের ব্রান্ডিং মানে আমাদের মতো করেই”.
 * The moment is theirs — first open, once, never again — and everything in it is ours: the
 * card is our dark grey, the button is MovieHouse red, and the picture inside is the real
 * widget's own shape so what is promised is what the launcher will add.
 *
 * Shown only where it can work: [dev.sourovstore.moviehouse.widget.MhWidget.canPin] is
 * asked first, so a launcher that cannot pin a widget is never shown a button that does
 * nothing.
 */
@Composable
fun WidgetOffer(onAdd: () -> Unit, onSkip: () -> Unit) {
    Dialog(onDismissRequest = onSkip) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MhSurface)
                .padding(20.dp),
        ) {
            Text(
                "Keep MovieHouse one tap away",
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Add our widget to your home screen — search, shorts and whatever you were " +
                    "watching, without opening anything first.",
                color = MhTextSecondary, fontSize = 12.5.sp,
            )
            Spacer(Modifier.height(16.dp))
            WidgetPreview()
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { onSkip() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) { Text("Not now", color = MhTextSecondary, fontSize = 13.sp) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(MhRed).clickable { onAdd() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text("Add widget", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * The widget as it will really look.
 *
 * THE OWNER, 2026-09-18: *“যদি আপনার স্ক্রিনশট নিতে সমস্যা হয় তাহলে আমার দেওয়া এই ইমেজটা
 * ব্যাবহার করতে পারেন পার্ফেক্টভাবে”* — so this is his own picture of it, the same one the
 * launcher's widget list now shows (`res/xml/mh_widget_info.xml`, previewImage), and the
 * layout it shows is what `mh_widget.xml` really draws: our mark, a search line, four posters
 * with their names. A drawn-by-hand imitation of a widget is exactly the thing he objected
 * to; one picture, used in both places, cannot drift from what gets added.
 */
@Composable
private fun WidgetPreview() {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(
            dev.sourovstore.moviehouse.R.drawable.mh_widget_preview
        ),
        contentDescription = "MovieHouse widget",
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
    )
}
