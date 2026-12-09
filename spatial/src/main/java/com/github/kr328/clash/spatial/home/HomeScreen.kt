package com.github.kr328.clash.spatial.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ClashStatus
import com.github.kr328.clash.spatial.ImportState
import com.github.kr328.clash.spatial.ProfileImports
import com.github.kr328.clash.spatial.describe
import com.github.kr328.clash.spatial.profiles.ProfileList
import com.github.kr328.clash.spatial.profiles.rememberProfileList
import com.github.kr328.clash.spatial.proxies.PROXIES_ID
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.rememberMainWindowSwap
import com.github.kr328.clash.spatial.scan.ScanQrCode
import com.github.kr328.clash.spatial.scan.ScanResult
import com.github.kr328.clash.spatial.settings.SETTINGS_ID
import com.github.kr328.clash.spatial.stateColor
import com.github.kr328.clash.spatial.stateText
import com.github.kr328.clash.spatial.subscriptionRequest
import com.github.kr328.clash.spatial.ui.Card
import com.github.kr328.clash.spatial.ui.Dimens
import com.github.kr328.clash.spatial.ui.InfoLine
import com.github.kr328.clash.spatial.ui.Message
import com.github.kr328.clash.spatial.ui.NavHeader
import com.github.kr328.clash.spatial.ui.NoticeKind
import com.github.kr328.clash.spatial.ui.Semantic
import com.github.kr328.clash.spatial.ui.StatusDot
import com.github.kr328.clash.spatial.ui.Tones
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.SideNavigation
import com.pico.spatial.ui.design.SideNavigationItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.filled.Settings
import com.pico.spatial.ui.design.icons.outlined.Collapse
import com.pico.spatial.ui.design.icons.outlined.Planet
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.launch

/**
 * Main window. Left, in the navigation column: the running state with the start/stop switch,
 * the selected profile and the traffic, then the proxy groups and settings windows and the
 * collapse into the toggle card. Right: the profile list, with QR import.
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val control = rememberClashControl()
    val status = control.status
    val scope = rememberCoroutineScope()
    val collapse = rememberMainWindowSwap(running = status.running)
    val profiles = rememberProfileList(
        onActiveChanged = { scope.launch { control.refreshActiveProfile() } }
    )

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* The foreground service runs either way; the permission only shows its notification. */ }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // CameraX + bundled ML Kit in a plain Android activity, shown in this window's container.
    var scanMessage by remember { mutableStateOf<String?>(null) }
    val qrScanner = rememberLauncherForActivityResult(ScanQrCode()) { result ->
        scanMessage = when (result) {
            is ScanResult.Success -> {
                val request = subscriptionRequest(result.text, context.getString(R.string.new_profile))
                if (request != null) {
                    ProfileImports.start(request)
                    null
                } else {
                    context.getString(R.string.qr_not_subscription)
                }
            }
            ScanResult.Canceled -> null
            ScanResult.NoPermission -> context.getString(R.string.qr_no_camera_permission)
            is ScanResult.Error -> context.getString(R.string.qr_scan_failed, result.message)
        }
    }
    val scan = {
        scanMessage = null
        qrScanner.launch(Unit)
    }

    // Profile imports started from links or QR codes run in ProfileImports. The list re-reads
    // on every step, so the new profile shows up (as importing) as soon as it exists.
    val importState by ProfileImports.state.collectAsState()
    val importUuid = (importState as? ImportState.Running)?.uuid
    LaunchedEffect(importState::class, importUuid) {
        profiles.refresh()
        if (importState is ImportState.Succeeded) {
            control.refreshActiveProfile()
        }
    }

    val importMessage = when (val state = importState) {
        ImportState.Idle -> null
        is ImportState.Running -> Message(
            state.progress?.let {
                stringResource(R.string.profile_importing_progress, state.name, it.describe(context))
            } ?: stringResource(R.string.profile_importing, state.name),
            NoticeKind.Progress,
        )
        is ImportState.Succeeded -> Message(stringResource(R.string.profile_imported, state.name), NoticeKind.Success)
        is ImportState.Failed -> Message(stringResource(R.string.profile_import_failed, state.reason), NoticeKind.Error)
    }

    Row(modifier = modifier.fillMaxSize()) {
        SideNavigation(
            modifier = Modifier.fillMaxHeight().width(Dimens.NavWidth),
            header = { NavHeader(title = stringResource(R.string.launch_name)) },
        ) {
            StatusCard(status = status, onEnabledChange = control.setEnabled)

            Spacer(modifier = Modifier.height(16.dp))

            NavAction(PicoIcons.Outlined.Planet, stringResource(R.string.open_proxies)) {
                context.openWindowContainer(PROXIES_ID, PROXIES_ID)
            }
            NavAction(PicoIcons.Filled.Settings, stringResource(R.string.open_settings)) {
                context.openWindowContainer(SETTINGS_ID, SETTINGS_ID)
            }
            // Shows the toggle card and hides this window (see WindowSwap.kt).
            NavAction(PicoIcons.Outlined.Collapse, stringResource(R.string.collapse_to_card), onClick = collapse)
        }

        ProfileList(
            state = profiles,
            running = status.running,
            onScan = scan,
            messages = listOfNotNull(
                importMessage,
                scanMessage?.let { Message(it, NoticeKind.Error) },
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = Dimens.PagePaddingH, vertical = Dimens.PagePaddingV),
        )
    }
}

/** Running state, the start/stop switch, selected profile and traffic. */
@Composable
private fun StatusCard(status: ClashStatus, onEnabledChange: (Boolean) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color = status.stateColor())
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = status.stateText(),
                style = PicoTheme.typography.titleLarge,
                color = Tones.Primary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            // The switch follows the service state, not the tap itself.
            Switch(checked = status.running, onCheckedChange = onEnabledChange)
        }

        Spacer(modifier = Modifier.height(18.dp))

        InfoLine(
            label = stringResource(R.string.label_profile),
            value = status.activeProfile ?: stringResource(R.string.no_active_profile),
        )
        Spacer(modifier = Modifier.height(10.dp))
        InfoLine(
            label = stringResource(R.string.label_traffic),
            value = status.traffic ?: stringResource(R.string.value_none),
        )

        // An error of the last start attempt, else why the service stopped.
        (status.message ?: status.stopReason)?.let {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = it,
                style = PicoTheme.typography.bodySmall,
                color = Semantic.negative,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A navigation row that opens something instead of selecting a page. */
@Composable
private fun NavAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    SideNavigationItem(
        selected = false,
        modifier = Modifier.spatialHoverEffect().clickable(onClick = onClick),
        leading = { Icon(imageVector = icon, contentDescription = null) },
    ) {
        Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
