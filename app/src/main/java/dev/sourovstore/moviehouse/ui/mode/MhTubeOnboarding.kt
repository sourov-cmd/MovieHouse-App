package dev.sourovstore.moviehouse.ui.mode

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeTopic
import dev.sourovstore.moviehouse.data.TubeTopics
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — ONBOARDING (owner, 2026-12-10 — Flow parity, night queue 1)
 * =============================================================================
 * The first entry into MH Tube, in the arrangement the owner saw in Flow's
 * onboarding video: a topics step (sections of chips, pick at least three,
 * selected chips turn brand red with a check), then playback, Home-feed and
 * history steps, then a notifications step, then the Home feed. Five real
 * steps, one progress segment each across the top with Skip at the top
 * right, as the paired Flow screenshot showed them (2026-12-11). Our own
 * design and code — Flow's arrangement only, nothing copied.
 *
 * The picks are real, not decoration: each picked topic becomes a chip on
 * the Home feed that loads that topic's videos ([TubeTopic.query] through
 * the search door). MH Tube is a visitor with no YouTube-side taste
 * profile, and the screen does not pretend otherwise. The notifications
 * step flips the same switch the Tube settings carry — new uploads from
 * followed channels, noted in the app's Notifications list; no push is
 * promised, because none is sent.
 *
 * [editing] is the same topics step opened later from the Tube settings:
 * one step, any number of picks (including none), Save instead of
 * Continue, and Back leaves without saving. On the first run Back on the
 * topics step is Skip, and Back on any later step returns to the step
 * before it — the flow never strands the viewer. The middle steps flip
 * the same switches the Tube settings carry, so every choice is real and
 * can be changed again there.
 */
