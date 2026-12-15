package dev.sourovstore.moviehouse.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.account.MhButton
import dev.sourovstore.moviehouse.account.MhField
import dev.sourovstore.moviehouse.account.MhPasswordField
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.ui.common.IconStar
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.TitleRequest
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * অ্যাডমিন প্যানেল — সম্পূর্ণ অ্যাপের ভেতরে, native Compose, কোনো ওয়েবসাইট নয়।
 * শুধু সেই ইউজারই এই পর্দা খুলতে পারে যার `user.admin == true` (সার্ভার বলে দেয়),
 * এবং ভেতরে ঢুকতে আলাদা করে অ্যাডমিন পাসওয়ার্ড/OTP দিতে হয়।
 *
 * ২০২৬-১০-০৮ (মালিক): "Admin Panel-টা Basic Level-এ আছে … সম্পূর্ণ পাওয়ারফুল, ফাংশনাল
 * এবং Professional ডিজাইনে … Chart/Graph/Pie … App Friendly"। তাই:
 *  • Dashboard — লাইভ/আজ/সপ্তাহ/মাসে কতজন, ৩০ দিনের অ্যাক্টিভ-ইউজার bar (ফোন+TV ভাগ),
 *    অ্যাপে কাটানো সময়ের line, ফোন-বনাম-TV donut, দিনের কোন ঘণ্টায় কতজন, নতুন অ্যাকাউন্ট,
 *    সবচেয়ে দেখা টাইটেল (পোস্টারসহ), সবচেয়ে বেশি সময় কাটানো ইউজার, অ্যাপ ভার্সন।
 *  • Live — এখন কে কোন ডিভাইসে আছে (প্রতি মিনিটে নিজে থেকে রিফ্রেশ)।
 *  • Active — আজ / ৭ দিন / ৩০ দিনে কে কে ছিল, কতক্ষণ, কয় ডিভাইসে।
 *  • Users — খোঁজা, ফিল্টার (ব্লক করা / আজ অ্যাক্টিভ / পাসওয়ার্ড নেই), তালিকাতেই Block/Unblock;
 *    ইউজারের পাতায় ১৪ দিনের chart, ঘণ্টার ছক, ডিভাইস (ফোন/TV, ভার্সন), ইতিহাস, সব অ্যাকশন।
 *  • Controls — অ্যাক্টিভিটি ট্র্যাকিং চালু/বন্ধ আর beat-এর ব্যবধান (লিমিট বাঁচাতে)।
 * সব সংখ্যা activity.js থেকে, একটাই কলে; chart-গুলো AdminCharts.kt (Canvas, কোনো লাইব্রেরি নয়)।
 * সব লেখা ইংরেজিতে।
 */
@Composable
fun AdminScreen(topInset: Dp, bottomInset: Dp, onBack: () -> Unit) {
    if (!AdminApi.signedIn) {
        AdminLogin(topInset, onBack)
        return
    }
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Dashboard", "Live", "Active", "Users", "Mail", "Sources", "Requests", "Downloads", "Controls", "Security", "Audit", "Feedback")
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(MhBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("‹", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { onBack() }.padding(end = 10.dp))
            Text("Admin", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(AdminApi.email ?: "", color = MhTextDim, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(
                "Sign out",
                color = MhRed, fontSize = 13.sp,
                modifier = Modifier.clickable { scope.launch { AdminApi.signOut(); onBack() } },
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp)) {
            tabs.forEachIndexed { i, name ->
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (tab == i) MhRed else MhCard)
                        .clickable { tab = i }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
            }
        }
        HorizontalDivider(color = MhCard)
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> DashboardTab(bottomInset)
                1 -> LiveTab(bottomInset)
                2 -> ActiveTab(bottomInset)
                3 -> UsersTab(bottomInset)
                4 -> MailTab(bottomInset)
                5 -> SourcesTab(bottomInset)
                6 -> RequestsTab(bottomInset)
                7 -> DownloadsTab(bottomInset)
                8 -> ControlsTab(bottomInset)
                9 -> SecurityTab(bottomInset)
                10 -> AuditTab(bottomInset)
                else -> FeedbackTab(bottomInset)
            }
        }
    }
}

/* ------------------------------------------------------------------ login */

