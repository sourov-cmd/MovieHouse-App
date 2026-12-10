package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.data.AppMode
import dev.sourovstore.moviehouse.data.MhProfile
import dev.sourovstore.moviehouse.data.ModeStore
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.ProfileKind
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * MY SPACE — THE FRONT DOOR (owner, 2026-12-10, Netflix as the reference)
 * =============================================================================
 * My Space already exists as the bottom-bar tab; this screen is its front
 * door, exactly as the owner described it: tapping My Space opens a
 * professional branded screen with a living animated background; MovieHouse
 * and MH Tube rise onto it one by one, bottom to top; tapping MovieHouse
 * raises the profiles the same way; entering a profile zooms its avatar open
 * and plays that profile's own intro (the caller runs the ident, never
 * skippable) before the app opens under that profile. MH Tube has no
 * profiles. A back arrow walks the steps back, file-manager style.
 *
 * Profile rules (owner): defaults (Main, Kids, Guest, Private) can never be
 * deleted; custom profiles cap at five and only those delete; any profile
 * can be PIN-locked; Private activates with a PIN and always needs it;
 * setting/changing/removing a PIN asks for the account password first
 * (Netflix's rule), so nobody can lock the owner out.
 *
 * Brand colours and official Material icons only (owner's firm rule) — the
 * old blue placeholder accent is gone from this system.
 */

private enum class MySpaceStep { MODES, PROFILES }

private sealed interface PinPurpose {
    data class Enter(val profile: MhProfile) : PinPurpose
    data object ActivatePrivate : PinPurpose
    data class SetPin(val profile: MhProfile) : PinPurpose
}

/**
 * Enters [profile] as the active one: leaving the Guest profile wipes its
 * activity first (it cleans up after itself), then the switch happens and
 * the list reloads under the new profile's scope.
 */
fun enterProfile(profile: MhProfile) {
    val leaving = ProfileStore.active
    if (leaving != null && leaving.kind == ProfileKind.GUEST && profile.kind != ProfileKind.GUEST) {
        val scope = ProfileStore.scopeKey(leaving)
        MyList.wipeProfile(scope)
        Settings.wipeProfileHistory(scope)
        dev.sourovstore.moviehouse.download.Downloads.removeProfileDownloads(leaving.id)
    }
    ProfileStore.enter(profile.id)
    MyList.reload()
    Settings.loadProfilePrefs()
}

@Composable
fun MySpaceScreen(
    onBack: () -> Unit,
    onEnterTube: () -> Unit,
    onEnterProfile: (MhProfile) -> Unit,
    startAtProfiles: Boolean = false,
) {
    var step by remember {
        mutableStateOf(if (startAtProfiles) MySpaceStep.PROFILES else MySpaceStep.MODES)
    }
    var manage by remember { mutableStateOf(false) }
    var pinPurpose by remember { mutableStateOf<PinPurpose?>(null) }
    var editing by remember { mutableStateOf<MhProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var zooming by remember { mutableStateOf<String?>(null) }
    var passwordGate by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()

    fun enterWithZoom(profile: MhProfile) {
        if (zooming != null) return
        zooming = profile.id
        scope.launch {
            delay(460)
            enterProfile(profile)
            onEnterProfile(profile)
        }
    }

    fun tapProfile(profile: MhProfile) {
        when {
            manage -> editing = profile
            profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated ->
                pinPurpose = PinPurpose.ActivatePrivate
            ProfileStore.needsPin(profile) -> pinPurpose = PinPurpose.Enter(profile)
            else -> enterWithZoom(profile)
        }
    }

    Box(Modifier.fillMaxSize().background(MhBg)) {
        AnimatedBrandBackdrop(
            tint = if (step == MySpaceStep.PROFILES) {
                ProfileStore.active?.let { Color(it.colourArgb) } ?: MhRed
            } else {
                MhRed
            },
        )

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    when {
                        manage -> manage = false
                        step == MySpaceStep.PROFILES -> step = MySpaceStep.MODES
                        else -> onBack()
                    }
                }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = MhTextPrimary)
                }
                Text(
                    if (step == MySpaceStep.MODES) "My Space" else "Who's watching?",
                    color = MhTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                if (step == MySpaceStep.PROFILES) {
                    TextButton(onClick = { manage = !manage }) {
                        Icon(
                            if (manage) Icons.Rounded.Check else Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = MhTextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (manage) "Done" else "Manage", color = MhTextPrimary)
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) },
                label = "mySpaceStep",
            ) { current ->
                when (current) {
                    MySpaceStep.MODES -> ModeStep(
                        onMovieHouse = { step = MySpaceStep.PROFILES },
                        onTube = {
                            ModeStore.select(AppMode.MH_TUBE)
                            onEnterTube()
                        },
                    )
                    MySpaceStep.PROFILES -> ProfileStep(
                        manage = manage,
                        zoomingId = zooming,
                        onTap = { tapProfile(it) },
                        onAdd = { creating = true },
                    )
                }
            }
        }

        pinPurpose?.let { purpose ->
            PinPad(
                title = when (purpose) {
                    is PinPurpose.Enter -> "Enter PIN for ${purpose.profile.name}"
                    PinPurpose.ActivatePrivate -> "Create a PIN for Private"
                    is PinPurpose.SetPin -> "Set a PIN for ${purpose.profile.name}"
                },
                subtitle = when (purpose) {
                    PinPurpose.ActivatePrivate ->
                        "Private opens only with this PIN. Remember it — it protects this profile."
                    is PinPurpose.SetPin -> "This profile will ask for the PIN every time it opens."
                    is PinPurpose.Enter -> null
                },
                onCancel = { pinPurpose = null },
                onPin = { pin ->
                    when (purpose) {
                        is PinPurpose.Enter ->
                            if (ProfileStore.verifyPin(purpose.profile.id, pin)) {
                                pinPurpose = null
                                enterWithZoom(purpose.profile)
                                true
                            } else {
                                false
                            }
                        PinPurpose.ActivatePrivate ->
                            if (ProfileStore.activatePrivate(pin)) {
                                pinPurpose = null
                                ProfileStore.byId(ProfileStore.PRIVATE_ID)?.let { enterWithZoom(it) }
                                true
                            } else {
                                false
                            }
                        is PinPurpose.SetPin ->
                            if (ProfileStore.setPin(purpose.profile.id, pin)) {
                                pinPurpose = null
                                true
                            } else {
                                false
                            }
                    }
                },
            )
        }

        if (creating) {
            ProfileEditorSheet(
                existing = null,
                onDismiss = { creating = false },
                onSave = { name, colour, icon, limit ->
                    val created = ProfileStore.createCustom(name, colour, icon)
                    if (created != null && limit > 0) ProfileStore.setDailyLimit(created.id, limit)
                    creating = false
                },
                onDelete = null,
                onSetPin = null,
                onRemovePin = null,
            )
        }

        passwordGate?.let { action ->
            PasswordGateDialog(
                onDismiss = { passwordGate = null },
                onVerified = {
                    passwordGate = null
                    action()
                },
            )
        }

        editing?.let { profile ->
            ProfileEditorSheet(
                existing = profile,
                onDismiss = { editing = null },
                onSave = { name, colour, icon, limit ->
                    if (limit != profile.dailyLimitMinutes) {
                        // The limit is a parental control: changing it proves
                        // the account password first, like a PIN change.
                        passwordGate = {
                            ProfileStore.update(profile.id, name, colour, icon)
                            ProfileStore.setDailyLimit(profile.id, limit)
                            editing = null
                        }
                    } else {
                        ProfileStore.update(profile.id, name, colour, icon)
                        editing = null
                    }
                },
                onDelete = if (profile.deletable) {
                    {
                        val deleted = ProfileStore.delete(profile.id)
                        if (deleted != null) {
                            val scopeKey = ProfileStore.scopeKey(deleted)
                            MyList.wipeProfile(scopeKey)
                            Settings.wipeProfileHistory(scopeKey)
                            dev.sourovstore.moviehouse.download.Downloads
                                .removeProfileDownloads(deleted.id)
                        }
                        editing = null
                    }
                } else {
                    null
                },
                onSetPin = {
                    // Netflix's rule: PIN changes prove the account password first.
                    passwordGate = {
                        editing = null
                        pinPurpose = PinPurpose.SetPin(profile)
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
        }
    }
}

/**
 * The living branded background (owner, 2026-12-10): a red wash that starts
 * at the top and fades away as it comes down — strong at the crown, almost
 * nothing at the floor — with the colours themselves slowly moving: the
 * wash breathes, a second deeper glow drifts across the top, and quiet
 * light motes rise through it. On the profiles step the drifting glow
 * takes the active profile's colour.
 */
@Composable
private fun AnimatedBrandBackdrop(tint: Color) {
    val transition = rememberInfiniteTransition(label = "mySpaceBackdrop")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mySpaceDrift",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mySpaceBreathe",
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // The wash: red at the top, opacity falling away down the screen.
        // Its reach breathes a little, so the colour itself is alive.
        val reach = 0.52f + 0.10f * drift
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to MhRed.copy(alpha = 0.30f * breathe),
                    reach * 0.45f to MhRed.copy(alpha = 0.13f * breathe),
                    reach to MhRed.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                ),
            ),
        )
        // A deeper glow drifting across the crown.
        val radius = size.maxDimension * 0.72f
        val crown = Offset(w * (0.18f + 0.64f * drift), -h * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(tint.copy(alpha = 0.20f * breathe), Color.Transparent),
                center = crown,
                radius = radius,
            ),
            radius = radius,
            center = crown,
        )
        // A faint floor glow so the bottom is not dead black.
        val floor = Offset(w * (0.82f - 0.5f * drift), h * 1.04f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(MhRed.copy(alpha = 0.10f), Color.Transparent),
                center = floor,
                radius = radius * 0.8f,
            ),
            radius = radius * 0.8f,
            center = floor,
        )
        // Rising light motes — quiet, slow, never busy.
        for (i in 0 until 16) {
            val seed = i * 0.618f
            val x = w * ((seed * 7.13f) % 1f)
            val rise = ((seed + drift * 0.35f) % 1f)
            val y = h * (1f - rise)
            val twinkle = 0.25f + 0.55f * (0.5f + 0.5f * sin((drift * 6.28f + i).toDouble()).toFloat())
            drawCircle(
                color = Color.White.copy(alpha = 0.09f * twinkle),
                radius = 2.2f + (i % 3),
                center = Offset(x, y),
            )
        }
    }
}

