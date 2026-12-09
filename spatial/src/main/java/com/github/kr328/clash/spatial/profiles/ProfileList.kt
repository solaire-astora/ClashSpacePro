package com.github.kr328.clash.spatial.profiles

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.spatial.ImportState
import com.github.kr328.clash.spatial.ProfileImports
import com.github.kr328.clash.spatial.describe
import com.github.kr328.clash.spatial.fileRequest
import com.github.kr328.clash.spatial.ui.Card
import com.github.kr328.clash.spatial.ui.Dimens
import com.github.kr328.clash.spatial.ui.EmptyState
import com.github.kr328.clash.spatial.ui.Message
import com.github.kr328.clash.spatial.ui.Notice
import com.github.kr328.clash.spatial.ui.NoticeKind
import com.github.kr328.clash.spatial.ui.PageHeader
import com.github.kr328.clash.spatial.ui.Pill
import com.github.kr328.clash.spatial.ui.Semantic
import com.github.kr328.clash.spatial.ui.Tones
import com.github.kr328.clash.spatial.ui.neutralButtonColors
import com.github.kr328.clash.spatial.ui.neutralIconButtonColors
import com.github.kr328.clash.util.withProfile
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.LinearProgressDefaults
import com.pico.spatial.ui.design.LinearProgressIndicator
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.CheckCircle
import com.pico.spatial.ui.design.icons.outlined.DashedCircle
import com.pico.spatial.ui.design.icons.outlined.Delete
import com.pico.spatial.ui.design.icons.outlined.Download
import com.pico.spatial.ui.design.icons.outlined.Folder
import com.pico.spatial.ui.design.icons.outlined.Link
import com.pico.spatial.ui.design.icons.outlined.ScanCode
import com.pico.spatial.ui.design.windows.AlertDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Date
import java.util.UUID

/** Profiles as the :background service has them, plus the actions on them. */
@Stable
class ProfileListState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onActiveChanged: () -> Unit,
) {
    var profiles by mutableStateOf<List<Profile>>(emptyList())
        private set

    /** False until the first query returns, so an empty list is not shown as "no profiles" too early. */
    var loaded by mutableStateOf(false)
        private set

    /** Profiles whose subscription is being downloaded again. */
    var updating by mutableStateOf<Set<UUID>>(emptySet())
        private set

    /** Result or progress of the last action, shown above the list. */
    var message by mutableStateOf<Message?>(null)
        private set

    /** Time the update times are shown relative to; moves on with every refresh. */
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set

    suspend fun refresh() {
        profiles = withProfile { queryAll() }
        now = System.currentTimeMillis()
        loaded = true
    }

    /** Makes [profile] the active one; a running service reloads it. */
    fun select(profile: Profile) {
        if (profile.active || !profile.imported) return

        message = null
        scope.launch {
            try {
                withProfile { setActive(profile) }
                Log.i("Selected profile ${profile.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Select profile ${profile.name}: $e", e)
                message = Message(
                    context.getString(R.string.profile_switch_failed, e.message ?: e.toString()),
                    NoticeKind.Error,
                )
            }
            refresh()
            onActiveChanged()
        }
    }

    /**
     * Downloads a URL profile again and applies it if it validates.
     *
     * The phone app hands this to its ProfileWorker through an alarm broadcast; here the
     * download runs as a direct call instead, because PICO OS can hold broadcasts and
     * the result (or the error) should show up in this window.
     */
    fun update(profile: Profile) {
        if (profile.uuid in updating || !profile.imported || profile.type == Profile.Type.File) return

        updating = updating + profile.uuid
        message = Message(context.getString(R.string.profile_updating, profile.name), NoticeKind.Progress)
        scope.launch {
            message = try {
                withProfile {
                    patch(profile.uuid, profile.name, profile.source, profile.interval, profile.ageSecretKey)
                    try {
                        commit(profile.uuid) { status ->
                            // Binder thread: hand the progress to the window's scope.
                            scope.launch {
                                message = Message(
                                    context.getString(
                                        R.string.profile_updating_progress, profile.name, status.describe(context)
                                    ),
                                    NoticeKind.Progress,
                                )
                            }
                        }
                    } catch (e: Exception) {
                        // Drop the pending copy patch() made; the imported profile is untouched.
                        if (e !is CancellationException) runCatching { release(profile.uuid) }
                        throw e
                    }
                }
                Log.i("Updated profile ${profile.name}")
                Message(context.getString(R.string.profile_update_done, profile.name), NoticeKind.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Update profile ${profile.name}: $e", e)
                Message(
                    context.getString(R.string.profile_update_failed, profile.name, e.message ?: e.toString()),
                    NoticeKind.Error,
                )
            } finally {
                updating = updating - profile.uuid
            }
            refresh()
            if (profile.active) onActiveChanged()
        }
    }

    fun delete(profile: Profile) {
        message = null
        scope.launch {
            try {
                withProfile { delete(profile.uuid) }
                Log.i("Deleted profile ${profile.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Delete profile ${profile.name}: $e", e)
                message = Message(
                    context.getString(R.string.profile_delete_failed, e.message ?: e.toString()),
                    NoticeKind.Error,
                )
            }
            refresh()
            if (profile.active) onActiveChanged()
        }
    }
}

@Composable
fun rememberProfileList(onActiveChanged: () -> Unit): ProfileListState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeChanged by rememberUpdatedState(onActiveChanged)
    val state = remember(context, scope) {
        ProfileListState(context, scope) { activeChanged() }
    }

    // Scheduled updates in :background change profiles too, and the broadcasts announcing
    // them may be held by PICO OS, so the list is re-read every few seconds.
    LaunchedEffect(state) {
        while (isActive) {
            state.refresh()
            delay(5000)
        }
    }

    return state
}

