package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * MH Tube's Wellbeing, Flow's whole system in our own code: the watch
 * time card, bedtime reminder (daily alarm), break reminder (counts
 * only while the app is on screen; five minutes away resets it) and
 * the daily limit guard (counts real playing time through the one
 * registered player in [TubeBackgroundPlay], warns five minutes
 * before, pauses at the limit and stands the Time's up page up).
 * Flow's reminder titles carry emoji; ours do not (owner rule).
 * Android Auto is not detected here, so the limit pauses there too —
 * a named gap, not a silent one.
 */
object TubeWellbeing {
    private const val PREF = "mh_tube_wellbeing"
    private const val CHANNEL = "mh_tube_reminders"
    private const val ID_BEDTIME = 71_001
    private const val ID_BREAK = 71_002
    private const val ID_WARN = 71_003
    private const val ID_LIMIT = 71_004
    private const val WARN_MS = 5 * 60_000L
    private const val KEEP_MS = 15 * 60_000L

    private var appContext: Context? = null
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private var awaySince = 0L

    // Daily limit tally, one local day at a time.
    private var tallyDay = -1L
    private var playedMs = 0L
    private var extraMs = 0L
    private var warned = false
    private var reached = false
    private var segmentStart = 0L
    private var counting = false

    /** The Time's up page stands (MainActivity draws it, never over PiP). */
    var timesUp by mutableStateOf(false)
        private set

    // Break reminder count, foreground time only.
    private var breakAccumMs = 0L
    private var breakSegmentStart = 0L

    fun install(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        loadTally()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    foreground = true
                    if (awaySince > 0L &&
                        SystemClock.elapsedRealtime() - awaySince >= 5 * 60_000L
                    ) {
                        breakAccumMs = 0L
                    }
                    awaySince = 0L
                    scheduleBreak()
                }

                override fun onStop(owner: LifecycleOwner) {
                    foreground = false
                    awaySince = SystemClock.elapsedRealtime()
                    bankBreak()
                    handler.removeCallbacks(breakFire)
                }
            },
        )
        scheduleBedtime()
        onPlaybackChanged()
    }

    // ---- Daily limit guard -------------------------------------------

    private fun today(): Long {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun rollDay() {
        val day = today()
        if (tallyDay == day) return
        if (tallyDay > day) return // clock moved back: keep stored day
        tallyDay = day
        playedMs = 0L
        extraMs = 0L
        warned = false
        reached = false
        timesUp = false
        saveTally()
    }

    private fun loadTally() {
        val sp = appContext?.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            ?: return
        tallyDay = sp.getLong("day", -1L)
        playedMs = sp.getLong("played", 0L)
        extraMs = sp.getLong("extra", 0L)
        warned = sp.getBoolean("warned", false)
        reached = sp.getBoolean("reached", false)
        rollDay()
    }

    private fun saveTally() {
        appContext?.getSharedPreferences(PREF, Context.MODE_PRIVATE)?.edit()
            ?.putLong("day", tallyDay)
            ?.putLong("played", playedMs)
            ?.putLong("extra", extraMs)
            ?.putBoolean("warned", warned)
            ?.putBoolean("reached", reached)
            ?.apply()
    }

    private fun limitMs(): Long =
        TubeSettingsStore.dailyLimitMinutes * 60_000L + extraMs

    /** Played so far today, the live segment included. */
    fun watchedTodayMs(): Long {
        rollDay()
        return playedMs + if (counting) {
            SystemClock.elapsedRealtime() - segmentStart
        } else {
            0L
        }
    }

    fun limitTodayMs(): Long = limitMs()

    /** The limit already ran out today (the 30-second wait rule). */
    fun ranOutToday(): Boolean {
        rollDay()
        return TubeSettingsStore.dailyLimitEnabled && reached &&
            watchedTodayMs() >= limitMs()
    }

    private fun shouldCount(): Boolean {
        if (!TubeSettingsStore.dailyLimitEnabled) return false
        val player = TubeBackgroundPlay.player ?: return false
        if (!player.isPlaying) return false
        val now = TubeBackgroundPlay.nowPlaying ?: return false
        return !now.isMusic || TubeSettingsStore.dailyLimitCountMusic
    }

    /** The registered player or its playing state changed. */
    fun onPlaybackChanged() {
        if (appContext == null) return
        rollDay()
        val want = shouldCount()
        if (want && !counting) {
            counting = true
            segmentStart = SystemClock.elapsedRealtime()
        } else if (!want && counting) {
            bankSegment()
        }
        scheduleGuard()
    }

    /** A wellbeing setting changed: re-arm everything it drives. */
    fun onSettingsChanged() {
        if (appContext == null) return
        rollDay()
        if (counting && !shouldCount()) bankSegment()
        if (!counting && shouldCount()) {
            counting = true
            segmentStart = SystemClock.elapsedRealtime()
        }
        scheduleGuard()
        scheduleBedtime()
        breakAccumMs = 0L
        breakSegmentStart = SystemClock.elapsedRealtime()
        scheduleBreak()
    }

    private fun bankSegment() {
        if (!counting) return
        playedMs += SystemClock.elapsedRealtime() - segmentStart
        counting = false
        saveTally()
    }

    private val guardTick = Runnable { guardCheck() }

    private fun scheduleGuard() {
        handler.removeCallbacks(guardTick)
        if (!counting) return
        val left = limitMs() - watchedTodayMs()
        val midnight = msToMidnight()
        val delayMs = when {
            left <= 0L -> 0L
            !warned && left > WARN_MS -> minOf(left - WARN_MS, midnight)
            else -> minOf(left, midnight)
        }
        handler.postDelayed(guardTick, delayMs.coerceAtLeast(0L))
    }

    private fun msToMidnight(): Long {
        val c = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return (c.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1_000L) + 1_000L
    }

    private fun guardCheck() {
        if (!counting) return
        rollDay()
        if (!TubeSettingsStore.dailyLimitEnabled) {
            bankSegment()
            return
        }
        val left = limitMs() - watchedTodayMs()
        when {
            left <= 0L -> {
                bankSegment()
                reached = true
                saveTally()
                val now = TubeBackgroundPlay.nowPlaying
                if (now == null || !now.isMusic ||
                    TubeSettingsStore.dailyLimitCountMusic
                ) {
                    TubeBackgroundPlay.player?.pause()
                }
                timesUp = true
                if (!foreground) {
                    post(
                        ID_LIMIT, "Time's up",
                        "You reached your daily limit, so playback is paused.",
                    )
                }
            }
            left <= WARN_MS && !warned -> {
                warned = true
                saveTally()
                post(
                    ID_WARN, "5 minutes left today",
                    "Your daily limit is almost up.",
                )
                scheduleGuard()
            }
            else -> scheduleGuard()
        }
    }

    fun closeTimesUp() {
        timesUp = false
    }

    /** Keep watching: the overrun plus exactly fifteen more minutes. */
    fun keepWatching() {
        rollDay()
        val overrun = (watchedTodayMs() - limitMs()).coerceAtLeast(0L)
        extraMs += overrun + KEEP_MS
        warned = false
        saveTally()
        timesUp = false
        onPlaybackChanged()
    }

    // ---- Break reminder ----------------------------------------------

    private val breakFire = Runnable {
        if (!TubeSettingsStore.breakReminderEnabled || !foreground) return@Runnable
        post(ID_BREAK, "Take a break!", "You've been watching for a while.")
        breakAccumMs = 0L
        breakSegmentStart = SystemClock.elapsedRealtime()
        scheduleBreak()
    }

    private fun bankBreak() {
        if (breakSegmentStart > 0L) {
            breakAccumMs += SystemClock.elapsedRealtime() - breakSegmentStart
            breakSegmentStart = 0L
        }
    }

    private fun scheduleBreak() {
        handler.removeCallbacks(breakFire)
        if (!foreground || !TubeSettingsStore.breakReminderEnabled) return
        if (breakSegmentStart == 0L) {
            breakSegmentStart = SystemClock.elapsedRealtime()
        }
        val total = TubeSettingsStore.breakFrequencyMinutes * 60_000L
        val left = (total - breakAccumMs).coerceAtLeast(0L)
        handler.postDelayed(breakFire, left)
    }

    // ---- Bedtime reminder --------------------------------------------

    private fun bedtimeIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, ID_BEDTIME,
            Intent(context, TubeBedtimeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun scheduleBedtime() {
        val context = appContext ?: return
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = bedtimeIntent(context)
        alarm.cancel(pending)
        if (!TubeSettingsStore.bedtimeEnabled) return
        val start = TubeSettingsStore.bedtimeStartMinutes
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, start / 60)
            set(Calendar.MINUTE, start % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarm.canScheduleExactAlarms()
        if (exact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun onBedtimeAlarm(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        TubeSettingsStore.init(context.applicationContext)
        if (TubeSettingsStore.bedtimeEnabled) {
            post(
                ID_BEDTIME, "It's bedtime!",
                "Time to wind down based on your schedule.",
            )
        }
        // Flow re-arms on profile reconcile and can miss a day; ours
        // reschedules here so the reminder truly repeats daily.
        scheduleBedtime()
    }

    // ---- Notifications -----------------------------------------------

    private fun post(id: Int, title: String, text: String) {
        val context = appContext ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL, "Reminders",
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = "Bedtime and break reminders"
                        setShowBadge(true)
                    },
                )
            }
        }
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notice)
        }
    }
}

