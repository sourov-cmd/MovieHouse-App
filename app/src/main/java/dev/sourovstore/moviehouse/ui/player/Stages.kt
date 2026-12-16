package dev.sourovstore.moviehouse.ui.player

import android.media.AudioManager
import android.view.SurfaceView
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MbBarFill
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The three surfaces of the one playback in [PlaybackHost].
 * =============================================================================
 * None of them owns a player, so moving between them costs nothing and loses nothing —
 * which is the whole of the owner's *“যেখান থেকেই যেখানেই যেভাবেই যাক না কেনো … যেখান পর্যন্ত
 * ভিডিওটি চলা ছিলো সেখান থেকেই চলবে”* (2026-09-18).
 */

/** The picture itself: one SurfaceView, handed to the running player. */
@Composable
fun PlayerSurface(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = remember { SurfaceView(context) }
    DisposableEffect(view) {
        PlaybackHost.player(context)
        PlaybackHost.attach(view)
        onDispose { PlaybackHost.detach(view) }
    }
    /*
     * THE PICTURE ITSELF KEEPS THE DISPLAY AWAKE WHILE IT PLAYS (owner, 2026-11-03: "ছোটো পর্দায় এখনো কি ভিডিও চলার
     * সময় স্ক্রিন বন্ধ হওয়ার সমস্যা আছে"). Measured on the emulator with a 15 s timeout: the watch page's small player
     * and the floating window both played on while the display went to sleep - the small player never asked to stay
     * awake and the floating window's window flag never landed. View.keepScreenOn on the very surface that shows the
     * film works for every stage (small player, floating window, offline page) and ends with it: paused, closed or
     * gone, the phone sleeps as usual.
     */
    val playing = PlaybackHost.playing
    DisposableEffect(view, playing) {
        view.keepScreenOn = playing
        onDispose { view.keepScreenOn = false }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

/**
 * THE PICTURE AT ITS OWN SHAPE, INSIDE A BOX OF ANY SHAPE
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের কিছু কিছু ভিডিওর ক্ষেত্রে মনে হয় ভিডিওটি ওপর-নিচে স্ট্রেচ
 * (Stretch) হয়ে লম্বাটে দেখাচ্ছে … কিন্তু Moviebox এ ভিডিওর প্রপোরশন বা রেশিও (Aspect Ratio)
 * একদম ঠিক আছে। এখানে ভিডিওর উপরে ও নিচে হালকা কালো বর্ডার রয়েছে”*.
 *
 * He is exactly right, and this was the cause: the small player, the floating window and the
 * system's window each put a bare `SurfaceView` at `fillMaxSize()` inside a 16:9 box, and a
 * SurfaceView draws the frame across whatever it is given. A 2.39:1 film therefore had its
 * people stretched tall inside a 16:9 slot, and a 4:3 one squashed. Only the full screen
 * player was right, because it alone sized the picture to the film ([fitByWidth]).
 *
 * One rule, used by all three from now on: match the side that runs out first and leave true
 * black on the other two edges — his “হালকা কালো বর্ডার”, nothing cut off, nothing stretched.
 */
@Composable
fun FittedPicture(
    videoAspect: Float,
    modifier: Modifier = Modifier,
    /**
     * WHERE THE PLATFORM'S WINDOW SHOULD COME FROM (owner, 2026-09-27)
     * -------------------------------------------------------------------------
     * His recording of Home pressed on our watch page shows the WHOLE page shrinking
     * into the floating window — the poster, the rails, everything — and only then
     * settling onto the picture. The reference app's window grows out of the video
     * rectangle alone.
     *
     * That animation is not ours to draw: the platform makes it, from the rectangle the
     * app hands it in [android.app.PictureInPictureParams.Builder.setSourceRectHint].
     * We handed it none, so the platform used the whole window. The picture that is on
     * the page reports its own bounds here, and [Pip] gives them to the platform.
     */
    reportsPipSource: Boolean = false,
) {
    BoxWithConstraints(
        if (!reportsPipSource) modifier
        else modifier.onGloballyPositioned { c ->
            val o = c.boundsInWindow()
            if (o.width > 1f && o.height > 1f) {
                Pip.sourceRect = android.graphics.Rect(
                    o.left.roundToInt(), o.top.roundToInt(),
                    o.right.roundToInt(), o.bottom.roundToInt(),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val boxAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 16f / 9f
        val a = videoAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
        PlayerSurface(
            if (a >= boxAspect) Modifier.fillMaxWidth().aspectRatio(a)
            else Modifier.fillMaxHeight().aspectRatio(a)
        )
    }
}

/**
 * The player inside the watch page.
 *
 * The reference app's small player is one thin line along the bottom of the picture and
 * nothing else over it: play or pause, a hairline bar with a dot, `09:08/49:54`, then the
 * floating window and full screen. There is no close button, because closing the picture
 * and looking at a poster instead is not a thing their app does — the owner asked for that
 * one to go: *“ছোটো পর্দায় (X) করে ভিডিও বন্ধ হয়ে পোস্টার দেখানোর সিস্টেমটাও আমাদের লাগবে না”*.
 *
 * Volume, brightness, double-tap skip and sideways scrubbing work here exactly as they do
 * on the full screen (*“Moviebox এর ছোটো স্ক্রিনেরও সবকিছুই করে যায় … কিন্তু আমাদের ক্ষেত্রে
 * সেগুলো করা যায় না”*).
 */
@Composable
fun InlineStage(
    onExpand: (positionMs: Long) -> Unit,
    onBack: (() -> Unit)? = null,
    /**
     * The small picture's own Settings (owner design round, 2026-12-02): a gear at
     * the top-right, beside where Cast will sit, opening the watch page's Settings
     * sheet — speed, sleep timer, equaliser, night mode, background play. Null on a
     * page that has no such sheet (the downloads' watch page, for now).
     */
    onSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val audio = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    var controls by remember { mutableStateOf(true) }
    var gauge by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var gaugeSeq by remember { mutableIntStateOf(0) }
    var skipSeq by remember { mutableIntStateOf(0) }
    var skipSide by remember { mutableIntStateOf(0) }
    var skipTotal by remember { mutableIntStateOf(0) }
    var scrubTo by remember { mutableStateOf<Long?>(null) }
    var seekDragging by remember { mutableStateOf(false) }
    var scrubFrom by remember { mutableLongStateOf(-1L) }
    /** True while a finger is holding the picture down for double speed. */
    var held by remember { mutableStateOf(false) }

    val playing = PlaybackHost.playing
    val position = PlaybackHost.position
    val duration = PlaybackHost.duration

    LaunchedEffect(controls, playing, seekDragging) { if (controls && playing && !seekDragging) { delay(3400); controls = false } }
    LaunchedEffect(gaugeSeq) { if (gauge != null) { delay(900); gauge = null } }

    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
        // The slot keeps the page's 16:9 shape (that is where the page's own layout is), and
        // the film is drawn at ITS shape inside it — see FittedPicture.
        FittedPicture(PlaybackHost.aspect, Modifier.fillMaxSize(), reportsPipSource = true)

        // Night mode's warm wash, the same one the full screen wears (2026-12-02).
        if (Settings.nightMode) Box(Modifier.matchParentSize().background(NightWash))

        val steps = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        val volume = remember {
            FineVolume(steps, audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / steps)
        }
        Box(
            Modifier.matchParentSize().playerGestures(
                enabled = Settings.gesturesEnabled,
                onVerticalDrag = { side, upPx, heightPx ->
                    if (side == DragSide.RIGHT) {
                        val level = volume.drag(upPx, heightPx)
                        val (systemStep, gain) = volume.split()
                        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, systemStep, 0) }
                        PlaybackHost.setVolume(gain)
                        gauge = "Volume" to level
                        gaugeSeq += 1
                    } else {
                        val w = activity?.window
                        if (w != null) {
                            val a = w.attributes
                            val cur = if (a.screenBrightness < 0f) screenBrightnessNow(context) else a.screenBrightness
                            val v = brightnessAfter(cur, upPx, heightPx)
                            a.screenBrightness = v
                            w.attributes = a
                            PlayerBrightness.keep(context, v)
                            gauge = "Brightness" to v
                            gaugeSeq += 1
                        }
                    }
                },
                onZoom = { },
                onDoubleTap = { forward ->
                    val secs = Settings.doubleTapSeconds
                    val side = if (forward) 1 else -1
                    skipTotal = if (skipSide == side) skipTotal + secs else secs
                    skipSide = side
                    if (!PlaybackHost.unseekable) skipSeq += 1
                    PlaybackHost.nudge(if (forward) secs * 1000L else -secs * 1000L)
                },
                onSingleTap = { controls = !controls },
                /*
                 * PRESS AND HOLD FOR DOUBLE SPEED, HERE TOO (owner, 2026-09-18)
                 * -----------------------------------------------------------------
                 * *“এখন ছোটো পর্দায় Tap করে ধরে রাখলে যে 2X এ চলে বড় পর্দায় তা কিন্তু ছোটো
                 * পর্দায় নাই”* — it was an empty lambda here while the full screen had it.
                 * The same setting decides the speed on both screens, and letting go puts
                 * the viewer's own chosen speed back rather than 1x.
                 */
                onHold = { on ->
                    held = on
                    PlaybackHost.setSpeed(
                        if (on) Settings.holdSpeed.removeSuffix("x").toFloatOrNull() ?: 2f
                        else Settings.playbackSpeed,
                    )
                },
                onGestureEnd = {
                    scrubTo?.let { PlaybackHost.seekTo(it) }
                    scrubTo = null
                    scrubFrom = -1L
                },
                /*
                 * WHY EVERY SCRUB WENT BACKWARDS (owner, 2026-09-18)
                 * -----------------------------------------------------------------
                 * *“এখন কাটা-কাটি করার চেষ্টা করলে সঠিকভাবে ভিডিও এগোনো পিছানো না করে সবসময়
                 * পিছাতে থাকে বলতে গেলে প্রথম থেকেই আবার ভিডিও চালু হয়”*.
                 *
                 * He is describing this exactly. The gesture engine is a `pointerInput`
                 * whose lambdas are created once, so `position` and `duration` read here
                 * were the values from the composition that BUILT the modifier — zero, at
                 * the moment the page opened. Every drag therefore measured from zero and
                 * landed back at the beginning. The live figures are read from the host
                 * (an object, never a captured snapshot), and the span is the film's own,
                 * so a long film and a short episode both feel right ([seekTargetMs]).
                 */
                onHorizontalDrag = { dx, widthPx ->
                    val dur = PlaybackHost.duration
                    if (dur > 0 && widthPx > 0) {
                        if (scrubFrom < 0) scrubFrom = PlaybackHost.position
                        scrubTo = seekTargetMs(scrubFrom, dx, widthPx, dur)
                    }
                },
            )
        )

        // The wheel shows only when there is genuinely nothing buffered left
        // to play (PlaybackHost.starved) — never for the hand-over from the big
        // picture, which passes through BUFFERING with the film already
        // downloaded. No timer, no forcing: the state itself decides (owner,
        // 2026-12-03). A named wait (finding a server, resolving) still shows
        // its words, as before.
        if (!PlaybackHost.ready && !PlaybackHost.failed && !PlaybackHost.ended &&
            (PlaybackHost.starved || PlaybackHost.status.isNotEmpty())) {
            Column(
                Modifier.matchParentSize().padding(8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // A named wait turns too (owner, fix round 4): while a server
                // is being found the player has loaded nothing yet, so the
                // starved rule alone left the words sitting there with no
                // spinner — the wait looked like a hang.
                if (PlaybackHost.starved || PlaybackHost.status.isNotEmpty()) CircularProgressIndicator(
                    color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp),
                )
                if (PlaybackHost.status.isNotEmpty()) {
                    if (PlaybackHost.starved || PlaybackHost.status.isNotEmpty()) Spacer(Modifier.height(8.dp))
                    Text(
                        PlaybackHost.status, color = Color.White, fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (PlaybackHost.failed) {
            Box(Modifier.matchParentSize().padding(horizontal = 24.dp), Alignment.Center) {
                Text(
                    PlaybackHost.status.ifBlank {
                        "We tried every server and none of them would play this. " +
                            "Please tell us at support@sourovstore.dev"
                    },
                    color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center,
                )
            }
        }

        // Captions on the small picture too (round 5, settings audit): they were drawn by
        // the full screen and the app's own window only, so captions switched on in full
        // screen vanished on the way back here. Sized by "Subtitle size", like the others.
        HostCue(
            inlineCueSp(Settings.subtitleSize),
            Modifier.matchParentSize().padding(bottom = if (controls && !Pip.active) 34.dp else 8.dp),
        )
        /*
         * IN THE MIDDLE, NOT IN A CORNER (owner, 2026-09-18)
         * ---------------------------------------------------------------------------------
         * *“সাউন্ড বাড়ানো-কমানো বা Brightness … করলে Preview টা উপরে বাম দিকের কর্ণারে দেখায়
         * এটা কেমন কথা আর এটা দেখতেও প্রফেশনাল লাগে না”* — right again: these three read-outs
         * were dropped into the Box with no alignment at all, so they landed top-left, while
         * the full screen centres the same three. Centred here now, from one place.
         */
        Box(Modifier.matchParentSize(), Alignment.Center) {
            scrubTo?.let { t -> ScrubPreview(t, t - (if (scrubFrom >= 0) scrubFrom else t), PlaybackHost.duration) }
            gauge?.let { (label, value) -> GaugeReadout(label, value) }
            if (skipSeq > 0) SkipBurst(skipSide, skipTotal, skipSeq)
        }
        // The same pill the full screen shows while a finger holds the picture down.
        if (held) {
            Box(Modifier.matchParentSize().padding(top = 10.dp), Alignment.TopCenter) {
                HoldSpeedPill(Settings.holdSpeed)
            }
        }

        if (controls && !Pip.active) {
            Box(Modifier.matchParentSize()) {
                if (onBack != null) {
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                                )
                            )
                            .fillMaxWidth().padding(6.dp)
                    ) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                if (onSettings != null) {
                    // The small player's top-right corner: Settings alone. Cast sat
                    // beside it until the owner dropped Cast altogether (2026-12-03)
                    // after its third crash in a row.
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable { onSettings() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Settings, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
                    }
                }
                InlineControlBar(
                    playing = playing,
                    position = position,
                    duration = duration,
                    onPlayPause = { PlaybackHost.playPause() },
                    onSeek = { PlaybackHost.seekTo(it) },
                    onPip = if (Settings.pip && Pip.supported(context)) {
                        { Pip.enter(context, PlaybackHost.aspect) }
                    } else null,
                    onExpand = { onExpand(PlaybackHost.position) },
                    modifier = Modifier.align(Alignment.BottomStart),
                    onDragging = { seekDragging = it; if (it) controls = true },
                )
            }
        }

        /*
         * THE GESTURE TOUR, WHERE THE FILM ACTUALLY STARTS (owner, 2026-09-29)
         * ---------------------------------------------------------------------------------
         * *“প্রথমবার কেউ অপেন করলে যে Gesture … Preview দেখানো হয় সেগুলো বর্তমানে বড় পর্দায় দেখানো হয়
         * … প্রথমে যেহেতু ছোটো পর্দায় ভিডিও চালু হয় তাই ছোটো পর্দায় মনে হয় দেখানো উচিৎ”*. Every film
         * opens here, and every one of these four gestures works here, so this is where they
         * are taught: once per install, a second and a half after the first real frame, over
         * the running picture. Pinch-to-zoom is the full screen's alone and stays there.
         * Anyone who already went through the full-screen tour is not shown it again.
         */
        var coachStep by remember { mutableIntStateOf(-1) }
        LaunchedEffect(playing, Pip.active) {
            if (Settings.inlineCoachDone || Settings.coachDone || coachStep >= 0) return@LaunchedEffect
            if (!playing || Pip.active) return@LaunchedEffect
            delay(1500)
            if (PlaybackHost.playing && !Pip.active) coachStep = 0
        }
        // 2026-11-03 (owner: "Preview বারবার দেখাতেই থাকে"): a tour the viewer has seen counts as seen even when they
        // leave the page, open a sheet or go to PiP before the last step - it is never started again on the next film.
        if (coachStep >= 0) {
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Settings.markInlineCoachDone() } }
        }
        if (coachStep >= 0 && !Pip.active) {
            InlineCoach(
                coachStep,
                onNext = {
                    if (coachStep >= INLINE_COACH_STEPS - 1) {
                        Settings.markInlineCoachDone(); coachStep = -1
                    } else coachStep += 1
                },
                onSkip = { Settings.markInlineCoachDone(); coachStep = -1 },
            )
        }

        // Up next (see UpNext): the last seconds of an episode offer the next one here too.
        var upNextTick by remember { mutableIntStateOf(0) }
        // ready: right after moving on, the clock still holds the last episode's end.
        if (coachStep < 0 && !Pip.active && Settings.autoplayNext && !PlaybackHost.ended && PlaybackHost.ready &&
            UpNext.due(position, duration) && upNextTick >= 0
        ) {
            val nx = MediaNav.next()
            val k = UpNext.hostKey()
            if (nx != null && k != null && UpNext.dismissed != k) {
                val (heading, title) = UpNext.label(PlaybackHost.target?.season, nx.first, nx.second)
                UpNextCard(
                    heading, title, UpNext.secondsLeft(position, duration), compact = true,
                    onPlay = { MediaNav.go(context, +1) },
                    onDismiss = { UpNext.dismissed = k; upNextTick += 1 },
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = if (controls) 46.dp else 8.dp),
                )
            }
        }
    }
}

/** Double tap, hold, brightness, volume — the tour's first four; pinch is full screen only. */
private const val INLINE_COACH_STEPS = 4

/**
 * The tour on the small picture: the same live hand as the full screen's, drawn at this
 * size, with one compact line of words under it instead of a card that would bury a 16:9
 * picture. A tap anywhere moves on; "Skip" ends it for good.
 */
@Composable
private fun InlineCoach(step: Int, onNext: () -> Unit, onSkip: () -> Unit) {
    val tips = coachTips(Settings.doubleTapSeconds, Settings.holdSpeed)
    val tip = tips[step.coerceIn(0, INLINE_COACH_STEPS - 1)]
    val progress = rememberCoachProgress(tip.gesture)
    val frame = coachFrame(tip.gesture, progress)
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.38f))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) { onNext() }
    ) {
        CoachGestureFrame(tip.gesture, progress, Modifier.fillMaxSize())
        if (frame.badgeAlpha > 0.01f) {
            Text(
                tip.badge,
                color = Color.Black.copy(alpha = frame.badgeAlpha * frame.fade),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.92f * frame.badgeAlpha * frame.fade))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 12.dp, end = 8.dp, top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tip.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repeat(INLINE_COACH_STEPS) { i ->
                        Box(
                            Modifier.padding(end = 4.dp).size(if (i == step) 6.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (i == step) Color.White else Color.White.copy(alpha = 0.35f))
                        )
                    }
                }
            }
            if (step < INLINE_COACH_STEPS - 1) {
                Text(
                    "Skip", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .clickable { onSkip() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Text(
                if (step >= INLINE_COACH_STEPS - 1) "Got it" else "Next",
                color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White)
                    .clickable { onNext() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** The reference app's one line of controls: pause · bar with a dot · time · PiP · full. */
@Composable
private fun InlineControlBar(
    playing: Boolean,
    position: Long,
    duration: Long,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPip: (() -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    onDragging: (Boolean) -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
            )
            .padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clickable { onPlayPause() }.padding(5.dp)) {
            if (playing) Icon(Icons.Rounded.Pause, null, tint = Color.White, modifier = Modifier.size(17.dp)) else Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(6.dp))
        ScrubBar(position, duration, onSeek, Modifier.weight(1f), onDragging = onDragging)
        Spacer(Modifier.width(9.dp))
        Text(
            clock(position) + "/" + clock(duration.coerceAtLeast(0)),
            color = Color.White, fontSize = 10.sp, maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        if (onPip != null) {
            Box(Modifier.clickable { onPip() }.padding(5.dp)) { Icon(Icons.Rounded.PictureInPicture, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Box(Modifier.clickable { onExpand() }.padding(5.dp)) { Icon(Icons.Rounded.Fullscreen, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

/**
 * The floating window **inside the app**, after Back from the watch page.
 * =============================================================================
 * THE OWNER, 2026-09-18: *“তাদের কিন্তু ছোটো পর্দার স্ক্রিনের ওইখান থেকে Back করলেই কিন্তু PIP
 * Screen আসে … App এর ভিতরেই PIP Screen টা আসে”*.
 *
 * It is draggable, it keeps playing, tapping it opens the watch page again at the exact
 * second, and the close cross is the only thing that stops the film.
 */
@Composable
fun MiniWindow(onOpen: () -> Unit) {
    val density = LocalDensity.current
    /*
     * WHY IT COULD NOT BE MOVED (owner, 2026-09-18)
     * ---------------------------------------------------------------------------------
     * *“অ্যাপের ভিতরেই যে PIP হয় সেটা পার্ফেক্ট হয় নাই কারন এইটা নড়া-চড়া করা যায় না”* — and this
     * is the whole of it. The window was dragged with `detectDragGestures`, but the position
     * it added the finger's movement to was a value read during composition and captured by
     * the gesture block, which Compose does not restart while a finger is down. Every event
     * therefore added its own two or three pixels to the SAME starting point, so the window
     * quivered where it stood and came back. Two float states, read inside the callback, move
     * with the finger — and the drag is `consume`d, so nothing behind the window steals it.
     */
    var dragX by remember { mutableStateOf<Float?>(null) }
    var dragY by remember { mutableStateOf<Float?>(null) }
    var controls by remember { mutableStateOf(true) }
    val aspect = PlaybackHost.aspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)

    /*
     * THE FLOATING WINDOW KEEPS THE SCREEN ON WHILE ITS FILM RUNS (owner, 2026-10-24:
     * *"আবার ছোটো পর্দায়ও কিছুক্ষণ পরে বন্ধ হয়ে যায়"*).
     * -----------------------------------------------------------------------------
     * The big player holds FLAG_KEEP_SCREEN_ON while there is a picture ([PlayerScreen]);
     * this window, which shows the very same film after Back, did not — so the display
     * went to sleep over the running sound after the system timeout. Awake while the
     * film really plays ([PlaybackHost.playing]), asleep with it; no extra tapping.
     */
    // 2026-11-03: LocalContext here is a ContextWrapper, not the Activity, so the plain cast gave null and the flag was
    // never set (measured on the emulator: the floating window played, the display slept after the timeout).
    val activityWindow = LocalContext.current.findActivity()?.window
    DisposableEffect(PlaybackHost.playing) {
        if (PlaybackHost.playing) activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // THE WINDOW IS THE SHAPE OF THE FILM (owner, 2026-09-18)
        // ---------------------------------------------------------------------------------
        // *“আমাদের শোর্টসের কোনো PIP নাই এখনো শর্টসের সাইজ অনুযায়ী”* — and his screenshot of
        // their window on a short is a TALL window, not a letterboxed 16:9 one. So a
        // landscape film gets a 196 dp-wide window and a portrait one a 232 dp-tall window.
        //
        // ONE SHAPE FOR BOTH WINDOWS (owner, 2026-09-25)
        // ---------------------------------------------------------------------------------
        // *“PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা যায় না”* — the
        // outside window's shape is [Pip.windowAspect], measured off theirs, and this one is
        // built from the very same number, so a film cannot be one shape inside the app and
        // another outside it. The picture is fitted inside, so a scope film shows its bars
        // rather than the window flattening to match them.
        // THE SAME WINDOW, NOT A SECOND ONE (owner, 2026-09-26)
        // -------------------------------------------------------------------------------
        // Shape AND size now come from the platform's own window on this phone
        // ([Pip.windowSizeDp]); measured before this change, the two differed by 14% —
        // 598×336 outside, 515×289 inside — which is what made them look like two windows.
        val conf = LocalConfiguration.current
        val (wDp, hDp) = Pip.windowSizeDp(aspect, conf.screenWidthDp, conf.screenHeightDp)
        val w = wDp.dp
        val h = hDp.dp
        val maxX = with(density) { (maxWidth - w - 12.dp).toPx() }.coerceAtLeast(0f)
        val maxY = with(density) { (maxHeight - h - 90.dp).toPx() }.coerceAtLeast(0f)
        LaunchedEffect(controls) { if (controls) { delay(2600); controls = false } }
        Box(
            Modifier.offset {
                IntOffset(
                    (dragX ?: maxX).coerceIn(0f, maxX).roundToInt(),
                    (dragY ?: maxY).coerceIn(0f, maxY).roundToInt(),
                )
            }
                .size(w, h)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .pointerInput(maxX, maxY) {
                    detectDragGestures(
                        onDragStart = {
                            if (dragX == null) dragX = maxX
                            if (dragY == null) dragY = maxY
                        },
                    ) { change, drag ->
                        change.consume()
                        dragX = ((dragX ?: maxX) + drag.x).coerceIn(0f, maxX)
                        dragY = ((dragY ?: maxY) + drag.y).coerceIn(0f, maxY)
                    }
                }
                .clickable { controls = true }
        ) {
            FittedPicture(aspect, Modifier.fillMaxSize())
            if (!PlaybackHost.ready && !PlaybackHost.failed && !PlaybackHost.ended) {
                Box(Modifier.matchParentSize(), Alignment.Center) {
                    CircularProgressIndicator(
                        color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (controls) {
                // The same three actions the platform draws on the outside window, in the
                // same places, from one definition — and no scrim, because the platform
                // lays nothing over its picture and neither does this one now.
                //
                // ON THE PICTURE, NOT ON THE BLACK BESIDE IT (owner, 2026-09-28)
                // -------------------------------------------------------------------
                // *“PIP এর অপশনগুলো ভিডিওটাতে না থেকে অন্য যায়গায় থাকে”*. A scope film is
                // fitted inside the window, so the window's own corners are black bars;
                // controls put in the corners of the WINDOW then sit beside the picture
                // rather than on it. They are laid out on the picture's own rectangle,
                // which is the rectangle the viewer is looking at.
                val (picW, picH) = Pip.fitInside(wDp, hDp, aspect)
                Box(Modifier.align(Alignment.Center).size(picW.dp, picH.dp)) {
                    FloatingActions(
                        playing = PlaybackHost.playing,
                        onBack10 = { PlaybackHost.nudge(-10_000L) },
                        onToggle = { PlaybackHost.playPause() },
                        onForward10 = { PlaybackHost.nudge(10_000L) },
                        onExpand = { PlaybackHost.mini = false; onOpen() },
                        onClose = { PlaybackHost.close() },
                    )
                }
            }
            // A hairline of progress, so the window says how far along the film is.
            val f = (
                if (PlaybackHost.duration > 0)
                    PlaybackHost.position.toFloat() / PlaybackHost.duration
                else 0f
                ).coerceIn(0f, 1f)
            // THE SUBTITLE GOES INSIDE THE WINDOW, AS THEIRS DOES.
            // `view_video_float.xml` carries a `SimpleSubtitleView` in the window itself,
            // 12sp white with a shadow, sitting above the progress hairline. A viewer who
            // sends the film to the window while reading subtitles keeps reading them.
            val cue = PlaybackHost.cueText
            if (cue.isNotEmpty()) {
                Text(
                    cue,
                    color = Color.White,
                    // "Subtitle size" (Settings) reaches the window too (round 5): it was a
                    // fixed 10sp here whatever the viewer chose. Same three steps as the
                    // full screen (14/17/20sp), scaled to the window.
                    fontSize = windowCueSp(Settings.subtitleSize).sp,
                    lineHeight = (windowCueSp(Settings.subtitleSize) + 2).sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp)) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.22f)))
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(HudFill))
            }
        }
    }
}

/*
 * ONE SET OF FLOATING CONTROLS FOR BOTH WINDOWS (owner, 2026-09-20, again 2026-09-27)
 * =============================================================================
 * *“আমাদের in app PIP টা হুবহু বাইরের PIP এর মত হতে হবে … একটাই ইমপ্লিমেন্টেশন”*, and on
 * 2026-09-27: *“অ্যাপের বাইরেরটাই পার্ফেক্ট ও ভালোভাবে কাজ করে তাই আমি বলি কি PIP দুই রকম বা
 * ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা যায় না”*.
 *
 * So the outside window is the specification, and it was read off two independent sources
 * rather than guessed:
 *
 *  - Android's own floating window, which draws the expand glyph in the TOP-LEFT corner, the close cross in the
 *    TOP-RIGHT corner, and the app's [android.app.RemoteAction]s in a row along the
 *    bottom, over a dark scrim that appears on a tap and fades out again.
 *  - the reference app's own float layout, `res/layout/view_video_float.xml`, read out of
 *    their APK on 2026-09-27: `iv_full` the expand arrow top-left 40dp, `iv_close` the close cross top-right 40dp, a
 *    `black_20` scrim (`v_trans_float`) behind the controls, and a subtitle view INSIDE
 *    the window. Their transport sits in the middle of the window rather than along the
 *    bottom; the corners are identical to the platform's.
 *
 * Ours put BOTH corner buttons in the top-right and drew no scrim, so the two windows did
 * not look like one window — which is the whole of his complaint. The corners now sit where
 * both references put them, the scrim is drawn, and the transport keeps the platform's own
 * bottom row, because the platform's window is the one he calls perfect.
 */
@Composable
fun androidx.compose.foundation.layout.BoxScope.FloatingActions(
    playing: Boolean,
    onBack10: () -> Unit,
    onToggle: () -> Unit,
    onForward10: () -> Unit,
    onExpand: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    Box(Modifier.matchParentSize()) {
        // The scrim the platform lays over its picture while its controls are up. Theirs is
        // `@color/black_20`; this is that value.
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.20f)))
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundControl(26.dp, onBack10) { IconSkip(15.dp, back = true) }
            Spacer(Modifier.width(10.dp))
            RoundControl(30.dp, onToggle) {
                if (playing) IconPause(15.dp) else IconPlay(15.dp, Color.White)
            }
            Spacer(Modifier.width(10.dp))
            RoundControl(26.dp, onForward10) { IconSkip(15.dp, back = false) }
        }
        // Back to the page: top-LEFT, where the platform and the reference app both put it.
        if (onExpand != null) {
            Box(Modifier.align(Alignment.TopStart).padding(3.dp)) {
                RoundControl(24.dp, onExpand) { IconExpand(12.dp) }
            }
        }
        // Stop the film: top-RIGHT, likewise.
        if (onClose != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(3.dp)) {
                RoundControl(24.dp, onClose) { IconClose(12.dp, Color.White) }
            }
        }
    }
}

/** One round control on the floating window, the size the platform's own actions are. */
@Composable
private fun RoundControl(size: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The system's floating window: **the picture, and nothing else**.
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের PIP Screen টা কেমন যেনো হয়েছে পার্ফেক্ট হয় নাই একদমই”* —
 * and his screenshot shows why: the whole page was being shrunk into the window, so what
 * the window held was a black page with the Download pill across the middle of it. The
 * platform draws no chrome of its own in there, so anything of ours in the window is
 * something covering a two-inch picture. This is the picture, edge to edge, alone.
 */
@Composable
fun PipStage() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The platform sizes its window to the shape we asked for, but a phone maker's own
        // rounding can still leave the window a pixel or two off the film's ratio, and a
        // SurfaceView at fillMaxSize would stretch the frame into it. Fitted here too, so
        // nothing in the app can ever show a stretched picture.
        FittedPicture(PlaybackHost.aspect, Modifier.fillMaxSize())
        HostCue(windowCueSp(Settings.subtitleSize), Modifier.matchParentSize().padding(bottom = 4.dp))
        /*
         * THE WINDOW SAYS WHEN IT IS LOADING (owner, 2026-09-29)
         * ---------------------------------------------------------------------------
         * *“ওইটুকু সময় কি আমাদের PIP তে লোডিং দেখানো ঠিক হবে”* — yes: YouTube, Netflix and
         * MovieBox all draw a small spinner on a floating window that is waiting for data,
         * and a still picture with no sign is what reads as broken. Held back 400 ms so a
         * seek inside the buffer (the usual ±10 s) never flashes one.
         */
        var showWait by remember { mutableStateOf(false) }
        val waiting = !PlaybackHost.ready && !PlaybackHost.failed && !PlaybackHost.ended && PlaybackHost.target != null
        LaunchedEffect(waiting) {
            if (!waiting) { showWait = false; return@LaunchedEffect }
            delay(400); showWait = true
        }
        if (showWait) {
            Box(Modifier.matchParentSize(), Alignment.Center) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                    Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

internal fun screenBrightnessNow(context: android.content.Context): Float = runCatching {
    android.provider.Settings.System.getInt(
        context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS,
    ) / 255f
}.getOrDefault(0.5f).coerceIn(0f, 1f)

private fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    return if (h > 0) String.format("%d:%02d:%02d", h, (t % 3600) / 60, t % 60)
    else String.format("%d:%02d", t / 60, t % 60)
}

/**
 * THEIR PROGRESS BAR, AND THE ONLY ONE IN THE APP
 * -----------------------------------------------------------------------------
 * A hairline, the played part in our red, one round dot on it — no Material slider with
 * its thick track and its big thumb. Drawn once here and used by the small picture and by
 * the full screen alike, so the same film cannot have two different bars (the owner's
 * point of 2026-09-18 about the two screens not matching).
 */
@Composable
internal fun ScrubBar(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onDragging: (Boolean) -> Unit = {},
    thickness: Dp = 2.5.dp,
    dot: Dp = 9.dp,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    // Keep the knob at the dropped place until the player reports a position
    // near it; clearing at once made it jump back, then forward again.
    LaunchedEffect(position, dragFraction) {
        val f = dragFraction ?: return@LaunchedEffect
        if (duration > 0 && kotlin.math.abs(position - (f * duration).toLong()) < 1500L) dragFraction = null
    }
    LaunchedEffect(dragFraction) {
        if (dragFraction != null) { kotlinx.coroutines.delay(2500); dragFraction = null }
    }
    Box(
        modifier.height(20.dp)
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o -> onDragging(true); dragFraction = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        dragFraction?.let { onSeek((it * duration).toLong()) }
                        onDragging(false)
                    },
                    onDragCancel = { dragFraction = null; onDragging(false) },
                ) { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                detectTapGestures { o ->
                    val f = (o.x / size.width).coerceIn(0f, 1f)
                    onSeek((f * duration).toLong())
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val f = dragFraction ?: (if (duration > 0) position.toFloat() / duration else 0f).coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxWidth().height(thickness).clip(RoundedCornerShape(thickness))
                .background(Color.White.copy(alpha = 0.30f))
        )
        Box(
            Modifier.fillMaxWidth(f).height(thickness).clip(RoundedCornerShape(thickness))
                .background(MbBarFill)
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The knob can never sit left of the bar's start (owner's phone,
            // 2026-12-04: two "Padding must be non-negative" crashes on his
            // A207F): on a first or transitional measure the bar can be
            // narrower than its own knob, and the subtraction then goes
            // negative — the Live player's own bar already coerces this.
            val x = ((maxWidth - dot) * f).coerceAtLeast(0.dp)
            Box(Modifier.padding(start = x).size(dot).clip(CircleShape).background(Color.White))
            // While dragging, the target time rides in a bubble above the
            // knob (owner, 2026-12-15): where you will land, and how far
            // from where you are, before you let go.
            if (dragFraction != null && duration > 0) {
                val target = (f * duration).toLong()
                val deltaSec = (target - position) / 1000
                fun clock(ms: Long): String {
                    val t = (ms / 1000).coerceAtLeast(0)
                    return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, (t % 3600) / 60, t % 60)
                    else "%d:%02d".format(t / 60, t % 60)
                }
                val label = clock(target) + when {
                    deltaSec > 0 -> "  +" + clock(deltaSec * 1000)
                    deltaSec < 0 -> "  -" + clock(-deltaSec * 1000)
                    else -> ""
                }
                val bx = ((maxWidth - 76.dp) * f).coerceAtLeast(0.dp)
                Box(
                    Modifier.offset(x = bx, y = (-34).dp).wrapContentSize(unbounded = true).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 8.dp, vertical = 4.dp),
                ) { Text(label, color = Color.White, fontSize = 12.sp, maxLines = 1) }
            }
        }
    }
}

