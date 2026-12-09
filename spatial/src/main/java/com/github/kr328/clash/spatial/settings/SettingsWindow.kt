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
import com.github.kr328.clash.spatial.ui.Dimens
import com.github.kr328.clash.spatial.ui.NavHeader
import com.github.kr328.clash.spatial.ui.Notice
import com.github.kr328.clash.spatial.ui.NoticeKind
import com.github.kr328.clash.spatial.ui.PageHeader
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.SideNavigation
import com.pico.spatial.ui.design.SideNavigationItem
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Grid
import com.pico.spatial.ui.design.icons.outlined.Info
import com.pico.spatial.ui.design.icons.outlined.Wifi
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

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
            modifier = Modifier.fillMaxHeight().width(Dimens.NavWidth),
            header = { NavHeader(title = stringResource(R.string.settings_title)) },
        ) {
            Section.entries.forEach { item ->
                SideNavigationItem(
                    selected = item == section,
                    modifier = Modifier.spatialHoverEffect().clickable { section = item },
                    leading = { Icon(imageVector = item.icon, contentDescription = null) },
                ) {
                    Text(text = stringResource(item.title), maxLines = 1)
                }
            }
        }

        val content = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(horizontal = Dimens.PagePaddingH, vertical = Dimens.PagePaddingV)
        when (section) {
            Section.Network -> NetworkSettings(settings, status, editable, content)
            Section.AccessControl -> AccessControlSettings(settings, status, editable, content)
            Section.About -> AboutSection(content)
        }
    }
}

/** Title of a section plus the notice saying whether, and when, changes apply. */
@Composable
internal fun SectionHeader(
    @StringRes title: Int,
    settings: VpnSettings,
    status: ClashStatus,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeader(title = stringResource(title))

        when {
            status.running -> Notice(
                text = stringResource(R.string.settings_locked_running),
                kind = NoticeKind.Locked,
                modifier = Modifier.fillMaxWidth(),
            )
            settings.loaded && status.known -> Notice(
                text = stringResource(R.string.settings_apply_next_start),
                kind = NoticeKind.Info,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        settings.message?.let {
            Notice(text = it, kind = NoticeKind.Error, modifier = Modifier.fillMaxWidth())
        }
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
