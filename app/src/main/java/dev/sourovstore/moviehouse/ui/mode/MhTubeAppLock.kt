package dev.sourovstore.moviehouse.ui.mode

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH Tube's app lock, Flow's Security system in our own code: it locks
 * at the first start of the process and after the app has been away
 * from the screen for the chosen time (elapsedRealtime, so changing
 * the phone's time cannot shorten it; only the first leave counts).
 * Picture-in-picture is not away: the wait starts there, but only
 * opening the full app can lock, so music and PiP keep working. The
 * phone's credential screen is its own activity, and leaving for it
 * is not leaving the app. A lock the phone can no longer ask for,
 * because its screen lock was removed, gives way.
 */
object TubeAppLock : DefaultLifecycleObserver {
    private var appContext: Context? = null
    private var installed = false
    private var leftAt: Long? = null
    private var authenticating = false
    private var checkAfterAuthentication = false

    private val _locked = mutableStateOf<Boolean?>(null)

    /** Null until installed, so nothing is shown before the setting reads. */
    val locked: Boolean? get() = _locked.value

    fun install(context: Context) {
        if (installed) return
        installed = true
        appContext = context.applicationContext
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        _locked.value = TubeSettingsStore.appLockEnabled && isDeviceSecure()
    }

    /** The lock needs a PIN, pattern or password on the phone. */
    fun isDeviceSecure(): Boolean {
        val ctx = appContext ?: return false
        val km = ctx.getSystemService(KeyguardManager::class.java)
        return km?.isDeviceSecure == true
    }

    fun beginAuthentication() {
        authenticating = true
    }

    fun endAuthentication(succeeded: Boolean) {
        authenticating = false
        val check = checkAfterAuthentication
        checkAfterAuthentication = false
        when {
            succeeded -> unlock()
            check -> lockIfAwayTooLong()
        }
    }

    fun unlockIfDeviceInsecure() {
        if (!isDeviceSecure()) unlock()
    }

    /** Turning the lock off in Settings opens the app at once. */
    fun onEnabledChanged(enabled: Boolean) {
        if (!enabled) unlock()
    }

    fun onPictureInPictureChanged(inPip: Boolean) {
        if (inPip) {
            if (leftAt == null) leftAt = now()
        } else {
            lockIfAwayTooLong()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (authenticating) {
            authenticating = false
            checkAfterAuthentication = true
        } else {
            lockIfAwayTooLong()
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (leftAt == null) leftAt = now()
    }

    private fun lockIfAwayTooLong() {
        val from = leftAt ?: return
        leftAt = null
        val delayMs = TubeSettingsStore.appLockDelayMinutes * 60_000L
        if (TubeSettingsStore.appLockEnabled && now() - from >= delayMs &&
            isDeviceSecure()
        ) {
            _locked.value = true
        }
    }

    private fun unlock() {
        leftAt = null
        _locked.value = false
    }

    private fun now(): Long = SystemClock.elapsedRealtime()
}

/**
 * Asks for the phone's own unlock (fingerprint, face or screen lock)
 * through the platform credential screen. [onResult] gets whether it
 * succeeded; a phone with no screen lock answers false at once.
 */
@Composable
fun rememberTubeUnlock(onResult: (Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val succeeded = result.resultCode == Activity.RESULT_OK
        TubeAppLock.endAuthentication(succeeded)
        onResult(succeeded)
    }
    return remember(launcher, context) {
        {
            val km = context.getSystemService(KeyguardManager::class.java)
            val intent = km?.createConfirmDeviceCredentialIntent(
                "Unlock MH Tube", null,
            )
            if (intent == null) {
                TubeAppLock.endAuthentication(false)
                onResult(false)
            } else {
                TubeAppLock.beginAuthentication()
                launcher.launch(intent)
            }
        }
    }
}

/**
 * What stands over everything while locked, at Flow's measures: the
 * phone's prompt opens by itself once per lock, the button opens it
 * again after a cancel, and Back leaves the app rather than reaching
 * the screen underneath.
 */
@Composable
fun TubeAppLockScreen() {
    val context = LocalContext.current
    val unlock = rememberTubeUnlock()
    var prompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        TubeAppLock.unlockIfDeviceInsecure()
        if (!prompted) {
            prompted = true
            unlock()
        }
    }
    BackHandler { (context as? Activity)?.moveTaskToBack(true) }
    Box(
        Modifier.fillMaxSize().background(MhBg).statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(72.dp)
                    .background(MhCard, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MhTubeAccent,
                    modifier = Modifier.size(40.dp),
                )
            }
            Text(
                "MH Tube is locked",
                color = MhTextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                "Use your fingerprint, face or screen lock to open it",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = unlock,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MhTubeAccent,
                ),
            ) {
                Icon(
                    Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Unlock", color = MhTextPrimary)
            }
        }
    }
}