/**
 * The profile pane of the main window: header with link, file and QR import, feedback, then
 * one card per profile. Tap a card to select the profile; update and delete are on the card.
 */
@Composable
fun ProfileList(
    state: ProfileListState,
    running: Boolean,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
    /** Feedback of the window (imports, QR scans), shown above the list's own. */
    messages: List<Message> = emptyList(),
) {
    var deleting by remember { mutableStateOf<Profile?>(null) }
    var importingLink by rememberSaveable { mutableStateOf(false) }
    var pickerError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    // DocumentsUI's picker. The import copies the file right away, while this activity
    // still holds the read grant that came with the result.
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        ProfileImports.start(fileRequest(context, uri, context.getString(R.string.new_profile)))
    }
    val importState by ProfileImports.state.collectAsState()
    val importing = importState as? ImportState.Running

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        PageHeader(
            title = stringResource(R.string.profiles_title),
            actions = {
                Button(
                    onClick = { importingLink = true },
                    colors = neutralButtonColors(),
                    leadingIcon = { Icon(imageVector = PicoIcons.Outlined.Link, contentDescription = null) },
                ) {
                    Text(text = stringResource(R.string.link_import))
                }
                Button(
                    onClick = {
                        pickerError = null
                        try {
                            // Profiles are YAML, which providers label inconsistently.
                            filePicker.launch(arrayOf("*/*"))
                        } catch (e: ActivityNotFoundException) {
                            pickerError = context.getString(R.string.file_import_no_picker)
                        }
                    },
                    colors = neutralButtonColors(),
                    leadingIcon = { Icon(imageVector = PicoIcons.Outlined.Folder, contentDescription = null) },
                ) {
                    Text(text = stringResource(R.string.file_import))
                }
                Button(
                    onClick = onScan,
                    colors = neutralButtonColors(),
                    leadingIcon = { Icon(imageVector = PicoIcons.Outlined.ScanCode, contentDescription = null) },
                ) {
                    Text(text = stringResource(R.string.scan_qr_import))
                }
            },
        )

        val notices = messages + listOfNotNull(
            state.message,
            pickerError?.let { Message(it, NoticeKind.Error) },
        )
        if (notices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notices.forEach { Notice(text = it.text, kind = it.kind, modifier = Modifier.fillMaxWidth()) }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.loaded && state.profiles.isEmpty()) {
                EmptyState(
                    icon = PicoIcons.Outlined.ScanCode,
                    title = stringResource(R.string.profiles_empty_title),
                    description = stringResource(R.string.profiles_empty),
                )
                return@Box
            }

            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(Dimens.CardGap),
            ) {
                items(state.profiles, key = { it.uuid }) { profile ->
                    // A profile being imported is pending until the import commits it.
                    val importProgress = if (importing != null && importing.uuid == profile.uuid) {
                        importing.progress?.describe(context) ?: stringResource(R.string.profile_importing_row)
                    } else {
                        null
                    }
                    ProfileCard(
                        profile = profile,
                        now = state.now,
                        importProgress = importProgress,
                        updating = profile.uuid in state.updating,
                        onSelect = { state.select(profile) },
                        onUpdate = { state.update(profile) },
                        onDelete = { deleting = profile },
                    )
                }
            }

            ScrollIndicator(listState, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }

    if (importingLink) {
        LinkImportSheet(
            onImport = { request ->
                importingLink = false
                ProfileImports.start(request)
            },
            onDismiss = { importingLink = false },
        )
    }

    deleting?.let { profile ->
        DeleteDialog(
            profile = profile,
            stopsClash = profile.active && running,
            onConfirm = {
                deleting = null
                state.delete(profile)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: Profile,
    now: Long,
    /** Set while this profile is being imported: replaces its details and actions. */
    importProgress: String?,
    updating: Boolean,
    onSelect: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onSelect,
        enabled = profile.imported && !profile.active,
        contentPadding = PaddingValues(start = Dimens.CardPadding, end = 12.dp, top = 16.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (profile.active) {
                Icon(
                    imageVector = PicoIcons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.profile_selected),
                    tint = Semantic.accent,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Icon(
                    imageVector = PicoIcons.Outlined.DashedCircle,
                    contentDescription = null,
                    tint = Tones.Tertiary,
                    modifier = Modifier.size(26.dp),
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = profile.name,
                        style = PicoTheme.typography.titleMedium,
                        color = Tones.Primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile.active) {
                        Pill(text = stringResource(R.string.profile_in_use), color = Semantic.accent)
                    }
                }
                Text(
                    text = importProgress ?: profile.details(context, now),
                    style = PicoTheme.typography.bodySmall,
                    color = Tones.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (importProgress == null && profile.imported && profile.total > 0) {
                    UsageBar(profile)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (importProgress != null) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    return@Row
                }
                if (profile.imported && profile.type != Profile.Type.File) {
                    if (updating) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    } else {
                        IconButton(onClick = onUpdate, colors = neutralIconButtonColors()) {
                            Icon(
                                imageVector = PicoIcons.Outlined.Download,
                                contentDescription = stringResource(R.string.profile_update),
                            )
                        }
                    }
                }
                IconButton(onClick = onDelete, colors = neutralIconButtonColors(), enabled = !updating) {
                    Icon(
                        imageVector = PicoIcons.Outlined.Delete,
                        contentDescription = stringResource(R.string.profile_delete),
                    )
                }
            }
        }
    }
}

