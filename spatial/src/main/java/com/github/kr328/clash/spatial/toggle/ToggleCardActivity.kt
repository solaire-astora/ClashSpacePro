package com.github.kr328.clash.spatial.toggle

import android.os.Bundle
import com.github.kr328.clash.spatial.EXTRA_START_HIDDEN
import com.pico.spatial.ui.platform.stub.SpatialStubActivity

/**
 * PICO Spatial SDK's window bundle (openWindowContainer's bundle) inside the activity intent.
 * Not public API: if it changes, the card is still hidden from its content, only later.
 */
private const val SDK_WINDOW_BUNDLE = "pico_os_extra_data_bundle"

/**
 * Container activity of the toggle card alone (bound with targetActivity in Main.kt), so that
 * the manifest can give the card PICO system UI's `com.picoxr.systemui.excludeRunning`
 * meta-data. With it, the Dock lists the app's windows without the card: one entry instead of
 * two. The proxy groups and settings windows keep the SDK's shared SpatialStubActivity.
 *
 * Only the Dock's list changes. The system still counts the card as one of the app's
 * containers, so while it exists, closing the main window does not force-stop the app and
 * the VPN keeps running (see WindowSwap.kt).
 */
class ToggleCardActivity : SpatialStubActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // A card opened only to keep the app open goes to the back before its first frame,
        // so that it does not flash up next to the main window. rememberToggleCardSwap hides
        // it again from its content, which is then a no-op.
        val startHidden = intent.getBundleExtra(SDK_WINDOW_BUNDLE)?.getBoolean(EXTRA_START_HIDDEN) == true
        if (savedInstanceState == null && startHidden) {
            moveTaskToBack(true)
        }
    }
}
