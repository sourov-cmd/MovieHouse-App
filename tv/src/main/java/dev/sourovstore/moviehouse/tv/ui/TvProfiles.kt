package dev.sourovstore.moviehouse.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.MhProfile
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.ProfileKind
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.Settings

/**
 * PROFILES ON TV (next-update queue: TV parity for the profile system)
 * =====================================================================
 * The phone's profiles (owner, 2026-12-10 — Main, Kids, Guest, Private,
 * customs capped at five) in the television shape: Settings > Profiles,
 * one focusable row per profile, OK enters it. The store is the shared
 * :core [ProfileStore], so the rules are the phone's rules exactly —
 * defaults never delete, a locked profile and Private ask for their PIN
 * (the TV's own D-pad [PinPad]), Private activates with its first PIN,
 * leaving Guest wipes its list and history, and Kids forces Family Mode
 * on through [Settings.familyModeEffective] without touching the switch.
 *
 * Data separation is the core scope keys: Main keeps today's exact keys
 * and the account mirror (list/history sync — the core sync already
 * refuses every other profile), so a TV that never opens this pane runs
 * exactly as the released one. Other profiles keep their list, history
 * and language/subtitle preferences on this TV only; the account server
 * does not know profiles yet, on either app.
 *
 * Deliberately not here yet: creating/renaming/deleting a custom profile
 * and setting its PIN or daily limit (they need the TV keyboard and the
 * account-password gate the phone uses), and a "Who's watching?" door at
 * startup — entering a profile is a Settings choice for now, so the
 * released startup flow is unchanged.
 */
@Composable
fun TvProfilesPane(onEntered: (MhProfile) -> Unit) {
    var pinFor by remember { mutableStateOf<MhProfile?>(null) }
    var activatingPrivate by remember { mutableStateOf(false) }

    fun enter(profile: MhProfile) {
        // Leaving Guest wipes its activity first (it cleans up after
        // itself) — the phone's enterProfile rule, minus downloads,
        // which the TV does not have.
        val leaving = ProfileStore.active
        if (leaving != null && leaving.kind == ProfileKind.GUEST && profile.kind != ProfileKind.GUEST) {
            val scope = ProfileStore.scopeKey(leaving)
            MyList.wipeProfile(scope)
            Settings.wipeProfileHistory(scope)
        }
        ProfileStore.enter(profile.id)
        MyList.reload()
        Settings.loadProfilePrefs()
        onEntered(profile)
    }

    fun tap(profile: MhProfile) {
        when {
            profile.id == ProfileStore.active?.id -> Unit
            profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated ->
                activatingPrivate = true
            ProfileStore.needsPin(profile) -> pinFor = profile
            else -> enter(profile)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().focusRestorer().focusGroup(),
            contentPadding = PaddingValues(start = 44.dp, top = 44.dp, end = 56.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "profiles-head") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Who's watching?", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Each profile keeps its own list, history and preferences on this TV. " +
                            "Main also keeps the account list and history you share with your phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.widthIn(max = 620.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                }
            }
            items(ProfileStore.profiles, key = { it.id }) { profile ->
                ProfileRow(profile, active = profile.id == ProfileStore.active?.id) { tap(profile) }
            }
        }

        pinFor?.let { profile ->
            PinPad(
                title = "Enter PIN for ${profile.name}",
                subtitle = "This profile opens only with its PIN.",
                onDone = { pin ->
                    if (!ProfileStore.verifyPin(profile.id, pin)) "Wrong PIN."
                    else { pinFor = null; enter(profile); null }
                },
                onCancel = { pinFor = null },
            )
            BackHandler { pinFor = null }
        }
        if (activatingPrivate) {
            PinPad(
                title = "Create a PIN for Private",
                subtitle = "Private opens only with this PIN. Remember it — it protects this profile.",
                onDone = { pin ->
                    if (!ProfileStore.activatePrivate(pin)) "That PIN could not be set. Try again."
                    else {
                        activatingPrivate = false
                        ProfileStore.byId(ProfileStore.PRIVATE_ID)?.let { enter(it) }
                        null
                    }
                },
                onCancel = { activatingPrivate = false },
            )
            BackHandler { activatingPrivate = false }
        }
    }
}

@Composable
private fun ProfileRow(profile: MhProfile, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (active) Color(0x1AFFFFFF) else Mh.Card,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).background(Color(profile.colourArgb), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    profile.name.take(1).uppercase().ifBlank { "M" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleLarge)
                Text(profileLine(profile, active), style = MaterialTheme.typography.bodyMedium)
            }
            when {
                active -> Icon(TvIcons.Tick, contentDescription = "Active profile", modifier = Modifier.size(24.dp))
                ProfileStore.needsPin(profile) ->
                    Icon(TvIcons.Lock, contentDescription = "PIN locked", modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** The one honest line under a profile's name: what entering it means. */
private fun profileLine(profile: MhProfile, active: Boolean): String = when {
    active -> "Watching now"
    profile.kind == ProfileKind.MAIN -> "Your account list and history, shared with your phone"
    profile.kind == ProfileKind.KIDS -> "Family Mode stays on; 18+ titles stay hidden"
    profile.kind == ProfileKind.GUEST -> "Leaving Guest clears its list and history"
    profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated ->
        "Set a PIN to activate this profile"
    profile.kind == ProfileKind.PRIVATE -> "Opens only with its PIN"
    profile.locked -> "Opens only with its PIN"
    else -> "Its own list, history and preferences on this TV"
}
