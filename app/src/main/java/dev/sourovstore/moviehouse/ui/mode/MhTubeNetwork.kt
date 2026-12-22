package dev.sourovstore.moviehouse.ui.mode

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeProxy
import dev.sourovstore.moviehouse.data.TubeProxyConfig
import dev.sourovstore.moviehouse.data.TubeProxyType
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeStreamClient
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — NETWORK PAGE (Flow's Network settings, own code)
 * =============================================================================
 * Flow's page is a draft form: nothing reaches the network stack
 * until Save, and Save stands enabled only when the draft differs
 * from the saved proxy and is valid (host named and port in range
 * while enabled). The stream-client pick below is the exception —
 * it saves at once, apart from the proxy draft, as Flow's does.
 * Cast is excluded by the owner, so the notice names local devices
 * only and never claims casting.
 */

private val NetworkAccent = Color(0xFFE50914)

private fun streamClientLabel(client: TubeStreamClient): String =
    when (client) {
        TubeStreamClient.AUTOMATIC -> "Automatic"
        TubeStreamClient.VISIONOS -> "visionOS"
        TubeStreamClient.VISIONOS_EXPERIMENTAL -> "visionOS Experimental"
        TubeStreamClient.MOBILE_WEB -> "Mobile web"
        TubeStreamClient.WEB -> "Web"
        TubeStreamClient.TV -> "TV"
        TubeStreamClient.TV_SIMPLY -> "TV Simply"
        TubeStreamClient.ANDROID_VR -> "Android VR"
    }

/** Truthful for our ladder: Android VR stands first, not visionOS. */
private fun streamClientBody(client: TubeStreamClient): String =
    when (client) {
        TubeStreamClient.AUTOMATIC ->
            "MH Tube's own order, best for most people"
        TubeStreamClient.VISIONOS -> "Apple's visionOS client"
        TubeStreamClient.VISIONOS_EXPERIMENTAL ->
            "A newer visionOS build"
        TubeStreamClient.MOBILE_WEB ->
            "Every audio track, slower to start"
        TubeStreamClient.WEB -> "Desktop web, slower to start"
        TubeStreamClient.TV ->
            "Also plays music label and kids videos"
        TubeStreamClient.TV_SIMPLY -> "A games console TV client"
        TubeStreamClient.ANDROID_VR ->
            "The client MH Tube already asks first"
    }

@Composable
fun TubeNetworkPage(
    onSaveState: (canSave: Boolean, save: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val saved = TubeSettingsStore.proxyConfig
    var enabled by remember { mutableStateOf(saved.enabled) }
    var type by remember { mutableStateOf(saved.type) }
    var bypassOnVpn by remember { mutableStateOf(saved.bypassOnVpn) }
    var host by remember { mutableStateOf(saved.host) }
    var portText by remember { mutableStateOf(saved.port.toString()) }
    var username by remember { mutableStateOf(saved.username) }
    var password by remember { mutableStateOf(saved.password) }
    var showPassword by remember { mutableStateOf(false) }
    var streamOpen by remember { mutableStateOf(false) }

    val port = portText.toIntOrNull()
    val hostError = enabled && host.isBlank()
    val portError = enabled && (port == null || port !in 1..65535)
    val draft = TubeProxyConfig(
        enabled = enabled,
        type = type,
        host = host.trim(),
        port = port ?: 0,
        username = username.trim(),
        password = password,
        bypassOnVpn = bypassOnVpn,
    )
    val valid = !hostError && !portError
    LaunchedEffect(draft, valid, saved) {
        onSaveState(draft != saved && valid) {
            TubeSettingsStore.setProxyConfig(draft)
            Toast.makeText(
                context, "Proxy settings saved", Toast.LENGTH_SHORT,
            ).show()
        }
    }

    NetworkNotice(
        "Route remote traffic through an HTTP or SOCKS5 " +
            "proxy. Local devices stay direct.",
    )
    NetworkGroup("Proxy Settings")
    NetworkSwitchRow(
        icon = Icons.Outlined.Public,
        title = "Enable Proxy",
        body = "Use the configured proxy for remote network traffic",
        checked = enabled,
        onChange = { enabled = it },
    )
    // Proxy type: Flow's two-pick toggle group.
    Column(
        Modifier.padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text("Proxy Type", color = MhTextPrimary, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(
                TubeProxyType.HTTP to "HTTP",
                TubeProxyType.SOCKS5 to "SOCKS5",
            ).forEach { (value, label) ->
                val picked = type == value
                Text(
                    text = label,
                    color = if (picked) Color.White else MhTextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (picked) NetworkAccent else MhSurface,
                        )
                        .clickable { type = value }
                        .padding(vertical = 10.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
    NetworkSwitchRow(
        icon = Icons.Outlined.VpnLock,
        title = "Skip the proxy on VPN",
        body = "Connect directly while a VPN is on",
        checked = bypassOnVpn,
        enabled = enabled,
        onChange = { bypassOnVpn = it },
    )
    if (TubeProxy.pausedByVpn) {
        NetworkInfoRow(
            title = "Proxy paused",
            body = "A VPN is on, so traffic connects directly.",
        )
    }

    NetworkGroup("Server")
    NetworkField(
        icon = Icons.Outlined.Public,
        label = "Host",
        value = host,
        onChange = { host = it },
        error = if (hostError) {
            "Enter a proxy host before enabling the proxy."
        } else {
            null
        },
    )
    NetworkField(
        icon = Icons.Outlined.Tag,
        label = "Port",
        value = portText,
        onChange = { next ->
            portText = next.filter { it.isDigit() }.take(5)
        },
        keyboardType = KeyboardType.Number,
        error = if (portError) {
            "Enter a valid proxy port between 1 and 65535."
        } else {
            null
        },
    )

    NetworkGroup("Sign-in")
    NetworkField(
        icon = Icons.Outlined.Person,
        label = "Username",
        value = username,
        onChange = { username = it },
    )
    NetworkField(
        icon = Icons.Outlined.Lock,
        label = "Password",
        value = password,
        onChange = { password = it },
        keyboardType = KeyboardType.Password,
        visualTransformation = if (showPassword) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailing = {
            IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                    if (showPassword) {
                        Icons.Outlined.VisibilityOff
                    } else {
                        Icons.Outlined.Visibility
                    },
                    contentDescription = if (showPassword) {
                        "Hide password"
                    } else {
                        "Show password"
                    },
                    tint = MhTextSecondary,
                )
            }
        },
    )
    NetworkFooter("Leave these empty if the proxy has no sign-in.")
    NetworkNotice(
        "Downloads and long streams may need a restart to use " +
            "the new proxy.",
    )

    NetworkGroup("Video streams")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable { streamOpen = true }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Language,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("Stream client", color = MhTextPrimary, fontSize = 16.sp)
            Text(
                streamClientLabel(TubeSettingsStore.streamClient),
                color = MhTextSecondary,
                fontSize = 13.sp,
            )
        }
    }
    NetworkFooter(
        "If this client fails, MH Tube tries the others in its " +
            "usual order",
    )
    Spacer(Modifier.height(24.dp))

    if (streamOpen) {
        AlertDialog(
            onDismissRequest = { streamOpen = false },
            containerColor = MhCard,
            title = {
                Text(
                    "Stream client",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column {
                    Text(
                        "MH Tube asks this client for videos first. " +
                            "Shorts, music and downloads skip the web " +
                            "clients, which they cannot play.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    TubeStreamClient.entries.forEach { client ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    TubeSettingsStore.setStreamClient(client)
                                    streamOpen = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected =
                                    TubeSettingsStore.streamClient == client,
                                onClick = {
                                    TubeSettingsStore.setStreamClient(client)
                                    streamOpen = false
                                },
                            )
                            Column {
                                Text(
                                    streamClientLabel(client),
                                    color = MhTextPrimary,
                                    fontSize = 15.sp,
                                )
                                Text(
                                    streamClientBody(client),
                                    color = MhTextSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { streamOpen = false }) {
                    Text("Close", color = NetworkAccent)
                }
            },
        )
    }
}

@Composable
private fun NetworkGroup(title: String) {
    Text(
        text = title,
        color = NetworkAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(
            start = 32.dp, end = 16.dp, top = 26.dp, bottom = 4.dp,
        ),
    )
}

@Composable
private fun NetworkNotice(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, color = MhTextSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun NetworkFooter(text: String) {
    Text(
        text = text,
        color = MhTextSecondary,
        fontSize = 13.sp,
        modifier = Modifier.padding(
            start = 32.dp, end = 16.dp, top = 6.dp,
        ),
    )
}

@Composable
private fun NetworkInfoRow(title: String, body: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(title, color = MhTextPrimary, fontSize = 16.sp)
        Text(body, color = MhTextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun NetworkSwitchRow(
    icon: ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MhTextSecondary,
            modifier = Modifier
                .size(22.dp)
                .alpha(if (enabled) 1f else 0.4f),
        )
        Spacer(Modifier.width(16.dp))
        Column(
            Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.4f),
        ) {
            Text(title, color = MhTextPrimary, fontSize = 16.sp)
            Text(body, color = MhTextSecondary, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = if (enabled) onChange else null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = NetworkAccent,
            ),
            thumbContent = {
                Icon(
                    imageVector = if (checked) {
                        Icons.Rounded.Check
                    } else {
                        Icons.Rounded.Close
                    },
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

@Composable
private fun NetworkField(
    icon: ImageVector,
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    visualTransformation: VisualTransformation =
        VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier.padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            leadingIcon = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MhTextSecondary,
                )
            },
            trailingIcon = trailing,
            singleLine = true,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MhTextPrimary,
                unfocusedTextColor = MhTextPrimary,
                focusedLabelColor = NetworkAccent,
                unfocusedLabelColor = MhTextSecondary,
                focusedBorderColor = NetworkAccent,
                unfocusedBorderColor = MhTextSecondary,
                cursorColor = NetworkAccent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(
                error,
                color = NetworkAccent,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
