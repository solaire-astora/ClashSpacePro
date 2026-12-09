package com.github.kr328.clash.spatial.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ClashStatus
import com.github.kr328.clash.spatial.rememberClashControl
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.SideNavigation
import com.pico.spatial.ui.design.SideNavigationItem
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Grid
import com.pico.spatial.ui.design.icons.outlined.Info
import com.pico.spatial.ui.design.icons.outlined.Wifi

/** Window id of the settings window; also its tag, so at most one is open. */
const val SETTINGS_ID = "Settings"

private enum class Section(@StringRes val title: Int, val icon: ImageVector) {
    Network(R.string.settings_network, PicoIcons.Outlined.Wifi),
    AccessControl(R.string.settings_access_control, PicoIcons.Outlined.Grid),
    About(R.string.settings_about, PicoIcons.Outlined.Info),
}

/** The settings window: sections on the left, the selected section on the right. */
@Composable
fun SettingsWindow(modifier: Modifier = Modifier) {
    val status = rememberClashControl().status
    val settings = rememberVpnSettings()
    var section by rememberSaveable { mutableStateOf(Section.Network) }

    // TunService reads these options only when the VPN starts, so they are locked while it
    // runs; also until both the values and the running state have been read once.
    val editable = settings.loaded && status.known && !status.running

    Row(modifier = modifier.fillMaxSize()) {
        SideNavigation(
            modifier = Modifier.fillMaxHeight().width(280.dp),
            header = {
                Box(modifier = Modifier.padding(start = 8.dp, top = 26.dp, bottom = 26.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = PicoTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                }
            },
        ) {
            Section.entries.forEach { item ->
                SideNavigationItem(
                    selected = item == section,
                    modifier = Modifier.clickable { section = item },
                    leading = { Icon(imageVector = item.icon, contentDescription = null) },
                ) {
                    Text(text = stringResource(item.title), maxLines = 1)
                }
            }
        }

        val content = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(horizontal = 32.dp, vertical = 24.dp)
        when (section) {
            Section.Network -> NetworkSettings(settings, status, editable, content)
            Section.AccessControl -> AccessControlSettings(settings, status, editable, content)
            Section.About -> AboutSection(content)
        }
    }
}

/** Title of a section plus the line saying whether, and when, changes apply. */
@Composable
internal fun SectionHeader(
    @StringRes title: Int,
    settings: VpnSettings,
    status: ClashStatus,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(title), style = PicoTheme.typography.titleLarge, maxLines = 1)

        val hint = when {
            status.running -> stringResource(R.string.settings_locked_running)
            settings.loaded && status.known -> stringResource(R.string.settings_apply_next_start)
            else -> null
        }
        hint?.let { Text(text = it, style = PicoTheme.typography.bodyMedium) }
        settings.message?.let { Text(text = it, style = PicoTheme.typography.bodySmall) }
    }
}

/** Opacity of controls that cannot be used right now. */
private const val LOCKED_ALPHA = 0.4f

/**
 * Shows [content] dimmed and swallows input on it while [locked]. Used instead of the
 * controls' own disabled state: a disabled PICO Switch drops its track colour, so on and
 * off look the same, and SegmentItem has no disabled state at all.
 */
@Composable
internal fun Locked(locked: Boolean, content: @Composable () -> Unit) {
    Box(modifier = if (locked) Modifier.alpha(LOCKED_ALPHA) else Modifier) {
        content()
        if (locked) {
            // Drawn on top, so it is hit first and the control below gets no events.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}
