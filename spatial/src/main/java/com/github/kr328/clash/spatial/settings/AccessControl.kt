package com.github.kr328.clash.spatial.settings

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.service.model.AccessControlMode
import com.github.kr328.clash.spatial.ClashStatus
import com.pico.spatial.ui.design.Checkbox
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.SearchField
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

private val ICON_SIZE = 40.dp

private val MODES = listOf(
    AccessControlMode.AcceptAll to R.string.access_control_mode_all,
    AccessControlMode.AcceptSelected to R.string.access_control_mode_allow,
    AccessControlMode.DenySelected to R.string.access_control_mode_deny,
)

@Immutable
internal class AppEntry(val packageName: String, val label: String, val system: Boolean)

/** Installed apps that may use the network, read once per window; icons are read as rows show. */
@Stable
internal class InstalledApps(private val context: Context) {
    /** Null while loading. */
    var apps by mutableStateOf<List<AppEntry>?>(null)
        private set

    private val icons = LruCache<String, ImageBitmap>(256)

    suspend fun load() {
        apps = try {
            withContext(Dispatchers.IO) { query() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Load installed apps: $e", e)
            emptyList()
        }
    }

    /** Same choice as the phone app: apps asking for INTERNET, plus system uids; not this app. */
    private fun query(): List<AppEntry> {
        val pm = context.packageManager
        return pm.getInstalledPackages(PackageManager.GET_PERMISSIONS).mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            if (info.packageName == context.packageName) return@mapNotNull null

            val network = info.requestedPermissions?.contains(Manifest.permission.INTERNET) == true ||
                app.uid < Process.FIRST_APPLICATION_UID
            if (!network) return@mapNotNull null

            AppEntry(
                packageName = info.packageName,
                label = app.loadLabel(pm).toString(),
                system = app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }
    }

    fun cachedIcon(packageName: String): ImageBitmap? = icons.get(packageName)

    suspend fun loadIcon(packageName: String, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            context.packageManager.getApplicationIcon(packageName)
                .toBitmap(sizePx, sizePx)
                .asImageBitmap()
                .also { icons.put(packageName, it) }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
}

/** Which apps go through the VPN: mode plus the app list, read by TunService when it starts. */
@Composable
internal fun AccessControlSettings(
    settings: VpnSettings,
    status: ClashStatus,
    editable: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val installed = remember(context) { InstalledApps(context) }
    LaunchedEffect(installed) { installed.load() }

    var query by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    val selected = settings.accessControlPackages.value

    // Ordered when the list loads or "show system apps" changes, with the apps selected at
    // that moment first, so that rows do not jump while being ticked. Selected system apps
    // stay visible even when system apps are hidden.
    val ordered = remember(installed.apps, settings.loaded, showSystem) {
        val apps = installed.apps
        if (apps == null || !settings.loaded) return@remember null

        val chosen = settings.accessControlPackages.value
        val collator = Collator.getInstance()
        apps.filter { showSystem || !it.system || it.packageName in chosen }
            .sortedWith(
                compareByDescending<AppEntry> { it.packageName in chosen }
                    .thenBy(collator) { it.label }
                    .thenBy { it.packageName }
            )
    }
    val visible = remember(ordered, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            ordered
        } else {
            ordered?.filter {
                it.label.contains(keyword, ignoreCase = true) || it.packageName.contains(keyword, ignoreCase = true)
            }
        }
    }
    // Packages no longer installed stay in the stored set but are not counted.
    val selectedCount = remember(installed.apps, selected) {
        installed.apps?.count { it.packageName in selected }
    }

    fun toggle(packageName: String) {
        val current = settings.accessControlPackages.value
        settings.accessControlPackages.set(
            if (packageName in current) current - packageName else current + packageName
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(R.string.settings_access_control, settings, status)

        if (!settings.loaded) return@Column

        val mode = settings.accessControlMode.value
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Locked(locked = !editable) {
                SegmentControl(modifier = Modifier.fillMaxWidth()) {
                    MODES.forEach { (value, label) ->
                        SegmentItem(
                            selected = mode == value,
                            onClick = { if (editable) settings.accessControlMode.set(value) },
                            title = { Text(text = stringResource(label), maxLines = 1) },
                        )
                    }
                }
            }
            Text(
                text = stringResource(
                    when (mode) {
                        AccessControlMode.AcceptAll -> R.string.access_control_all_summary
                        AccessControlMode.AcceptSelected -> R.string.access_control_allow_summary
                        AccessControlMode.DenySelected -> R.string.access_control_deny_summary
                    }
                ),
                style = PicoTheme.typography.bodySmall,
            )
        }

        val focusManager = LocalFocusManager.current
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                onSearch = { focusManager.clearFocus() },
                modifier = Modifier.weight(1f),
                placeholder = { Text(text = stringResource(R.string.access_control_search)) },
            )
            selectedCount?.let {
                Text(
                    text = stringResource(R.string.access_control_selected_count, it),
                    style = PicoTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            }
            Text(
                text = stringResource(R.string.access_control_show_system),
                style = PicoTheme.typography.bodyMedium,
                maxLines = 1,
            )
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }

        val listState = rememberLazyListState()
        // A new search or filter starts at the top; otherwise the list would keep the old
        // first visible row in place and hide the rows above it.
        LaunchedEffect(query, showSystem) { listState.scrollToItem(0) }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                visible == null -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(40.dp))
                    Text(text = stringResource(R.string.access_control_loading), style = PicoTheme.typography.bodyMedium)
                }

                visible.isEmpty() -> Text(
                    text = stringResource(R.string.access_control_no_match),
                    style = PicoTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(visible, key = { it.packageName }) { app ->
                            AppRow(
                                app = app,
                                installed = installed,
                                checked = app.packageName in selected,
                                enabled = editable,
                                onToggle = { toggle(app.packageName) },
                            )
                        }
                    }
                    ScrollIndicator(listState, modifier = Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
}

@Composable
private fun AppRow(
    app: AppEntry,
    installed: InstalledApps,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(text = app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle),
        supportingContent = {
            Text(text = app.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { AppIcon(app.packageName, installed) },
        trailingContent = {
            Locked(locked = !enabled) {
                Checkbox(checked = checked, onCheckedChange = { if (enabled) onToggle() })
            }
        },
    )
}

@Composable
private fun AppIcon(packageName: String, installed: InstalledApps) {
    val sizePx = with(LocalDensity.current) { ICON_SIZE.roundToPx() }
    val icon by produceState(installed.cachedIcon(packageName), packageName, sizePx) {
        if (value == null) value = installed.loadIcon(packageName, sizePx)
    }

    Box(modifier = Modifier.size(ICON_SIZE)) {
        icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}
