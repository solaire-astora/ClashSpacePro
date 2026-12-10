# Junction XR

A spatial app for PICO OS 6 (PICO Space Pro, code name Swan) that runs the Clash Meta
(mihomo) core as a system VPN. The UI is built with the PICO Spatial SDK; the core, VPN
service and shared modules come from ClashMetaForAndroid 2.11.37 (commit 6e635124,
GPL-3.0). This repository starts its own history and has no git link to that project.

The app was called ClashSpacePro before 1.0.0 (application ID
`io.github.solaire_astora.clashspacepro`); the repository keeps that name. From 1.0.0 the
application ID is `io.github.solaire_astora.junctionxr`, installed next to an old build
rather than over it.

Source: <https://github.com/solaire-astora/ClashSpacePro>

## Features

- **Main window**: a navigation column on the left, as in the other windows: a status card
  (running state, start/stop switch that asks for notification and VPN permission the first
  time, active profile, traffic), then "代理组", "设置" and "收起为小卡片". The profile list fills the
  rest.
- **Profile list** (right of the main window, "扫码导入" in its header): one card per
  profile with its source, last update, expiry and subscription usage bar. Tap a profile
  to select it (a running proxy reloads it at once), re-download a subscription with the
  update button, delete with confirmation. A profile being imported shows its download/verify step; failed
  imports are removed instead of being left half-created.
