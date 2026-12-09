package com.github.kr328.clash.spatial.toggle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.profileText
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.statusText
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text

/** Window id of the toggle card; also used as its tag so at most one card is open. */
const val TOGGLE_CARD_ID = "ToggleCard"

/**
 * Small window that stays in the user's space: running state plus a start/stop switch.
 * Stands in for the Android quick-settings tile, which PICO OS has no place for.
 */
@Composable
fun ToggleCard(modifier: Modifier = Modifier) {
    val control = rememberClashControl()
    val status = control.status

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.launch_name),
                style = PicoTheme.typography.titleMedium,
            )
            Text(
                text = status.statusText(),
                style = PicoTheme.typography.bodyMedium,
            )
            Text(
                text = status.traffic?.let { stringResource(R.string.traffic_total, it) }
                    ?: status.profileText(),
                style = PicoTheme.typography.bodySmall,
            )
            status.message?.let {
                Text(text = it, style = PicoTheme.typography.bodySmall)
            }
        }

        // The switch follows the service broadcasts, not the tap itself.
        Switch(
            checked = status.running,
            onCheckedChange = control.setEnabled,
        )
    }
}
