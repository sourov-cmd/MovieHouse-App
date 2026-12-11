package dev.sourovstore.moviehouse.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.MhProfile
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.ProfileKind
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.launch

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
 * Managing profiles is here too, in the phone's shape: Manage turns the
 * rows into editors (name, brand-family colour, daily watch limit), Add
 * profile creates a custom one up to the same five-profile limit, only a
 * custom profile can be deleted (its list and history on this TV go with
 * it), and setting, changing or removing a PIN — or changing the daily
 * limit, a parental control — first proves the account password, so
 * nobody can lock the owner out of their own profile and a child cannot
 * raise their own limit. The limit itself is kept by TvActivity's
 * counting loop (TvDailyLimit.kt): minutes count only while a player
 * actually plays, and at the limit playback pauses behind the
 * "Time's up for today" screen. The name and the password are typed on
 * the TV keyboard, the same field the sign-in page uses.
 *
 * Data separation is the core scope keys: Main keeps today's exact keys
 * and the account mirror (list/history sync — the core sync already
 * refuses every other profile), so a TV that never opens this pane runs
 * exactly as the released one. Other profiles keep their list, history
 * and language/subtitle preferences on this TV only; the account server
 * does not know profiles yet, on either app.
 *
 * Deliberately not here yet: choosing an avatar icon (TV rows draw the
 * name's first letter), and a "Who's watching?" door at startup —
 * entering a profile is a Settings choice for now, so the released
 * startup flow is unchanged.
 */
@Composable
fun TvProfilesPane(onEntered: (MhProfile) -> Unit) {
    var manage by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MhProfile?>(null) }
    var pinFor by remember { mutableStateOf<MhProfile?>(null) }
    var setPinFor by remember { mutableStateOf<MhProfile?>(null) }
    var activatingPrivate by remember { mutableStateOf(false) }
    var passwordGate by remember { mutableStateOf<(() -> Unit)?>(null) }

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
            manage -> editing = profile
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (manage) "Manage profiles" else "Who's watching?",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f),
                        )
                        MhButton(if (manage) "Done" else "Manage") { manage = !manage }
                    }
                    Text(
                        if (manage) {
                            "Choose a profile to rename it, change its colour or its PIN. " +
                                "Only profiles you created can be deleted."
                        } else {
                            "Each profile keeps its own list, history and preferences on this TV. " +
                                "Main also keeps the account list and history you share with your phone."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.widthIn(max = 620.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                }
            }
            items(ProfileStore.profiles, key = { it.id }) { profile ->
                ProfileRow(
                    profile,
                    active = profile.id == ProfileStore.active?.id,
                    manage = manage,
                ) { tap(profile) }
            }
            if (ProfileStore.canCreateCustom()) {
                item(key = "profiles-add") {
                    AddProfileRow { creating = true }
                }
            } else {
                item(key = "profiles-full") {
                    Text(
                        "You have ${ProfileStore.MAX_CUSTOM} profiles of your own, the most there can be. " +
                            "Delete one in Manage to add another.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.widthIn(max = 620.dp),
                    )
                }
            }
        }

        if (creating) {
            ProfileEditorOverlay(
                existing = null,
                onDismiss = { creating = false },
                onSave = { name, colour, limit ->
                    // The editor already refused a blank name; a null here
                    // is the five-profile limit arriving under it.
                    val created = ProfileStore.createCustom(name, colour, "person")
                    if (created == null) {
                        "That profile could not be created. You may already have " +
                            "${ProfileStore.MAX_CUSTOM} profiles of your own."
                    } else {
                        if (limit > 0) ProfileStore.setDailyLimit(created.id, limit)
                        creating = false
                        null
                    }
                },
                onDelete = null,
                onSetPin = null,
                onRemovePin = null,
            )
            BackHandler { creating = false }
        }

        editing?.let { profile ->
            ProfileEditorOverlay(
                existing = profile,
                onDismiss = { editing = null },
                onSave = { name, colour, limit ->
                    if (limit != profile.dailyLimitMinutes) {
                        // The limit is a parental control: changing it
                        // proves the account password first, like a PIN
                        // change (the phone's gate exactly), so the child
                        // cannot raise their own limit. The editor stays
                        // open behind the gate; a wrong password changes
                        // nothing.
                        passwordGate = {
                            ProfileStore.update(profile.id, name, colour, null)
                            ProfileStore.setDailyLimit(profile.id, limit)
                            editing = null
                        }
                    } else {
                        ProfileStore.update(profile.id, name, colour, null)
                        editing = null
                    }
                    null
                },
                onDelete = if (profile.deletable) {
                    {
                        val wasActive = ProfileStore.active?.id == profile.id
                        val deleted = ProfileStore.delete(profile.id)
                        if (deleted != null) {
                            val scope = ProfileStore.scopeKey(deleted)
                            MyList.wipeProfile(scope)
                            Settings.wipeProfileHistory(scope)
                            if (wasActive) {
                                // The store fell back to Main; reload under
                                // it and let Settings re-sync the account
                                // list and history, like entering Main.
                                MyList.reload()
                                Settings.loadProfilePrefs()
                                ProfileStore.active?.let { onEntered(it) }
                            }
                        }
                        editing = null
                    }
                } else {
                    null
                },
                // An unactivated Private profile gets its PIN by
                // activating, not here, so the two routes never fight.
                onSetPin = if (profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated) {
                    null
                } else {
                    {
                        // Netflix's rule: PIN changes prove the account
                        // password first (the phone's gate exactly).
                        passwordGate = {
                            editing = null
                            setPinFor = profile
                        }
                    }
                },
                onRemovePin = if (profile.locked && profile.kind != ProfileKind.PRIVATE) {
                    {
                        passwordGate = {
                            ProfileStore.clearPin(profile.id)
                            editing = null
                        }
                    }
                } else {
                    null
                },
            )
            BackHandler { editing = null }
        }

        passwordGate?.let { action ->
            PasswordGateOverlay(
                onDismiss = { passwordGate = null },
                onVerified = {
                    passwordGate = null
                    action()
                },
            )
            BackHandler { passwordGate = null }
        }

        setPinFor?.let { profile ->
            PinPad(
                title = "Set a PIN for ${profile.name}",
                subtitle = "This profile will ask for the PIN every time it opens.",
                onDone = { pin ->
                    if (!ProfileStore.setPin(profile.id, pin)) "That PIN could not be set. Try again."
                    else { setPinFor = null; null }
                },
                onCancel = { setPinFor = null },
            )
            BackHandler { setPinFor = null }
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
        // Back leaves Manage before it leaves Settings. The overlays
        // above register their own Back later, so theirs wins while one
        // is open.
        BackHandler(enabled = manage) { manage = false }
    }
}

