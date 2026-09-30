package dev.sourovstore.moviehouse.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.common.IconChevron
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.common.IconGear
import dev.sourovstore.moviehouse.ui.common.IconHistory
import dev.sourovstore.moviehouse.ui.common.IconLock
import dev.sourovstore.moviehouse.ui.common.IconPlus
import dev.sourovstore.moviehouse.ui.common.IconProfile
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhGreen
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    topInset: Dp,
    bottomInset: Dp,
    onSettings: () -> Unit,
    onNotifications: () -> Unit,
    onHistory: () -> Unit = {},
    onAdmin: () -> Unit = {},
    onMyList: () -> Unit = {},
    onDownloads: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize().background(MhBg)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topInset + 14.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(MhRed),
                    contentAlignment = Alignment.Center
                ) { IconProfile(30.dp, Color.White, filled = true) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        Account.email ?: "Your account",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        (Account.entitlement?.plan ?: "free").replaceFirstChar { it.uppercase() } + " plan",
                        color = MhTextSecondary, fontSize = 12.sp,
                    )
                }
            }
        }
        item { Line("Notifications", onNotifications) { IconBell(20.dp, Color.White) } }
        item { Line("Watch history", onHistory) { IconHistory(20.dp, Color.White) } }
        item { Line("Downloads", onDownloads) { IconDownloads(20.dp, Color.White) } }
        item { Line("My List", onMyList) { IconPlus(20.dp, Color.White) } }
        item { Line("App Settings", onSettings) { IconGear(20.dp, Color.White) } }
        // অ্যাডমিন সারিটা শুধু তখনই বসে যখন সার্ভার বলে এই অ্যাকাউন্ট অ্যাডমিন।
        // অন্য কারো ফোনে এই অপশনটার অস্তিত্বই নেই।
        item { if (Account.isAdmin) Line("Admin", onAdmin) { IconLock(20.dp, MhRed) } }
        item {
            if (Settings.familyMode) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconLock(16.dp, MhGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Family Mode is on", color = MhGreen, fontSize = 12.sp)
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clickable { scope.launch { Account.signOut() } }
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text("Sign out", color = MhTextSecondary, fontSize = 14.sp) }
        }
        item {
            Text(
                "Signed in as ${Account.email ?: "—"}",
                color = MhTextDim, fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item { Spacer(Modifier.height(bottomInset + 100.dp)) }
    }
}

@Composable
private fun Line(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(14.dp))
            Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            IconChevron(16.dp)
        }
        HorizontalDivider(color = Color(0xFF1A1A1A), thickness = 1.dp)
    }
}
