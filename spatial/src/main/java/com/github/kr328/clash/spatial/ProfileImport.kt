package com.github.kr328.clash.spatial

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.github.kr328.clash.R
import com.github.kr328.clash.common.Global
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.core.model.FetchStatus
import com.github.kr328.clash.service.model.Profile
import com.github.kr328.clash.service.util.pendingDir
import com.github.kr328.clash.util.withProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A profile import: from an install-config link, a QR code, a link the user entered or a file. */
data class ImportRequest(
    val url: String,
    val name: String,
    val type: Profile.Type,
    val updateIntervalMinutes: Long,
)

/** Parses clash://install-config?url=... or clashmeta://install-config?url=... */
fun installConfigRequest(uri: Uri, defaultName: String): ImportRequest? {
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if ((scheme != "clash" && scheme != "clashmeta") || uri.host != "install-config") return null

    val url = uri.getQueryParameter("url") ?: return null

    return ImportRequest(
        url = url,
        name = uri.getQueryParameter("name") ?: defaultName,
        type = when (uri.getQueryParameter("type")?.lowercase(Locale.ROOT)) {
            "file" -> Profile.Type.File
            else -> Profile.Type.Url
        },
        updateIntervalMinutes = uri.getQueryParameter("update-interval")?.toLongOrNull() ?: 0L,
    )
}

/**
 * Import request for a subscription given as text (scanned from a QR code, typed or pasted):
 * an install-config link, or (as in the phone app) a plain http(s) subscription URL with a
 * host. Returns null for anything else.
 */
fun subscriptionRequest(text: String, defaultName: String): ImportRequest? {
    val content = text.trim()
    val uri = Uri.parse(content)

    installConfigRequest(uri, defaultName)?.let { return it }

    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    val host = uri.host
    if ((scheme != "http" && scheme != "https") || host.isNullOrEmpty()) return null

    return ImportRequest(
        url = content,
        name = host,
        type = Profile.Type.Url,
        updateIntervalMinutes = 0L,
    )
}

/**
 * Import request for a local file picked with the document picker; [ImportRequest.url] is
 * the file's content:// URI, read once by [importProfile]. Named after the file, without
 * its extension.
 */
fun fileRequest(context: Context, uri: Uri, defaultName: String): ImportRequest {
    val displayName = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (e: Exception) {
        Log.w("Read file name: $e")
        null
    }

    return ImportRequest(
        url = uri.toString(),
        name = displayName?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() } ?: defaultName,
        type = Profile.Type.File,
        updateIntervalMinutes = 0L,
    )
}

sealed interface ImportState {
    data object Idle : ImportState
    /**
     * [uuid] is set once the profile exists (it shows in the profile list as pending from then
     * on); [progress] is the core's last download/verify step.
     */
    data class Running(
        val name: String,
        val uuid: UUID? = null,
        val progress: FetchStatus? = null,
    ) : ImportState
    data class Succeeded(val name: String) : ImportState
    data class Failed(val name: String, val reason: String) : ImportState
}

/**
 * Runs profile imports in the application scope and publishes their state.
 *
 * Callers also bring the main window to the front: the app binds the :background service
 * only while a window is visible, and PICO OS freezes apps a few seconds after their last
 * window goes away, which would stall the download. The work itself is not tied to the
 * window's composition, which PICO recreates when the launch activity is started again.
 */
object ProfileImports {
    private val current = MutableStateFlow<ImportState>(ImportState.Idle)

    val state: StateFlow<ImportState> = current.asStateFlow()

    fun start(request: ImportRequest) {
        // The URL is not logged: subscription links usually carry an access token.
        Log.i("Importing profile ${request.name} (${request.type})")
        current.value = ImportState.Running(request.name)

        Global.launch {
            current.value = try {
                importProfile(
                    request,
                    onCreated = { uuid -> current.update { (it as? ImportState.Running)?.copy(uuid = uuid) ?: it } },
                    onProgress = { status ->
                        current.update { (it as? ImportState.Running)?.copy(progress = status) ?: it }
                    },
                )
                Log.i("Imported profile ${request.name}")
                ImportState.Succeeded(request.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Import profile ${request.name}: $e", e)
                ImportState.Failed(request.name, e.message ?: e.toString())
            }
        }
    }
}

/**
 * Creates the profile, downloads and validates it (commit), and selects it.
 * There is no profile editor page yet, so nothing waits for user confirmation.
 */
private suspend fun importProfile(
    request: ImportRequest,
    onCreated: (UUID) -> Unit,
    onProgress: (FetchStatus) -> Unit,
) {
    // Same lower bound as the phone app: automatic updates no more often than every 15 minutes.
    val interval = if (request.updateIntervalMinutes > 0) {
        TimeUnit.MINUTES.toMillis(request.updateIntervalMinutes.coerceAtLeast(15L))
    } else {
        0L
    }

    withProfile {
        val uuid = create(request.type, request.name)
        onCreated(uuid)
        try {
            if (request.type == Profile.Type.File) {
                // create() leaves an empty config.yaml in the pending dir, and the core
                // fetches a File profile only when that file is missing: put the picked file
                // there instead. The source stays empty; the file is not read again.
                copyIntoPending(uuid, Uri.parse(request.url))
                patch(uuid, request.name, "", interval, null)
            } else {
                patch(uuid, request.name, request.url, interval, null)
            }
            // Called on a binder thread; the state flow takes it from there.
            commit(uuid) { onProgress(it) }
        } catch (e: Exception) {
            // There is no editor to fix a failed import, so do not leave it in the profile list.
            if (e !is CancellationException) runCatching { delete(uuid) }
            throw e
        }

        val imported = queryByUUID(uuid)
            ?: throw IllegalStateException("profile $uuid missing after commit")
        setActive(imported)
    }
}

/** Larger than any profile seen in practice; guards against picking a video by mistake. */
private const val MAX_PROFILE_BYTES = 16L * 1024 * 1024

/**
 * Copies [source] into config.yaml of the pending profile [uuid]. Runs in this (UI)
 * process, which holds the picker's read grant; the :background service owns the directory
 * but runs under the same uid, and nothing else touches a profile that is being created.
 */
private suspend fun copyIntoPending(uuid: UUID, source: Uri) = withContext(Dispatchers.IO) {
    val context = Global.application
    val target = context.pendingDir.resolve(uuid.toString()).resolve("config.yaml")

    val input = context.contentResolver.openInputStream(source)
        ?: throw FileNotFoundException("cannot open the file")
    val copied = input.use { from ->
        target.outputStream().use { to ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = from.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_PROFILE_BYTES) {
                    throw IllegalArgumentException(context.getString(R.string.file_import_too_large))
                }
                to.write(buffer, 0, read)
            }
            total
        }
    }
    if (copied == 0L) throw IllegalArgumentException(context.getString(R.string.file_import_empty))
}