@Composable
private fun AdminLogin(topInset: Dp, onBack: () -> Unit) {
    /**
     * প্যানেলে ঢোকার পর্দা — মালিকের নিয়ম: **এখানে একটাও মেইল খরচ হবে না**।
     * তাই প্রথম পথ প্যানেলের পাসওয়ার্ড। ইমেইলের কোড রাখা হয়েছে শুধু শেষ ভরসা
     * হিসেবে (পাসওয়ার্ড হারিয়ে গেলে), এবং সেটা আলাদা করে চাপতে হয়।
     */
    var password by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(AdminApi.suggestedEmail()) }
    var code by remember { mutableStateOf("") }
    var useCode by remember { mutableStateOf(false) }
    var codeSent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().background(MhBg).padding(horizontal = 26.dp).padding(top = topInset + 70.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Admin sign-in", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (useCode) "A one-time code is emailed to authorised addresses only."
            // ২০২৬-০৯-০৯: শুধু সাইন-ইন থাকা আর যথেষ্ট নয় — টোকেন চুরি হলেও যেন
            // কেউ প্যানেলে ঢুকতে না পারে, তাই এখানে দ্বিতীয় প্রমাণ বাধ্যতামূলক।
            else "Enter the panel password. Being signed in is not enough, and nothing is emailed.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))

        if (!useCode) {
            MhPasswordField(password, { password = it; error = null }, "Panel password", show, { show = !show })
            Spacer(Modifier.height(16.dp))
            MhButton(if (busy) "Checking…" else "Open panel", enabled = !busy && password.isNotEmpty()) {
                busy = true; error = null
                scope.launch {
                    error = AdminApi.loginWithPassword(password, AdminApi.suggestedEmail().ifBlank { null })
                    busy = false
                    if (error != null) password = ""
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Use an email code instead",
                color = MhTextDim, fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = !busy) { useCode = true; error = null },
            )
        } else if (!codeSent) {
            MhField(email, { email = it; error = null }, "Admin email", androidx.compose.ui.text.input.KeyboardType.Email)
            Spacer(Modifier.height(16.dp))
            MhButton(if (busy) "Sending…" else "Send code", enabled = !busy) {
                busy = true; error = null
                scope.launch {
                    val err = AdminApi.requestCode(email)
                    busy = false
                    if (err == null) codeSent = true else error = err
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Back to the panel password", color = MhTextDim, fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = !busy) { useCode = false; error = null })
        } else {
            MhField(code, { if (it.length <= 6 && it.all(Char::isDigit)) { code = it; error = null } }, "6-digit code", androidx.compose.ui.text.input.KeyboardType.NumberPassword)
            Spacer(Modifier.height(16.dp))
            MhButton(if (busy) "Checking…" else "Open panel", enabled = !busy) {
                busy = true; error = null
                scope.launch {
                    val err = AdminApi.verify(email, code)
                    busy = false
                    error = err
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Use a different address", color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable { codeSent = false; code = "" })
        }

        if (error != null) {
            Spacer(Modifier.height(16.dp))
            Text(error!!, color = MhRed, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Spacer(Modifier.height(26.dp))
        Text("Back", color = MhTextDim, fontSize = 13.sp, modifier = Modifier.clickable { onBack() })
    }
}

/* -------------------------------------------------------------- dashboard */

@Composable
private fun DashboardTab(bottomInset: Dp) {
    var stats by remember { mutableStateOf<AdminStats?>(null) }
    var overview by remember { mutableStateOf<Overview?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reloads by remember { mutableIntStateOf(0) }
    var updatedAt by remember { mutableLongStateOf(0L) }
    // Live while open (owner, 2026-10-09: "বের হয়ে আবার ঢুকতে হবে নাকি"): a fresh read every
    // minute for as long as this tab is on screen; leaving the tab stops it. The server keeps a
    // 60 s cache, so however many times this asks, the database is read at most once a minute.
    LaunchedEffect(reloads) {
        while (true) {
            failed = false
            val st = AdminApi.stats(30, fresh = true)
            val ov = AdminApi.overview(fresh = true)
            if (st != null) { stats = st; updatedAt = System.currentTimeMillis() } else if (stats == null) failed = true
            if (ov != null) overview = ov
            delay(REFRESH_MS)
        }
    }
    val s = stats
    if (s == null) {
        if (failed) Retry { reloads++ } else Loading()
        return
    }
    val o = overview?.stats
    // The charts start on the first day usage was recorded (audit 2026-10-12: the 30-day chart drew 27 empty days
    // and the "average" divided 3 days of users by 30, showing 9.6 where the true daily average was ~100).
    val days = daysWithData(s.daily, s.dataSince)
    val labels = days.map { shortDay(it.day) }
    val todaySec = s.daily.lastOrNull()?.seconds ?: 0L
    val todayUsers = s.daily.lastOrNull()?.users ?: 0

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("Refresh now", color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { reloads++ }.padding(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(s.liveCount.toString(), "Live now", accent = MhGreen, sub = "last ${s.liveWindowMs / 60000} min", modifier = Modifier.weight(1f))
                StatTile(s.dau.toString(), "Active today", sub = "${minutesOf(todaySec)} in app", modifier = Modifier.weight(1f))
                StatTile(s.wau.toString(), "This week", sub = partialSince(s.dataSince, 7), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(s.mau.toString(), "This month", sub = partialSince(s.dataSince, 30), modifier = Modifier.weight(1f))
                // "New today" is the Bangladesh day since midnight; unconfirmed sign-ups are named, not hidden
                StatTile(
                    (o?.users ?: 0).toString(), "All accounts",
                    sub = "${o?.newToday ?: 0} new today" + if ((o?.unverified ?: -1) > 0) " · ${o?.unverified} unconfirmed" else "",
                    modifier = Modifier.weight(1f),
                )
                StatTile((o?.banned ?: 0).toString(), "Blocked", accent = if ((o?.banned ?: 0) > 0) MhRed else Color.White, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))

            ChartCard("Active users — last 30 days", note = "phone red, TV blue") {
                BarChart(
                    values = days.map { (it.users - it.tv).coerceAtLeast(0).toFloat() },
                    stack = days.map { it.tv.toFloat() },
                    labels = labels,
                    labelEvery = labelStep(days.size),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Today $todayUsers · best day ${days.maxOfOrNull { it.users } ?: 0} · average ${"%.1f".format(days.map { it.users }.average().takeIf { !it.isNaN() } ?: 0.0)}" +
                        if (days.size < s.daily.size) " (${days.size} days of data)" else "",
                    color = MhTextDim, fontSize = 10.5.sp,
                )
            }

            ChartCard("Time in app per day", note = "hours, all users") {
                LineChart(values = days.map { it.seconds / 3600f }, labels = labels, labelEvery = labelStep(days.size))
                Spacer(Modifier.height(6.dp))
                Text(
                    "Today ${minutesOf(todaySec)} · ${if (days.size < s.daily.size) "${days.size} days" else "30 days"} ${minutesOf(days.sumOf { it.seconds })} · ${days.sumOf { it.opens }} app opens",
                    color = MhTextDim, fontSize = 10.5.sp,
                )
                // Time is reported only by app 1.2.44 (66) and newer; say how much of the audience that is,
                // so a small number is read as "not reported yet", not as "nobody watches".
                val phones = s.versions.filter { it.platform == "android" }
                val total = phones.sumOf { it.n }
                if (total > 0) {
                    val reporting = phones.filter { it.version >= 66 }.sumOf { it.n }
                    Text(
                        "Counted only from app 1.2.44 and newer: ${reporting * 100 / total}% of phones (${reporting} of ${total})",
                        color = MhTextDim, fontSize = 10.5.sp,
                    )
                }
            }

            // 2026-10-13: the slices were seconds while the centre counted people. Apps before 1.2.44 send no
            // time, so 485 phone users and 22 TV users read "Phone 100% · TV 0%". The ring now splits the
            // same people the centre counts.
            ChartCard("Phone vs TV", note = "people, 30 days") {
                DonutChart(
                    parts = listOf(
                        Triple("Phone", (s.platforms["android"]?.users ?: 0).toFloat(), MhRed),
                        Triple("TV", (s.platforms["tv"]?.users ?: 0).toFloat(), MhBlue),
                    ),
                    centre = "${(s.platforms["android"]?.users ?: 0) + (s.platforms["tv"]?.users ?: 0)}",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${s.platforms["android"]?.users ?: 0} on phone · ${s.platforms["tv"]?.users ?: 0} on TV · " +
                        "${s.multiDeviceUsers} on more than one device",
                    color = MhTextDim, fontSize = 10.5.sp,
                )
            }

            ChartCard("When people watch", note = "Bangladesh time, 30 days") {
                HourStrip(s.hours)
                Spacer(Modifier.height(6.dp))
                val peak = s.hours.indices.maxByOrNull { s.hours[it] } ?: 0
                Text("Busiest hour: ${hourLabel(peak)}", color = MhTextDim, fontSize = 10.5.sp)
            }

            ChartCard("New accounts — last 30 days") {
                BarChart(values = s.newUsers.map { it.n.toFloat() }, labels = s.newUsers.map { shortDay(it.day) }, color = MhTeal, height = 80)
                Spacer(Modifier.height(6.dp))
                Text("${s.newUsers.sumOf { it.n }} new in 30 days · ${o?.new7d ?: 0} this week", color = MhTextDim, fontSize = 10.5.sp)
            }

            ChartCard("Most watched — 7 days", note = "by people") {
                if (s.topTitles.isEmpty()) Text("Nothing watched this week.", color = MhTextDim, fontSize = 12.sp)
                s.topTitles.take(8).forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp, 48.dp).clip(RoundedCornerShape(5.dp)).background(MhSurface)) {
                            if (!t.poster.isNullOrBlank()) AsyncImage(
                                model = MbImg.thumb(t.poster) ?: t.poster, contentDescription = null,
                                contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, color = Color.White, fontSize = 12.5.sp, maxLines = 1)
                            Text(if (t.type == "tv") "Series" else "Movie", color = MhTextDim, fontSize = 10.5.sp)
                        }
                        Text("${t.viewers}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(" viewers", color = MhTextDim, fontSize = 10.5.sp)
                    }
                }
            }

            ChartCard("Most time in app — 30 days") {
                val max = s.topUsers.maxOfOrNull { it.seconds }?.toFloat() ?: 1f
                if (s.topUsers.isEmpty()) Text("No activity yet.", color = MhTextDim, fontSize = 12.sp)
                s.topUsers.forEach { u ->
                    RankBar(u.email.ifBlank { u.userId }, u.seconds.toFloat(), max, "${minutesOf(u.seconds)} · ${u.days}d")
                }
            }

            ChartCard("App versions in use", note = "devices seen in 30 days") {
                // One line per platform and version, named the way the owner reads them
                // ("Phone 1.2.43", "TV 1.2.5"); the server refreshes a device's version on every
                // app open now (2026-10-09), so this is what people actually run, not what they
                // ran when they last signed in.
                val rows = s.versions.filter { it.version > 0 }
                val max = rows.maxOfOrNull { it.n }?.toFloat() ?: 1f
                if (rows.isEmpty()) Text("No data yet.", color = MhTextDim, fontSize = 12.sp)
                rows.forEach { v -> RankBar(versionLabel(v.platform, v.version), v.n.toFloat(), max, "${v.n}", color = if (v.platform == "tv") MhBlue else MhPurple) }
                val unknown = s.versions.filter { it.version <= 0 }.sumOf { it.n }
                if (unknown > 0) Text("$unknown devices never reported a version (web, or very old builds).", color = MhTextDim, fontSize = 10.5.sp)
            }

            if (o != null) ChartCard("Accounts & downloads") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mini("${o.activeSessions}", "sessions", Modifier.weight(1f))
                    Mini("${o.devices}", "devices", Modifier.weight(1f))
                    Mini("${o.dlActive}", "downloads", Modifier.weight(1f))
                    Mini("${o.codes1h}", "codes 1h", Modifier.weight(1f))
                }
            }
            Text("Updated ${ts(updatedAt)} · refreshes every minute · tap to refresh now", color = MhTextDim, fontSize = 10.sp,
                modifier = Modifier.padding(8.dp).clickable { reloads++ })
            Spacer(Modifier.height(bottomInset + 40.dp))
        }
    }
}

@Composable
private fun Mini(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(label, color = MhTextDim, fontSize = 10.sp)
    }
}

