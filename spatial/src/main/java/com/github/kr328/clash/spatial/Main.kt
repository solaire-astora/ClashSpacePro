package com.github.kr328.clash.spatial

import androidx.compose.ui.unit.dp
import com.github.kr328.clash.spatial.home.HomeScreen
import com.github.kr328.clash.spatial.proxies.PROXIES_ID
import com.github.kr328.clash.spatial.proxies.ProxyGroupsWindow
import com.github.kr328.clash.spatial.settings.SETTINGS_ID
import com.github.kr328.clash.spatial.settings.SettingsWindow
import com.github.kr328.clash.spatial.toggle.TOGGLE_CARD_ID
import com.github.kr328.clash.spatial.toggle.ToggleCard
import com.github.kr328.clash.spatial.toggle.ToggleCardActivity
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.platform.resize.CaptionBarType

/** Spatial container declarations, registered from MainApplication via launch(::mainApp). */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                HomeScreen()
            }
        }

        // 360x200 dp is just above the 320x180 dp minimum window size in the PICO design guide.
        // A new card goes right of the main window, 56 dp away (the design guide's default
        // gap); without an anchor PICO OS put it about there anyway. A card that exists keeps
        // the place the user moved it to. Its own activity keeps it out of the Dock's list.
        WindowContainer(
            TOGGLE_CARD_ID,
            defaultSize = WindowContainerSize(width = 360.dp, height = 200.dp),
            defaultCaptionBarType = CaptionBarType.AutomaticHide,
            placement = {
                containers.firstOrNull { it.id == MAIN_ID }
                    ?.let { Placement.right(it) }
                    ?: Placement.none()
            },
            targetActivity = ToggleCardActivity::class.java,
        ) {
            PicoTheme {
                ToggleCard(startHidden = bundle?.getBoolean(EXTRA_START_HIDDEN) == true)
            }
        }

        // Group list plus a grid of about three proxy columns.
        WindowContainer(
            PROXIES_ID,
            defaultSize = WindowContainerSize(width = 1200.dp, height = 720.dp),
        ) {
            PicoTheme {
                ProxyGroupsWindow()
            }
        }

        // Section list plus a settings pane wide enough for the app list's search row.
        WindowContainer(
            SETTINGS_ID,
            defaultSize = WindowContainerSize(width = 1100.dp, height = 720.dp),
        ) {
            PicoTheme {
                SettingsWindow()
            }
        }
    }
