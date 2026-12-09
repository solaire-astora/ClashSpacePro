package com.github.kr328.clash.spatial.toggle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.profileText
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.rememberToggleCardSwap
import com.github.kr328.clash.spatial.stateColor
import com.github.kr328.clash.spatial.stateText
import com.github.kr328.clash.spatial.ui.Semantic
import com.github.kr328.clash.spatial.ui.StatusDot
import com.github.kr328.clash.spatial.ui.Tones
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Expand

/** Window id of the toggle card; also used as its tag so at most one card is open. */
const val TOGGLE_CARD_ID = "ToggleCard"

/**
 * Small window that stays in the user's space: running state plus a start/stop switch.
 * Stands in for the Android quick-settings tile, which PICO OS has no place for, and is the
 * collapsed form of the main window: its expand button swaps back (see WindowSwap.kt).
 */
@Composable
fun ToggleCard(modifier: Modifier = Modifier, startHidden: Boolean = false) {
    val control = rememberClashControl()
    val status = control.status
    val expand = rememberToggleCardSwap(startHidden)

    // Running: traffic, then the profile. Stopped: the profile. An error (or why the service
    // stopped) replaces the second line.
    val traffic = status.traffic?.let { stringResource(R.string.traffic_total, it) }
    val profile = status.profileText()
    val firstLine = traffic ?: profile
    val error = status.message ?: status.stopReason
    val secondLine = error ?: profile.takeIf { traffic != null }

    // The window's corners are rounded by 32 dp: keep the content clear of them.
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 28.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.launch_name),
                style = PicoTheme.typography.titleSmall,
                color = Tones.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = expand) {
                Icon(
                    imageVector = PicoIcons.Outlined.Expand,
                    contentDescription = stringResource(R.string.expand_main_window),
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(color = status.stateColor(), size = 12.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = status.stateText(),
                style = PicoTheme.typography.headlineLarge,
                color = Tones.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // The switch follows the service state, not the tap itself.
            Switch(
                checked = status.running,
                onCheckedChange = control.setEnabled,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = firstLine,
                style = PicoTheme.typography.bodySmall,
                color = Tones.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            secondLine?.let {
                Text(
                    text = it,
                    style = PicoTheme.typography.bodySmall,
                    color = if (error != null) Semantic.negative else Tones.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