@Composable
private fun ProfileRow(profile: MhProfile, active: Boolean, manage: Boolean, onClick: () -> Unit) {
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
                Text(
                    if (manage) manageLine(profile) else profileLine(profile, active),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            when {
                active && !manage ->
                    Icon(TvIcons.Tick, contentDescription = "Active profile", modifier = Modifier.size(24.dp))
                ProfileStore.needsPin(profile) ->
                    Icon(TvIcons.Lock, contentDescription = "PIN locked", modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun AddProfileRow(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Card,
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
                Modifier.size(56.dp).background(Color(0x1FFFFFFF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(TvIcons.Plus, contentDescription = null, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("Add profile", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Its own list, history and preferences on this TV",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * Create or edit one profile, full screen over the pane like the PIN pad:
 * name (TV keyboard), brand-family colour, daily watch limit (the phone's
 * choices), and — for an existing profile — its PIN actions and, for a
 * custom profile only, Delete behind a confirm. [onSave] returns an error
 * line to show, or null when saved. PIN and limit changes are gated by
 * the account password in the caller.
 */
@Composable
private fun ProfileEditorOverlay(
    existing: MhProfile?,
    onDismiss: () -> Unit,
    onSave: (name: String, colour: Long, limitMinutes: Int) -> String?,
    onDelete: (() -> Unit)?,
    onSetPin: (() -> Unit)?,
    onRemovePin: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var colour by remember { mutableStateOf(existing?.colourArgb ?: ProfileStore.PALETTE[0]) }
    var limit by remember { mutableStateOf(existing?.dailyLimitMinutes ?: 0) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }

    fun save() {
        if (name.isBlank()) {
            error = "Give the profile a name."
            return
        }
        error = onSave(name.trim(), colour, limit)
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xF00B0C0F)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(640.dp).focusGroup(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).background(Color(colour), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name.trim().take(1).uppercase().ifBlank { "M" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(18.dp))
                Text(
                    if (existing == null) "New profile" else "Edit profile",
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            TvTextField(
                value = name,
                onChange = { if (it.length <= 24) { name = it; error = null } },
                hint = "Profile name",
                password = false,
                modifier = Modifier.focusRequester(nameFocus),
                onDone = { save() },
            )
            Text("Colour", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileStore.PALETTE.forEach { c ->
                    ColourChoice(c, selected = c == colour) { colour = c }
                }
            }
            Text("Daily watch limit", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DailyLimitChoices.forEach { minutes ->
                    LimitChoice(minutes, selected = limit == minutes) { limit = minutes }
                }
            }
            error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF8A8A))
            }
            if (confirmDelete && existing != null && onDelete != null) {
                Text(
                    "Delete ${existing.name}? Its list and history on this TV will be " +
                        "removed. This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MhButton("Delete profile", TvIcons.Trash, primary = true) { onDelete() }
                    MhButton("Keep profile") { confirmDelete = false }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MhButton(
                        if (existing == null) "Create profile" else "Save",
                        primary = true,
                    ) { save() }
                    MhButton("Cancel") { onDismiss() }
                }
                if (existing != null && (onSetPin != null || onRemovePin != null || onDelete != null)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (onSetPin != null) {
                            MhButton(
                                if (existing.locked) "Change PIN" else "Lock with PIN",
                                TvIcons.Lock,
                            ) { onSetPin() }
                        }
                        if (onRemovePin != null) {
                            MhButton("Remove PIN") { onRemovePin() }
                        }
                        if (onDelete != null) {
                            MhButton("Delete profile", TvIcons.Trash) { confirmDelete = true }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { nameFocus.focusSoon() }
}

@Composable
private fun ColourChoice(colourArgb: Long, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(colourArgb),
            contentColor = Color.White,
            focusedContainerColor = Color(colourArgb),
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
    ) {
        Box(
            Modifier.fillMaxSize()
                .border(
                    width = if (selected) 3.dp else 0.dp,
                    color = if (selected) Color.White else Color.Transparent,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(TvIcons.Tick, contentDescription = "Chosen colour", modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun LimitChoice(minutes: Int, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Mh.Red else Mh.Card,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
    ) {
        Text(
            dailyLimitLabel(minutes),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

/**
 * The account-password gate (Netflix's rule, the phone's exactly):
 * setting, changing or removing a profile PIN — or changing its daily
 * watch limit — first proves the account password, so nobody can lock
 * the owner out of their own profile or raise a child's limit.
 */
@Composable
private fun PasswordGateOverlay(
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val fieldFocus = remember { FocusRequester() }

    fun submit() {
        if (busy) return
        if (password.isEmpty()) {
            error = "Enter your password."
            return
        }
        val mail = Account.email
        if (mail == null) {
            error = "Sign in again to make this change."
            return
        }
        busy = true
        error = null
        scope.launch {
            val result = runCatching { Account.passwordLogin(mail, password) }.getOrNull()
            busy = false
            if (result?.ok == true) onVerified()
            else error = "That password did not match."
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xF00B0C0F)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(520.dp).focusGroup(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Account password", style = MaterialTheme.typography.headlineMedium)
            Text(
                "PIN and daily-limit changes need your account password, so " +
                    "nobody can lock you out of your own profile or raise a limit.",
                style = MaterialTheme.typography.bodyMedium,
            )
            TvTextField(
                value = password,
                onChange = { password = it.take(128); error = null },
                hint = "Password",
                password = true,
                modifier = Modifier.focusRequester(fieldFocus),
                onDone = { submit() },
            )
            error?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFFF8A8A))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MhButton(if (busy) "Checking..." else "Continue", primary = true) { submit() }
                MhButton("Cancel") { onDismiss() }
            }
        }
    }
    LaunchedEffect(Unit) { fieldFocus.focusSoon() }
}

/**
 * A text field in the sign-in page's shape: the TV keyboard opens on OK,
 * and Up/Down move focus like everywhere else (a text field otherwise
 * keeps them for its own cursor and the remote cannot leave it).
 */
@Composable
private fun TvTextField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    password: Boolean,
    modifier: Modifier = Modifier,
    onDone: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontFamily = Inter),
        cursorBrush = SolidColor(Mh.Red),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionDown -> {
                        if (down) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)
                        true
                    }
                    Key.DirectionUp -> {
                        if (down) focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Up)
                        true
                    }
                    Key.DirectionCenter -> {
                        if (!down) keyboard?.show()
                        true
                    }
                    else -> false
                }
            },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth()
                    .background(
                        if (focused) Color(0x40FFFFFF) else Color(0x1FFFFFFF),
                        RoundedCornerShape(10.dp),
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                if (value.isEmpty()) {
                    Text(hint, style = MaterialTheme.typography.titleMedium, color = Mh.TextDim)
                }
                inner()
            }
        },
    )
}

/** The one honest line under a profile's name: what entering it means. */
private fun profileLine(profile: MhProfile, active: Boolean): String =
    profileLineBase(profile, active) + limitSuffix(profile)

private fun limitSuffix(profile: MhProfile): String =
    if (profile.dailyLimitMinutes > 0) {
        " · Daily limit " + dailyLimitLabel(profile.dailyLimitMinutes)
    } else {
        ""
    }

private fun profileLineBase(profile: MhProfile, active: Boolean): String = when {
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

/** The line under a profile's name in Manage: what can be done to it. */
private fun manageLine(profile: MhProfile): String = when {
    profile.deletable -> "Rename, recolour, daily limit, PIN or delete"
    profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated ->
        "Rename, recolour or daily limit; its PIN is set by activating it"
    else -> "Rename, recolour, daily limit or PIN; this profile cannot be deleted"
} + limitSuffix(profile)
