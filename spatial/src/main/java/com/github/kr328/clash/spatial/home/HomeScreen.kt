package com.github.kr328.clash.spatial.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ImportState
import com.github.kr328.clash.spatial.ProfileImports
import com.github.kr328.clash.spatial.describe
import com.github.kr328.clash.spatial.profileText
import com.github.kr328.clash.spatial.scan.ScanQrCode
import com.github.kr328.clash.spatial.scan.ScanResult
import com.github.kr328.clash.spatial.profiles.ProfileList
import com.github.kr328.clash.spatial.proxies.PROXIES_ID
import com.github.kr328.clash.spatial.profiles.rememberProfileList
import com.github.kr328.clash.spatial.qrCodeRequest
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.rememberMainWindowSwap
import com.github.kr328.clash.spatial.settings.SETTINGS_ID
import com.github.kr328.clash.spatial.statusText
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.VerticalDivider
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Collapse
import com.pico.spatial.ui.platform.containers.openWindowContainer
import kotlinx.coroutines.launch

/**
 * Main window. Left: start/stop Clash, running state, selected profile, traffic while
 * running, QR import, collapse into the toggle card. Right: the profile list.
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
                val request = qrCodeRequest(result.text, context.getString(R.string.new_profile))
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

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(40.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.4f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.launch_name),
                style = PicoTheme.typography.headlineMedium,
            )

            // The switch follows the service broadcasts, not the tap itself.
            Switch(
                checked = status.running,
                onCheckedChange = control.setEnabled,
            )

            Text(text = status.statusText(), style = PicoTheme.typography.bodyLarge)

            Text(text = status.profileText(), style = PicoTheme.typography.bodyMedium)

            status.traffic?.let {
                Text(
                    text = stringResource(R.string.traffic_total, it),
                    style = PicoTheme.typography.bodyMedium,
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(onClick = {
                    scanMessage = null
                    qrScanner.launch(Unit)
                }) {
                    Text(text = stringResource(R.string.scan_qr_import))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { context.openWindowContainer(PROXIES_ID, PROXIES_ID) }) {
                        Text(text = stringResource(R.string.open_proxies))
                    }
                    Button(onClick = { context.openWindowContainer(SETTINGS_ID, SETTINGS_ID) }) {
                        Text(text = stringResource(R.string.open_settings))
                    }
                }

                // Shows the toggle card and hides this window (see WindowSwap.kt).
                Button(
                    onClick = collapse,
                    leadingIcon = { Icon(imageVector = PicoIcons.Outlined.Collapse, contentDescription = null) },
                ) {
                    Text(text = stringResource(R.string.collapse_to_card))
                }
            }

            scanMessage?.let {
                Text(text = it, style = PicoTheme.typography.bodySmall)
            }

            val importText = when (val state = importState) {
                ImportState.Idle -> null
                is ImportState.Running -> state.progress?.let {
                stringResource(R.string.profile_importing_progress, state.name, it.describe(context))
            } ?: stringResource(R.string.profile_importing, state.name)
                is ImportState.Succeeded -> stringResource(R.string.profile_imported, state.name)
                is ImportState.Failed -> stringResource(R.string.profile_import_failed, state.reason)
            }
            importText?.let {
                Text(text = it, style = PicoTheme.typography.bodySmall)
            }

            status.message?.let {
                Text(text = it, style = PicoTheme.typography.bodySmall)
            }
        }

        VerticalDivider()

        ProfileList(
            state = profiles,
            running = status.running,
            modifier = Modifier
                .weight(0.6f)
                .fillMaxHeight(),
        )
    }
}