/** Subscription usage: a bar plus "used / total". */
@Composable
private fun UsageBar(profile: Profile) {
    val context = LocalContext.current
    val used = profile.upload + profile.download
    val fraction = (used.toDouble() / profile.total).coerceIn(0.0, 1.0).toFloat()

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.weight(1f),
            height = LinearProgressDefaults.Small,
        )
        Text(
            text = context.getString(
                R.string.profile_usage,
                Formatter.formatShortFileSize(context, used),
                Formatter.formatShortFileSize(context, profile.total),
            ),
            style = PicoTheme.typography.bodySmall,
            color = Tones.Secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DeleteDialog(
    profile: Profile,
    stopsClash: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.delete_profile_title, profile.name)) },
        content = {
            Text(
                text = stringResource(
                    if (stopsClash) R.string.delete_profile_active_message
                    else R.string.delete_profile_message
                )
            )
        },
        buttons = {
            // Same layout as the SpatialUI sample: right-aligned, neutral cancel button first.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onDismiss, colors = neutralButtonColors()) {
                    Text(text = stringResource(R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onConfirm) {
                    Text(text = stringResource(R.string.profile_delete))
                }
            }
        },
    )
}

/** Second line of a card: source, last update and expiry, as far as known. */
private fun Profile.details(context: Context, now: Long): String {
    if (!imported) return context.getString(R.string.profile_pending)

    val parts = mutableListOf<String>()

    when (type) {
        Profile.Type.Url -> Uri.parse(source).host?.let(parts::add)
        Profile.Type.File -> parts += context.getString(R.string.profile_type_file)
        Profile.Type.External -> parts += context.getString(R.string.profile_type_external)
    }

    if (updatedAt > 0) {
        // DateUtils would say "0 minutes ago" for the first minute.
        val ago = if (now - updatedAt < DateUtils.MINUTE_IN_MILLIS) {
            context.getString(R.string.just_now)
        } else {
            DateUtils.getRelativeTimeSpanString(updatedAt, now, DateUtils.MINUTE_IN_MILLIS)
        }
        parts += context.getString(R.string.profile_updated_at, ago)
    }

    if (expire > 0) {
        parts += context.getString(
            R.string.profile_expires,
            DateFormat.getDateFormat(context).format(Date(expire)),
        )
    }

    return parts.joinToString(" · ")
}
