package com.github.kr328.clash.spatial

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ui.Semantic
import com.github.kr328.clash.spatial.ui.Tones
import com.github.kr328.clash.core.util.trafficTotal
import com.github.kr328.clash.remote.Broadcasts
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.remote.StatusClient
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService
import com.github.kr328.clash.util.withClash
import com.github.kr328.clash.util.withProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Clash state as one window sees it. Every window keeps its own copy, fed by the same broadcasts. */
@Stable
class ClashStatus {
    var running by mutableStateOf(false)
        internal set

    /** False until [running] has been read from the status provider once. */
    var known by mutableStateOf(false)
        internal set
    var stopReason by mutableStateOf<String?>(null)
        internal set
    var activeProfile by mutableStateOf<String?>(null)
        internal set

    /** Total forwarded traffic; null while stopped. */
    var traffic by mutableStateOf<String?>(null)
        internal set

    /** Last user-facing error of an action started from this window. */
    var message by mutableStateOf<String?>(null)
        internal set
}

@Composable
fun ClashStatus.statusText(): String {
    val reason = stopReason
    return when {
        running -> stringResource(R.string.status_running)
        reason != null -> stringResource(R.string.status_stopped_with_reason, reason)
        else -> stringResource(R.string.status_stopped)
    }
}

/** Running or stopped, without the reason: for headings next to a [stateColor] dot. */
@Composable
fun ClashStatus.stateText(): String =
    stringResource(if (running) R.string.status_running else R.string.status_stopped)

/** Green while running, red when stopped by an error, grey otherwise. */
@Composable
fun ClashStatus.stateColor(): Color = when {
    running -> Semantic.positive
    stopReason != null -> Semantic.negative
    else -> Tones.Tertiary
}

@Composable
fun ClashStatus.profileText(): String {
    val profile = activeProfile
    return if (profile != null) {
        stringResource(R.string.active_profile, profile)
    } else {
        stringResource(R.string.no_active_profile)
    }
}

/** Reads the running state straight from the :background status provider (no broadcasts). */
private class RunningProbe(private val context: Context, private val status: ClashStatus) {
    /** Same running check as the phone app: the status provider reports a loaded profile. */
    suspend fun refresh() {
        status.running =
            withContext(Dispatchers.IO) { StatusClient(context).currentProfile() } != null
        status.known = true
    }

    /** After a start/stop request, re-checks every 200 ms for up to 5 s until it took effect. */
    suspend fun follow(expected: Boolean) {
        repeat(25) {
            refresh()
            if (status.running == expected) return
            delay(200)
        }
    }
}

/**
 * True once, at the first start of the VPN while notifications are not allowed. App store
 * rules (PICO): no permission prompt before the feature that needs it is used, and no repeated
 * prompts; after that the user changes it in the system settings.
 */
private fun Context.shouldAskNotificationPermission(): Boolean {
    val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) return false

    val prefs = getSharedPreferences("permissions", Context.MODE_PRIVATE)
    if (prefs.getBoolean(KEY_NOTIFICATIONS_ASKED, false)) return false
    prefs.edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply()
    return true
}

private const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"

class ClashControl(
    val status: ClashStatus,
    /** Starts or stops Clash; may first ask for VPN consent in this window. */
    val setEnabled: (Boolean) -> Unit,
    /** Re-reads the selected profile (suspends until the :background service is bound). */
    val refreshActiveProfile: suspend () -> Unit,
)

/**
 * State and start/stop action for one window (main window or toggle card).
 * Must be called from that window's content, so the VPN consent dialog is launched by its activity.
 */
@Composable
fun rememberClashControl(): ClashControl {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = remember { ClashStatus() }
    val probe = remember(context, status) { RunningProbe(context, status) }

    val vpnConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            context.startClashService()
            scope.launch { probe.follow(expected = true) }
        } else {
            status.message = context.getString(R.string.vpn_permission_denied)
        }
    }

    // Starts the service, first asking for VPN consent if this app is not yet the VPN.
    val startService: () -> Unit = {
        val vpnRequest = context.startClashService()
        if (vpnRequest == null) {
            scope.launch { probe.follow(expected = true) }
        } else {
            try {
                vpnConsent.launch(vpnRequest)
            } catch (e: ActivityNotFoundException) {
                status.message = context.getString(R.string.unable_to_start_vpn)
            }
        }
    }

    // The service starts whatever the answer: the permission only shows its notification
    // (and lets PICO OS show the app's toasts).
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { startService() }

    val control = remember(status, vpnConsent) {
        val refreshActiveProfile: suspend () -> Unit = {
            status.activeProfile = withProfile { queryActive() }?.name
        }

        ClashControl(
            status = status,
            setEnabled = { enabled ->
                status.message = null

                if (!enabled) {
                    context.stopClashService()
                    scope.launch { probe.follow(expected = false) }
                } else {
                    scope.launch {
                        // Same precondition as the phone app: an imported profile must be selected.
                        val active = withProfile { queryActive() }
                        if (active == null || !active.imported) {
                            status.message = context.getString(R.string.no_profile_selected)
                            return@launch
                        }

                        if (context.shouldAskNotificationPermission()) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            startService()
                        }
                    }
                }
            },
            refreshActiveProfile = refreshActiveProfile,
        )
    }

    // The selected profile changes from other windows too (profile list, link import), and
    // the broadcasts announcing it may be held by PICO OS, so it is re-read every 2 s.
    LaunchedEffect(control) {
        while (isActive) {
            control.refreshActiveProfile()
            delay(2000)
        }
    }

    // PICO OS 6.3 can hold broadcasts to a foreground app indefinitely (seen on a Swan:
    // "not runnable because INFINITE_DEFER"), so the running state is polled as well and
    // the broadcasts below are only a faster path.
    LaunchedEffect(probe) {
        while (isActive) {
            probe.refresh()
            delay(1000)
        }
    }

    // Total forwarded traffic, refreshed every second while running (same cadence as the phone app).
    LaunchedEffect(status.running) {
        if (!status.running) {
            status.traffic = null
            return@LaunchedEffect
        }

        // A start usually comes with a profile load; broadcasts announcing it may not arrive.
        control.refreshActiveProfile()

        while (isActive) {
            status.traffic = withClash { queryTrafficTotal() }.trafficTotal()
            delay(1000)
        }
    }

    DisposableEffect(Unit) {
        val observer = object : Broadcasts.Observer {
            override fun onServiceRecreated() {
                status.running = false
            }

            override fun onStarted() {
                status.running = true
                status.stopReason = null
            }

            override fun onStopped(cause: String?) {
                status.running = false
                status.stopReason = cause
            }

            override fun onProfileChanged() {
                scope.launch { control.refreshActiveProfile() }
            }

            override fun onProfileUpdateCompleted(uuid: UUID?) = Unit

            override fun onProfileUpdateFailed(uuid: UUID?, reason: String?) = Unit

            override fun onProfileLoaded() {
                scope.launch { control.refreshActiveProfile() }
            }
        }

        Remote.broadcasts.addObserver(observer)

        onDispose {
            Remote.broadcasts.removeObserver(observer)
        }
    }

    return control
}