- **Toggle card**: the collapsed form of the main window, standing in for the
  quick-settings tile that PICO OS does not offer: name, state, switch, traffic and profile,
  360×200 dp. "收起为小卡片" in the main window shows the card and hides the main window;
  the card's expand button does the reverse. Only one of the two shows at a time: each hides
  the other when it comes up (the main window: launcher icon, VPN notification, expand; the
  card: collapse). When the VPN starts, the card is created hidden, right of the main
  window, and is hidden before its first frame. See
  [closing windows](#closing-windows-stops-the-vpn) for why the hidden one stays open.
  The Dock lists only the main window: the card runs in its own activity
  (`ToggleCardActivity`) marked with PICO system UI's `com.picoxr.systemui.excludeRunning`
  meta-data.
  Design: `docs/design/compact-main-window.md`.
- **Subscription link**: "链接导入" in the profile list header opens a sheet: paste (the
  "粘贴" button reads a link copied elsewhere, such as in the browser) or type an http(s)
  subscription URL or a `clash://install-config?url=...` link, optionally name it (default:
  the link's host, or its `name` parameter), and import. The profile is downloaded,
  validated and selected; progress and errors show above the list, and a failed import
  leaves no profile behind.
- **Local file**: "文件导入" opens the system file picker (DocumentsUI); the picked file is
  copied into a new local-file profile named after it, validated and selected. A local
  profile keeps its own copy: it has no update button, and later edits to the file do not
  reach it. Files over 16 MB are refused.
- **QR import**: "扫码导入" in the main window scans a subscription URL or a
  `clash://install-config?url=...` link with the headset camera and makes it the active
  profile. The camera has no optical zoom; zooming (up to 5×) crops the centre of the
  frame and scales it up, for the preview and recognition alike. Zoom with a one-hand
  pinch-and-drag up/down or a scroll; the last zoom is kept.
- **Link import**: opening `clash://install-config?url=<url>&name=<name>` (or
  `clashmeta://`) imports the profile and opens the main window.
- **External control**: the actions `<applicationId>.action.START_CLASH`, `STOP_CLASH`
  and `TOGGLE_CLASH` start, stop or toggle the VPN, for example over adb:

  ```bash
  adb shell am start -a io.github.solaire_astora.junctionxr.action.TOGGLE_CLASH
  ```

- **Proxy groups** ("代理组" in the main window, its own window): mode switch (rule /
  global / direct, for this session as in the phone app), the groups with their current
  proxy, and the selected group's proxies with latency (green up to 300 ms, amber up to
  800 ms, red above or on timeout). Tap a proxy to switch a manual
  (Selector) group; the choice is saved per profile. "测速" tests the group's latency.
  Needs the proxy running.

- **Settings** ("设置" in the main window, its own window), three sections:
  - **网络**: VpnService options: bypass LAN, DNS hijacking, system proxy, allow apps to
    bypass the VPN, IPv6, and the TUN stack (System / gVisor / Mixed / Mips; Mips is the
    stored default).
  - **分应用代理**: all apps, only the selected apps, or all but the selected apps go through
    the proxy; the app list has search, a "show system apps" switch, and lists the selected
    apps first.
  - **关于**: app and mihomo core versions, license and credits.

  `TunService` reads these when the VPN starts, so they are locked (dimmed) while the proxy
  runs and apply at the next start. There is no restart button.

Not yet available: editing a profile's name, URL or update interval; boot auto-start is
not offered.

## Using it on PICO OS

### Closing windows stops the VPN

When the app's last window is closed with its close button, PICO OS force-stops the whole
package, the VPN service included. A hidden (minimized) window still counts as open. So
while the VPN runs the app keeps both the main window and the toggle card, one of them
hidden, and closing the visible one leaves the VPN running; the launcher icon or the VPN
notification brings the main window back. If the card was closed, it is reopened hidden the
next time the main window shows. Closing a window while it is the only one still stops
everything (for example before the VPN was ever started).

The Dock lists only the main window (the card is left out, see Features), hidden or not,
and tapping the app's icon shows a hidden main window. If the main window was closed while
the VPN runs, the app no longer shows as running in the Dock although the VPN and the
hidden card are still there: open it from its icon, or stop the VPN with the "停止" button
of its notification. While the VPN is off, closing the visible window also closes the
hidden one.

### Notifications

Allow notifications for the app: PICO OS drops its toasts while notification permission
is denied. Import and start/stop results are also shown in the windows themselves.

The app asks for the permission once, at the first start of the VPN (main window or toggle
card), and starts either way; it never asks at launch, and not again after a denial
(`shouldAskNotificationPermission` in `ClashControl.kt`). App store rules (PICO) forbid
prompts before the feature that needs them, and repeated prompts.

## App icon

`artwork/icon/make_icon.py` draws the icon (a rail junction: a straight track and a branch
leaving it at a switch point) and writes every file made from it: the PICO OS 6 layered
icon (`res/drawable/icon_3d_layer_*.png`, background and foreground, with their
distance-field images `icon_3d_sdf_*.png`, listed by the manifest's `icon.3d.list` /
`icon.sdf.list` meta-data as in PICO's Spatial UI sample), the flat icon
`res/mipmap-xxxhdpi/ic_spatial_launcher.png` (`android:icon`), the notification icon
`res/drawable/ic_logo_service.xml` (overrides the service module's Clash Meta logo), and
the store uploads in `artwork/icon/store/`. Change the geometry or colours at the top of
the script and run it (`python3 artwork/icon/make_icon.py`, needs Pillow, numpy, scipy).

## Modules

| Module | Origin | Role |
| --- | --- | --- |
| `spatial` | new | The app: Spatial UI (Compose) windows, `MainApplication`, `MainActivity`. Spacing, text tones, cards and notices shared by all windows are in `spatial/.../spatial/ui/Design.kt` |
| `client` | from ClashMetaForAndroid `app` | UI-side IPC client: `Remote`, `StatusClient`, `withClash` / `withProfile`, `startClashService` |
| `core` | ClashMetaForAndroid | mihomo core (Go, submodule `core/src/foss/golang/clash`, prebuilt into `libclash.so`, see Build) + JNI bridge |
| `service` | ClashMetaForAndroid | `ClashService` / `TunService` (VpnService), profiles, runs in `:background` |
| `common` | ClashMetaForAndroid | shared utilities |

Keep changes to `core`, `service` and `common` small and listed here: fixes from
ClashMetaForAndroid are brought over by hand (diff against its release that matches the
version above). Changes so far, the first two for PICO OS holding broadcasts (see Device
notes):

- `service/.../util/LocalBroadcasts.kt` (new), `util/Broadcast.kt`, `clash/module/Module.kt`:
  the app's own broadcasts reach receivers in the sending process directly; the system copy
  is skipped there.
- `TunService.kt`, `ClashService.kt`: `onStartCommand` handles `ACTION_CLASH_REQUEST_STOP`,
  which `stopClashService()` (in `client`) now sends as a service command.
- `clash/module/StaticNotificationModule.kt`, `DynamicNotificationModule.kt`, string `stop`:
  the running notification has a "停止" button that sends that same stop command to the
  service. PICO's notification center shows it (the Dock offers no other place for a
  switch).
- `core/build.gradle.kts`, `core/src/main/cpp/CMakeLists.txt`: no Go or git during the
  build; the bridge links the prebuilt `libclash.so` (see Build).
- `core/build.gradle.kts` (`CMFA_VERSION`), `core/.../bridge/Bridge.kt`: the core is
  initialised with ClashMetaForAndroid's version 2.11.37 instead of the app's versionName,
  so subscription downloads keep the User-Agent `ClashMetaForAndroid/2.11.37` (servers pick
  the config format by it) while the app has its own version.
- `common/.../compat/App.kt`: the process name comes from the public
  `Application.getProcessName()` only; upstream's fallback to the hidden
  `ActivityThread.currentProcessName()` (Android 8 and older) is gone, and with it the
  `hideapi` module of hidden-API stubs. App stores reject calls to non-public APIs.

The mihomo core is a git submodule (MetaCubeX/mihomo, branch Alpha); update it with
`git -C core/src/foss/golang/clash fetch`, check out the wanted commit, then run
`core/build-libclash.sh`.

## Build

Requirements: JDK 17 or later, Android SDK with platform 35 (NDK 27.2.12479018, pinned in
`build.gradle.kts`, is installed by AGP on first build), network access to Google Maven,
Maven Central and `artifact.bytedance.com` (PICO Spatial SDK). Gradle 8.13, AGP 8.13.2.

```bash
./gradlew assembleRelease   # or :spatial:assembleDebug
```

Output: `spatial/build/outputs/apk/release/JunctionXR-<version>-release.apk`, signed with
`release.keystore` when `signing.properties` exists, else with the debug key. Application
ID `io.github.solaire_astora.junctionxr`, no build flavors. Version 1.0.0; versionCode
is major × 1000000 + minor × 1000 + patch. Only `arm64-v8a` is built;
minSdk is 35 (Spatial SDK requirement), so the APK installs on PICO OS 6 devices only.

The build runs Gradle and the NDK only. Everything else it needs is in the repository:

- **Go core**: `core/build-libclash.sh` builds mihomo and `core/src/main/golang` into
  `core/src/main/jniLibs/arm64-v8a/libclash.so` (packaged as is) and writes
  `core/src/main/cpp/libclash.h` and `version.h` (the core version shown under 关于); the
  Gradle build only compiles the JNI bridge against them. After changing anything under
  `core/src/main/golang` or `core/src/foss/golang` (the mihomo submodule included), run
  it and commit its three outputs with the change. It needs Go, the submodule
  (`git submodule update --init`) and NDK 27.2.12479018; debug and release builds use the
  same library (built without the `debug` tag). Go 1.23 and later use pidfd, which
  Android's seccomp policy can reject with a crash: with such a Go, apply
  `patches/go/disable_pidfd_on_android.patch` to `$(go env GOROOT)` first (`patch -p1`), as
  ClashMetaForAndroid's release builds do; the script refuses an unpatched Go 1.23+.
- **Geo data** (`spatial/src/main/assets`: geoip, geosite, ASN, BundleMRS from
  MetaCubeX/meta-rules-dat): refresh with `./gradlew :spatial:updateGeoFiles` and commit.
- **kaidl** (not on Maven Central): `third_party/maven`, see its README.

## Publishing on PICO Vibe Lab

Vibe Lab (https://developer-cn.picoxr.com/vibelab/myapp) takes a GitHub repository and a
full commit id and builds the APK itself; pick 技术栈 "Android Spatial". Its packager
requirements ("Android Spatial 与 Unity 应用的提交要求") and how this project meets them:

| Requirement | Here |
| --- | --- |
| One application module, `./gradlew assembleRelease` gives exactly one release APK | `spatial` only, no flavors |
| Gradle wrapper 8.13, AGP 8.13.x | 8.13, 8.13.2 |
| compileSdk / targetSdk 35 or 36, minSdk at most 35 | 35 / 35 / 35 |
| Built with JDK 17: Java and Kotlin targets at most 17 | 17 (root `build.gradle.kts`) |
| NDK unset or 27.2.12479018, CMake 3.22.1 | 27.2.12479018, AGP default CMake |
| Public Maven repositories only, no `mavenLocal()` | Google, Maven Central, Volcengine, `third_party/maven` |
| No other tools (Go, Node, ...) during the build | Go core prebuilt, geo data committed |
| No release signing needed in the build, no keystore or `local.properties` in the repo | falls back to the debug key; both ignored by `.gitignore` |

`libclash.so` is about 74 MB: GitHub warns about files over 50 MB and rejects files over
100 MB. Vibe Lab builds only what is committed at the given commit; it is not known whether
it checks out submodules, and the build does not need them.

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
  The close button (drawn by `com.picoxr.worldspace`) calls the `spatial_container` service's
  `closeSpatialContainerById(id, killProcessIfLast = true)`; in `pico-ext-services` the
  package is killed only when it has exactly one container whose lifecycle state is below
  DESTROYING (4), so a hidden container (BACKGROUND, 3) keeps it alive. Verified by replaying
  that call over adb (`service call spatial_container 1 i32 <id> i32 1`) with the other
  window hidden: both processes and `tun0` stayed up. The manifest flag
  `pxr.spatial.process_keep_alive` that would skip the kill is honoured for system apps only.
- **Hiding a window**: the SDK's `minimizeWindowContainer` / `restoreWindowContainer`
  (6.3.4) throw "There is no stage open" outside Full Space, so the main window and card are
  hidden with `Activity.moveTaskToBack(true)` (the container goes to BACKGROUND, reason
  `changeTaskVisibility`, no system animation) and shown again by starting their activity:
  `openWindowContainer` with the card's tag, or the launcher intent for the main window.
  The launcher intent, like the VPN notification's, brings back a hidden main window instead
  of opening a second one, and opens a new one if it was closed.
- **Broadcasts can be held indefinitely**: both our processes, the UI one and the
  `:background` one with the foreground service, were seen "not runnable because
  INFINITE_DEFER" in `dumpsys activity broadcasts` (reason `mBroadcastConsumerDeferApply`;
  other apps too), for minutes. So no CLASH_STARTED/STOPPED reached the UI; the service's
  own profile-changed / override-changed signals stayed queued (a mode change did nothing);
  the UI's stop request never arrived. Hence: the UI polls the status provider
  (`RunningProbe` in `ClashControl.kt`), the service signals itself in-process
  (`LocalBroadcasts`), and stop is a service command. Worth reporting to the PICO OS team.
- A plain Activity gets a system default window container, and `SpatialLaunchActivity`
  crashes if started inside it, so start it with `FLAG_ACTIVITY_NEW_TASK` from an activity
  with an empty `taskAffinity`.
- Apps are frozen a few seconds after their last window is hidden.
- Toasts are dropped while notification permission is denied.
- CameraX gets the passthrough camera image in a plain Android activity, so QR scanning
  uses CameraX + bundled ML Kit (`QrScannerActivity`), not SpatialML. The camera is
  EXTERNAL level with fixed focus and no zoom, mounted at 90° (upright image is portrait).
  Next to a preview stream CameraX caps analysis at 1080p: 4:3 falls back to 1280x960,
  16:9 gives 1920x1080 (used), 1.5x the pixels per degree of the 1280x720 the quickie
  library analysed. ML Kit keeps up at ~30 frames/s.

- Profile switching while running reloads the core through `ACTION_PROFILE_CHANGED`, now
  delivered in-process (an earlier test passed only because the broadcast happened not to
  be held). Updating a subscription does not use the phone app's alarm → `ProfileWorker` path; the
  window calls `patch` + `commit` directly so the result and errors show up in it.

- Settings are written from the UI process through `PreferenceProvider` (a content
  provider in `:background`) into the same `SharedPreferences` instance that `TunService`
  reads; nothing is cached on the UI side, so no `service` change was needed. Verified with
  `:background` kept alive between stop and start: IPv6 on adds `fdfe:dcba:9876::1` to
  `tun0`, bypass LAN off replaces the split routes with `default dev tun0`, the System stack
  opens a kernel TCP listener on 172.19.0.1, and "all but selected" removes the app's uid
  from the VPN's uid ranges (`dumpsys connectivity`).
- A disabled Spatial UI `Switch` drops its track colour, so on and off look the same; the
  settings window dims locked controls and blocks their input instead.
- The Dock (`com.picoxr.systemui`, read from PICO OS 6.3.0): its icon menu is fixed (Quit,
  which closes all the app's containers and force-stops it, and Keep in / Remove from Dock).
  It leaves out a container whose task was started with `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`
  or whose activity has the meta-data `com.picoxr.systemui.excludeRunning` = true. Apps
  cannot add shortcuts: system UI reads only pinned shortcuts, and its pin confirmation
  refuses every package but `tech.sanway.store`. Notification action buttons are shown in
  the notification center and work.


## Testing on a device

With adb root on a Swan:

- **Keep the display on without wearing the headset**: `setprop persist.pvr.sleep_by_static 0`,
  `setprop persist.psensor.sleep.delay -1`, `setprop persist.psensor.screenoff.delay 65535`
  (defaults seen on one device: `1`, `-1`, unset), then `input keyevent KEYCODE_WAKEUP` if it
  is already asleep.
- **Screenshot**: `am startservice -p com.picoxr.systemui -a systemui.intent.action.SCREEN_CAPTURE
  --ei type 0 --es from adb` saves the user's view to `/sdcard/DCIM/Screenshots/`. It is ignored
  while the display is asleep, and windows outside the field of view are not in it. Delete
  pulled copies through the media index (`content delete --uri
  content://media/external/images/media --where "_display_name='<file>'"`): `rm` leaves
  entries that still show, as broken thumbnails, in the gallery and in the file picker's
  "最近". Item URIs (`.../media/<id>`) cannot be deleted as root ("UID 0 has no associated
  package"); use the `--where` form.
- **Tapping**: `input tap x y` reaches app windows in their own pixel coordinates, except in
  the display's top-left 236×208 px, which a systemui window takes. Each window
  container is an Android window at the display origin (the main window is 1920×1280 for
  960×640 dp); dialogs are separate windows, centred in it. Read the frames with
  `dumpsys window windows`. Taps reach only the focused window; to focus the main window,
  send it the launcher intent (`am start -a android.intent.action.MAIN -c
  android.intent.category.LAUNCHER -n <applicationId>/com.github.kr328.clash.MainActivity`).
  This is not reliable while another of the app's windows is open: once, with the proxy
  groups window open, `dumpsys window` reported the main window focused after the launcher
  intent, yet the tap landed in the proxy groups window (and switched its mode). Close the
  other windows first (see Window buttons below), or dump right before tapping.
  `uiautomator dump` lists the focused window's Compose nodes with their bounds.
- **Closing a hidden window without its container id**: `dumpsys activity activities` shows
  its task and root task; when the root task holds only that task, `am stack remove
  <rootTaskId>` closes it (used to close a hidden toggle card after a test).
- **Window buttons**: the system close and minimize buttons are not Android windows. Their
  effect can be replayed as root: `service call spatial_container 1 i32 <id> i32 1` closes
  container `<id>` like the close button (with `killProcessIfLast`), `service call
  spatial_container 9 i32 <id> i32 0` hides it (`1` shows it again). Container ids and
  states are in `logcat` (`ContainerManager_STATE`).
- **Typing**: focusing a text field opens the system keyboard, a window at the display
  origin ([0,0][1488,864] on one device) that takes the taps there while it is shown. Type
  with `input text`, delete with `input keyevent KEYCODE_DEL`; `KEYCODE_ENTER` runs the
  field's keyboard action (search in settings, import in the link sheet). `input
  keycombination KEYCODE_CTRL_LEFT KEYCODE_A` / `KEYCODE_C` select and copy in a focused
  field; there is no shell clipboard command. `KEYCODE_BACK` hides the keyboard and keeps
  a sheet open.
- **Clipboard**: the screenshot command above puts every capture on the clipboard as an
  image, replacing whatever was copied. To test pasting, copy, paste, then take the
  screenshot.
- **Sheets and dialogs**: a sheet is its own window centred on its parent (the link sheet
  was [480,211][1440,1068] in the 1920×1280 main window), and `uiautomator dump` does not
  see inside it; tap by position. Alert dialogs (delete) are visible to `uiautomator dump`.
- **File picker**: DocumentsUI's picker is a full 1920×1280 window at the display origin, so
  its roots menu (top left) is in the tap dead zone, and its search only covers the current
  root. A file pushed with `adb push` appears in "最近" once indexed: `content call --uri
  content://media --method scan_file --arg /sdcard/Download/<file>` (the
  `MEDIA_SCANNER_SCAN_FILE` broadcast did nothing). Back did not close the picker in search
  mode; `am force-stop com.android.documentsui` does, and the app gets a cancel. Remove the
  test file with `content delete` on `content://media/external/file` as above.
- **Serving a test profile**: `python3 -m http.server 18080 --bind 127.0.0.1` on the Mac and
  `adb reverse tcp:18080 tcp:18080` make `http://127.0.0.1:18080/<file>` reachable from
  the core. mihomo rejects a profile without any proxy (`profile does not contain proxies
  or proxy-providers`), so give it at least a dummy one. An import selects the new
  profile: select the previous one again and delete the test profile afterwards.

## License

Copyright © 2026 solaire-astora. The code taken from ClashMetaForAndroid and mihomo stays
under its authors' copyright (credited on the About page and in `NOTICE`).

GPL-3.0, inherited from ClashMetaForAndroid: see `LICENSE` and `NOTICE`. Keep both, and
publish the source of any build you distribute. The source of this app is published at
<https://github.com/solaire-astora/ClashSpacePro>; the app's About page (设置 → 关于) shows
the no-warranty notice and that address as plain text: PICO store review rejects links
that leave the app for the web.
