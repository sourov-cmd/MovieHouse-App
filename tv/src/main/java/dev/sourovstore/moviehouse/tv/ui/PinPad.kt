package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/** Pure, tested: a PIN the pad accepts — exactly four digits. */
fun pinValid(p: String): Boolean = p.length == 4 && p.all { it.isDigit() }

/**
 * A 4-digit PIN, entered with the D-pad on a drawn number pad or with the remote's own number
 * keys. [onDone] gets the four digits; it returns an error line to show (wrong PIN, the two
 * entries differ …) or null to close.
 */
@Composable
fun PinPad(
    title: String,
    subtitle: String,
    onDone: (String) -> String?,
    onCancel: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    fun press(d: String) {
        if (pin.length >= 4) return
        error = null
        pin += d
        if (pin.length == 4) {
            val e = onDone(pin)
            if (e != null) { error = e; pin = "" }
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xF00B0C0F))
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val digit = when (ev.key) {
                    Key.Zero, Key.NumPad0 -> "0"; Key.One, Key.NumPad1 -> "1"; Key.Two, Key.NumPad2 -> "2"
                    Key.Three, Key.NumPad3 -> "3"; Key.Four, Key.NumPad4 -> "4"; Key.Five, Key.NumPad5 -> "5"
                    Key.Six, Key.NumPad6 -> "6"; Key.Seven, Key.NumPad7 -> "7"; Key.Eight, Key.NumPad8 -> "8"
                    Key.Nine, Key.NumPad9 -> "9"; else -> null
                }
                when {
                    digit != null -> { press(digit); true }
                    ev.key == Key.Back || ev.key == Key.Escape -> { onCancel(); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).background(Color(0x22E50914), CircleShape), contentAlignment = Alignment.Center) {
                Icon(TvIcons.Lock, null, tint = Mh.Red, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.width(420.dp))
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier.size(16.dp)
                            .background(if (i < pin.length) Color.White else Color.Transparent, CircleShape)
                            .border(2.dp, if (error != null) Mh.Red else Color(0x88FFFFFF), CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(error ?: " ", style = MaterialTheme.typography.bodyMedium, color = Mh.Red)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "<")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { k ->
                            val mod = if (k == "1") Modifier.focusRequester(first) else Modifier
                            Key(k, mod) {
                                when (k) {
                                    "C" -> { pin = ""; error = null }
                                    "<" -> pin = pin.dropLast(1)
                                    else -> press(k)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            MhButton("Cancel") { onCancel() }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

@Composable
private fun Key(k: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 64.dp, height = 44.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x1FFFFFFF), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                when (k) { "C" -> "Clear"; "<" -> "Delete"; else -> k },
                style = if (k.length == 1 && k[0].isDigit()) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
            )
        }
    }
}
