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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhSurface

/*
 * MY SPACE, PREMIUM (owner, 2026-09-29: *"My Space এর ভিতরে যত কিছু … যেনো দেখতে আরো Premium লাগে"*)
 * -----------------------------------------------------------------------------------------
 * Was: an email line and six bare rows. Now: a profile card (initial, account, plan), three
 * real numbers (titles in My List, downloads, space the downloads take), a storage bar
 * against the phone's free space, rows grouped into cards (Library / App), and the version
 * at the foot. Every row still opens exactly what it opened before; nothing was removed.
 */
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
    val context = LocalContext.current
    val listCount = MyList.items.size
    val rev = Downloads.revision
    val dlCount = remember(rev) {
        runCatching { Downloads.init(context); Downloads.all().size }.getOrDefault(0)
    }
    val used = remember(rev) { runCatching { Downloads.bytesOnDisk() }.getOrDefault(0L) }
    val free = remember(rev) { runCatching { TransferRate.freeBytes(context) }.getOrDefault(0L) }
    val email = Account.email
    val initial = email?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()

    LazyColumn(Modifier.fillMaxSize().background(MhBg)) {
        item {
            Text(
                "My Space", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = topInset + 12.dp, bottom = 12.dp),
            )
        }
        // ---- Profile card
        item {
            Column(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A0D12), MhSurface)))
                    .border(1.dp, Color(0x33E50914), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(54.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(MhRed, MhRedDark))),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (initial != null) Text(initial, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        else IconProfile(30.dp, Color.White, filled = true)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            email ?: "Your account", color = Color.White, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            (Account.entitlement?.plan ?: "free").replaceFirstChar { it.uppercase() } + " plan",
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x40E50914))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth()) {
                    Stat("$listCount", "My List", Modifier.weight(1f).clickable { onMyList() })
                    Stat("$dlCount", "Downloads", Modifier.weight(1f).clickable { onDownloads() })
                    Stat(sizeText(used.takeIf { it > 0 }) ?: "0 MB", "Saved", Modifier.weight(1f).clickable { onDownloads() })
                }
                if (free > 0) {
                    Spacer(Modifier.height(14.dp))
                    val share = (used.toFloat() / (used + free).toFloat()).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x22FFFFFF))) {
                        Box(
                            Modifier.fillMaxWidth(share.coerceAtLeast(if (used > 0) 0.02f else 0f)).fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(MhRed, Color(0xFFFF5A63))))
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Downloads use ${sizeText(used.takeIf { it > 0 }) ?: "0 MB"} · ${sizeText(free) ?: "0 MB"} free on this phone",
                        color = MhTextSecondary, fontSize = 11.sp,
                    )
                }
            }
        }
        item { SectionTitle("Library") }
        item {
            Group {
                Line("Watch history", onHistory) { IconHistory(20.dp, Color.White) }
                Line("Downloads", onDownloads) { IconDownloads(20.dp, Color.White) }
                Line("My List", onMyList, last = true) { IconPlus(20.dp, Color.White) }
            }
        }
        item { SectionTitle("App") }
        item {
            Group {
                Line("Notifications", onNotifications) { IconBell(20.dp, Color.White) }
                // অ্যাডমিন সারিটা শুধু তখনই বসে যখন সার্ভার বলে এই অ্যাকাউন্ট অ্যাডমিন।
                // অন্য কারো ফোনে এই অপশনটার অস্তিত্বই নেই।
                Line("App Settings", onSettings, last = !Account.isAdmin) { IconGear(20.dp, Color.White) }
                if (Account.isAdmin) Line("Admin", onAdmin, last = true) { IconLock(20.dp, MhRed) }
            }
        }
        item {
            if (Settings.familyMode) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconLock(16.dp, MhGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Family Mode is on", color = MhGreen, fontSize = 12.sp)
                }
            }
        }
        item {
            Box(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFF3A3B42), RoundedCornerShape(12.dp))
                    .clickable { scope.launch { Account.signOut() } }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Sign out", color = MhRed, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
        item {
            Text(
                "MovieHouse ${BuildConfig.VERSION_NAME}",
                color = MhTextDim, fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        item { Spacer(Modifier.height(bottomInset + 100.dp)) }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = MhTextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = MhTextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MhCard),
        content = content,
    )
}

@Composable
private fun Line(label: String, onClick: () -> Unit, last: Boolean = false, icon: @Composable () -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF2E2F36)),
                contentAlignment = Alignment.Center,
            ) { icon() }
            Spacer(Modifier.width(14.dp))
            Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            IconChevron(16.dp)
        }
        if (!last) HorizontalDivider(color = Color(0xFF2B2C33), thickness = 1.dp, modifier = Modifier.padding(start = 62.dp))
    }
}
