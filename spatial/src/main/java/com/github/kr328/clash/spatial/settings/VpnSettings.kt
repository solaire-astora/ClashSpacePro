package com.github.kr328.clash.spatial.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.service.model.AccessControlMode
import com.github.kr328.clash.service.store.ServiceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.reflect.KMutableProperty1

/**
 * Writes run one at a time, in the order they were made, and outlive the window: closing it
 * right after a change must not drop the change.
 */
private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

/**
 * The VPN options of [ServiceStore] as the settings window shows them.
 *
 * From this (UI) process the store goes through the :background process's
 * PreferenceProvider: every read and write is a binder call into the SharedPreferences
 * instance that TunService itself reads when the VPN starts. Nothing is cached on this side,
 * so a change made here applies at the next start without restarting :background.
 */
@Stable
class VpnSettings internal constructor(private val context: Context) {
    private val store = ServiceStore(context.applicationContext)

    /** False until every value has been read once; nothing is editable before that. */
    var loaded by mutableStateOf(false)
        private set

    /** Error of the last failed write, if any. */
    var message by mutableStateOf<String?>(null)
        private set

    val bypassPrivateNetwork = Setting(ServiceStore::bypassPrivateNetwork, true)
    val dnsHijacking = Setting(ServiceStore::dnsHijacking, true)
    val systemProxy = Setting(ServiceStore::systemProxy, true)
    val allowBypass = Setting(ServiceStore::allowBypass, true)
    val allowIpv6 = Setting(ServiceStore::allowIpv6, false)
    val tunStackMode = Setting(ServiceStore::tunStackMode, "mips")
    val accessControlMode = Setting(ServiceStore::accessControlMode, AccessControlMode.AcceptAll)
    val accessControlPackages = Setting(ServiceStore::accessControlPackages, emptySet())

    private val all = listOf(
        bypassPrivateNetwork, dnsHijacking, systemProxy, allowBypass, allowIpv6,
        tunStackMode, accessControlMode, accessControlPackages,
    )

    suspend fun load() {
        try {
            all.forEach { it.load() }
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Load settings: $e", e)
            message = context.getString(R.string.settings_load_failed, e.message ?: e.toString())
        }
    }

    /** One stored value: [value] shows it, [set] changes it here and in the store. */
    @Stable
    inner class Setting<T>(private val property: KMutableProperty1<ServiceStore, T>, initial: T) {
        var value by mutableStateOf(initial)
            private set

        internal suspend fun load() {
            value = withContext(Dispatchers.IO) { property.get(store) }
        }

        fun set(newValue: T) {
            if (newValue == value) return

            value = newValue
            message = null
            writeScope.launch {
                try {
                    property.set(store, newValue)
                    Log.i("Setting ${property.name} = ${describe(newValue)}")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("Save ${property.name}: $e", e)
                    message = context.getString(R.string.settings_save_failed, e.message ?: e.toString())
                }
            }
        }

        private fun describe(value: T): String =
            if (value is Set<*>) "${value.size} packages" else value.toString()
    }
}

@Composable
fun rememberVpnSettings(): VpnSettings {
    val context = LocalContext.current
    val settings = remember(context) { VpnSettings(context) }

    LaunchedEffect(settings) {
        settings.load()
    }

    return settings
}