/** The floating window's caption size for the "Subtitle size" setting (full screen: 12/14/17/20/23sp). */
internal fun windowCueSp(setting: String): Int = when (setting) {
    "Smallest" -> 8
    "Small" -> 9
    "Large" -> 12
    "Largest" -> 13
    else -> 10
}

/** The small picture's caption size for the "Subtitle size" setting. */
internal fun inlineCueSp(setting: String): Int = when (setting) {
    "Smallest" -> 10
    "Small" -> 11
    "Large" -> 14
    "Largest" -> 16
    else -> 12
}

/** The app player's current caption, bottom-centred, at [sizeSp], in the viewer's own look. */
@Composable
private fun HostCue(sizeSp: Int, modifier: Modifier) {
    val cue = PlaybackHost.cueText
    if (cue.isEmpty()) return
    // The same caption look as the full screen (Appearance page, 2026-12-02), read from
    // the same place: [cueStyle]. The shadow stays — on the small picture it is what
    // keeps a caption readable when the viewer has the background box off.
    val style = cueStyle()
    Box(modifier, Alignment.BottomCenter) {
        // The position lifts the whole caption block — band and all — off the
        // bottom edge (owner, fix round 3); the edge and the face ride the
        // same style the full screen reads, so the small picture agrees.
        Box(Modifier.fillMaxWidth().padding(bottom = cueLiftDp(style.positionPct).dp), contentAlignment = Alignment.BottomCenter) {
            if (style.window != null) {
                Box(Modifier.fillMaxWidth().height((sizeSp * 2 + 18).dp).background(style.window))
            }
            Text(
                cue,
                color = style.color,
                fontSize = sizeSp.sp,
                lineHeight = (sizeSp + 3).sp,
                fontFamily = cueFontFamilyResolved(style.font),
                fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 3,
                // "None" means none here too: the old always-on black shadow
                // would undo the viewer's own pick.
                style = androidx.compose.ui.text.TextStyle(
                    shadow = edgeShadow(style.edge, style.edgeColor),
                ),
                modifier = (if (style.bg) {
                    Modifier.clip(RoundedCornerShape(4.dp))
                        .background(style.bgColor)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                } else Modifier.padding(horizontal = 12.dp)),
            )
        }
    }
}

/** The Activity behind a Compose context, unwrapping ContextWrappers (themes, locale wrappers ...). */
internal fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}


