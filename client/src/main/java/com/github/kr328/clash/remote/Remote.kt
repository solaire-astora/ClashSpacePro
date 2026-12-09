package com.github.kr328.clash.remote

import android.content.Context
import com.github.kr328.clash.common.Global
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.store.AppStore
import com.github.kr328.clash.util.ApplicationObserver
import com.github.kr328.clash.util.verifyApk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Remote {
    /**
     * Called on the main thread after the background service crashed repeatedly.
     * All created activities are already finished; the UI layer decides how to report it.
     */
    var onServiceCrashed: () -> Unit = {}

    /**
     * Called after the installed APK failed verification (missing native library for this ABI).
     * All created activities are already finished; the UI layer decides how to report it.
     */
    var onApkBroken: () -> Unit = {}

    val broadcasts: Broadcasts = Broadcasts(Global.application)
    val service: Service = Service(Global.application) {
        ApplicationObserver.createdActivities.forEach { it.finish() }

        onServiceCrashed()
    }

    fun launch() {
        ApplicationObserver.attach(Global.application)

        ApplicationObserver.onVisibleChanged {
            if (it) {
                Log.d("App becomes visible")
                service.bind()
                broadcasts.register()
            } else {
                Log.d("App becomes invisible")
                service.unbind()
                broadcasts.unregister()
            }
        }

        Global.launch(Dispatchers.IO) {
            verifyApp()
        }
    }

    private suspend fun verifyApp() {
        val context = Global.application
        val store = AppStore(context)
        val updatedAt = getLastUpdated(context)

        if (store.updatedAt != updatedAt) {
            if (!context.verifyApk()) {
                Global.launch(Dispatchers.Main) {
                    ApplicationObserver.createdActivities.forEach { it.finish() }

                    onApkBroken()
                }
            } else {
                store.updatedAt = updatedAt
            }
        }
    }

    private fun getLastUpdated(context: Context): Long {
        return context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }
}