/** Tiles rise one by one, bottom to top, with a spring settle (owner's spec). */
@Composable
private fun RiseIn(index: Int, content: @Composable () -> Unit) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(110L * index)
        rise.animateTo(
            1f,
            spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        )
    }
    Box(
        Modifier
            .alpha(rise.value.coerceIn(0f, 1f))
            .scale(0.82f + 0.18f * rise.value.coerceIn(0f, 1f))
            .offset(y = ((1f - rise.value) * 64).dp),
    ) {
        content()
    }
}

@Composable
private fun ModeStep(onMovieHouse: () -> Unit, onTube: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RiseIn(0) {
            Text(
                "Choose your world",
                color = MhTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        RiseIn(1) {
            Text(
                "Each mode has its own design, its own home.",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            RiseIn(2) {
                ModeChoiceTile(
                    title = "MovieHouse",
                    tagline = "Movies, series, live TV and sports",
                    accent = MhRed,
                    onClick = onMovieHouse,
                ) {
                    // The real MovieHouse logo, not letters (owner, 2026-12-10).
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            dev.sourovstore.moviehouse.R.drawable.mh_glyph,
                        ),
                        contentDescription = "MovieHouse",
                        modifier = Modifier.size(104.dp),
                    )
                }
            }
            RiseIn(3) {
                ModeChoiceTile(
                    title = "MH Tube",
                    tagline = "Videos, music and shorts",
                    accent = MhRed,
                    onClick = onTube,
                ) {
                    MhTubeLogoMark(accent = MhRed, modifier = Modifier.size(96.dp))
                }
            }
        }
    }
}

