package com.github.kr328.clash.spatial.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.spatial.ImportState
import com.github.kr328.clash.spatial.ProfileImports
import com.github.kr328.clash.spatial.profileText
import com.github.kr328.clash.spatial.qrCodeRequest
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.statusText
import com.github.kr328.clash.spatial.toggle.TOGGLE_CARD_ID
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.containers.openWindowContainer
import io.github.g00fy2.quickie.QRResult
import io.github.g00fy2.quickie.ScanQRCode

/**
 * Main window: start/stop Clash; shows the running state, the selected profile and,
 * while running, the total forwarded traffic. Opens the toggle card.
 */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val control = rememberClashControl()
    val status = control.status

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

    // Same scanner as the phone app (quickie: CameraX + bundled ML Kit, no Google Play services).
    // It is a plain Android activity, which PICO OS shows in a system window.
    var scanMessage by remember { mutableStateOf<String?>(null) }
    val qrScanner = rememberLauncherForActivityResult(ScanQRCode()) { result ->
        scanMessage = when (result) {
            is QRResult.QRSuccess -> {
                val text = result.content.rawValue
                    ?: result.content.rawBytes?.let { String(it) }.orEmpty()
                val request = qrCodeRequest(text, context.getString(R.string.new_profile))
                if (request != null) {
                    ProfileImports.start(request)
                    null
                } else {
                    context.getString(R.string.qr_not_subscription)
                }
            }
            QRResult.QRUserCanceled -> null
            QRResult.QRMissingPermission -> context.getString(R.string.qr_no_camera_permission)
            is QRResult.QRError -> {
                Log.w("Scan QR code: ${result.exception}", result.exception)
                context.getString(R.string.qr_scan_failed, result.exception.toString())
            }
        }
    }

    // Profile imports started from links or QR codes run in ProfileImports.
    val importState by ProfileImports.state.collectAsState()
    LaunchedEffect(importState) {
        if (importState is ImportState.Succeeded) {
            control.refreshActiveProfile()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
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

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = {
                scanMessage = null
                qrScanner.launch(null)
            }) {
                Text(text = stringResource(R.string.scan_qr_import))
            }

            // With a tag the card is reused: opening it again brings the existing card to the front.
            Button(onClick = { context.openWindowContainer(TOGGLE_CARD_ID, TOGGLE_CARD_ID) }) {
                Text(text = stringResource(R.string.open_toggle_card))
            }
        }

        scanMessage?.let {
            Text(text = it, style = PicoTheme.typography.bodySmall)
        }

        val importText = when (val state = importState) {
            ImportState.Idle -> null
            is ImportState.Running -> stringResource(R.string.profile_importing, state.name)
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
}
