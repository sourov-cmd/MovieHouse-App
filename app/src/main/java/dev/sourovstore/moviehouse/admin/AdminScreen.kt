package dev.sourovstore.moviehouse.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.account.MhButton
import dev.sourovstore.moviehouse.account.MhField
import dev.sourovstore.moviehouse.account.MhPasswordField
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.TitleRequest
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * অ্যাডমিন প্যানেল — সম্পূর্ণ অ্যাপের ভেতরে, native Compose, কোনো ওয়েবসাইট নয়।
 * শুধু সেই ইউজারই এই পর্দা খুলতে পারে যার `user.admin == true` (সার্ভার বলে দেয়),
 * এবং ভেতরে ঢুকতে আলাদা করে অ্যাডমিন OTP দিতে হয়।
 * সব লেখা ইংরেজিতে।
 */
@Composable
fun AdminScreen(topInset: Dp, bottomInset: Dp, onBack: () -> Unit) {
    if (!AdminApi.signedIn) {
        AdminLogin(topInset, onBack)
        return
    }
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Overview", "Users", "Requests", "Downloads", "Controls", "Security", "Audit")
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(MhBlack)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Admin", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(AdminApi.email ?: "", color = MhTextDim, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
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
                0 -> OverviewTab(bottomInset)
                1 -> UsersTab(bottomInset)
                2 -> RequestsTab(bottomInset)
                3 -> DownloadsTab(bottomInset)
                4 -> ControlsTab(bottomInset)
                5 -> SecurityTab(bottomInset)
                else -> AuditTab(bottomInset)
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
        Modifier.fillMaxSize().background(MhBlack).padding(horizontal = 26.dp).padding(top = topInset + 70.dp),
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

/* --------------------------------------------------------------- overview */

@Composable
private fun OverviewTab(bottomInset: Dp) {
    var data by remember { mutableStateOf<Overview?>(null) }
    LaunchedEffect(Unit) { data = AdminApi.overview() }
    val s = data?.stats
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            if (s == null) Loading() else {
                Column(Modifier.padding(16.dp)) {
                    Grid(
                        listOf(
                            "Users" to s.users.toString(),
                            "New today" to s.newToday.toString(),
                            "New this week" to s.new7d.toString(),
                            "Banned" to s.banned.toString(),
                            "Active sessions" to s.activeSessions.toString(),
                            "Devices" to s.devices.toString(),
                            "Active downloads" to s.dlActive.toString(),
                            "Downloads 24h" to s.dlToday.toString(),
                            "Codes sent (1h)" to s.codes1h.toString(),
                            "Failed attempts (1h)" to s.failed1h.toString(),
                        )
                    )
                    Spacer(Modifier.height(18.dp))
                    Text("Most downloaded (7 days)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    if (data!!.topTitles.isEmpty()) {
                        Text("No downloads yet.", color = MhTextDim, fontSize = 12.sp)
                    } else {
                        data!!.topTitles.forEach {
                            Text("${it.type.uppercase()} #${it.tmdbId} — ${it.n}", color = MhTextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(bottomInset + 40.dp)) }
    }
}

@Composable
private fun Grid(cells: List<Pair<String, String>>) {
    Column {
        cells.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (label, value) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MhCard)
                            .padding(14.dp),
                    ) {
                        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(label, color = MhTextSecondary, fontSize = 11.sp)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/* ------------------------------------------------------------------ users */

@Composable
private fun UsersTab(bottomInset: Dp) {
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf<AdminUser?>(null) }
    val scope = rememberCoroutineScope()

    fun load() {
        loading = true
        scope.launch { list = AdminApi.users(query)?.users ?: emptyList(); loading = false }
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

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MhField(query, { query = it }, "Search email")
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(6.dp)).background(MhRed).clickable { load() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) { Text("Find", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }

        /* মেইল ছাড়াই কাউকে ঢোকানো — মালিকের চাওয়া। Brevo-র কোটা শেষ হলে বা কারো
           মেইল না এলে এখান থেকেই অ্যাকাউন্ট বানিয়ে পাসওয়ার্ড ধরিয়ে দেওয়া যায়। */
        Text(
            if (showMake) "Hide: add an account without email" else "Add an account without email",
            color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp).clickable { showMake = !showMake },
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
        if (loading) Loading() else LazyColumn(Modifier.fillMaxSize()) {
            items(list) { u ->
                Column(Modifier.fillMaxWidth().clickable { open = u }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u.email, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            u.status.uppercase(),
                            color = if (u.status == "banned") MhRed else MhGreen,
                            fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    Text("Joined ${ts(u.created)} · Last seen ${ts(u.lastSeen)}", color = MhTextDim, fontSize = 11.sp)
                }
                HorizontalDivider(color = MhCard)
            }
            item {
                if (list.isEmpty()) Text("No users found.", color = MhTextDim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                Spacer(Modifier.height(bottomInset + 40.dp))
            }
        }
    }
}

@Composable
private fun UserDetailSheet(u: AdminUser, onClose: () -> Unit) {
    var detail by remember { mutableStateOf<UserDetail?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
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

    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(u.email, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Close", color = MhRed, fontSize = 13.sp, modifier = Modifier.clickable { onClose() })
            }
            Spacer(Modifier.height(4.dp))
            val d = detail
            val live = d?.user ?: u
            Text(
                "Status ${u.status} · Plan ${d?.entitlement?.plan ?: "free"} · " +
                    "${d?.devices?.count { it.revoked == 0 } ?: 0} devices · ${d?.activeSessions ?: 0} sessions",
                color = MhTextSecondary, fontSize = 12.sp,
            )
            Text(
                (if (live.hasPassword) "Has a password" else "No password yet") +
                    (if (live.emailVerified == 1) " · email verified" else " · email NOT verified") +
                    (if (live.otpExempt == 1) " · may set a password with no code" else ""),
                color = MhTextDim, fontSize = 11.sp,
            )
            Spacer(Modifier.height(16.dp))
            Text("ACTIONS", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        item {
            /* মেইল ছাড়াই এই ইউজারকে ঢোকানোর পথ — অ্যাডমিন পাসওয়ার্ডটা নিজেই বসিয়ে দেন */
            Column {
                MhField(pw, { pw = it }, "New password for this user")
                Spacer(Modifier.height(8.dp))
                ActionRow("Save this password (no email)") {
                    if (pw.isNotBlank()) { act("set_password", label = "Password", password = pw); pw = "" }
                }
                ActionRow("Remove their password") { act("clear_password", label = "Password removal") }
                ActionRow("Mark their email as verified") { act("verify_email", label = "Verification") }
                ActionRow(
                    if ((detail?.user ?: u).otpExempt == 1) "Stop allowing a code-free password setup"
                    else "Let them set a password with no code",
                ) {
                    act("otp_exempt", label = "Code-free setup", on = (detail?.user ?: u).otpExempt != 1)
                }
                Spacer(Modifier.height(10.dp))
                ActionRow("Ban this account") { act("ban", label = "Ban") }
                ActionRow("Lift the ban") { act("unban", label = "Unban") }
                ActionRow("Sign out of every device") { act("logout", label = "Sign-out") }
                ActionRow("Clear device list") { act("reset_devices", label = "Device reset") }
                ActionRow("Give Plus for 30 days") { act("plan", "plus", 30, "Plan change") }
                ActionRow("Give Premium for 30 days") { act("plan", "premium", 30, "Plan change") }
                ActionRow("Back to Free") { act("plan", "free", null, "Plan change") }
                ActionRow("Delete this account", danger = true) { act("delete", label = "Delete"); onClose() }
            }
        }
        item {
            val d = detail
            if (d != null) {
                Spacer(Modifier.height(18.dp))
                Text("DEVICES", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                d.devices.forEach { dev ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${dev.name ?: "Unknown"} · v${dev.appVersion} · ${ts(dev.lastSeen)}" +
                                (if (dev.deviceKey != null) " · same-phone id" else "") +
                                (if (dev.revoked == 1) " · removed" else ""),
                            color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f),
                        )
                        if (dev.revoked == 0) Text(
                            "Remove",
                            color = MhRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { act("revoke_device", label = "Device removal", deviceId = dev.id) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("RECENT DOWNLOADS", color = MhTextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (d.downloads.isEmpty()) Text("None.", color = MhTextDim, fontSize = 11.sp)
                d.downloads.forEach {
                    Text("${it.type.uppercase()} #${it.tmdbId} · ${it.quality ?: "-"} · ${it.status}",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (msg != null) {
                Spacer(Modifier.height(14.dp))
                Text(msg!!, color = MhGreen, fontSize = 12.sp)
            }
            Spacer(Modifier.height(60.dp))
        }
    }
}

@Composable
private fun ActionRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (danger) MhRedDark else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
    ) { Text(label, color = Color.White, fontSize = 13.sp) }
}

/* -------------------------------------------------------------- downloads */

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
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${d.type.uppercase()} #${d.tmdbId}", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (d.status == "active") {
                        Text("Revoke", color = MhRed, fontSize = 12.sp, modifier = Modifier.clickable {
                            scope.launch { AdminApi.revokeDownload(d.id); load() }
                        })
                    } else {
                        Text(d.status, color = MhTextDim, fontSize = 11.sp)
                    }
                }
                Text("${d.email ?: "?"} · ${d.quality ?: "-"} · ${ts(d.created)}", color = MhTextDim, fontSize = 11.sp)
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
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        r.title.ifBlank { r.subjectId },
                        color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (r.count == 1) "1 ask" else "" + r.count + " asks",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    listOfNotNull(
                        r.releaseDate?.takeIf { it.isNotBlank() }?.let { "expected " + it },
                        // The book keeps seconds; this panel's clock speaks milliseconds.
                        r.last?.let { "last asked " + ts(it * 1000) },
                    ).joinToString(" · ").ifBlank { r.subjectId },
                    color = MhTextDim, fontSize = 11.sp,
                )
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

@Composable
private fun SecurityTab(bottomInset: Dp) {
    var data by remember { mutableStateOf<SecurityView?>(null) }
    LaunchedEffect(Unit) { data = AdminApi.security() }
    val d = data ?: run { Loading(); return }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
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