private fun hourLabel(h: Int): String = when {
    h == 0 -> "12 am"; h < 12 -> "$h am"; h == 12 -> "12 pm"; else -> "${h - 12} pm"
}

@Composable
private fun Retry(onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Could not load. Check the connection.", color = MhTextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Text("Try again", color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onRetry() })
    }
}

/* ------------------------------------------------------------------- live */

@Composable
private fun LiveTab(bottomInset: Dp) {
    var stats by remember { mutableStateOf<AdminStats?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var reloads by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloads) {
        while (true) {
            stats = AdminApi.stats(30, fresh = true) ?: stats
            tick++
            delay(15_000)
        }
    }
    val s = stats ?: run { Loading(); return }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("Refresh now", color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { reloads++ }.padding(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${s.liveCount}", "people live", accent = MhGreen, modifier = Modifier.weight(1f))
                StatTile("${s.livePhones}", "phones", modifier = Modifier.weight(1f))
                StatTile("${s.liveTvs}", "TVs", accent = MhBlue, modifier = Modifier.weight(1f))
            }
            Text(
                "Anyone whose app was open in the last ${s.liveWindowMs / 60000} minutes. Refreshes every 15 seconds.",
                color = MhTextDim, fontSize = 10.5.sp, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        if (s.live.isEmpty()) item { Text("Nobody is in the app right now.", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
        items(s.live) { r ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(MhCard).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(MhGreen))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.email.ifBlank { r.userId }, color = Color.White, fontSize = 13.sp, maxLines = 1)
                    Text(
                        "${if (r.platform == "tv") "TV" else "Phone"} · ${r.device.ifBlank { "unknown device" }} · v${r.appVersion}",
                        color = MhTextDim, fontSize = 11.sp, maxLines = 1,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(minutesOf(r.secondsToday), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("today · seen ${ago(r.lastAt)}", color = MhTextDim, fontSize = 10.sp)
                }
            }
        }
        item { Spacer(Modifier.height(bottomInset + 40.dp)) }
    }
}

/** "3m ago", "just now". */
private fun ago(ms: Long): String {
    if (ms <= 0) return "—"
    val d = (System.currentTimeMillis() - ms) / 1000
    return when {
        d < 60 -> "just now"
        d < 3600 -> "${d / 60}m ago"
        d < 86400 -> "${d / 3600}h ago"
        else -> "${d / 86400}d ago"
    }
}

/* ----------------------------------------------------------------- active */

@Composable
private fun ActiveTab(bottomInset: Dp) {
    var period by remember { mutableIntStateOf(1) }
    var rows by remember { mutableStateOf<List<ActiveUser>?>(null) }
    var open by remember { mutableStateOf<AdminUser?>(null) }
    // Live while open: a fresh list every minute (see DashboardTab); a period change reloads at once.
    LaunchedEffect(period) {
        rows = null
        while (true) {
            val got = AdminApi.activeUsers(period)
            if (got.isNotEmpty() || rows == null) rows = got
            delay(REFRESH_MS)
        }
    }

    val selected = open
    if (selected != null) {
        UserDetailSheet(selected, onClose = { open = null })
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1 to "Today", 7 to "7 days", 30 to "30 days").forEach { (d, l) -> Chip(l, period == d) { period = d } }
            Spacer(Modifier.weight(1f))
            Text("live · 1 min", color = MhTextDim, fontSize = 10.sp)
        }
        val list = rows
        if (list == null) { Loading(); return }
        val max = list.maxOfOrNull { it.seconds }?.toFloat() ?: 1f
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            item {
                Text(
                    "${list.size} people · ${minutesOf(list.sumOf { it.seconds })} in app · " +
                        "${list.count { "tv" in it.platforms }} used a TV",
                    color = MhTextDim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            if (list.isEmpty()) item { Text("Nobody was active in this period.", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
            items(list) { u ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(MhCard)
                        .clickable { open = AdminUser(id = u.userId, email = u.email, status = u.status.ifBlank { "active" }) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u.email.ifBlank { u.userId }, color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        if (u.status == "banned") Pill("BLOCKED", MhRed)
                        u.platforms.forEach { Pill(if (it == "tv") "TV" else "PHONE", if (it == "tv") MhBlue else MhTextDim) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MhSurface)) {
                        Box(Modifier.fillMaxWidth((u.seconds / max).coerceIn(0.02f, 1f)).height(4.dp).background(MhRed))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${minutesOf(u.seconds)} · ${u.days} ${if (u.days == 1) "day" else "days"} · ${u.opens} opens · " +
                            "${u.devices} ${if (u.devices == 1) "device" else "devices"} · last ${ago(u.lastAt)}",
                        color = MhTextDim, fontSize = 10.5.sp,
                    )
                }
            }
            item { Spacer(Modifier.height(bottomInset + 40.dp)) }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) MhRed else MhCard).clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun Pill(label: String, color: Color) {
    Box(
        Modifier.padding(start = 4.dp).clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.18f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) { Text(label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
}

/* ------------------------------------------------------------------ users */

private enum class UserFilter(val label: String) { ALL("All"), BLOCKED("Blocked"), TODAY("Active today"), WEEK("Active 7d"), NOPW("No password"), QUIET("Quiet 30d") }

@Composable
private fun UsersTab(bottomInset: Dp) {
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf<AdminUser?>(null) }
    var filter by remember { mutableStateOf(UserFilter.ALL) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    var total by remember { mutableStateOf<Int?>(null) }
    var more by remember { mutableStateOf(false) }
    var moreBusy by remember { mutableStateOf(false) }
    fun load() {
        loading = true
        scope.launch {
            val r = AdminApi.users(query)
            list = r?.users ?: emptyList(); total = r?.total; more = (r?.users?.size ?: 0) >= 100
            loading = false
        }
    }
    // Next hundred, oldest first after the ones shown (owner, 2026-10-09: "100 of 100" was a wall).
    fun loadMore() {
        if (moreBusy || !more) return
        moreBusy = true
        scope.launch {
            val r = AdminApi.users(query, offset = list.size)
            val got = r?.users ?: emptyList()
            list = list + got.filter { g -> list.none { it.id == g.id } }
            more = got.size >= 100
            moreBusy = false
        }
    }
    LaunchedEffect(Unit) { load() }

    val selected = open
    if (selected != null) {
        UserDetailSheet(selected, onClose = { open = null; load() })
        return
    }

    var newMail by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var makeMsg by remember { mutableStateOf<String?>(null) }
    var makeBusy by remember { mutableStateOf(false) }
    var showMake by remember { mutableStateOf(false) }

    val dayAgo = System.currentTimeMillis() - 86_400_000L
    val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
    val shown = when (filter) {
        UserFilter.ALL -> list
        UserFilter.BLOCKED -> list.filter { it.status == "banned" }
        UserFilter.TODAY -> list.filter { it.lastActive > dayAgo }
        UserFilter.WEEK -> list.filter { it.lastActive > weekAgo }
        UserFilter.NOPW -> list.filter { !it.hasPassword }
        UserFilter.QUIET -> list.filter { it.days30d == 0 }
    }.let { l -> if (filter == UserFilter.ALL) l else l.sortedByDescending { it.lastActive } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { MhField(query, { query = it }, "Search email") }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(6.dp)).background(MhRed).clickable { load() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) { Text("Find", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UserFilter.values().forEach { f -> Chip(f.label, filter == f) { filter = f } }
        }
        Spacer(Modifier.height(6.dp))

        /* মেইল ছাড়াই কাউকে ঢোকানো — মালিকের চাওয়া। Brevo-র কোটা শেষ হলে বা কারো
           মেইল না এলে এখান থেকেই অ্যাকাউন্ট বানিয়ে পাসওয়ার্ড ধরিয়ে দেওয়া যায়। */
        Text(
            if (showMake) "Hide: add an account without email" else "+ Add an account without email",
            color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clickable { showMake = !showMake },
        )
        if (showMake) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                MhField(newMail, { newMail = it; makeMsg = null }, "New account email")
                Spacer(Modifier.height(8.dp))
                MhField(newPw, { newPw = it; makeMsg = null }, "Password for them")
                Spacer(Modifier.height(4.dp))
                Text(
                    "Needs 6+ characters with a capital, a small letter, a number and a symbol. " +
                        "No email is sent — they sign in with this password straight away.",
                    color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp,
                )
                Spacer(Modifier.height(8.dp))
                ActionRow(if (makeBusy) "Creating…" else "Create this account (no email)") {
                    if (!makeBusy) {
                        makeBusy = true; makeMsg = null
                        scope.launch {
                            val err = AdminApi.createUser(newMail, newPw)
                            makeBusy = false
                            makeMsg = err ?: "Account ready: ${newMail.trim().lowercase()}"
                            if (err == null) { newMail = ""; newPw = ""; load() }
                        }
                    }
                }
                if (makeMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(makeMsg!!, color = if (makeMsg!!.startsWith("Account ready")) MhGreen else MhRed, fontSize = 11.5.sp)
                }
            }
        }
        if (msg != null) Text(msg!!, color = MhGreen, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (loading) Loading() else LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    "${shown.size} shown · ${list.size} loaded" + (total?.let { " of $it accounts" } ?: ""),
                    color = MhTextDim, fontSize = 10.5.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(shown, key = { it.id }) { u ->
                Row(
                    Modifier.fillMaxWidth().clickable { open = u }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(when {
                        u.status == "banned" -> MhRed
                        u.lastActive > dayAgo -> MhGreen
                        u.lastActive > weekAgo -> MhAmber
                        else -> MhTextDim
                    }))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.email, color = Color.White, fontSize = 13.sp, maxLines = 1)
                        Text(userLine(u), color = MhTextDim, fontSize = 10.5.sp, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    val blocked = u.status == "banned"
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(if (blocked) MhGreen.copy(alpha = 0.18f) else MhRed.copy(alpha = 0.18f))
                            .clickable {
                                scope.launch {
                                    val ok = AdminApi.userAction(u.id, if (blocked) "unban" else "ban")
                                    msg = if (ok) (if (blocked) "Unblocked ${u.email}" else "Blocked ${u.email}") else "Could not change ${u.email}"
                                    if (ok) list = list.map { if (it.id == u.id) it.copy(status = if (blocked) "active" else "banned") else it }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text(if (blocked) "Unblock" else "Block", color = if (blocked) MhGreen else MhRed, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
                HorizontalDivider(color = MhCard)
            }
            item {
                if (shown.isEmpty()) Text("No users match.", color = MhTextDim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                if (more && filter == UserFilter.ALL) {
                    Text(
                        if (moreBusy) "Loading…" else "Load the next 100",
                        color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().clickable { loadMore() }.padding(16.dp),
                    )
                } else if (more) {
                    Text("Filters look at the loaded accounts; load more under All, or search.", color = MhTextDim, fontSize = 10.5.sp, modifier = Modifier.padding(16.dp))
                }
                Spacer(Modifier.height(bottomInset + 40.dp))
            }
        }
    }
}

/**
 * The one line under a user's email, from what the server now really sends: when they last
 * opened the app (any version, 2026-10-09), how much in 30 days when known, how many devices,
 * phone/TV, and only then the flags. "No activity" is said only when there truly is none —
 * then the sign-in time stands in, and a brand-new account says so.
 */
private fun userLine(u: AdminUser): String {
    val now = System.currentTimeMillis()
    val parts = ArrayList<String>(5)
    when {
        u.lastActive > 0 -> {
            parts += "open ${ago(u.lastActive)}"
            if (u.seconds30d > 0) parts += "${minutesOf(u.seconds30d)} in 30d"
            if (u.days30d > 0) parts += "${u.days30d}d"
        }
        u.lastSeen > 0 -> parts += "signed in ${ago(u.lastSeen)}"
        now - u.created < 86_400_000L -> parts += "joined today"
        else -> parts += "joined ${ago(u.created)} · never opened"
    }
    if (u.devices > 0) parts += "${u.devices} ${if (u.devices == 1) "device" else "devices"}" + (if ("tv" in u.platforms) " · TV" else "")
    if (!u.hasPassword) parts += "no password"
    if (u.emailVerified == 0) parts += "unverified"
    return parts.joinToString(" · ")
}

/** "android"/66 → "Phone 1.2.44 (66)", "tv"/9 → "TV 1.2.6 (9)"; unknown codes keep the number. */
/**
 * "since 10 Oct" under the week/month tiles while usage has been recorded for fewer days than the tile
 * covers (recording began 2026-10-10, so on that day today, week and month were all the same number).
 */
private fun partialSince(dataSince: String?, days: Int): String? {
    val d = dataSince ?: return null
    val bd = java.util.TimeZone.getTimeZone("GMT+06:00")
    val iso = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = bd }
    val start = runCatching { iso.parse(d) }.getOrNull() ?: return null
    val windowStart = iso.format(Date(System.currentTimeMillis() - (days - 1) * 86_400_000L))
    if (d <= windowStart) return null
    return "since " + java.text.SimpleDateFormat("d MMM", java.util.Locale.ENGLISH).apply { timeZone = bd }.format(start)
}

internal fun versionLabel(platform: String, code: Int): String {
    val who = when (platform) { "tv" -> "TV"; "web" -> "Web"; else -> "Phone" }
    val name = if (platform == "tv") tvVersionName(code) else phoneVersionName(code)
    return if (name != null) "$who $name ($code)" else "$who build $code"
}

/*
 * Release names by versionCode, for every build there has been (audit 2026-10-12: the panel listed "Phone build 26"
 * because only the newest six had names). Read off version.properties' whole history: the phone went 1.0.x up to
 * code 11, 1.1.x for 12-21 and 1.2.x from 22 (code 22 = 1.2.0, code 69 = 1.2.47); the TV line is 1.0.0, 1.1.0, 1.2.0
 * and then 1.2.x (code 10 = 1.2.7). A code past the newest known keeps the same step, which is how each release
 * has been numbered.
 */
internal fun phoneVersionName(code: Int): String? = when {
    code >= 22 -> "1.2.${code - 22}"
    code >= 12 -> "1.1.${code - 12}"
    code >= 5 -> "1.0.${code - 2}"
    else -> null
}
internal fun tvVersionName(code: Int): String? = when {
    code >= 4 -> "1.2.${code - 3}"
    code == 3 -> "1.2.0"
    code == 2 -> "1.1.0"
    code == 1 -> "1.0.0"
    else -> null
}

/** The days from the first recorded one on ([dataSince]); all of them when it is unknown or older than the window. */
internal fun <T> daysWithData(daily: List<T>, dataSince: String?, dayOf: (T) -> String): List<T> {
    val d = dataSince ?: return daily
    val from = daily.indexOfFirst { dayOf(it) >= d }
    return if (from <= 0) daily else daily.drop(from)
}
private fun daysWithData(daily: List<DailyRow>, dataSince: String?): List<DailyRow> = daysWithData(daily, dataSince) { it.day }

/** A date label every this many bars: about five labels whatever the span. */
internal fun labelStep(n: Int): Int = maxOf(1, (n + 4) / 5)

private const val REFRESH_MS = 15_000L
private val TODAY_ISO: String get() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(Date())

@Composable
private fun UserDetailSheet(u: AdminUser, onClose: () -> Unit) {
    var detail by remember { mutableStateOf<UserDetail?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(u.id) { detail = AdminApi.userDetail(u.id) }

    var pw by remember { mutableStateOf("") }

    fun act(
        action: String,
        plan: String? = null,
        days: Int? = null,
        label: String,
        password: String? = null,
        deviceId: String? = null,
        on: Boolean? = null,
    ) {
        scope.launch {
            msg = if (AdminApi.userAction(u.id, action, plan, days, password, deviceId, on))
                "$label done." else "$label failed."
            detail = AdminApi.userDetail(u.id)
        }
    }

    val d = detail
    val live = d?.user ?: u
    val blocked = live.status == "banned"

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MhCard).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(u.email, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                    Text("Close", color = MhRed, fontSize = 13.sp, modifier = Modifier.clickable { onClose() })
                }
                Spacer(Modifier.height(6.dp))
                Row {
                    Pill(if (blocked) "BLOCKED" else live.status.uppercase(), if (blocked) MhRed else MhGreen)
                    Pill((d?.entitlement?.plan ?: "free").uppercase(), MhAmber)
                    if (!live.hasPassword) Pill("NO PASSWORD", MhTextDim)
                    if (live.emailVerified != 1) Pill("EMAIL NOT VERIFIED", MhTextDim)
                    if (live.otpExempt == 1) Pill("CODE-FREE SETUP", MhPurple)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Joined ${ts(live.created)} · ${d?.devices?.count { it.revoked == 0 } ?: 0} devices · ${d?.activeSessions ?: 0} sessions" +
                        (live.country?.let { " · $it" } ?: ""),
                    color = MhTextDim, fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(minutesOf(d?.activity?.totalSeconds ?: 0), "in app, 14d", modifier = Modifier.weight(1f))
                StatTile("${d?.activity?.activeDays ?: 0}", "active days", modifier = Modifier.weight(1f))
                StatTile("${d?.history?.rows ?: 0}", "history rows", modifier = Modifier.weight(1f))
            }
        }
        item {
            val a = d?.activity
            if (a != null) {
                ChartCard("Time in app — last 14 days", note = "minutes") {
                    BarChart(values = a.days.map { it.seconds / 60f }, labels = a.days.map { shortDay(it.day) }, height = 90, labelEvery = 3)
                    Spacer(Modifier.height(6.dp))
                    val last = a.days.lastOrNull { it.seconds > 0 || it.opens > 0 }
                    Text(
                        if (last == null) "Not seen in the app in 14 days."
                        else "Last day in app: ${shortDay(last.day)} · ${minutesOf(last.seconds)} · ${last.opens} opens" +
                            last.devices.joinToString("") { " · ${if (it.platform == "tv") "TV" else "phone"} ${hm(it.firstAt)}–${hm(it.lastAt)}" },
                        color = MhTextDim, fontSize = 10.5.sp,
                    )
                }
                ChartCard("Hours of the day", note = "Bangladesh time, 14 days") { HourStrip(a.hours, MhBlue) }
            }
        }
        item {
            if (d != null) {
                ChartCard("Devices", note = "${d.devices.count { it.revoked == 0 }} active") {
                    if (d.devices.isEmpty()) Text("No devices yet.", color = MhTextDim, fontSize = 11.sp)
                    d.devices.forEach { dev ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill(if (dev.platform == "tv") "TV" else "PHONE", if (dev.platform == "tv") MhBlue else MhTextSecondary)
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(dev.name ?: "Unknown", color = Color.White, fontSize = 12.sp, maxLines = 1)
                                Text(
                                    "v${dev.appVersion} · seen ${ts(dev.lastSeen)}" +
                                        (if (dev.deviceKey != null) " · same-phone id" else "") +
                                        (if (dev.revoked == 1) " · removed" else ""),
                                    color = MhTextDim, fontSize = 10.5.sp,
                                )
                            }
                            if (dev.revoked == 0) Text(
                                "Remove", color = MhRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { act("revoke_device", label = "Device removal", deviceId = dev.id) },
                            )
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Section("ACCESS")
            ActionRow(if (blocked) "Unblock this account" else "Block this account", danger = !blocked) {
                act(if (blocked) "unban" else "ban", label = if (blocked) "Unblock" else "Block")
            }
            ActionRow("Sign out of every device") { act("logout", label = "Sign-out") }
            ActionRow("Clear device list") { act("reset_devices", label = "Device reset") }
            Section("PASSWORD")
            MhField(pw, { pw = it }, "New password for this user")
            Spacer(Modifier.height(6.dp))
            ActionRow("Save this password (no email)") {
                if (pw.isNotBlank()) { act("set_password", label = "Password", password = pw); pw = "" }
            }
            ActionRow("Remove their password") { act("clear_password", label = "Password removal") }
            ActionRow("Mark their email as verified") { act("verify_email", label = "Verification") }
            ActionRow(
                if (live.otpExempt == 1) "Stop allowing a code-free password setup" else "Let them set a password with no code",
            ) { act("otp_exempt", label = "Code-free setup", on = live.otpExempt != 1) }
            Section("PLAN")
            ActionRow("Give Plus for 30 days") { act("plan", "plus", 30, "Plan change") }
            ActionRow("Give Premium for 30 days") { act("plan", "premium", 30, "Plan change") }
            ActionRow("Back to Free") { act("plan", "free", null, "Plan change") }
            Section("DANGER")
            if (!confirmDelete) ActionRow("Delete this account", danger = true) { confirmDelete = true }
            else {
                Text("This cannot be undone. Delete ${u.email}?", color = MhRed, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { ActionRow("Yes, delete", danger = true) { act("delete", label = "Delete"); onClose() } }
                    Box(Modifier.weight(1f)) { ActionRow("Cancel") { confirmDelete = false } }
                }
            }
        }
        item {
            if (d != null && d.downloads.isNotEmpty()) {
                Section("RECENT DOWNLOADS")
                d.downloads.forEach {
                    Text("${it.type.uppercase()} #${it.tmdbId} · ${it.quality ?: "-"} · ${it.status}",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (msg != null) {
                Spacer(Modifier.height(14.dp))
                Text(msg!!, color = if (msg!!.endsWith("failed.")) MhRed else MhGreen, fontSize = 12.sp)
            }
            Spacer(Modifier.height(60.dp))
        }
    }
}

@Composable
private fun Section(label: String) {
    Text(label, color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun ActionRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (danger) MhRedDark else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) { Text(label, color = Color.White, fontSize = 13.sp) }
}

private val HM = SimpleDateFormat("HH:mm", Locale.ENGLISH)
private fun hm(ms: Long): String = if (ms <= 0) "—" else HM.format(Date(ms))

/* -------------------------------------------------------------- downloads */

/**
 * The viewers' own words (2026-12-02): every feedback note, newest first — who
 * sent it, its category and stars, the words themselves, the phone and app it
 * came from, and its screenshot when there is one. Read-only: feedback is for
 * reading and acting on in the product, not for answering in the panel.
 */
@Composable
private fun FeedbackTab(bottomInset: Dp) {
    var rows by remember { mutableStateOf<List<FeedbackItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun load() {
        loading = true
        scope.launch {
            val r = AdminApi.feedback()
            rows = r?.items ?: emptyList()
            failed = r == null
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    if (loading) { Loading(); return }
    if (failed) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Could not load feedback.", color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            Text("Try again", color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { load() })
        }
        return
    }
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp)) {
            Text("No feedback yet.", color = MhTextDim, fontSize = 13.sp)
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset + 16.dp),
    ) {
        items(rows) { f ->
            var shot by remember(f.id) { mutableStateOf<ByteArray?>(null) }
            var shotBusy by remember(f.id) { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(10.dp)).background(MhSurface)
                    .padding(horizontal = 13.dp, vertical = 11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(MhRed)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(f.category, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    if (f.rating > 0) {
                        Spacer(Modifier.width(9.dp))
                        Row {
                            for (i in 1..5) {
                                IconStar(
                                    11.dp,
                                    if (i <= f.rating) Color(0xFFF5C518) else Color(0xFF55565C),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        f.ts.replace("T", " ").take(16),
                        color = MhTextDim, fontSize = 10.5.sp,
                    )
                }
                if (!f.email.isNullOrBlank()) {
                    Spacer(Modifier.height(7.dp))
                    Text(f.email, color = Color.White, fontSize = 12.5.sp)
                }
                if (f.message.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(f.message, color = Color(0xFFD8D8D8), fontSize = 13.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    listOfNotNull(
                        f.model?.takeIf { it.isNotBlank() },
                        if (f.android > 0) "Android API " + f.android else null,
                        f.appVersion?.takeIf { it.isNotBlank() }?.let { "App " + it },
                    ).joinToString(" · "),
                    color = MhTextDim, fontSize = 11.sp,
                )
                if (f.hasImage) {
                    Spacer(Modifier.height(9.dp))
                    if (shot == null) {
                        Text(
                            if (shotBusy) "Loading screenshot…" else "View screenshot",
                            color = MhRed, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(enabled = !shotBusy) {
                                shotBusy = true
                                scope.launch {
                                    shot = AdminApi.feedbackImage(f.id)
                                    shotBusy = false
                                }
                            },
                        )
                    } else {
                        val bmp = remember(shot) {
                            shot?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
                        }
                        if (bmp != null) {
                            androidx.compose.foundation.Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Feedback screenshot",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Text("That screenshot could not be read.", color = MhTextDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsTab(bottomInset: Dp) {
    var rows by remember { mutableStateOf<List<AdminDownload>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    fun load() { loading = true; scope.launch { rows = AdminApi.downloads()?.downloads ?: emptyList(); loading = false } }
    LaunchedEffect(Unit) { load() }

    if (loading) { Loading(); return }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows) { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp, 48.dp).clip(RoundedCornerShape(5.dp)).background(MhSurface)) {
                    if (!d.poster.isNullOrBlank()) AsyncImage(
                        model = MbImg.thumb(d.poster) ?: d.poster, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val name = d.title?.takeIf { it.isNotBlank() } ?: "${if (d.type == "tv") "Series" else "Movie"} #${d.tmdbId}"
                    val ep = if (d.type == "tv" && d.season != null && d.episode != null) "  S${d.season}E${d.episode}" else ""
                    Text(name + ep, color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    if (d.status == "active") {
                        Text("Revoke", color = MhRed, fontSize = 12.sp, modifier = Modifier.clickable {
                            scope.launch { AdminApi.revokeDownload(d.id); load() }
                        })
                    } else {
                        Text(d.status, color = MhTextDim, fontSize = 11.sp)
                    }
                }
                Text(
                    listOfNotNull(d.email ?: "?", d.quality, d.sizeBytes?.takeIf { it > 0 }?.let { "%.0f MB".format(it / 1048576.0) }, ts(d.created)).joinToString(" · "),
                    color = MhTextDim, fontSize = 11.sp, maxLines = 1,
                )
                }
            }
            HorizontalDivider(color = MhCard)
        }
        item {
            if (rows.isEmpty()) Text("No downloads yet.", color = MhTextDim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
            Spacer(Modifier.height(bottomInset + 40.dp))
        }
    }
}

/* --------------------------------------------------------------- requests */

/**
 * WHAT THE VIEWERS ARE ASKING FOR (owner, 2026-09-16)
 * =========================================================================
 * *"admin panel থেকেও বুঝা যাবে যে ইউজাররা রিকোয়েস্ট করছে সেটার জন্য"*
 *
 * Titles our own viewers asked for on a Coming Soon page, most-wanted first, with the date
 * the library expects each one. One phone counts once, so the order is people and not taps.
 *
 * This list is aggregates only — a title, a count, when the last person asked. Who asked is
 * not stored in a readable form anywhere, so there is nothing here to leak and nothing to
 * moderate; it is a shopping list.
 */
@Composable
private fun RequestsTab(bottomInset: Dp) {
    var rows by remember { mutableStateOf<List<TitleRequest>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    fun load() { loading = true; scope.launch { rows = Api.topRequests(200); loading = false } }
    LaunchedEffect(Unit) { load() }

    if (loading) { Loading(); return }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (rows.isEmpty()) "Nobody has asked for a title yet."
                    else "" + rows.sumOf { it.count } + " requests across " + rows.size + " titles",
                    color = MhTextDim, fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                Text("Refresh", color = MhRed, fontSize = 12.sp, modifier = Modifier.clickable { load() })
            }
            HorizontalDivider(color = MhCard)
        }
        items(rows) { r ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp, 48.dp).clip(RoundedCornerShape(5.dp)).background(MhSurface)) {
                    if (!r.poster.isNullOrBlank()) AsyncImage(
                        model = MbImg.thumb(r.poster) ?: r.poster, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize(),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        r.title.ifBlank { r.subjectId },
                        color = Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (r.count == 1) "1 ask" else "" + r.count + " asks",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    listOfNotNull(
                        // "expected" only reads as a date for a title still to come; for one that is
                        // already out (or has no date) the year says enough.
                        r.releaseDate?.takeIf { it.length >= 4 && it != "null" }?.let { d ->
                            if (d > TODAY_ISO) "expected $d" else "released ${d.take(4)}"
                        },
                        // The book keeps seconds; this panel's clock speaks milliseconds.
                        r.last?.let { "last asked " + ts(it * 1000) },
                    ).joinToString(" · ").ifBlank { r.subjectId },
                    color = MhTextDim, fontSize = 11.sp, maxLines = 1,
                )
                }
            }
            HorizontalDivider(color = MhCard)
        }
        item { Spacer(Modifier.height(bottomInset + 40.dp)) }
    }
}

/* --------------------------------------------------------------- controls */

@Composable
private fun ControlsTab(bottomInset: Dp) {
    var cfg by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }
    var minVer by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        cfg = AdminApi.config()
        notice = cfg["notice"] ?: ""
        minVer = cfg["min_app_version"] ?: "0"
        loading = false
    }
    fun set(k: String, v: String) {
        scope.launch {
            if (AdminApi.setConfig(mapOf(k to v))) { cfg = cfg + (k to v); saved = "Saved." } else saved = "Save failed."
        }
    }

    if (loading) { Loading(); return }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Toggle("Maintenance mode", "Everyone except admins is locked out.", cfg["maintenance"] == "1") { set("maintenance", if (it) "1" else "0") }
            Toggle("Allow new sign-ups", "Turn off to stop new accounts.", cfg["signups_open"] != "0") { set("signups_open", if (it) "1" else "0") }
            Toggle("Downloads enabled", "Turn off to stop all new downloads.", cfg["downloads_enabled"] != "0") { set("downloads_enabled", if (it) "1" else "0") }
            Toggle("Require captcha on sign-in", "Invisible check, only shown as a note.", cfg["require_turnstile"] == "1") { set("require_turnstile", if (it) "1" else "0") }
            Spacer(Modifier.height(14.dp))
            Text("API PROTECTION", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Who may use the movie API. Measure = check every account but refuse nobody (see Security for the count). " +
                    "On = no account, no play/search. Strict = the MovieBox recipe too (only after the TV app sends accounts as well).",
                color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
            )
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("off" to "Off", "soft" to "Measure", "on" to "On", "strict" to "Strict").forEach { (v, l) ->
                    val on = (cfg["api_auth"] ?: "off") == v
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) MhRed else MhCard)
                            .clickable { set("api_auth", v) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) { Text(l, color = Color.White, fontSize = 11.5.sp) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("ACTIVITY TRACKING", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "The Dashboard, Live and Active tabs come from a small signal the app sends while it is open. " +
                    "Each signal is one database write; a longer gap means fewer writes if the daily limit ever gets tight.",
                color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
            )
            Toggle("Count activity", "Off = no signals, no new data (old charts stay).", cfg["activity_enabled"] != "0") { set("activity_enabled", if (it) "1" else "0") }
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(300 to "5 min", 600 to "10 min", 900 to "15 min", 1800 to "30 min").forEach { (sec, l) ->
                    val on = (cfg["activity_beat_sec"] ?: "600") == sec.toString()
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) MhRed else MhCard)
                            .clickable { set("activity_beat_sec", sec.toString()) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) { Text(l, color = Color.White, fontSize = 11.5.sp) }
                }
            }
            Text("Signal every … while the app is open (apps pick it up on their next signal).", color = MhTextDim, fontSize = 10.5.sp)
            Spacer(Modifier.height(18.dp))
            Text("IN-APP NOTICE", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            MhField(notice, { notice = it }, "Shown to every user (empty = nothing)")
            Spacer(Modifier.height(8.dp))
            MhButton("Save notice") { set("notice", notice) }
            Spacer(Modifier.height(20.dp))
            Text("FORCE UPDATE", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Any app older than this version code stops working until it updates — " +
                    "the update happens inside the app, never in a browser.",
                color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            MhField(minVer, { minVer = it.filter(Char::isDigit) }, "Minimum version code", androidx.compose.ui.text.input.KeyboardType.Number)
            Spacer(Modifier.height(8.dp))
            MhButton("Save minimum version") { set("min_app_version", minVer.ifBlank { "0" }) }
            if (saved != null) {
                Spacer(Modifier.height(14.dp))
                Text(saved!!, color = MhGreen, fontSize = 12.sp)
            }
            Spacer(Modifier.height(bottomInset + 50.dp))
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(sub, color = MhTextDim, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MhRed),
        )
    }
}

/* --------------------------------------------------------- security/audit */

/**
 * Security = "Signups & Abuse" on top (server abuse.js, 2026-10-13), then the last sign-in attempts.
 * The owner's question it answers: are these users real, or is someone abusing us — and what can I do
 * about it from here (block an address, see how many sign-in mails are left today).
 */
@Composable
private fun SecurityTab(bottomInset: Dp) {
    var data by remember { mutableStateOf<SecurityView?>(null) }
    var abuse by remember { mutableStateOf<AbuseView?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var blockField by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) {
        data = AdminApi.security()
        abuse = AdminApi.abuse()
        loaded = true
    }
    fun block(ip: String, on: Boolean) {
        scope.launch {
            val err = AdminApi.blockIp(ip, on)
            msg = err ?: if (on) "Blocked $ip. It takes effect within 30 seconds." else "Unblocked $ip."
            if (err == null) { blockField = ""; reload++ }
        }
    }
    if (!loaded) { Loading(); return }
    val d = data ?: SecurityView()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Text("SIGNUPS & ABUSE", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val a = abuse
            if (a == null || !a.ok) {
                Text("Could not load the abuse report.", color = MhRed, fontSize = 12.sp)
            } else {
                val share = a.realShare
                val tone = when { share == null -> MhTextSecondary; share >= 50 -> MhGreen; share >= 25 -> Color(0xFFE0A030); else -> MhRed }
                Text(a.verdict, color = tone, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Last 7 days: ${a.last7.signups} new · ${a.last7.verified} confirmed e-mail · ${a.last7.device} on a phone · " +
                        "${a.last7.watched} watched · ${a.last7.returned} came back another day",
                    color = MhTextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp,
                )
                if (a.last7.disposable + a.last7.typo > 0)
                    Text("${a.last7.disposable} temporary-mail · ${a.last7.typo} misspelled address", color = MhTextDim, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                // day by day: new → watched or came back
                a.series.takeLast(7).forEach { r ->
                    val pct = if (r.signups > 0) (100 * r.active / r.signups) else 0
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.day.takeLast(5), color = MhTextDim, fontSize = 11.sp, modifier = Modifier.width(46.dp))
                        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MhCard)) {
                            val max = (a.series.maxOfOrNull { it.signups } ?: 1).coerceAtLeast(1)
                            Box(Modifier.fillMaxHeight().fillMaxWidth(r.signups.toFloat() / max).background(MhTextDim.copy(alpha = 0.5f)))
                            Box(Modifier.fillMaxHeight().fillMaxWidth(r.active.toFloat() / max).background(MhGreen))
                        }
                        Text("${r.signups} new · $pct% real", color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp).width(104.dp))
                    }
                }
                Text("Green = watched something or came back on another day.", color = MhTextDim, fontSize = 10.5.sp)

                Spacer(Modifier.height(16.dp))
                Text("SIGN-IN MAILS (BREVO)", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                val b = a.brevo
                val low = b.dailyLimit > 0 && b.creditsLeft < b.dailyLimit / 5
                Text("${b.creditsLeft} of ${b.dailyLimit} left today", color = if (low) MhRed else MhGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                b.accounts.forEach { acc ->
                    Text(
                        "Account ${acc.slot} · ${acc.from} · " + (if (acc.ok) "${acc.creditsLeft ?: "?"} left" else (acc.error ?: "not reachable")),
                        color = if (acc.ok) MhTextSecondary else MhRed, fontSize = 11.sp,
                    )
                }
                if (b.accounts.size < 2) Text("Only one Brevo account: when it runs out, nobody can get a sign-in code until tomorrow.", color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp)

                Spacer(Modifier.height(16.dp))
                Text("API CALLS WITHOUT AN ACCOUNT (24h)", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                val g = a.gateway
                Text(
                    "Mode: " + when (g.mode) { "soft" -> "measuring"; "on" -> "account required"; "strict" -> "account required (recipe too)"; else -> "off" } +
                        " · ${g.last24h.noAccount} without account · ${g.last24h.badToken} bad token · ${g.last24h.limited} slowed · ${g.last24h.blocked} blocked",
                    color = MhTextSecondary, fontSize = 11.5.sp, lineHeight = 16.sp,
                )
                g.top.take(12).forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${r.ip}${if (r.via == "web") "  (our website)" else ""}", color = Color.White, fontSize = 12.sp)
                            Text("${r.n}× ${r.kind} · ${r.ua.take(40)}", color = MhTextDim, fontSize = 10.5.sp)
                        }
                        if (r.via != "web") SmallChip(if (r.isBlocked) "Unblock" else "Block", !r.isBlocked) { block(r.ip, !r.isBlocked) }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("BLOCKED ADDRESSES", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (a.blockedIps.isEmpty()) Text("None.", color = MhTextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                a.blockedIps.forEach { ip ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ip, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        SmallChip("Unblock", false) { block(ip, false) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                MhField(blockField, { blockField = it.trim() }, "Block an IP address")
                Spacer(Modifier.height(6.dp))
                MhButton("Block") { if (blockField.isNotBlank()) block(blockField, true) }
                msg?.let { Text(it, color = MhGreen, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }

                if (a.signupIps.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("ONE ADDRESS, MANY E-MAILS (24h)", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    a.signupIps.forEach {
                        Text(
                            "${it.ip} — ${it.emails} e-mails, ${it.codes} codes" + if (it.via == "web") " (our website: many people)" else "",
                            color = if (it.via == "web") MhTextDim else MhRed, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                if (a.sharedDevices.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("ONE PHONE, MANY ACCOUNTS", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    a.sharedDevices.forEach { Text("${it.device} — ${it.accounts} accounts", color = MhRed, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (a.manyDevices.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("ONE ACCOUNT, MANY PHONES", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    a.manyDevices.forEach { Text("${it.email} — ${it.devices} devices", color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (a.domains.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text("E-MAIL DOMAINS OTHER THAN GMAIL (14 days)", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        a.domains.take(15).joinToString(" · ") { it.domain + " " + it.n + (if (it.disposable) " (temp)" else if (it.typo) " (typo)" else "") },
                        color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("SUSPICIOUS ADDRESSES (24h)", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (d.suspicious.isEmpty()) Text("Nothing unusual.", color = MhGreen, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            d.suspicious.forEach {
                Text("${it.ip} — ${it.emails} emails, ${it.codes} codes", color = MhRed, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("RECENT SIGN-IN ATTEMPTS", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
        }
        items(d.recent) { a ->
            Column(Modifier.padding(vertical = 5.dp)) {
                Text(a.email, color = Color.White, fontSize = 12.sp)
                Text(
                    "${ts(a.created)} · ${a.ip ?: "-"} · ${if (a.used == 1) "used" else "unused"} · ${a.attempts} attempts" +
                        if (a.purpose == "admin") " · ADMIN" else "",
                    color = MhTextDim, fontSize = 11.sp,
                )
            }
        }
        item { Spacer(Modifier.height(bottomInset + 40.dp)) }
    }
}

@Composable
private fun SmallChip(label: String, danger: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(if (danger) MhRed else MhCard)
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 6.dp),
    ) { Text(label, color = Color.White, fontSize = 11.sp) }
}

@Composable
private fun AuditTab(bottomInset: Dp) {
    var rows by remember { mutableStateOf<List<AuditRow>?>(null) }
    LaunchedEffect(Unit) { rows = AdminApi.audit()?.audit ?: emptyList() }
    val list = rows ?: run { Loading(); return }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { Spacer(Modifier.height(12.dp)) }
        items(list) { a ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${a.action}${a.target?.let { " → $it" } ?: ""}", color = Color.White, fontSize = 12.sp)
                Text("${ts(a.at)} · ${a.email} · ${a.detail ?: ""}", color = MhTextDim, fontSize = 11.sp)
            }
            HorizontalDivider(color = MhCard)
        }
        item {
            if (list.isEmpty()) Text("Nothing logged yet.", color = MhTextDim, fontSize = 12.sp)
            Spacer(Modifier.height(bottomInset + 40.dp))
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Loading…", color = MhTextDim, fontSize = 13.sp)
    }
}

private val FMT = SimpleDateFormat("dd MMM, HH:mm", Locale.ENGLISH)
private fun ts(ms: Long): String = if (ms <= 0) "—" else FMT.format(Date(ms))