@Composable
private fun ModeChoiceTile(
    title: String,
    tagline: String,
    accent: Color,
    onClick: () -> Unit,
    face: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    // Deep red-black, so each logo's own glow melts into the
                    // tile instead of showing its edges.
                    Brush.radialGradient(
                        listOf(Color(0xFF2E060A), Color(0xFF151517)),
                    ),
                )
                .border(2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            face()
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = MhTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            tagline,
            color = MhTextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(140.dp),
        )
    }
}

@Composable
private fun ProfileStep(
    manage: Boolean,
    zoomingId: String?,
    onTap: (MhProfile) -> Unit,
    onAdd: () -> Unit,
) {
    val profiles = ProfileStore.profiles
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        // Three tiles per row, rising one by one like the mode tiles.
        val rows = profiles.chunked(3)
        rows.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEachIndexed { colIndex, profile ->
                    RiseIn(rowIndex * 3 + colIndex) {
                        ProfileTile(
                            profile = profile,
                            manage = manage,
                            zooming = zoomingId == profile.id,
                            dimmed = zoomingId != null && zoomingId != profile.id,
                            onClick = { onTap(profile) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }
        if (ProfileStore.canCreateCustom()) {
            RiseIn(profiles.size) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.5.dp, MhTextSecondary.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .clickable(onClick = onAdd),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add profile",
                            tint = MhTextSecondary,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Add profile", color = MhTextSecondary, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            when {
                manage -> "Tap a profile to edit it. Only profiles you created can be deleted."
                !ProfileStore.privateActivated ->
                    "Private is sealed until you set its PIN. Guest forgets everything when you leave it."
                else -> "Every profile keeps its own list, history and downloads."
            },
            color = MhTextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun ProfileTile(
    profile: MhProfile,
    manage: Boolean,
    zooming: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    val zoom = remember { Animatable(1f) }
    LaunchedEffect(zooming) {
        if (zooming) {
            zoom.animateTo(2.4f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
        }
    }
    val colour = Color(profile.colourArgb)
    val sealed = profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .scale(zoom.value)
            .alpha(if (dimmed) 0.2f else 1f),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                colour,
                                colour.copy(alpha = 0.78f),
                                colour.copy(alpha = 0.45f),
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(260f, 300f),
                        ),
                    )
                    .border(
                        1.dp,
                        Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape(22.dp),
                    )
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                // Gloss sweep + a soft light pool behind the icon, so the
                // avatar reads as a designed face, not a flat colour tile.
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.30f, size.height * 0.22f),
                            radius = size.maxDimension * 0.75f,
                        ),
                        radius = size.maxDimension * 0.75f,
                        center = Offset(size.width * 0.30f, size.height * 0.22f),
                    )
                }
                Icon(
                    profileIcon(profile.icon),
                    contentDescription = profile.name,
                    tint = Color.Black.copy(alpha = 0.28f),
                    modifier = Modifier.size(50.dp).offset(y = 2.dp),
                )
                Icon(
                    profileIcon(profile.icon),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (sealed) 0.55f else 0.97f),
                    modifier = Modifier.size(50.dp),
                )
            }
            if (profile.locked || sealed) {
                Box(
                    Modifier
                        .offset(x = 6.dp, y = (-6).dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MhBg)
                        .border(1.dp, MhTextSecondary.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (manage) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp, y = 6.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MhRed),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            profile.name,
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.width(104.dp),
        )
        if (sealed) {
            Text("Tap to set up", color = MhTextSecondary, fontSize = 11.sp)
        }
    }
}

