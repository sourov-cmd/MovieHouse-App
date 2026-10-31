package dev.sourovstore.moviehouse.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * ADMIN: MAIL AND SOURCES (owner, 2026-10-31)
 * =============================================================================
 * *"এডমিন প্যানেলটাও ফুললি ব্যাবহার করেও দেখবেন … লাইভ মানে রিয়েলটাইম যা হয় তা সব এখানে
 * পার্ফেক্টভাবে দেখায় কি না … বড় বড় প্লাটফর্মের মতো সম্পূর্ণ মনিটরিং"*.
 *
 *  - Mail: every Brevo account (slot), what it has left right now, WHEN it refills (Brevo refills
 *    each account at its own hour; the server learns that hour from what it sees), which slots can
 *    still send, the next refill as a countdown, and adding / replacing / removing an account
 *    without opening Cloudflare (slots 2-10; a slot whose key lives in Cloudflare says so).
 *  - Sources: the Library (cinefreak + movielinkbd) as it really is — playable, hidden, dead links,
 *    adult, what arrived in the last 24 h and when the newest title came in, with a plain warning
 *    when a source has gone quiet. Read from the Library's own public /health?detail=1 (cached
 *    there for 5 minutes, so opening this page costs nothing).
 */

@Serializable data class MailAccount(
    val slot: Int = 0, val from: String = "", val key: String = "", val creditsLeft: Int? = null,
    val off: Boolean = false, val refillUtc: String? = null,
)
@Serializable data class MailAlert(val level: String = "ok", val message: String = "")
@Serializable data class MailStatus(
    val ok: Boolean = false, val error: String? = null, val message: String? = null, val warning: String? = null,
    val mode: Int = 0, val off: List<Int> = emptyList(), val accounts: List<MailAccount> = emptyList(),
    val totalLeft: Int = 0, val reserve: Int = 0, val usableSlots: List<Int> = emptyList(),
    val nextRefillInMs: Long? = null, val alert: MailAlert = MailAlert(),
)
@Serializable data class LibSource(
    val name: String = "", val titles: Int = 0, val playable: Int = 0, val hidden: Int = 0, val dead: Int = 0,
    val adult: Int = 0, val newestAt: Long = 0, val touchedAt: Long = 0, val new24h: Int = 0, val updated24h: Int = 0,
)
@Serializable data class LibHost(val host: String = "", val files: Int = 0)
@Serializable data class LibHealth(
    val ok: Boolean = false, val build: String = "", val updatedAt: Long = 0,
    val sources: List<LibSource> = emptyList(), val hosts: List<LibHost> = emptyList(), val at: Long = 0,
)

object AdminSystem {
    const val LIB_HEALTH = "https://lib.sourovstore.dev/health?detail=1"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = okhttp3.OkHttpClient.Builder()
        .connectTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    suspend fun libHealth(): LibHealth? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(okhttp3.Request.Builder().url(LIB_HEALTH).build()).execute().use { r ->
                json.decodeFromString<LibHealth>(r.body?.string() ?: "{}")
            }
        }.getOrNull()
    }

    /** "00:28" UTC → the same moment on this phone's clock ("06:28" in Dhaka). */
    fun refillLocal(utc: String?, offsetMin: Int): String? {
        val m = Regex("""^(\d{1,2}):(\d{2})$""").find(utc?.trim().orEmpty()) ?: return null
        val total = ((m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() + offsetMin) % 1440 + 1440) % 1440
        return "%02d:%02d".format(java.util.Locale.ROOT, total / 60, total % 60)
    }

    /** "5h 12m", "48m", "now". */
    fun inText(ms: Long?): String {
        if (ms == null || ms <= 0) return "now"
        val min = ms / 60_000
        return if (min >= 60) "${min / 60}h ${min % 60}m" else "${min.coerceAtLeast(1)}m"
    }

    /** "3 days ago" style for unix seconds. */
    fun agoSec(sec: Long, nowSec: Long = System.currentTimeMillis() / 1000): String {
        if (sec <= 0) return "never"
        val d = (nowSec - sec).coerceAtLeast(0)
        return when {
            d < 3600 -> "${d / 60}m ago"
            d < 86400 -> "${d / 3600}h ago"
            else -> "${d / 86400}d ago"
        }
    }

    /** A source with no new title for this long is called out on the page. */
    fun quiet(src: LibSource, nowSec: Long = System.currentTimeMillis() / 1000): Boolean =
        src.newestAt > 0 && nowSec - src.newestAt > 3 * 86400

    fun sourceLabel(name: String) = when (name) {
        "cinefreak" -> "cinefreak"
        "movielinkbd" -> "movielinkbd"
        else -> name
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp)).background(MhCard).padding(12.dp),
        content = content,
    )
}

