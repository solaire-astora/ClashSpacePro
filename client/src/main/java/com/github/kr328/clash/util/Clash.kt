package com.github.kr328.clash.util

import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.github.kr328.clash.common.compat.startForegroundServiceCompat
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.service.ClashService
import com.github.kr328.clash.service.TunService
import com.github.kr328.clash.remote.StatusClient
import com.github.kr328.clash.store.ClientStore

/**
 * Starts the Clash service. Returns the VPN consent intent if the user has not yet
 * authorized this app as a VPN; the caller must launch it and call this again on RESULT_OK.
 */
fun Context.startClashService(): Intent? {
    val startTun = ClientStore(this).enableVpn

    if (startTun) {
        val vpnRequest = VpnService.prepare(this)
        if (vpnRequest != null)
            return vpnRequest

        startForegroundServiceCompat(TunService::class.intent)
    } else {
        startForegroundServiceCompat(ClashService::class.intent)
    }

    return null
}

/**
 * Asks the running Clash service to stop.
 *
 * Swan port: upstream sends a broadcast, but PICO OS 6.3 can hold broadcasts to the
 * `:background` process indefinitely (INFINITE_DEFER), so the switch did nothing, and a held
 * stop could still land after a later start. A service command is delivered at once. Nothing
 * is sent when no service runs, since the command would create one.
 */
fun Context.stopClashService() {
    if (StatusClient(this).currentProfile() == null) return

    val service = if (ClientStore(this).enableVpn) TunService::class else ClashService::class
    startService(service.intent.setAction(Intents.ACTION_CLASH_REQUEST_STOP))
}