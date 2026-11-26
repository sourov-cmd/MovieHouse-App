package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.tv.BuildConfig
import dev.sourovstore.moviehouse.tv.TvUpdater
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * THE TV UPDATE PAGE (owner, 2026-11-26 — the phone's 1.2.70 update
 * screen, in its TV form): the same design the phone got — the eyebrow,
 * the illustration (the person before the TV this time, jumping until
 * the update starts, then turning its gear), the version in display
 * type, the installed/available table, what is new in Bangla and
 * English tabs (Bangla first — his words), and one big button that
 * FILLS with the download as it comes down.
 *
 * TV differences are the platform's own: the page fits the 1080p
 * screen without scrolling, every action is remote-focusable, and
 * focus follows the state (the button, then Cancel while downloading,
 * then Install). mandatory = true keeps the old rule (owner,
 * 2026-10-04): no Later, and Back does nothing — the callers own Back.
 * The machinery is [TvUpdater]'s; its check still only ever trusts a
 * TV answer, so this page can never offer the phone's APK.
 */
@Composable
fun UpdateOverlay(onLater: () -> Unit, mandatory: Boolean = false) {
    val ctx = LocalContext.current
    val rel = TvUpdater.latest ?: return
    val state = TvUpdater.state
    val busy = state == "downloading"
    val tabFr = remember { FocusRequester() }
    val actionFr = remember { FocusRequester() }
    // Focus follows the state — and on entry it lands on the Bangla
    // tab, not the button: the page is taller than a 1080p screen and
    // scrolls (like the phone's page), so focusing the button first
    // would scroll the illustration away before the viewer saw it.
    val notesRelease0 = remember(rel.notes) { notesAsRelease(rel.notes) }
    LaunchedEffect(state) {
        when (state) {
            "downloading", "ready" -> actionFr.focusSoon()
            else -> if (notesRelease0 != null) tabFr.focusSoon() else actionFr.focusSoon()
        }
    }

    // What is new, read from the release's own notes the way the phone
    // reads them: JSON notes carry the points (English + Bangla); plain
    // notes print as text; JSON is never shown raw.
    val notesRelease = notesRelease0
    var bnTab by remember { mutableStateOf(true) }
    val points = if (bnTab) visibleHighlightsBn(notesRelease) else visibleHighlights(notesRelease)
    val notesText = remember(rel.notes) { notesAsText(rel.notes) }
    val sizeMb = rel.sizeBytes / 1048576.0
    val pageScroll = rememberScrollState()

    Box(Modifier.fillMaxSize().background(Mh.Bg), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(920.dp)
                .verticalScroll(pageScroll),
        ) {
            Text(
                if (mandatory) "UPDATE REQUIRED" else "NEW UPDATE",
                color = Mh.Red, fontSize = 13.sp, fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(16.dp))
            UpdateIllustration(working = busy, tv = true)
            Spacer(Modifier.height(14.dp))
            Text(
                "Version ${rel.versionName} " + if (mandatory) "is required." else "is ready.",
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                lineHeight = 38.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (mandatory) {
                    "MovieHouse TV ${rel.versionName} is required to keep watching. " +
                        "The update installs from inside the app — it only takes a moment."
                } else {
                    "MovieHouse TV ${rel.versionName} is available. " +
                        "The update installs from inside the app — it only takes a moment."
                },
                color = Mh.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(16.dp))
            // Installed / available, the reference screen's own table.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Mh.Card)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Installed", color = Mh.TextDim, fontSize = 13.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text(BuildConfig.VERSION_NAME, color = Mh.TextSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Available", color = Mh.TextDim, fontSize = 13.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        rel.versionName + if (rel.sizeBytes > 0) " · ${"%.1f".format(sizeMb)} MB" else "",
                        color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            // What's new, in two languages — Bangla selected first.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("What's new", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (notesRelease != null) {
                    TvLangTab("বাংলা", bnTab, Modifier.focusRequester(tabFr)) { bnTab = true }
                    Spacer(Modifier.width(8.dp))
                    TvLangTab("English", !bnTab) { bnTab = false }
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                points.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    points.take(4).forEach { item ->
                        Column {
                            Text(item.title, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                            if (item.body.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(item.body, color = Mh.TextSecondary, fontSize = 13.5.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
                notesText.isNotBlank() -> Text(notesText, color = Mh.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                else -> Text(
                    "A new version with fixes and improvements.",
                    color = Mh.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
                )
            }
            Spacer(Modifier.height(24.dp))
            // The one big button, and what rides under it per state.
            when (state) {
                "downloading" -> {
                    TvFillButton(TvUpdater.progress, "Downloading · ${(TvUpdater.progress * 100).toInt()}%")
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (rel.sizeBytes > 0) {
                                "${"%.1f".format(sizeMb * TvUpdater.progress)} MB of ${"%.1f".format(sizeMb)} MB"
                            } else {
                                "${(TvUpdater.progress * 100).toInt()}%"
                            },
                            color = Mh.TextDim, fontSize = 12.5.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        MhButton("Cancel", modifier = Modifier.focusRequester(actionFr)) { TvUpdater.cancelDownload() }
                    }
                }
                "ready" -> {
                    Surface(
                        onClick = { TvUpdater.startInstall(ctx) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Color.White, contentColor = Color.Black,
                            focusedContainerColor = Mh.Red, focusedContentColor = Color.White,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                        modifier = Modifier.fillMaxWidth().height(56.dp).focusRequester(actionFr),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Install update", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (rel.sizeBytes > 0) "Downloaded · ${"%.1f".format(sizeMb)} MB" else "Downloaded",
                            color = Mh.TextDim, fontSize = 12.5.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        MhButton("Download again") { TvUpdater.startDownload(ctx) }
                    }
                }
                else -> {
                    Surface(
                        onClick = { TvUpdater.startDownload(ctx) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Mh.Red, contentColor = Color.White,
                            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                        modifier = Modifier.fillMaxWidth().height(56.dp).focusRequester(actionFr),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                if (TvUpdater.error != null) "Try again" else "Download update",
                                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (!mandatory) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            MhButton("Later") { onLater() }
                        }
                    }
                }
            }
            if (TvUpdater.error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    TvUpdater.error!!, color = Color(0xFFFF8A8A), fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "APK · DIRECT FROM SERVER",
                color = Mh.TextDim, fontSize = 11.sp, letterSpacing = 1.5.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
        }
    }
}

/** One language tab of the update page: a pill, red when it is the one
 *  showing, white under the remote's focus like every TV action. */
@Composable
private fun TvLangTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Mh.Red else Mh.Card, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.padding(horizontal = 15.dp, vertical = 7.dp)) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The downloading button: a dark red track the brand red fills as the
 *  file comes down, its label riding on top — the phone's own way of
 *  showing progress, no separate thin line. Display only; Cancel sits
 *  under it and holds the focus while the file comes down. */
@Composable
private fun TvFillButton(progress: Float, label: String) {
    Box(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF4A0F0D)),
    ) {
        Box(
            Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                .background(Mh.Red),
        )
        Text(
            label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

// ---------------------------------------------------------------------
// The release's notes, read the way the phone reads its own (the
// phone's WhatsNew.kt, kept in step by hand): JSON notes carry the
// points in English and Bangla; plain notes print as text; JSON is
// never shown raw.

@Serializable
private data class TvNotesItem(val title: String = "", val body: String = "")

@Serializable
private data class TvNotesRelease(
    val versionCode: Int = 0,
    val versionName: String = "",
    val highlights: List<TvNotesItem> = emptyList(),
    val highlightsBn: List<TvNotesItem> = emptyList(),
)

@Serializable
private data class TvNotesDoc(val releases: List<TvNotesRelease> = emptyList())

private val notesJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

private fun looksLikeJson(notes: String): Boolean {
    val t = notes.trim()
    return (t.startsWith("{") && t.endsWith("}")) || (t.startsWith("[") && t.endsWith("]"))
}

private fun notesAsRelease(notes: String): TvNotesRelease? {
    if (!looksLikeJson(notes)) return null
    val t = notes.trim()
    runCatching { notesJson.decodeFromString<TvNotesRelease>(t) }.getOrNull()
        ?.takeIf { it.highlights.isNotEmpty() }?.let { return it }
    return runCatching { notesJson.decodeFromString<TvNotesDoc>(t) }.getOrNull()
        ?.releases?.filter { it.highlights.isNotEmpty() }?.maxByOrNull { it.versionCode }
}

private fun notesAsText(notes: String): String = if (looksLikeJson(notes)) "" else notes.trim()

private fun visibleHighlights(release: TvNotesRelease?): List<TvNotesItem> =
    release?.highlights.orEmpty().filter { it.title.isNotBlank() }

/** The Bangla points, with the English ones as the fallback — the
 *  Bangla tab is never empty while the release itself has points. */
private fun visibleHighlightsBn(release: TvNotesRelease?): List<TvNotesItem> =
    release?.highlightsBn.orEmpty().filter { it.title.isNotBlank() }
        .ifEmpty { visibleHighlights(release) }
