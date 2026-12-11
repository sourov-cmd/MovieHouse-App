package dev.sourovstore.moviehouse.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.ui.mode.MhTubeAccent
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme

/**
 * MH TUBE — PLAYLIST WIDGET, THE CHOICE SCREEN
 * =============================================================================
 * Placing the playlist widget asks which of the viewer's own local lists
 * it stands for (Flow's playlist widget is configured the same way, in
 * our own code): one list by name, or "always the newest list", which
 * follows whatever list was made last. Each widget keeps its own choice
 * ([TubeWidgets.savePlaylistChoice]), so two widgets can stand for two
 * lists. Backing out places nothing — the result stays cancelled until
 * a choice is tapped, as the widget contract asks.
 */
class MhTubePlaylistWidgetConfigActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Cancelled until a choice is made: backing out places no widget.
        setResult(Activity.RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        TubePlaylistStore.init(applicationContext)
        val current = TubeWidgets.playlistChoice(this, widgetId)
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                PlaylistChoiceScreen(
                    currentChoice = current,
                    onPick = { playlistId -> pick(playlistId) },
                )
            }
        }
    }

    private fun pick(playlistId: String?) {
        TubeWidgets.savePlaylistChoice(this, widgetId, playlistId)
        AppWidgetManager.getInstance(this)
            .updateAppWidget(widgetId, TubeWidgets.buildPlaylist(this, widgetId))
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
        )
        finish()
    }
}

@Composable
private fun PlaylistChoiceScreen(
    currentChoice: String?,
    onPick: (playlistId: String?) -> Unit,
) {
    val lists = TubePlaylistStore.playlists
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = "MH Tube playlist widget",
            color = MhTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Choose the playlist this widget shows. " +
                "You can place more widgets for other playlists.",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(18.dp))
        ChoiceRow(
            title = "Always the newest playlist",
            sub = "Follows the playlist you made most recently",
            chosen = currentChoice.isNullOrBlank(),
            onClick = { onPick(null) },
        )
        if (lists.isEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "You have no playlists yet. Save a video from its " +
                    "watch page, or make a playlist in your Library — " +
                    "the newest one will stand in this widget.",
                color = MhTextSecondary,
                fontSize = 14.sp,
            )
        }
        for (list in lists) {
            Spacer(Modifier.height(10.dp))
            val count = TubePlaylistStore.videoCount(list.playlistId)
            ChoiceRow(
                title = list.name,
                sub = if (count == 1) "1 video" else "$count videos",
                chosen = currentChoice == list.playlistId,
                onClick = { onPick(list.playlistId) },
            )
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    sub: String,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MhCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = sub, color = MhTextSecondary, fontSize = 13.sp)
        }
        if (chosen) {
            Text(
                text = "Chosen",
                color = MhTubeAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
