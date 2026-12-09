package com.github.kr328.clash.spatial.proxies

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.Clash
import com.github.kr328.clash.core.model.Proxy
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TunnelState
import com.github.kr328.clash.spatial.rememberClashControl
import com.github.kr328.clash.spatial.statusText
import com.github.kr328.clash.util.withClash
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.SideNavigation
import com.pico.spatial.ui.design.SideNavigationItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TitleBar
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.CheckCircle
import com.pico.spatial.ui.design.icons.outlined.DashedCircle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Window id of the proxy groups window; also its tag, so at most one is open. */
const val PROXIES_ID = "Proxies"

/** mihomo's group type that can be switched by hand. */
private const val SELECTOR = "Selector"

/** mihomo reports this delay for proxies never tested, or whose last test failed. */
private fun Proxy.hasDelay() = delay in 1..Short.MAX_VALUE

/** Proxy groups of the running core, plus the actions on them. */
@Stable
class ProxyGroupsState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    /** Effective mode: the session override if set, else the profile's. */
    var mode by mutableStateOf<TunnelState.Mode?>(null)
        private set

    var names by mutableStateOf<List<String>>(emptyList())
        private set

    var groups by mutableStateOf<Map<String, ProxyGroup>>(emptyMap())
        private set

    var selected by mutableStateOf<String?>(null)
        private set

    /** Groups with a latency test running. */
    var testing by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Groups tested from this window: there, an unknown delay means the test failed. */
    var tested by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Result of the last action, shown above the proxies. */
    var message by mutableStateOf<String?>(null)
        private set

    suspend fun reloadNames() {
        val newNames = withClash { queryProxyGroupNames(false) }
        mode = withClash { queryOverride(Clash.OverrideSlot.Session).mode ?: queryTunnelState().mode }
        if (newNames != names) {
            names = newNames
            groups = groups.filterKeys { it in newNames }
        }
        if (selected !in newNames) selected = newNames.firstOrNull()
    }

    suspend fun reload(name: String) {
        val group = withClash { queryProxyGroup(name, ProxySort.Default) }
        groups = groups + (name to group)
    }

    fun clear() {
        mode = null
        names = emptyList()
        groups = emptyMap()
        selected = null
        message = null
    }

    fun open(name: String) {
        selected = name
        message = null
        scope.launch { safely("Load group $name") { reload(name) } }
    }

    /** Selects [proxy] in a Selector group; the service saves it for this profile. */
    fun select(group: String, proxy: String) {
        message = null
        scope.launch {
            safely("Select $proxy in $group") {
                if (!withClash { patchSelector(group, proxy) }) {
                    message = context.getString(R.string.proxy_select_failed, proxy)
                }
                reload(group)
            }
        }
    }

    /** Tests the latency of every proxy in [group]. */
    fun healthCheck(group: String) {
        if (group in testing) return

        testing = testing + group
        message = null
        scope.launch {
            try {
                withClash { healthCheck(group) }
                tested = tested + group
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Health check $group: $e", e)
                message = context.getString(R.string.proxy_test_failed, e.message ?: e.toString())
            } finally {
                testing = testing - group
            }
            safely("Load group $group") { reload(group) }
        }
    }

    /** Overrides the mode for this session (not saved in the profile), as the phone app does. */
    fun changeMode(newMode: TunnelState.Mode) {
        if (newMode == mode) return

        message = null
        scope.launch {
            safely("Set mode $newMode") {
                withClash {
                    val session = queryOverride(Clash.OverrideSlot.Session)
                    session.mode = newMode
                    patchOverride(Clash.OverrideSlot.Session, session)
                }
                mode = newMode
            }
        }
    }

    private suspend fun safely(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("$what: $e", e)
        }
    }
}

/**
 * Proxy groups while Clash is running. The selected group is re-read every 2 s (its current
 * proxy and delays change on their own for automatic groups), the others every 10 s; a
 * profile reload or mode change shows up in the group names within 2 s.
 */
