package com.github.kr328.clash.spatial.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.bridge.Bridge
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** App and core versions, license and credits. There is no public source repository to link yet. */
@Composable
internal fun AboutSection(modifier: Modifier) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    // Same source as the phone app's about dialog. It loads the core library into this
    // process, so it is read only once this section is opened.
    val coreVersion by produceState<String?>(null) {
        value = withContext(Dispatchers.IO) {
            try {
                Bridge.nativeCoreVersion().replace("_", "-")
            } catch (e: Throwable) {
                Log.w("Read core version: $e", e)
                ""
            }
        }
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = stringResource(R.string.launch_name), style = PicoTheme.typography.titleLarge, maxLines = 1)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            InfoRow(stringResource(R.string.about_version), appVersion)
            InfoRow(
                stringResource(R.string.about_core_version),
                when (val version = coreVersion) {
                    null -> stringResource(R.string.about_reading)
                    "" -> stringResource(R.string.about_unavailable)
                    else -> version
                },
            )
        }

        Text(text = stringResource(R.string.about_license_title), style = PicoTheme.typography.titleMedium)
        Text(text = stringResource(R.string.about_license), style = PicoTheme.typography.bodyMediumMultiline)

        Text(text = stringResource(R.string.about_credits), style = PicoTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            InfoRow(stringResource(R.string.credit_cmfa), stringResource(R.string.credit_cmfa_summary))
            InfoRow(stringResource(R.string.credit_mihomo), stringResource(R.string.credit_mihomo_summary))
        }
    }
}

@Composable
private fun InfoRow(title: String, detail: String) {
    ListItem(
        headlineContent = { Text(text = title, maxLines = 1) },
        modifier = Modifier.fillMaxWidth(),
        supportingContent = { Text(text = detail) },
    )
}