/** The bedtime alarm lands here; the next day is armed at once. */
class TubeBedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        TubeWellbeing.onBedtimeAlarm(context)
    }
}

/** Flow's spent-time words: "2 hr 5 min", "5 min", "0 min". */
internal fun tubeSpentLabel(ms: Long): String {
    val minutes = (ms / 60_000L).toInt()
    return if (minutes >= 60) {
        "${minutes / 60} hr ${minutes % 60} min"
    } else {
        "$minutes min"
    }
}

private fun tubeClockLabel(context: Context, minutesOfDay: Int): String {
    val c = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
        set(Calendar.MINUTE, minutesOfDay % 60)
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(c.time)
}

/** Flow's Time's up page, over everything except the PiP window. */
@Composable
fun TubeTimesUpScreen() {
    var waitLeft by remember { mutableIntStateOf(30) }
    LaunchedEffect(Unit) {
        while (waitLeft > 0) {
            delay(1_000)
            waitLeft -= 1
        }
    }
    BackHandler { TubeWellbeing.closeTimesUp() }
    Box(
        Modifier.fillMaxSize().background(MhBg).padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(88.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MhCard),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.HourglassBottom,
                    contentDescription = null,
                    tint = MhTubeAccent,
                    modifier = Modifier.size(44.dp),
                )
            }
            Text(
                "Time's up",
                color = MhTextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                "You watched ${tubeSpentLabel(TubeWellbeing.watchedTodayMs())} " +
                    "today. Your daily limit is " +
                    "${tubeSpentLabel(TubeWellbeing.limitTodayMs())}.",
                color = MhTextSecondary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = { TubeWellbeing.closeTimesUp() },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MhTubeAccent,
                    contentColor = Color.White,
                ),
            ) {
                Text("Close")
            }
            OutlinedButton(
                onClick = { TubeWellbeing.keepWatching() },
                enabled = waitLeft == 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (waitLeft > 0) {
                        "Keep watching in $waitLeft s"
                    } else {
                        "Keep watching"
                    },
                    color = if (waitLeft > 0) MhTextDim else MhTextPrimary,
                )
            }
            Text(
                "Keep watching adds 15 minutes.",
                color = MhTextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private data class WellbeingDay(val startMs: Long, val seconds: Long)

private fun wellbeingWeek(): List<WellbeingDay> {
    val sessions = TubeWatchStatsStore.sessions
    val days = (6 downTo 0).map { back ->
        val c = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -back)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        c.timeInMillis
    }
    return days.mapIndexed { index, start ->
        val end = if (index < days.lastIndex) {
            days[index + 1]
        } else {
            start + 24 * 3_600_000L
        }
        WellbeingDay(
            start,
            sessions.filter { it.startedAt in start until end }
                .sumOf { it.secondsWatched },
        )
    }
}

