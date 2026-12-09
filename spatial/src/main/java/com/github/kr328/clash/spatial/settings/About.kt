package com.github.kr328.clash.spatial.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.bridge.Bridge
import com.github.kr328.clash.spatial.ui.Card
import com.github.kr328.clash.spatial.ui.Dimens
import com.github.kr328.clash.spatial.ui.GroupRow
import com.github.kr328.clash.spatial.ui.RowGroup
import com.github.kr328.clash.spatial.ui.SectionLabel
import com.github.kr328.clash.spatial.ui.Tones
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Link
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val APP_ICON_SIZE = 72.dp

/** App and core versions, license notices with links to the source and license, and credits. */
@Composable
internal fun AboutSection(modifier: Modifier) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    // The launcher icon is an adaptive icon, which painterResource cannot draw.
    val iconPx = with(LocalDensity.current) { APP_ICON_SIZE.roundToPx() }
    val appIcon = remember(context, iconPx) {
        context.packageManager.getApplicationIcon(context.packageName).toBitmap(iconPx, iconPx).asImageBitmap()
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

    Box(modifier = modifier) {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.SectionGap),
        ) {
            item { AppHeader(appIcon) }

            item {
                RowGroup {
                    ValueRow(stringResource(R.string.about_version), appVersion)
                    ValueRow(
                        stringResource(R.string.about_core_version),
                        when (val version = coreVersion) {
                            null -> stringResource(R.string.about_reading)
                            "" -> stringResource(R.string.about_unavailable)
                            else -> version
                        },
                    )
                }
            }

            // GPL-3.0 "appropriate legal notices": copyright, no warranty, the license and
            // where to read it, and where the complete source is.
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(stringResource(R.string.about_license_title))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.about_copyright),
                            style = PicoTheme.typography.bodyMedium,
                            color = Tones.Primary,
                        )
                        Text(
                            text = stringResource(R.string.about_license),
                            style = PicoTheme.typography.bodyMediumMultiline,
                            color = Tones.Secondary,
                        )
                    }
                    RowGroup {
                        LinkRow(stringResource(R.string.about_source), stringResource(R.string.about_source_url))
                        LinkRow(
                            title = stringResource(R.string.about_license_name),
                            url = stringResource(R.string.about_license_url),
                            summary = stringResource(R.string.about_license_view),
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(stringResource(R.string.about_credits))
                    RowGroup {
                        GroupRow(
                            title = stringResource(R.string.credit_cmfa),
                            summary = stringResource(R.string.credit_cmfa_summary),
                        )
                        GroupRow(
                            title = stringResource(R.string.credit_mihomo),
                            summary = stringResource(R.string.credit_mihomo_summary),
                        )
                    }
                }
            }
        }
        ScrollIndicator(listState, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

/** Launcher icon, name and what the app is. */
@Composable
private fun AppHeader(icon: ImageBitmap) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(APP_ICON_SIZE))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.launch_name),
                style = PicoTheme.typography.headlineLarge,
                color = Tones.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.about_tagline),
                style = PicoTheme.typography.bodyMedium,
                color = Tones.Secondary,
                maxLines = 1,
            )
        }
    }
}

/** A row that opens [url] in the browser; shows the URL itself unless given a [summary]. */
@Composable
private fun LinkRow(title: String, url: String, summary: String = url) {
    val context = LocalContext.current
    GroupRow(
        title = title,
        summary = summary,
        summaryMaxLines = 1,
        onClick = {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: ActivityNotFoundException) {
                Log.w("Open $url: $e")
            }
        },
        trailing = {
            Icon(
                imageVector = PicoIcons.Outlined.Link,
                contentDescription = null,
                tint = Tones.Secondary,
                modifier = Modifier.size(22.dp),
            )
        },
    )
}

/** A row with a label on the left and its value on the right. */
@Composable
private fun ValueRow(title: String, value: String) {
    GroupRow(
        title = title,
        trailing = {
            Text(
                text = value,
                style = PicoTheme.typography.bodyMedium,
                color = Tones.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
