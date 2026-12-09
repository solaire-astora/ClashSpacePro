package com.github.kr328.clash.spatial.toggle

import com.pico.spatial.ui.platform.stub.SpatialStubActivity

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
class ToggleCardActivity : SpatialStubActivity()