@Composable
private fun TubeWatchTimeCard() {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val c = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            delay((c.timeInMillis - System.currentTimeMillis()).coerceAtLeast(1_000L))
            tick = System.currentTimeMillis()
        }
    }
    val week = remember(tick, TubeWatchStatsStore.sessions) { wellbeingWeek() }
    var picked by remember { mutableStateOf<Long?>(null) }
    val chosen = week.firstOrNull { it.startMs == picked } ?: week.last()
    val haptics = LocalHapticFeedback.current
    val dayLabel = when (chosen.startMs) {
        week.last().startMs -> "Today"
        week[week.lastIndex - 1].startMs -> "Yesterday"
        else -> SimpleDateFormat("EEEE", Locale.getDefault())
            .format(Date(chosen.startMs))
    }
    val weekSeconds = week.sumOf { it.seconds }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(28.dp)).background(MhCard)
            .padding(20.dp),
    ) {
        Text(dayLabel, color = MhTextSecondary, fontSize = 14.sp)
        Text(
            tubeSpentLabel(chosen.seconds * 1_000L),
            color = MhTextPrimary,
            fontSize = 36.sp,
        )
        Text(
            "Daily average ${tubeSpentLabel(weekSeconds * 1_000L / 7)} · " +
                "${tubeSpentLabel(weekSeconds * 1_000L)} this week",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(20.dp))
        if (weekSeconds == 0L) {
            Box(
                Modifier.fillMaxWidth().height(132.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No watch data yet",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            }
        } else {
            val max = week.maxOf { it.seconds }.coerceAtLeast(1L)
            Row(
                Modifier.fillMaxWidth().height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                week.forEach { day ->
                    val isChosen = day.startMs == chosen.startMs
                    Column(
                        Modifier.weight(1f).clickable {
                            haptics.performHapticFeedback(
                                HapticFeedbackType.TextHandleMove,
                            )
                            picked = if (day.startMs == week.last().startMs) {
                                null
                            } else {
                                day.startMs
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        val fraction = (day.seconds.toFloat() / max)
                            .coerceAtLeast(0.02f)
                        Box(
                            Modifier.fillMaxWidth(0.6f)
                                .height((132f * fraction).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isChosen) MhTubeAccent else MhTextDim,
                                ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            SimpleDateFormat("EEEEE", Locale.getDefault())
                                .format(Date(day.startMs)),
                            color = if (isChosen) {
                                MhTubeAccent
                            } else {
                                MhTextSecondary
                            },
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WellbeingSwitchRow(
    icon: ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = MhTextSecondary, modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = MhTextPrimary, fontSize = 16.sp)
            Text(
                body, color = MhTextSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MhTubeAccent,
                checkedThumbColor = Color.White,
            ),
            thumbContent = {
                Icon(
                    imageVector = if (checked) {
                        Icons.Rounded.Check
                    } else {
                        Icons.Rounded.Close
                    },
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

@Composable
private fun WellbeingChoiceRow(
    icon: ImageVector,
    title: String,
    body: String?,
    value: String,
    onTap: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = MhTextSecondary, modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = MhTextPrimary, fontSize = 16.sp)
            if (body != null) {
                Text(
                    body, color = MhTextSecondary, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Text(value, color = MhTextSecondary, fontSize = 14.sp)
    }
}

@Composable
private fun WellbeingFooter(text: String) {
    Text(
        text,
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(
            start = 32.dp, end = 16.dp, top = 6.dp, bottom = 8.dp,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WellbeingTimeDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinutes / 60,
        initialMinute = initialMinutes % 60,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    var keyboard by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Choose time",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { keyboard = !keyboard }) {
                    Icon(
                        if (keyboard) Icons.Outlined.Schedule
                        else Icons.Outlined.Keyboard,
                        contentDescription = null,
                        tint = MhTextSecondary,
                    )
                }
            }
        },
        text = {
            if (keyboard) TimeInput(state = state)
            else TimePicker(state = state)
        },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) {
                Text("Confirm", color = MhTubeAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextSecondary)
            }
        },
    )
}

@Composable
private fun WellbeingOptionsDialog(
    title: String,
    description: String,
    options: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(title, color = MhTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(description, color = MhTextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                options.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { onPick(option) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option, color = MhTextPrimary, fontSize = 15.sp)
                        Spacer(Modifier.weight(1f))
                        if (option == selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = MhTubeAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextSecondary)
            }
        },
    )
}

/** A limit change that loosens a ran-out day waits thirty seconds. */
@Composable
private fun WellbeingWaitDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var waitLeft by remember { mutableIntStateOf(30) }
    LaunchedEffect(Unit) {
        while (waitLeft > 0) {
            delay(1_000)
            waitLeft -= 1
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text(
                "Change your limit?",
                color = MhTextPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                "Your limit already ran out today, so changing it " +
                    "takes a short wait.",
                color = MhTextSecondary,
                fontSize = 14.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = waitLeft == 0) {
                Text(
                    if (waitLeft > 0) "Wait $waitLeft s" else "Change",
                    color = if (waitLeft > 0) MhTextDim else MhTubeAccent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextSecondary)
            }
        },
    )
}

/** Flow's Wellbeing page: card, bedtime, break, daily limit. */
@Composable
fun TubeWellbeingPage() {
    val context = LocalContext.current
    var pendingEnable by remember { mutableStateOf<String?>(null) }
    var bedtimeStartOpen by remember { mutableStateOf(false) }
    var wakeOpen by remember { mutableStateOf(false) }
    var frequencyOpen by remember { mutableStateOf(false) }
    var limitOpen by remember { mutableStateOf(false) }
    var waitAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun enable(kind: String) {
        when (kind) {
            "bedtime" -> TubeSettingsStore.setBedtimeEnabled(true)
            "break" -> TubeSettingsStore.setBreakReminderEnabled(true)
            "limit" -> TubeSettingsStore.setDailyLimitEnabled(true)
        }
        TubeWellbeing.onSettingsChanged()
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val kind = pendingEnable
        pendingEnable = null
        if (kind == null) return@rememberLauncherForActivityResult
        if (granted || kind == "limit") {
            enable(kind)
        }
        if (!granted) {
            Toast.makeText(
                context,
                "Allow notifications to get reminders",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun askEnable(kind: String) {
        val needs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needs) {
            pendingEnable = kind
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enable(kind)
        }
    }

    fun guarded(action: () -> Unit) {
        if (TubeWellbeing.ranOutToday()) waitAction = action else action()
    }

    Column(Modifier.fillMaxWidth()) {
        TubeWatchTimeCard()
        Text(
            "Based on your watch history in MH Tube. Actual use may " +
                "differ.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard)
                .padding(16.dp),
        )
        Text(
            "Tools to manage your time",
            color = MhTubeAccent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(
                start = 32.dp, end = 16.dp, top = 26.dp, bottom = 4.dp,
            ),
        )

        // Bedtime.
        val bedtimeOn = TubeSettingsStore.bedtimeEnabled
        val sleepMs = ((TubeSettingsStore.wakeMinutes -
            TubeSettingsStore.bedtimeStartMinutes + 1440) % 1440) * 60_000L
        WellbeingSwitchRow(
            icon = Icons.Outlined.Bedtime,
            title = "Bedtime Reminder",
            body = if (bedtimeOn) {
                "Sleep window: ${tubeSpentLabel(sleepMs)}"
            } else {
                "Get notified when it's time to sleep"
            },
            checked = bedtimeOn,
            onChange = { on ->
                if (on) askEnable("bedtime") else {
                    TubeSettingsStore.setBedtimeEnabled(false)
                    TubeWellbeing.onSettingsChanged()
                }
            },
        )
        if (bedtimeOn) {
            WellbeingChoiceRow(
                icon = Icons.Outlined.Alarm,
                title = "Bedtime Start",
                body = null,
                value = tubeClockLabel(
                    context, TubeSettingsStore.bedtimeStartMinutes,
                ),
                onTap = { bedtimeStartOpen = true },
            )
            WellbeingChoiceRow(
                icon = Icons.Outlined.WbSunny,
                title = "Wake Up Time",
                body = null,
                value = tubeClockLabel(
                    context, TubeSettingsStore.wakeMinutes,
                ),
                onTap = { wakeOpen = true },
            )
        }
        WellbeingFooter("A notification will be sent at start time.")

        // Break reminder.
        val breakOn = TubeSettingsStore.breakReminderEnabled
        WellbeingSwitchRow(
            icon = Icons.Outlined.FreeBreakfast,
            title = "Break Reminder",
            body = "Take regular breaks while watching",
            checked = breakOn,
            onChange = { on ->
                if (on) askEnable("break") else {
                    TubeSettingsStore.setBreakReminderEnabled(false)
                    TubeWellbeing.onSettingsChanged()
                }
            },
        )
        if (breakOn) {
            WellbeingChoiceRow(
                icon = Icons.Outlined.Timer,
                title = "Reminder frequency",
                body = "How often to remind you",
                value = "Every ${TubeSettingsStore.breakFrequencyMinutes} min",
                onTap = { frequencyOpen = true },
            )
        }

        // Daily limit.
        val limitOn = TubeSettingsStore.dailyLimitEnabled
        WellbeingSwitchRow(
            icon = Icons.Outlined.HourglassBottom,
            title = "Daily limit",
            body = "Pause videos after a set time each day",
            checked = limitOn,
            onChange = { on ->
                if (on) askEnable("limit") else guarded {
                    TubeSettingsStore.setDailyLimitEnabled(false)
                    TubeWellbeing.onSettingsChanged()
                }
            },
        )
        if (limitOn) {
            WellbeingChoiceRow(
                icon = Icons.Outlined.Timelapse,
                title = "Limit",
                body = "How long videos can play each day",
                value = tubeSpentLabel(
                    TubeSettingsStore.dailyLimitMinutes * 60_000L,
                ),
                onTap = { limitOpen = true },
            )
            WellbeingSwitchRow(
                icon = Icons.Outlined.MusicNote,
                title = "Count music too",
                body = "Music counts toward the limit and pauses with it",
                checked = TubeSettingsStore.dailyLimitCountMusic,
                onChange = { on ->
                    val apply = {
                        TubeSettingsStore.setDailyLimitCountMusic(on)
                        TubeWellbeing.onSettingsChanged()
                    }
                    if (!on) guarded(apply) else apply()
                },
            )
        }
        WellbeingFooter(
            "Counts the time videos play, Shorts, picture-in-picture " +
                "and background play included.",
        )
        Spacer(Modifier.height(24.dp))
    }

    if (bedtimeStartOpen) {
        WellbeingTimeDialog(
            initialMinutes = TubeSettingsStore.bedtimeStartMinutes,
            onDismiss = { bedtimeStartOpen = false },
            onPick = { minutes ->
                TubeSettingsStore.setBedtimeStartMinutes(minutes)
                TubeWellbeing.onSettingsChanged()
                bedtimeStartOpen = false
            },
        )
    }
    if (wakeOpen) {
        WellbeingTimeDialog(
            initialMinutes = TubeSettingsStore.wakeMinutes,
            onDismiss = { wakeOpen = false },
            onPick = { minutes ->
                TubeSettingsStore.setWakeMinutes(minutes)
                TubeWellbeing.onSettingsChanged()
                wakeOpen = false
            },
        )
    }
    if (frequencyOpen) {
        val options = TubeSettingsStore.BREAK_FREQUENCIES
        WellbeingOptionsDialog(
            title = "Frequency",
            description = "How often to remind you",
            options = options.map {
                if (it == 1) "Every 1 minute" else "Every $it minutes"
            },
            selected = "Every ${TubeSettingsStore.breakFrequencyMinutes} " +
                if (TubeSettingsStore.breakFrequencyMinutes == 1) {
                    "minute"
                } else {
                    "minutes"
                },
            onDismiss = { frequencyOpen = false },
            onPick = { picked ->
                options.firstOrNull {
                    picked == if (it == 1) {
                        "Every 1 minute"
                    } else {
                        "Every $it minutes"
                    }
                }?.let {
                    TubeSettingsStore.setBreakFrequencyMinutes(it)
                    TubeWellbeing.onSettingsChanged()
                }
                frequencyOpen = false
            },
        )
    }
    if (limitOpen) {
        val options = (15..480 step 15).toList()
        WellbeingOptionsDialog(
            title = "Limit",
            description = "How long videos can play each day",
            options = options.map { tubeSpentLabel(it * 60_000L) },
            selected = tubeSpentLabel(
                TubeSettingsStore.dailyLimitMinutes * 60_000L,
            ),
            onDismiss = { limitOpen = false },
            onPick = { picked ->
                val minutes = options.firstOrNull {
                    tubeSpentLabel(it * 60_000L) == picked
                }
                limitOpen = false
                if (minutes != null &&
                    minutes != TubeSettingsStore.dailyLimitMinutes
                ) {
                    val apply = {
                        TubeSettingsStore.setDailyLimitMinutes(minutes)
                        TubeWellbeing.onSettingsChanged()
                    }
                    // Lowering a ran-out limit waits; raising never does.
                    if (minutes < TubeSettingsStore.dailyLimitMinutes) {
                        guarded(apply)
                    } else {
                        apply()
                    }
                }
            },
        )
    }
    waitAction?.let { action ->
        WellbeingWaitDialog(
            onDismiss = { waitAction = null },
            onConfirm = {
                waitAction = null
                action()
            },
        )
    }
}