@Composable
private fun Tag(label: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(label, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TextAction(label: String, color: Color = MhRed, onClick: () -> Unit) {
    Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClick() }.padding(6.dp))
}

/* -------------------------------------------------------------------- mail */

@Composable
internal fun MailTab(bottomInset: Dp) {
    var st by remember { mutableStateOf<MailStatus?>(null) }
    var failed by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var seq by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var slot by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("") }
    val offsetMin = remember { java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000 }
    LaunchedEffect(seq) {
        while (true) {
            val r = AdminApi.mail()
            if (r != null) { st = r; failed = false } else if (st == null) failed = true
            delay(60_000)
        }
    }
    if (failed && st == null) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Could not load. Check the connection.", color = MhTextSecondary, fontSize = 13.sp)
            TextAction("Try again") { failed = false; seq++ }
        }
        return
    }
    val s = st ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading…", color = MhTextDim, fontSize = 13.sp) }
        return
    }
    fun apply(r: MailStatus?) {
        busy = false
        when {
            r == null -> note = "Could not reach the server."
            !r.ok -> note = r.message ?: r.error ?: "Refused."
            else -> { st = r; note = r.warning ?: "Saved." }
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            if (s.alert.level != "ok" && s.alert.message.isNotBlank()) {
                val c = if (s.alert.level == "down") MhRed else Color(0xFFFFB020)
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.16f)).padding(12.dp)) {
                    Text(s.alert.message, color = c, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${s.totalLeft}", "sends left now", accent = if (s.usableSlots.isEmpty()) MhRed else MhGreen, modifier = Modifier.weight(1f))
                StatTile("${s.usableSlots.size} of ${s.accounts.size}", "accounts can send", modifier = Modifier.weight(1f))
                StatTile(AdminSystem.inText(s.nextRefillInMs), "next refill", accent = MhBlue, modifier = Modifier.weight(1f))
            }
            Text(
                "Each Brevo account refills 300 sends a day at its own hour; the times below are learned from what the server sees " +
                    "and shown on this phone's clock. When an account runs out the next one sends. The last ${s.reserve} of each account are kept back.",
                color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        items(s.accounts, key = { it.slot }) { a ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Account ${a.slot}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    when {
                        a.off -> Tag("OFF", MhTextDim)
                        a.slot in s.usableSlots -> Tag("SENDING", MhGreen)
                        else -> Tag("EMPTY", MhRed)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(a.creditsLeft?.toString() ?: "?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(" left", color = MhTextDim, fontSize = 11.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text("${a.from}  ·  key ${a.key}", color = MhTextSecondary, fontSize = 11.sp, maxLines = 1)
                val local = AdminSystem.refillLocal(a.refillUtc, offsetMin)
                Text(
                    if (local != null) "Refills every day at about $local" else "Refill time not learned yet (it is learned at the next refill)",
                    color = MhTextDim, fontSize = 11.sp,
                )
                Row {
                    TextAction(if (a.off) "Turn on" else "Turn off", MhTextSecondary) {
                        if (busy) return@TextAction
                        busy = true
                        val next = if (a.off) s.off - a.slot else s.off + a.slot
                        scope.launch { apply(AdminApi.mailOff(next)) }
                    }
                    if (a.slot >= 2) TextAction("Remove") {
                        if (busy) return@TextAction
                        busy = true
                        scope.launch { apply(AdminApi.mailAccount(a.slot, null, null, remove = true)) }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text("Add or replace an account", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "Slot 2-10. Paste the Brevo API key (xkeysib-…) and a sender address whose domain is authenticated in that Brevo account. " +
                    "The key is checked with Brevo before it is saved, and stored encrypted.",
                color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp, modifier = Modifier.padding(vertical = 6.dp),
            )
            MhField(slot, { slot = it.filter { c -> c.isDigit() }.take(2) }, "Slot (2-10)", androidx.compose.ui.text.input.KeyboardType.Number)
            Spacer(Modifier.height(6.dp))
            MhField(key, { key = it.trim() }, "Brevo API key")
            Spacer(Modifier.height(6.dp))
            MhField(from, { from = it.trim() }, "Sender e-mail")
            Spacer(Modifier.height(10.dp))
            MhButton(if (busy) "Saving…" else "Save account", enabled = !busy && slot.isNotBlank() && key.length >= 20 && from.contains('@')) {
                busy = true
                scope.launch {
                    val r = AdminApi.mailAccount(slot.toIntOrNull() ?: 0, key, from, remove = false)
                    apply(r)
                    if (r?.ok == true) { key = ""; slot = ""; from = "" }
                }
            }
            note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(bottomInset + 40.dp))
        }
    }
}

/* ----------------------------------------------------------------- sources */

@Composable
internal fun SourcesTab(bottomInset: Dp) {
    var h by remember { mutableStateOf<LibHealth?>(null) }
    var failed by remember { mutableStateOf(false) }
    var seq by remember { mutableIntStateOf(0) }
    LaunchedEffect(seq) {
        while (true) {
            val r = AdminSystem.libHealth()
            if (r != null && r.ok) { h = r; failed = false } else if (h == null) failed = true
            delay(5 * 60_000L)
        }
    }
    if (failed && h == null) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Could not reach the Library.", color = MhTextSecondary, fontSize = 13.sp)
            TextAction("Try again") { failed = false; seq++ }
        }
        return
    }
    val x = h ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading…", color = MhTextDim, fontSize = 13.sp) }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${x.sources.sumOf { it.playable }}", "playable titles", accent = MhGreen, modifier = Modifier.weight(1f))
                StatTile("${x.sources.sumOf { it.new24h }}", "new in 24 h", modifier = Modifier.weight(1f))
                StatTile(AdminSystem.agoSec(x.updatedAt), "last update", accent = MhBlue, modifier = Modifier.weight(1f))
            }
            Text(
                "The Library is filled by two crawlers on GitHub every hour. MovieBox titles are not counted here: they are read live from MovieBox.",
                color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        items(x.sources, key = { it.name }) { s ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(AdminSystem.sourceLabel(s.name), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    if (AdminSystem.quiet(s)) Tag("NO NEW TITLES", Color(0xFFFFB020)) else Tag("OK", MhGreen)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("${s.playable}", "playable", accent = MhGreen, modifier = Modifier.weight(1f))
                    StatTile("${s.dead}", "dead links", accent = if (s.dead > 0) MhRed else Color.White, modifier = Modifier.weight(1f))
                    StatTile("${s.hidden}", "hidden", modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "${s.titles} titles · ${s.adult} adult (18+ only) · ${s.new24h} new and ${s.updated24h} updated in 24 h",
                    color = MhTextSecondary, fontSize = 11.5.sp,
                )
                Text(
                    "Newest title added ${AdminSystem.agoSec(s.newestAt)} · last change ${AdminSystem.agoSec(s.touchedAt)}",
                    color = MhTextDim, fontSize = 11.sp,
                )
                if (s.hidden > 0) Text(
                    "Hidden = files only on Google Drive, which phones cannot play reliably; they come back if the site re-uploads them.",
                    color = MhTextDim, fontSize = 10.5.sp, lineHeight = 15.sp,
                )
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            Text("Files by host", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            for (f in x.hosts) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(f.host, color = if (f.host == "dead" || f.host == "gone") MhRed else MhTextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${f.files}", color = Color.White, fontSize = 12.sp)
                }
            }
            Text("Library build ${x.build}", color = MhTextDim, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(bottomInset + 40.dp))
        }
    }
}
