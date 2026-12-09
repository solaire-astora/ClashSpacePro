# ClashSpacePro

A spatial app for PICO OS 6 (PICO Space Pro, code name Swan) that runs the Clash Meta
(mihomo) core as a system VPN. The UI is built with the PICO Spatial SDK; the core, VPN
service and shared modules come from ClashMetaForAndroid 2.11.37 (commit 6e635124,
GPL-3.0). This repository starts its own history and has no git link to that project.

## Features

- **Main window**: start/stop switch (asks for VPN permission the first time), running
  state, active profile, traffic.
- **Toggle card**: a small window opened from the main window ("打开开关卡片"), standing
  in for the quick-settings tile that PICO OS does not offer. Keep it open: see
  [closing windows](#closing-windows-stops-the-vpn).
- **QR import**: "扫码导入" in the main window scans a subscription URL or a
  `clash://install-config?url=...` link with the headset camera and makes it the active
  profile.
- **Link import**: opening `clash://install-config?url=<url>&name=<name>` (or
  `clashmeta://`) imports the profile and opens the main window.
- **External control**: the actions `<applicationId>.action.START_CLASH`, `STOP_CLASH`
  and `TOGGLE_CLASH` start, stop or toggle the VPN, for example over adb:

  ```bash
  adb shell am start -a io.github.solaire_astora.clashspacepro.alpha.action.TOGGLE_CLASH
  ```

Not yet available: profile list and switching, proxy groups, settings.

## Using it on PICO OS

### Closing windows stops the VPN

When the app's last window is closed with its close button, PICO OS force-stops the whole
package, the VPN service included. To keep the VPN running, either minimize the window, or
leave the toggle card open and close only the main window.

### Notifications

Allow notifications for the app: PICO OS drops its toasts while notification permission
is denied. Import and start/stop results are also shown in the windows themselves.

## Modules

| Module | Origin | Role |
| --- | --- | --- |
| `spatial` | new | The app: Spatial UI (Compose) windows, `MainApplication`, `MainActivity` |
| `client` | from ClashMetaForAndroid `app` | UI-side IPC client: `Remote`, `StatusClient`, `withClash` / `withProfile`, `startClashService` |
| `core` | ClashMetaForAndroid | mihomo core (Go, submodule `core/src/foss/golang/clash`) + JNI bridge |
| `service` | ClashMetaForAndroid | `ClashService` / `TunService` (VpnService), profiles, runs in `:background` |
| `common`, `hideapi` | ClashMetaForAndroid | shared utilities |

Keep changes to `core`, `service` and `common` small and listed here: fixes from
ClashMetaForAndroid are brought over by hand (diff against its release that matches the
version above). The mihomo core is a git submodule (MetaCubeX/mihomo, branch Alpha); update
it with `git -C core/src/foss/golang/clash fetch` and check out the wanted commit.

## Build

Requirements: JDK 21, Android SDK with platform 35 (the NDK version pinned in
`build.gradle.kts` is installed by AGP on first build), Go, network access to
`artifact.bytedance.com` (PICO Spatial SDK) and GitHub (geo data files).

```bash
# Full (non-shallow) submodule checkout: core/src/main/cpp/CMakeLists.txt derives the
# version string from the remote branch containing the pinned mihomo commit.
git submodule update --init
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :spatial:assembleAlphaDebug
```

Output: `spatial/build/outputs/apk/alpha/debug/`. Only `arm64-v8a` is built; minSdk is 35
(Spatial SDK requirement), so the APK installs on PICO OS 6 devices only.

Flavors: `alpha` (application ID suffix `.alpha`) and `meta` (`.meta`).

Go 1.23 and later use pidfd, which Android's seccomp policy can reject with a crash. When
building with such a Go, apply `patches/go/disable_pidfd_on_android.patch` to `$(go env
GOROOT)` first (`patch -p1`), as ClashMetaForAndroid's release builds do. Go 1.21 and 1.22
do not need it.

## Spatial SDK baseline

BOM `com.pico.spatial:bom:6.3.4`, same setup as the official sample
`Pico-Developer/PICO-Spatial-SDK-Sample-SpatialUI` (Compose module exclusions in
`spatial/build.gradle.kts`). Docs for agents:
https://developer.picoxr.com/llmstxt/document/spatial/zh/llms.txt

## Device notes

Verified on a Swan (PICO OS 6.3.0, Android 16):

- Window rendering, link import, QR import, VPN permission dialog, `tun0` up with system
  traffic routed through Clash (fake-ip DNS). The `:background` service is not frozen while
  the window is unfocused.
- **Closing the last window force-stops the package** (`forceStopPackage`), killing both
  processes. Minimizing, or closing the main window while the toggle card is open, does not.
- **Broadcasts can be held indefinitely**: the UI process, while in the foreground, was
  "not runnable because INFINITE_DEFER" in `dumpsys activity broadcasts` (other apps too),
  so no CLASH_STARTED/STOPPED reached it. The UI polls the status provider
  (`RunningProbe` in `ClashControl.kt`); broadcasts are only a faster path. Worth reporting
  to the PICO OS team.
- A plain Activity gets a system default window container, and `SpatialLaunchActivity`
  crashes if started inside it, so start it with `FLAG_ACTIVITY_NEW_TASK` from an activity
  with an empty `taskAffinity`.
- Apps are frozen a few seconds after their last window is hidden.
- Toasts are dropped while notification permission is denied.
- CameraX gets the passthrough camera image in a plain Android activity, so QR scanning
  uses the phone-style scanner (quickie: CameraX + bundled ML Kit), not SpatialML.

Still to verify: boot auto-start.

## License

GPL-3.0, inherited from ClashMetaForAndroid: see `LICENSE` and `NOTICE`. Keep both, and
publish the source of any build you distribute.
