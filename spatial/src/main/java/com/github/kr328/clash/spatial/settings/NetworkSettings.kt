package com.github.kr328.clash.spatial.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ClashStatus
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text

/** mihomo's TUN stacks; the store keeps the lower-case name. "mips" is the stored default. */
private val STACKS = listOf(
    "system" to R.string.tun_stack_system,
    "gvisor" to R.string.tun_stack_gvisor,
    "mixed" to R.string.tun_stack_mixed,
    "mips" to R.string.tun_stack_mips,
)

/** VpnService options, read by TunService when the VPN starts. */
@Composable
internal fun NetworkSettings(
    settings: VpnSettings,
    status: ClashStatus,
    editable: Boolean,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(R.string.settings_network, settings, status)

        if (!settings.loaded) return@Column

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    SwitchRow(
                        R.string.bypass_private_network, R.string.bypass_private_network_summary,
                        settings.bypassPrivateNetwork, editable,
                    )
                }
                item {
                    SwitchRow(R.string.dns_hijacking, R.string.dns_hijacking_summary, settings.dnsHijacking, editable)
                }
                item {
                    SwitchRow(R.string.system_proxy, R.string.system_proxy_summary, settings.systemProxy, editable)
                }
                item {
                    SwitchRow(R.string.allow_bypass, R.string.allow_bypass_summary, settings.allowBypass, editable)
                }
                item {
                    SwitchRow(R.string.allow_ipv6, R.string.allow_ipv6_summary, settings.allowIpv6, editable)
                }
                item {
                    StackRow(settings.tunStackMode, editable)
                }
            }
            ScrollIndicator(listState, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun SwitchRow(
    @StringRes title: Int,
    @StringRes summary: Int,
    setting: VpnSettings.Setting<Boolean>,
    enabled: Boolean,
) {
    val checked = setting.value
    ListItem(
        headlineContent = { Text(text = stringResource(title), maxLines = 1) },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { setting.set(!checked) },
        supportingContent = {
            Text(text = stringResource(summary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Locked(locked = !enabled) {
                Switch(checked = checked, onCheckedChange = { if (enabled) setting.set(it) })
            }
        },
    )
}

@Composable
private fun StackRow(setting: VpnSettings.Setting<String>, enabled: Boolean) {
    val current = setting.value.lowercase()
    ListItem(
        headlineContent = { Text(text = stringResource(R.string.tun_stack_mode), maxLines = 1) },
        modifier = Modifier.fillMaxWidth(),
        supportingContent = {
            Text(text = stringResource(R.string.tun_stack_mode_summary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Locked(locked = !enabled) {
                // Without a width the control takes the whole row and hides the title.
                SegmentControl(modifier = Modifier.width(400.dp)) {
                    STACKS.forEach { (stack, label) ->
                        SegmentItem(
                            selected = current == stack,
                            onClick = { if (enabled) setting.set(stack) },
                            title = { Text(text = stringResource(label), maxLines = 1) },
                        )
                    }
                }
            }
        },
    )
}
