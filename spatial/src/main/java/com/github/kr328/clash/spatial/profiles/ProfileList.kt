package com.github.kr328.clash.spatial.profiles

import android.content.Context
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.github.kr328.clash.util.withProfile
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.ListItem
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.ScrollIndicator
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.CheckCircle
import com.pico.spatial.ui.design.icons.outlined.DashedCircle
import com.pico.spatial.ui.design.icons.outlined.Delete
import com.pico.spatial.ui.design.icons.outlined.Download
import com.pico.spatial.ui.design.windows.AlertDialog
import com.pico.spatial.ui.foundation.vibrant.Vibrant
import com.pico.spatial.ui.foundation.vibrant.withVibrant
import com.pico.spatial.ui.graphics.Vibrant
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

    /** Result of the last action, shown above the list. */
    var message by mutableStateOf<String?>(null)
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
                message = context.getString(R.string.profile_switch_failed, e.message ?: e.toString())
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
        message = context.getString(R.string.profile_updating, profile.name)
        scope.launch {
            message = try {
                withProfile {
                    patch(profile.uuid, profile.name, profile.source, profile.interval, profile.ageSecretKey)
                    try {
                        commit(profile.uuid) { status ->
                            // Binder thread: hand the progress to the window's scope.
                            scope.launch {
                                message = context.getString(
                                    R.string.profile_updating_progress, profile.name, status.describe(context)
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
                context.getString(R.string.profile_update_done, profile.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Update profile ${profile.name}: $e", e)
                context.getString(R.string.profile_update_failed, profile.name, e.message ?: e.toString())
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
                message = context.getString(R.string.profile_delete_failed, e.message ?: e.toString())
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

/** The profile list pane of the main window: tap to select, update or delete per row. */
@Composable
fun ProfileList(
    state: ProfileListState,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    var deleting by remember { mutableStateOf<Profile?>(null) }
    val context = LocalContext.current
    val importState by ProfileImports.state.collectAsState()
    val importing = importState as? ImportState.Running

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.profiles_title),
            style = PicoTheme.typography.titleLarge,
        )

        state.message?.let {
            Text(text = it, style = PicoTheme.typography.bodySmall)
        }

        if (state.loaded && state.profiles.isEmpty()) {
            Text(
                text = stringResource(R.string.profiles_empty),
                style = PicoTheme.typography.bodyMedium,
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val listState = rememberLazyListState()

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(state.profiles, key = { it.uuid }) { profile ->
                    // A profile being imported is pending until the import commits it.
                    val importProgress = if (importing != null && importing.uuid == profile.uuid) {
                        importing.progress?.describe(context) ?: stringResource(R.string.profile_importing_row)
                    } else {
                        null
                    }
                    ProfileRow(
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
private fun ProfileRow(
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

    ListItem(
        headlineContent = {
            Text(text = profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = profile.imported && !profile.active, onClick = onSelect),
        supportingContent = {
            Text(
                text = importProgress ?: profile.details(context, now),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            if (profile.active) {
                Icon(
                    imageVector = PicoIcons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.profile_selected),
                )
            } else {
                Icon(imageVector = PicoIcons.Outlined.DashedCircle, contentDescription = null)
            }
        },
        trailingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (importProgress != null) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    return@Row
                }
                if (profile.imported && profile.type != Profile.Type.File) {
                    if (updating) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    } else {
                        IconButton(onClick = onUpdate) {
                            Icon(
                                imageVector = PicoIcons.Outlined.Download,
                                contentDescription = stringResource(R.string.profile_update),
                            )
                        }
                    }
                }
                IconButton(onClick = onDelete, enabled = !updating) {
                    Icon(
                        imageVector = PicoIcons.Outlined.Delete,
                        contentDescription = stringResource(R.string.profile_delete),
                    )
                }
            }
        },
    )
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
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Vibrant.withVibrant(Vibrant.Neutral),
                        contentColor = Color.Vibrant.withVibrant(Vibrant.Darkest),
                    ),
                ) {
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

/** Second line of a row: source, last update, subscription usage and expiry, as far as known. */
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

    if (total > 0) {
        parts += context.getString(
            R.string.profile_usage,
            Formatter.formatShortFileSize(context, upload + download),
            Formatter.formatShortFileSize(context, total),
        )
    }

    if (expire > 0) {
        parts += context.getString(
            R.string.profile_expires,
            DateFormat.getDateFormat(context).format(Date(expire)),
        )
    }

    return parts.joinToString(" · ")
}
