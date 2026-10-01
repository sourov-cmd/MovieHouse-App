package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MyList

private const val SCREEN = "mylist"

/** The account's own list — the same list as on the phone (MyList syncs through /v1/list). */
@Composable
fun MyListScreen(onOpen: (Card) -> Unit) {
    LaunchedEffect(Unit) { runCatching { MyList.sync() } }
    val items = MyList.items
    if (items.isEmpty()) {
        CenterMessage("Your list is empty. Add films and series with \u201cMy List\u201d on their page.")
        return
    }
    PosterGrid(
        items, SCREEN,
        header = {
            Column(Modifier.padding(top = 36.dp)) {
                Text("My List", style = MaterialTheme.typography.headlineMedium)
                Text("${items.size} title${if (items.size == 1) "" else "s"} \u00b7 the same list as on your phone", style = MaterialTheme.typography.bodyMedium)
            }
        },
        onClick = onOpen,
    )
    LaunchedEffect(Unit) { FocusMemory.arm(SCREEN) }
}
