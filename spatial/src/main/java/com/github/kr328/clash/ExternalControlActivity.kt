package com.github.kr328.clash

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.github.kr328.clash.common.constants.Intents
import com.github.kr328.clash.common.util.intent
import com.github.kr328.clash.remote.StatusClient
import com.github.kr328.clash.spatial.installConfigRequest
import com.github.kr328.clash.spatial.ProfileImports
import com.github.kr328.clash.util.startClashService
import com.github.kr328.clash.util.stopClashService

/**
 * Entry point for links and other apps (contract ported from the upstream phone app):
 * - clash://install-config?url=... / clashmeta://install-config?url=... imports a profile.
 *   The import runs in ProfileImports; the main window is brought up to show its progress.
 * - ACTION_START_CLASH / ACTION_STOP_CLASH / ACTION_TOGGLE_CLASH control the service.
 *   They run before finish(): a foreground service may only be started while this
 *   activity is in the foreground.
 */
class ExternalControlActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (intent.action) {
            Intent.ACTION_VIEW -> handleInstallConfig()

            Intents.ACTION_TOGGLE_CLASH -> if (isClashRunning()) stopClash() else startClash()

            Intents.ACTION_START_CLASH -> if (isClashRunning()) {
                toast(R.string.clash_started)
            } else {
                startClash()
            }

            Intents.ACTION_STOP_CLASH -> stopClash()
        }

        finish()
    }

    private fun handleInstallConfig() {
        val uri = intent.data ?: return
        val request = installConfigRequest(uri, getString(R.string.new_profile)) ?: return

        ProfileImports.start(request)

        // Keep a window visible while importing; it also shows the import progress.
        // NEW_TASK (with this activity's separate taskAffinity) makes PICO OS open the main
        // window in its own "Main" container. Started inside this activity's task it would
        // land in PICO's default container, which SpatialLaunchActivity rejects with a crash.
        startActivity(MainActivity::class.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun isClashRunning(): Boolean {
        return StatusClient(this).currentProfile() != null
    }

    private fun startClash() {
        // VPN consent needs the main window; the user grants it once by switching Clash on there.
        if (startClashService() != null) {
            toast(R.string.unable_to_start_vpn)
            return
        }

        toast(R.string.clash_started)
    }

    private fun stopClash() {
        stopClashService()
        toast(R.string.clash_stopped)
    }

    private fun toast(resId: Int) {
        Toast.makeText(applicationContext, resId, Toast.LENGTH_LONG).show()
    }
}
