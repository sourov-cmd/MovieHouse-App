package dev.sourovstore.moviehouse.tv

import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.tv.material3.Text
import androidx.tv.material3.MaterialTheme
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.security.Guard
import dev.sourovstore.moviehouse.tv.player.PlayerScreen
import dev.sourovstore.moviehouse.tv.ui.AccountScreen
import dev.sourovstore.moviehouse.tv.ui.CenterMessage
import dev.sourovstore.moviehouse.tv.ui.DetailScreen
import dev.sourovstore.moviehouse.tv.ui.FocusMemory
import dev.sourovstore.moviehouse.tv.ui.HomeScreen
import dev.sourovstore.moviehouse.tv.ui.LoginScreen
import dev.sourovstore.moviehouse.tv.ui.Mh
import dev.sourovstore.moviehouse.tv.ui.MhButton
import dev.sourovstore.moviehouse.tv.ui.MhTvTheme
import dev.sourovstore.moviehouse.tv.ui.MyListScreen
import dev.sourovstore.moviehouse.tv.ui.PlayRequest
import dev.sourovstore.moviehouse.tv.ui.Route
import dev.sourovstore.moviehouse.tv.ui.SearchScreen
import dev.sourovstore.moviehouse.tv.ui.SideNav
import kotlinx.coroutines.launch

class TvActivity : ComponentActivity() {

    private var lastRepeatAt = 0L

    /**
     * HOLDING THE D-PAD MUST NEVER FLOOD THE APP (owner, 2026-10-01: "দ্রুত D-Pad দিয়ে স্ক্রোল
     * করলে অ্যাপ ক্রাস করবে না তো")
     * -------------------------------------------------------------------------------------
     * A held key on many remotes repeats 20–30 times a second, and a cheap box cannot lay out
     * and draw a new row of posters that fast; the events queue up, the UI falls behind, and
     * the system eventually calls it not responding. Auto-repeated arrow presses are therefore
     * let through at most every 70 ms (~14 moves a second — still very fast scrolling). The
     * first press of a key is never touched, so a normal press always moves exactly once.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount > 0 && isArrow(event.keyCode)) {
            val now = SystemClock.uptimeMillis()
            if (now - lastRepeatAt < REPEAT_GAP_MS) return true
            lastRepeatAt = now
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isArrow(code: Int) = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN ||
        code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Startup work off the first frame: who is signed in, the list and history from the account.
        lifecycleScope.launch {
            runCatching { Account.refresh() }
            runCatching { HistorySync.sync() }
            runCatching { MyList.sync() }
            runCatching { TvUpdater.check() }
        }
        setContent { MhTvTheme { App() } }
    }

    @Composable
    private fun App() {
        // Root, modified: blocked. A rooted box is NOT blocked on TV (unlike the phone): a large
        // share of Android TV boxes are shipped rooted / test-keys by their makers, and blocking
        // them would block ordinary viewers who did nothing.
        val guard = remember { Guard.check(applicationContext, BuildConfig.CERT_SHA256.ifBlank { null }) }
        if (guard.repackaged || guard.hooked) {
            Box(Modifier.fillMaxSize().background(Mh.Bg), contentAlignment = Alignment.Center) {
                Text(guard.reason, style = MaterialTheme.typography.titleMedium)
            }
            return
        }
        if (TvUpdater.mustUpdate()) {
            CenterMessage("A new version of MovieHouse TV is required.") {
                MhButton("Update now", primary = true) { lifecycleScope.launch { TvUpdater.downloadAndInstall(this@TvActivity) } }
            }
            return
        }
        val stack = remember {
            mutableStateListOf<Route>(if (Account.signedIn) Route.Main(Route.Section.HOME) else Route.Login)
        }
        LaunchedEffect(Account.signedIn) {
            if (!Account.signedIn && stack.lastOrNull() != Route.Login) { stack.clear(); stack.add(Route.Login) }
            // Just signed in on this TV: bring the account's history and list over at once, so
            // Continue watching shows what was watched on the phone.
            if (Account.signedIn) {
                runCatching { HistorySync.sync() }
                runCatching { MyList.sync() }
            }
        }
        fun push(r: Route) {
            // A title opened afresh starts at its top on Play, not on the card it was left
            // from last time (that memory is for coming BACK to it).
            if (r is Route.Detail) dev.sourovstore.moviehouse.tv.ui.FocusMemory.forget("detail:" + r.card.mbId.orEmpty())
            stack.add(r)
        }
        fun pop() {
            if (stack.size > 1) {
                stack.removeAt(stack.lastIndex)
                when (val top = stack.last()) {
                    is Route.Main -> FocusMemory.arm(if (top.section == Route.Section.MY_LIST) "mylist" else top.section.name.lowercase())
                    is Route.Detail -> FocusMemory.arm("detail:" + top.card.mbId.orEmpty())
                    else -> Unit
                }
            } else finish()
        }
        val top = stack.last()
        BackHandler(enabled = top !is Route.Player) {
            // Back on a top-level page other than Home goes to Home first, like every TV app.
            if (top is Route.Main && top.section != Route.Section.HOME && stack.size == 1) {
                stack[0] = Route.Main(Route.Section.HOME)
            } else pop()
        }
        val holder = rememberSaveableStateHolder()
        holder.SaveableStateProvider(key = routeKey(top)) {
            when (top) {
                Route.Login -> LoginScreen(onSignedIn = { stack.clear(); stack.add(Route.Main(Route.Section.HOME)) })
                is Route.Main -> Row(Modifier.fillMaxSize().background(Mh.Bg)) {
                    SideNav(top.section, onSelect = { s -> stack[stack.lastIndex] = Route.Main(s) })
                    Box(Modifier.weight(1f)) {
                        when (top.section) {
                            Route.Section.HOME -> HomeScreen(
                                onOpen = { push(Route.Detail(it)) },
                                onResume = { r ->
                                    push(Route.Detail(r.card, r.season, r.episode))
                                },
                            )
                            Route.Section.SEARCH -> SearchScreen(onOpen = { push(Route.Detail(it)) })
                            Route.Section.MY_LIST -> MyListScreen(onOpen = { push(Route.Detail(it)) })
                            Route.Section.ACCOUNT -> AccountScreen(onSignedOut = { stack.clear(); stack.add(Route.Login) })
                        }
                    }
                }
                is Route.Detail -> DetailScreen(
                    card = top.card, startSeason = top.startSeason, startEpisode = top.startEpisode,
                    onPlay = { push(Route.Player(it)) },
                    onOpen = { push(Route.Detail(it)) },
                )
                is Route.Player -> PlayerScreen(top.request, onExit = { pop() })
            }
        }
    }

    private fun routeKey(r: Route): String = when (r) {
        Route.Login -> "login"
        is Route.Main -> "main:" + r.section
        is Route.Detail -> "detail:" + r.card.mbId + ":" + r.card.id
        is Route.Player -> "player:" + r.request.card.mbId + ":" + r.request.season + ":" + r.request.episode
    }

    companion object { private const val REPEAT_GAP_MS = 70L }
}
