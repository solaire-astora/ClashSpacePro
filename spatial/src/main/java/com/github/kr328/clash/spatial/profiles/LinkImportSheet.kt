package com.github.kr328.clash.spatial.profiles

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.spatial.ImportRequest
import com.github.kr328.clash.spatial.subscriptionRequest
import com.github.kr328.clash.spatial.ui.SectionLabel
import com.github.kr328.clash.spatial.ui.Tones
import com.github.kr328.clash.spatial.ui.neutralButtonColors
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.windows.Sheet

/**
 * Sheet to import a subscription from a link the user types or pastes: an http(s) URL or a
 * clash://install-config link, plus an optional name. [onImport] gets the request; the
 * import itself runs in ProfileImports, so the sheet closes right away.
 */
@Composable
fun LinkImportSheet(onImport: (ImportRequest) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var url by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    // Shown under the link field after a failed import attempt or an empty paste.
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val defaultName = stringResource(R.string.new_profile)
    val request = remember(url, defaultName) { subscriptionRequest(url, defaultName) }

    val submit = {
        if (request == null) {
            error = context.getString(R.string.link_import_invalid)
        } else {
            val customName = name.trim()
            onImport(if (customName.isEmpty()) request else request.copy(name = customName))
        }
    }

    Sheet(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.link_import_title)) },
        bottom = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onDismiss, colors = neutralButtonColors()) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = submit, enabled = url.isNotBlank()) {
                    Text(text = stringResource(R.string.link_import_confirm))
                }
            }
        },
    ) {
        Column(
            modifier = Modifier.width(560.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionLabel(stringResource(R.string.link_import_url_label))
            // Typing a long URL with the headset keyboard is slow: the paste button takes a
            // link copied in the browser.
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(text = "https://") },
                    supportingText = error?.let { { Text(text = it) } },
                    isError = error != null,
                    singleLine = true,
                    clearable = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next,
                    ),
                )
                Button(
                    onClick = {
                        val text = context.clipboardText()
                        if (text.isNullOrEmpty()) {
                            error = context.getString(R.string.link_import_clipboard_empty)
                        } else {
                            url = text
                            error = null
                        }
                    },
                    colors = neutralButtonColors(),
                ) {
                    Text(text = stringResource(R.string.link_import_paste))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            SectionLabel(stringResource(R.string.link_import_name_label))
            TextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                // The name used when this stays empty: the link's host, or its name parameter.
                placeholder = {
                    Text(text = request?.name ?: stringResource(R.string.link_import_name_hint))
                },
                singleLine = true,
                clearable = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )

            Text(
                text = stringResource(R.string.link_import_hint),
                style = PicoTheme.typography.bodySmall,
                color = Tones.Secondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Text of the first clipboard item, trimmed, or null. Only plain text counts: an image or a
 * file on the clipboard (PICO's screenshot puts the picture there) is not a link.
 * Readable while one of our windows has focus.
 */
private fun Context.clipboardText(): String? = try {
    getSystemService(ClipboardManager::class.java)
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.text
        ?.toString()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
} catch (e: SecurityException) {
    Log.w("Read clipboard: $e")
    null
}
