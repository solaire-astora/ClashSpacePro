package com.github.kr328.clash.spatial.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.spatial.ClashStatus
import com.github.kr328.clash.spatial.ui.Dimens
import com.github.kr328.clash.spatial.ui.GroupRow
import com.github.kr328.clash.spatial.ui.RowGroup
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
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SectionHeader(R.string.settings_network, settings, status)

        if (!settings.loaded) return@Column

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(Dimens.SectionGap),
            ) {
                item {
                    RowGroup {
                        SwitchRow(
                            R.string.bypass_private_network, R.string.bypass_private_network_summary,
                            settings.bypassPrivateNetwork, editable,
                        )
                        SwitchRow(R.string.dns_hijacking, R.string.dns_hijacking_summary, settings.dnsHijacking, editable)
                        SwitchRow(R.string.system_proxy, R.string.system_proxy_summary, settings.systemProxy, editable)
                        SwitchRow(R.string.allow_bypass, R.string.allow_bypass_summary, settings.allowBypass, editable)
                        SwitchRow(R.string.allow_ipv6, R.string.allow_ipv6_summary, settings.allowIpv6, editable)
                    }
                }
                item {
                    RowGroup {
                        StackRow(settings.tunStackMode, editable)
                    }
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
    GroupRow(
        title = stringResource(title),
        summary = stringResource(summary),
        onClick = { setting.set(!checked) },
        enabled = enabled,
        trailing = {
            Locked(locked = !enabled) {
                Switch(checked = checked, onCheckedChange = { if (enabled) setting.set(it) })
            }
        },
    )
}

@Composable
private fun StackRow(setting: VpnSettings.Setting<String>, enabled: Boolean) {
    val current = setting.value.lowercase()
    GroupRow(
        title = stringResource(R.string.tun_stack_mode),
        summary = stringResource(R.string.tun_stack_mode_summary),
        trailing = {
            Locked(locked = !enabled) {
                // Without a width the control takes the whole row and hides the title.
                SegmentControl(modifier = Modifier.width(360.dp)) {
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