@Composable
fun TubeOnboardingScreen(
    topInset: Dp,
    editing: Boolean = false,
    onFinished: () -> Unit,
    onCancel: () -> Unit = onFinished,
) {
    // 0 = topics, 1 = playback, 2 = Home feed, 3 = history,
    // 4 = notifications (first run only). Kept across rotation,
    // with the picks as their stored names.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var pickedNames by rememberSaveable {
        mutableStateOf(TubeOnboardingStore.topics.map { it.name }.sorted().joinToString(","))
    }
    val picked = TubeTopics.decode(pickedNames.split(",").filter { it.isNotBlank() })

    fun toggle(topic: TubeTopic) {
        val next = if (topic in picked) picked - topic else picked + topic
        pickedNames = next.map { it.name }.sorted().joinToString(",")
    }

    fun skip() {
        TubeOnboardingStore.skip()
        onFinished()
    }

    BackHandler {
        when {
            editing -> onCancel()
            step > 0 -> step -= 1
            else -> skip()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MhTubeAccent.copy(alpha = 0.38f), MhBg, MhBg),
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = topInset)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            // Progress bars: one segment per step, filled up to the step on
            // screen, with Skip at the top right (the paired Flow shot).
            // Editing is a single step, so it shows neither.
            if (!editing) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(TubeTopics.STEPS) { index ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (index < TubeTopics.filledSegments(step)) {
                                            MhTubeAccent
                                        } else {
                                            MhCard
                                        },
                                    ),
                            )
                        }
                    }
                    TextButton(onClick = { skip() }) {
                        Text(
                            "Skip",
                            color = MhTubeAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (step == 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editing) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = MhTextPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else {
                        Box(Modifier.size(44.dp)) { MhTubeLogoMark() }
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(
                        text = if (editing) "Your topics" else "Welcome to MH Tube",
                        color = MhTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "What do you enjoy watching?",
                    color = MhTextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (editing) {
                        "Picked topics sit as chips on your Home feed. " +
                            "Tap one there to load its videos."
                    } else {
                        "Pick at least ${TubeTopics.MIN_PICKS} topics. Each one becomes " +
                            "a chip on your Home feed — tap it there to load its videos."
                    },
                    color = MhTextSecondary,
                    fontSize = 15.sp,
                )

                for ((section, topics) in TubeTopics.sections) {
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = section.uppercase(),
                        color = MhTextDim,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (topic in topics) {
                            val selected = topic in picked
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) MhTubeAccent else MhCard)
                                    .clickable { toggle(topic) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = topic.label,
                                    color = if (selected) Color.White else MhTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(28.dp))
                val canContinue = TubeTopics.canContinue(picked.size, editing)
                Button(
                    onClick = {
                        if (editing) {
                            TubeOnboardingStore.complete(picked)
                            onFinished()
                        } else {
                            step = 1
                        }
                    },
                    enabled = canContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = when {
                            editing -> "Save topics"
                            !canContinue -> "Pick ${TubeTopics.MIN_PICKS - picked.size} more"
                            else -> "Continue"
                        },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else if (step == 1) {
                OnboardingStepHeader(
                    title = "Playback your way",
                    body = "How a video behaves when you leave it, pause it, " +
                        "or let it finish. Change any of these later in MH Tube settings.",
                    onBack = { step = 0 },
                )
                OnboardingSwitchRow(
                    title = "Play next video automatically",
                    body = "A finished video moves on to the first related video.",
                    checked = TubeSettingsStore.autoplayNext,
                    onChange = { TubeSettingsStore.setAutoplayNext(it) },
                )
                OnboardingSwitchRow(
                    title = "Background play",
                    body = "Leaving the app keeps the sound going, with media controls.",
                    checked = TubeSettingsStore.backgroundPlay,
                    onChange = { TubeSettingsStore.setBackgroundPlay(it) },
                )
                OnboardingSwitchRow(
                    title = "Picture-in-picture",
                    body = "Going Home while a video plays shrinks it into a floating window.",
                    checked = TubeSettingsStore.pictureInPicture,
                    onChange = { TubeSettingsStore.setPictureInPicture(it) },
                )
                OnboardingContinueButton { step = 2 }
            } else if (step == 2) {
                OnboardingStepHeader(
                    title = "Shape your Home feed",
                    body = "What the Home feed leaves out, and which tabs sit " +
                        "in the bottom bar. Your topic chips always stay.",
                    onBack = { step = 1 },
                )
                OnboardingSwitchRow(
                    title = "Hide Shorts in Home feed",
                    body = "Shorts rows are left out of Home; the Shorts tab is untouched.",
                    checked = TubeSettingsStore.hideShortsInFeed,
                    onChange = { TubeSettingsStore.setHideShortsInFeed(it) },
                )
                OnboardingSwitchRow(
                    title = "Hide live videos in Home feed",
                    body = "Live rows are left out of Home, unless the Live chip is tapped.",
                    checked = TubeSettingsStore.hideLiveInFeed,
                    onChange = { TubeSettingsStore.setHideLiveInFeed(it) },
                )
                OnboardingSwitchRow(
                    title = "Hide watched videos in Home feed",
                    body = "Watched rows are left out of Home, unless the Watched chip is tapped.",
                    checked = TubeSettingsStore.hideWatchedInFeed,
                    onChange = { TubeSettingsStore.setHideWatchedInFeed(it) },
                )
                OnboardingSwitchRow(
                    title = "Show Shorts tab",
                    body = "The Shorts tab sits in the bottom bar.",
                    checked = TubeSettingsStore.showShortsTab,
                    onChange = { TubeSettingsStore.setShowShortsTab(it) },
                )
                OnboardingSwitchRow(
                    title = "Show Music tab",
                    body = "The Music tab sits in the bottom bar.",
                    checked = TubeSettingsStore.showMusicTab,
                    onChange = { TubeSettingsStore.setShowMusicTab(it) },
                )
                OnboardingContinueButton { step = 3 }
            } else if (step == 3) {
                OnboardingStepHeader(
                    title = "History and Shorts",
                    body = "What MH Tube remembers on this device. Nothing here " +
                        "is sent to YouTube — MH Tube signs into no account.",
                    onBack = { step = 2 },
                )
                OnboardingSwitchRow(
                    title = "Save watch history",
                    body = "Videos and songs you open go into the Library tab's history.",
                    checked = TubeSettingsStore.saveHistory,
                    onChange = { TubeSettingsStore.setSaveHistory(it) },
                )
                OnboardingSwitchRow(
                    title = "Loop Shorts",
                    body = "A Short plays again until you swipe to the next one.",
                    checked = TubeSettingsStore.loopShorts,
                    onChange = { TubeSettingsStore.setLoopShorts(it) },
                )
                OnboardingContinueButton { step = 4 }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { step = 3 }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = MhTextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = "Never miss an upload",
                        color = MhTextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MhCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = MhTubeAccent,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "New videos from channels you follow can be noted " +
                        "in MH Tube's Notifications, grouped by channel. " +
                        "Follow a channel on its page to start the list.",
                    color = MhTextSecondary,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(22.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MhCard)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "New upload notices",
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Kept in the app — you can change this in MH Tube settings.",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = TubeSettingsStore.notifyUploads,
                        onCheckedChange = { TubeSettingsStore.setNotifyUploads(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = MhTubeAccent),
                    )
                }
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = {
                        TubeOnboardingStore.complete(picked)
                        onFinished()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        text = "Start watching",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** A later step's title, one honest line under it, and its way back. */
@Composable
private fun OnboardingStepHeader(title: String, body: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
    }
    Spacer(Modifier.height(10.dp))
    Text(text = body, color = MhTextSecondary, fontSize = 15.sp)
    Spacer(Modifier.height(22.dp))
}

/** One real Tube setting on an onboarding step — the settings switch itself. */
@Composable
private fun OnboardingSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(3.dp))
            Text(text = body, color = MhTextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MhTubeAccent),
        )
    }
    Spacer(Modifier.height(12.dp))
}

/** The Continue button every middle step ends with. */
@Composable
private fun OnboardingContinueButton(onClick: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        Text(
            text = "Continue",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
