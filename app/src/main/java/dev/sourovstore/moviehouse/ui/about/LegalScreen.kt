package dev.sourovstore.moviehouse.ui.about

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.SiteDocs
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * Privacy Policy / Terms of Use / Copyright, read inside the app (owner, 2026-10-03).
 * The words are the site's own, fetched and laid out in the app's type — see SiteDocs.
 */
@Composable
fun LegalScreen(page: SiteDocs.Page, topInset: Dp, bottomInset: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    var blocks by remember(page) { mutableStateOf<List<SiteDocs.Block>?>(null) }
    var failed by remember(page) { mutableStateOf(false) }
    var attempt by remember(page) { mutableIntStateOf(0) }

    LaunchedEffect(page, attempt) {
        failed = false
        val b = SiteDocs.load(page)
        if (b == null) failed = true else blocks = b
    }

    Column(Modifier.fillMaxSize().background(MhBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            Text(page.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        val list = blocks
        when {
            list != null -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = bottomInset + 40.dp),
            ) {
                // The bar above already carries the page title; the page's own h1 would repeat it.
                items(list.filter { it.kind != SiteDocs.Kind.TITLE }) { b -> LegalBlock(b) }
                item {
                    Spacer(Modifier.height(28.dp))
                    Text(
                        "Also at " + page.url.removePrefix("https://"),
                        color = MhTextDim, fontSize = 12.sp,
                        modifier = Modifier.clickable { openUrl(context, page.url) },
                    )
                }
            }
            failed -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Couldn't load this page.\nCheck your connection and try again.",
                        color = MhTextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Try again", filled = true) { attempt += 1 }
                        Pill("Open in browser") { openUrl(context, page.url) }
                    }
                }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun LegalBlock(b: SiteDocs.Block) {
    when (b.kind) {
        SiteDocs.Kind.TITLE -> Text(
            b.text, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        SiteDocs.Kind.NOTE -> Text(b.text, color = MhTextDim, fontSize = 12.sp, modifier = Modifier.padding(bottom = 14.dp))
        SiteDocs.Kind.H2 -> Text(
            b.text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp,
            modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
        )
        SiteDocs.Kind.H3 -> Text(
            b.text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
        )
        SiteDocs.Kind.P -> Text(
            b.text, color = Color(0xFFD2D2D6), fontSize = 14.sp, lineHeight = 21.sp,
            modifier = Modifier.padding(vertical = 5.dp),
        )
        SiteDocs.Kind.LI -> Row(Modifier.padding(start = 6.dp, top = 3.dp, bottom = 3.dp)) {
            Text("•", color = MhRed, fontSize = 14.sp, lineHeight = 21.sp)
            Spacer(Modifier.width(10.dp))
            Text(b.text, color = Color(0xFFD2D2D6), fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
internal fun Pill(label: String, filled: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (filled) MhRed else Color(0xFF2E2F36))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

internal fun openUrl(context: android.content.Context, url: String) {
    val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
    if (context !is android.app.Activity) i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(i) }
}