/** Official Material icons for profile avatars (owner's icon rule). */
private fun profileIcon(key: String): ImageVector = when (key) {
    "star" -> Icons.Rounded.Star
    "movie" -> Icons.Rounded.Movie
    "music" -> Icons.Rounded.MusicNote
    "sports" -> Icons.Rounded.SportsSoccer
    "kids" -> Icons.Rounded.ChildCare
    "heart" -> Icons.Rounded.Favorite
    "bolt" -> Icons.Rounded.Bolt
    else -> Icons.Rounded.Person
}

/**
 * The PIN pad: four dots and a number grid. A wrong PIN shakes and clears.
 * [onPin] returns true when the PIN was accepted (the caller closes the pad).
 */
@Composable
private fun PinPad(
    title: String,
    subtitle: String?,
    onCancel: () -> Unit,
    onPin: (String) -> Boolean,
) {
    var entered by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun press(digit: String) {
        if (entered.length >= 4) return
        wrong = false
        entered += digit
        if (entered.length == 4) {
            val pin = entered
            scope.launch {
                delay(140)
                if (!onPin(pin)) {
                    wrong = true
                    entered = ""
                    shake.animateTo(1f, tween(320, easing = LinearEasing))
                    shake.snapTo(0f)
                }
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(MhBg.copy(alpha = 0.97f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .offset(x = (sin(shake.value * 18.85f) * 10 * (1f - shake.value)).dp),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MhRed, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(14.dp))
            Text(title, color = MhTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (subtitle != null) {
                Spacer(Modifier.height(8.dp))
                Text(subtitle, color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    wrong -> MhRed
                                    i < entered.length -> MhTextPrimary
                                    else -> MhTextSecondary.copy(alpha = 0.35f)
                                },
                            ),
                    )
                }
            }
            if (wrong) {
                Spacer(Modifier.height(12.dp))
                Text("Wrong PIN. Try again.", color = MhRed, fontSize = 13.sp)
            }
            Spacer(Modifier.height(30.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    row.forEach { digit -> PinKey(digit) { press(digit) } }
                }
                Spacer(Modifier.height(14.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Spacer(Modifier.size(68.dp))
                PinKey("0") { press("0") }
                Box(
                    Modifier.size(68.dp).clip(CircleShape).clickable {
                        if (entered.isNotEmpty()) entered = entered.dropLast(1)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Backspace, contentDescription = "Delete", tint = MhTextPrimary, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(26.dp))
            TextButton(onClick = onCancel) {
                Text("Cancel", color = MhTextSecondary)
            }
        }
    }
}

@Composable
private fun PinKey(digit: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(MhCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(digit, color = MhTextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Create/edit a profile: name, brand-family colour, official icon. The lock
 * actions and delete (customs only) live here too; PIN changes are gated by
 * the account password by the caller.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditorSheet(
    existing: MhProfile?,
    onDismiss: () -> Unit,
    onSave: (name: String, colour: Long, icon: String, limitMinutes: Int) -> Unit,
    onDelete: (() -> Unit)?,
    onSetPin: (() -> Unit)?,
    onRemovePin: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var colour by remember { mutableStateOf(existing?.colourArgb ?: ProfileStore.PALETTE[0]) }
    var icon by remember { mutableStateOf(existing?.icon ?: "person") }
    var limit by remember { mutableStateOf(existing?.dailyLimitMinutes ?: 0) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = MhCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (existing == null) "New profile" else "Edit profile",
                    color = MhTextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MhTextSecondary)
                }
            }
            Spacer(Modifier.height(14.dp))
            // Live avatar preview.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(colour), Color(colour).copy(alpha = 0.62f)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(profileIcon(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 24) name = it },
                label = { Text("Profile name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            Text("Colour", color = MhTextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileStore.PALETTE.forEach { c ->
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(
                                width = if (c == colour) 2.5.dp else 0.dp,
                                color = if (c == colour) MhTextPrimary else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable { colour = c },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (c == colour) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Icon", color = MhTextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProfileStore.ICONS.forEach { key ->
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (key == icon) MhRed else MhBg)
                            .clickable { icon = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(profileIcon(key), contentDescription = key, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("Daily watch limit", color = MhTextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0 to "Off", 30 to "30 min", 60 to "1 hour", 120 to "2 hours", 180 to "3 hours")
                    .forEach { (minutes, label) ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (limit == minutes) MhRed else MhBg)
                                .clickable { limit = minutes }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(label, color = Color.White, fontSize = 13.sp)
                        }
                    }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onSave(name, colour, icon, limit) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MhRed),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text(if (existing == null) "Create profile" else "Save", color = Color.White, fontSize = 16.sp)
            }

            if (existing != null && onSetPin != null) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onSetPin, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (existing.locked) "Change PIN" else "Lock with PIN",
                        color = MhTextPrimary,
                    )
                }
            }
            if (existing != null && onRemovePin != null) {
                TextButton(onClick = onRemovePin, modifier = Modifier.fillMaxWidth()) {
                    Text("Remove PIN", color = MhTextSecondary)
                }
            }
            if (existing != null && onDelete != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MhRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete profile", color = MhRed)
                }
            }
        }
    }

    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = MhCard,
            title = { Text("Delete ${existing.name}?", color = MhTextPrimary) },
            text = {
                Text(
                    "Its list, history and downloads on this phone will be removed. This cannot be undone.",
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("Delete", color = MhRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Keep", color = MhTextPrimary)
                }
            },
        )
    }
}

/**
 * The account-password gate (Netflix's rule): setting, changing or removing
 * a profile PIN first proves the account password, so nobody can lock the
 * owner out of their own profile.
 */
@Composable
private fun PasswordGateDialog(
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = { Text("Account password", color = MhTextPrimary) },
        text = {
            Column {
                Text(
                    "PIN changes need your account password, so nobody can lock you out of your own profile.",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = MhRed, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = password.isNotEmpty() && !busy,
                onClick = {
                    val mail = Account.email
                    if (mail == null) {
                        error = "Sign in again to change PINs."
                        return@TextButton
                    }
                    busy = true
                    scope.launch {
                        val result = runCatching { Account.passwordLogin(mail, password) }.getOrNull()
                        busy = false
                        if (result?.ok == true) {
                            onVerified()
                        } else {
                            error = "That password did not match."
                        }
                    }
                },
            ) {
                Text(if (busy) "Checking..." else "Continue", color = MhRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}