@Composable
fun rememberProxyGroups(running: Boolean): ProxyGroupsState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(context, scope) { ProxyGroupsState(context, scope) }

    LaunchedEffect(state, running) {
        if (!running) {
            state.clear()
            return@LaunchedEffect
        }

        var round = 0
        while (isActive) {
            try {
                state.reloadNames()
                val selected = state.selected
                if (selected != null) state.reload(selected)
                if (round % 5 == 0) {
                    state.names.filter { it != selected }.forEach { state.reload(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The core may be reloading; the next round retries.
                Log.w("Load proxy groups: $e", e)
            }
            round++
            delay(2000)
        }
    }

    return state
}

/** The proxy groups window: mode and groups on the left, the selected group's proxies on the right. */
@Composable
fun ProxyGroupsWindow(modifier: Modifier = Modifier) {
    val control = rememberClashControl()
    val status = control.status
    val state = rememberProxyGroups(status.running)

    if (!status.running) {
        Column(
            modifier = modifier.fillMaxSize().padding(48.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = stringResource(R.string.proxies_title), style = PicoTheme.typography.headlineMedium)
            Text(text = stringResource(R.string.proxies_not_running), style = PicoTheme.typography.bodyLarge)
            Switch(checked = false, onCheckedChange = control.setEnabled)
            Text(text = status.statusText(), style = PicoTheme.typography.bodyMedium)
            status.message?.let { Text(text = it, style = PicoTheme.typography.bodySmall) }
        }
        return
    }

    Row(modifier = modifier.fillMaxSize()) {
        GroupNavigation(state, Modifier.fillMaxHeight().width(320.dp))
        GroupContent(state, Modifier.weight(1f).fillMaxHeight().padding(horizontal = 32.dp, vertical = 24.dp))
    }
}

@Composable
private fun GroupNavigation(state: ProxyGroupsState, modifier: Modifier) {
    SideNavigation(
        modifier = modifier,
        header = {
            Column(
                modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.proxies_title),
                    style = PicoTheme.typography.titleLarge,
                    maxLines = 1,
                )
                SegmentControl(modifier = Modifier.fillMaxWidth()) {
                    MODES.forEach { (mode, label) ->
                        SegmentItem(
                            selected = state.mode == mode,
                            onClick = { state.changeMode(mode) },
                            title = { Text(text = stringResource(label), maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) {
        state.names.forEach { name ->
            key(name) {
                SideNavigationItem(
                    selected = name == state.selected,
                    modifier = Modifier.clickable { state.open(name) },
                    trailing = {
                        state.groups[name]?.now?.takeIf { it.isNotEmpty() }?.let {
                            Text(
                                text = it,
                                style = PicoTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(110.dp),
                            )
                        }
                    },
                ) {
                    Text(text = name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun GroupContent(state: ProxyGroupsState, modifier: Modifier) {
    val name = state.selected
    if (name == null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(
                    if (state.mode == TunnelState.Mode.Direct) R.string.proxies_direct_mode
                    else R.string.proxies_empty
                ),
                style = PicoTheme.typography.bodyLarge,
            )
        }
        return
    }

    val group = state.groups[name]
    val selectable = group?.type == SELECTOR

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TitleBar(
            title = {
                Column {
                    Text(text = name, style = PicoTheme.typography.titleLarge, maxLines = 1)
                    if (group != null) {
                        Text(
                            text = groupSubtitle(group),
                            style = PicoTheme.typography.bodySmall,
                            maxLines = 1,
                        )
                    }
                }
            },
            trailingActions = {
                if (name in state.testing) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                } else {
                    Button(onClick = { state.healthCheck(name) }) {
                        Text(text = stringResource(R.string.proxy_test_latency))
                    }
                }
            },
        )

        state.message?.let { Text(text = it, style = PicoTheme.typography.bodySmall) }
        if (group != null && !selectable) {
            Text(text = stringResource(R.string.proxy_group_automatic), style = PicoTheme.typography.bodySmall)
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val gridState = rememberLazyGridState()
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(240.dp),
                modifier = Modifier.fillMaxSize().padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(group?.proxies.orEmpty(), key = { it.name }) { proxy ->
                    ProxyCard(
                        proxy = proxy,
                        current = proxy.name == group?.now,
                        selectable = selectable,
                        tested = name in state.tested,
                        onSelect = { state.select(name, proxy.name) },
                    )
                }
            }
            ScrollIndicator(gridState, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun ProxyCard(
    proxy: Proxy,
    current: Boolean,
    selectable: Boolean,
    tested: Boolean,
    onSelect: () -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(text = proxy.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = selectable && !current, onClick = onSelect),
        supportingContent = {
            val delay = when {
                proxy.hasDelay() -> stringResource(R.string.proxy_delay_ms, proxy.delay)
                tested -> stringResource(R.string.proxy_delay_timeout)
                else -> null
            }
            Text(
                text = listOfNotNull(proxy.subtitle.takeIf { it.isNotEmpty() }, delay).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            if (current) {
                Icon(
                    imageVector = PicoIcons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.profile_selected),
                )
            } else {
                Icon(imageVector = PicoIcons.Outlined.DashedCircle, contentDescription = null)
            }
        },
    )
}

@Composable
private fun groupSubtitle(group: ProxyGroup): String {
    val type = when (group.type) {
        SELECTOR -> stringResource(R.string.proxy_group_selector)
        "URLTest" -> stringResource(R.string.proxy_group_url_test)
        "Fallback" -> stringResource(R.string.proxy_group_fallback)
        "LoadBalance" -> stringResource(R.string.proxy_group_load_balance)
        "Relay" -> stringResource(R.string.proxy_group_relay)
        else -> group.type
    }
    return if (group.now.isNotEmpty()) {
        stringResource(R.string.proxy_group_current, type, group.now)
    } else {
        type
    }
}

private val MODES = listOf(
    TunnelState.Mode.Rule to R.string.mode_rule,
    TunnelState.Mode.Global to R.string.mode_global,
    TunnelState.Mode.Direct to R.string.mode_direct,
)
