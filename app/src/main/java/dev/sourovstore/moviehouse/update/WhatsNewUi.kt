package dev.sourovstore.moviehouse.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * "কী কী নতুন" পাতার চেহারা — আপডেটের পর্দা আর সেটিংসের পাতা, দুই জায়গাতেই একই অংশ।
 * =============================================================================
 * প্রতিটি বদলের সাথে তার আসল স্ক্রিনশট, তারপর এক লাইনে কী হলো। শেষে সাপোর্ট:
 * Telegram ও Facebook — ইউজার এক চাপে সেখানে পৌঁছে যায়।
 *
 * ছবি আঁকার কাজটা [imageContent] দিয়ে বাইরে থেকে দেওয়া যায়, তাই স্ক্রিনশট-টেস্ট
 * নেটওয়ার্ক ছাড়াই পুরো পাতাটা এঁকে দেখতে পারে (আসল অ্যাপে ওটা Coil)।
 */
internal typealias ShotContent = @Composable (url: String, modifier: Modifier) -> Unit

internal val defaultShotContent: ShotContent = { url, modifier ->
    AsyncImage(
        model = url,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.FillWidth,
    )
}

/** এক লাইনের বদল + তার ছবি। */
@Composable
internal fun WhatsNewCard(
    item: WhatsNewItem,
    shotUrl: String?,
    imageContent: ShotContent = defaultShotContent,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MhCard),
    ) {
        if (!shotUrl.isNullOrBlank()) {
            imageContent(
                shotUrl,
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2.1667f)          // 1560×720, ফোনের পর্দার মাপ
                    .background(MhBg),
            )
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(item.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (item.body.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(item.body, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

/**
 * পুরো তালিকা। রিলিজের তথ্য না পাওয়া গেলে সার্ভারের `notes` লেখাটাই দেখানো হয় —
 * পাতা কখনো ফাঁকা থাকে না।
 */
@Composable
internal fun WhatsNewList(
    doc: WhatsNewDoc?,
    release: WhatsNewRelease?,
    notesFallback: String,
    imageContent: ShotContent = defaultShotContent,
) {
    // The server's note, when that is all there is, may itself be a release written as JSON
    // (owner's screenshot, 2026-09-30: the page printed `{"versionCode": 26, …}` as prose).
    // Such a note is read as the cards it describes; a note that is JSON and cannot be read
    // is never shown as text — see notesAsRelease / notesAsText.
    val items = visibleHighlights(release).ifEmpty { visibleHighlights(notesAsRelease(notesFallback)) }
    if (items.isEmpty()) {
        val text = notesAsText(notesFallback)
        if (text.isNotBlank()) {
            Text(text, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 19.sp)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // প্রতিটি পয়েন্টের ছবি তার নিজের এন্ট্রি থেকেই আসে, ক্রম গুনে নয় — তাই
        // যে পয়েন্টের ছবি নেই তার কার্ডে অন্য কারো ছবি বসতে পারে না।
        items.forEach { item -> WhatsNewCard(item, shotUrlFor(doc, item), imageContent) }
    }
}

/** Telegram ও Facebook — সাপোর্টের দুই দরজা। */
@Composable
internal fun SupportRow(telegram: String, facebook: String) {
    val ctx = LocalContext.current
    fun open(url: String) {
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Text("Need help?", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(
            "Message us and we answer — the same team that builds MovieHouse.",
            color = MhTextDim, fontSize = 11.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SupportChip("Telegram", Modifier.weight(1f)) { open(telegram) }
            SupportChip("Facebook", Modifier.weight(1f)) { open(facebook) }
        }
    }
}

@Composable
private fun SupportChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MhCard)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * সেটিংস থেকে খোলা "What's new" পাতা।
 * আপডেট না থাকলেও ইউজার এখান থেকেই সাপোর্টে পৌঁছাতে পারে — সেটাই আসল কারণ।
 */
@Composable
internal fun WhatsNewScreen(topInset: Dp, bottomInset: Dp, onBack: () -> Unit) {
    LaunchedEffect(Unit) { WhatsNew.load() }
    val doc = WhatsNew.doc
    val release = pickRelease(doc, Updater.currentVersion)
    WhatsNewPage(
        topInset = topInset,
        bottomInset = bottomInset,
        heading = "What's new",
        versionLine = "MovieHouse " + dev.sourovstore.moviehouse.BuildConfig.VERSION_NAME,
        doc = doc,
        release = release,
        notesFallback = Updater.latest?.notes.orEmpty(),
        onBack = onBack,
    )
}

@Composable
internal fun WhatsNewPage(
    topInset: Dp,
    bottomInset: Dp,
    heading: String,
    versionLine: String,
    doc: WhatsNewDoc?,
    release: WhatsNewRelease?,
    notesFallback: String,
    onBack: (() -> Unit)?,
    imageContent: ShotContent = defaultShotContent,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = topInset + 18.dp, bottom = bottomInset + 24.dp),
    ) {
        if (onBack != null) {
            Text(
                "Back", color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.clickable { onBack() },
            )
            Spacer(Modifier.height(14.dp))
        }
        MhLogo(height = 26.dp)
        Spacer(Modifier.height(16.dp))
        Text(heading, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(versionLine, color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(16.dp))
        WhatsNewList(doc, release, notesFallback, imageContent)
        Spacer(Modifier.height(22.dp))
        SupportRow(WhatsNew.telegram(), WhatsNew.facebook())
    }
}
