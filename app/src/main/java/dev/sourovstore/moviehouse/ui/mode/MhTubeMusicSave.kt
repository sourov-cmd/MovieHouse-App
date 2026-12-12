package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeSavedCollection
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — MUSIC SAVE (owner, 2026-12-12 — save/liked songs +
 * collection saving)
 * =============================================================================
 * The shared pieces of collection saving, on [TubeMusicSaveStore]:
 * [TubeSaveCollectionButton] stands on an album's or a playlist's own
 * page and toggles the save; [TubeSavedCollectionRow] is how a saved
 * album/playlist stands in the Music tab's and the Library tab's
 * lists, a tap reopening its page. Both read the store's Compose
 * state, so saving on the page shows in the lists at once. The save
 * is this phone's only — MH Tube signs into no YouTube account, so
 * nothing is saved on YouTube's side and the button never says it is.
 */

/** "Save album" / "Saved" — the toggle on a collection's own page. */
@Composable
internal fun TubeSaveCollectionButton(
    kind: TubeSavedCollectionKind,
    id: String,
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
) {
    val saved = TubeMusicSaveStore.isSaved(kind, id)
    val noun = if (kind == TubeSavedCollectionKind.ALBUM) "album" else "playlist"
    Text(
        text = if (saved) "Saved" else "Save $noun",
        color = if (saved) MhTubeAccent else MhTextSecondary,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clickable {
                TubeMusicSaveStore.toggleCollection(kind, id, title, subtitle, thumbnailUrl)
            }
            .padding(vertical = 8.dp),
    )
}

/** One saved album/playlist: square poster, title, kind + subtitle — a tap opens it. */
@Composable
internal fun TubeSavedCollectionRow(
    collection: TubeSavedCollection,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MhCard),
        ) {
            if (!collection.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = collection.thumbnailUrl,
                    contentDescription = collection.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = collection.title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val kind = if (collection.kind == TubeSavedCollectionKind.ALBUM) {
                "Album"
            } else {
                "Playlist"
            }
            Text(
                text = listOfNotNull(
                    kind,
                    collection.subtitle.takeIf { it.isNotBlank() },
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
