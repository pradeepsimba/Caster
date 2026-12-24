# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Caster: an Android app (Kotlin, Jetpack Compose, Material 3; package `mano.algo.caster`, minSdk 26, targetSdk 37, single `:app` module) that shares the phone's videos over the local Wi-Fi. A browser or TV opens the phone's address, asks to pair, and the phone owner approves it. It also casts to Chromecast and works as a remote for Fire TV, Android TV, Samsung, LG and ADB-enabled TVs.

## Repository layout

- `Android/`: the Caster app (everything below, including the Gradle project; run all Gradle commands from this folder).
- `PC-App/`: the PC app (Java 25 + JavaFX, native helper `psfe`). Run its Gradle commands from this folder with JDK 25 (`JAVA_HOME`); see `PC-App/README.md`.
- `docs/`: the web player, served by GitHub Pages and bundled into the APK assets (`../../docs` from `Android/app`).

## Commands

Run from `Android/` (on Windows use `gradlew` / `gradlew.bat`).

- Unit tests: `./gradlew :app:testDebugUnitTest`
- One test class / method: `./gradlew :app:testDebugUnitTest --tests "mano.algo.caster.server.PairingManagerTest"` (add `.methodName` for a single test)
- Lint: `./gradlew :app:lintDebug`
- Debug build: `./gradlew :app:assembleDebug`
- Release APK: `./gradlew assembleRelease` (`build_apk.sh`; prints the output path)
- Install on a connected device: `./gradlew installDebug` (`run.sh`). It installs on every connected adb device; set `ANDROID_SERIAL` to pick one. `debug-on-device.bat` asks which device, installs, starts the app and tails its log; `connect_device.sh` connects over wireless adb.

"Recheck everything" in this project means: re-read the changes, then run unit tests + lint + a debug build.

Release signing reads `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) in `Android/`. `app/build.gradle.kts` creates the signing config whenever that file exists, so `assembleRelease` fails with "Keystore file not found" if the key named there is missing. Do not create or alter keys or secrets.

## Working rules for this repo

- The owner tests on their own phone and TVs. Write the code only: do not start, install to, or drive an emulator/device yourself. Compile, unit-test, lint and build checks are fine.
- When finishing, say plainly what was not tested on real hardware (TV protocols are mostly verified only against loopback fakes in the unit tests).

## Architecture

The app is a foreground service running an HTTP server, a Compose UI that controls it, and several independent "talk to a TV" clients. Most state lives in process-wide Kotlin `object` singletons exposing `StateFlow`s that the UI collects; there is no DI framework, and only `PcRemoteViewModel` currently uses a `ViewModel`.

**Sharing server (`server/`)**
- `MediaServerService` (foreground service, `mediaPlayback` type) owns the lifecycle: it binds the network, picks a port (with fallbacks), starts `LocalMediaServer` (Ktor Netty 3.2.3 + WebSockets), announces `<name>.local` via `MdnsResponder` (only on Android 16+, SDK >= BAKLAVA), and publishes `ServerState` (Stopped / Starting / Running / Error). It reconciles on network changes and has a watchdog and an auto-stop timer. Notification actions and shortcuts (`quick/QuickAction`, tile, widget, `WifiWatcher`/`WifiReceiver`) all go through its `start()`/`stop()`.
- `LocalMediaServer` serves the bundled web page (`docs/index.html`, added to the app's assets in `app/build.gradle.kts` and also the GitHub Pages site, so edit it there) plus a token-protected API (listing, thumbnails, `/video/{id}` with Range & `VideoTranscoder` support, subtitles, `/api/remote`, `/api/party` Watch Party sync & chat, `/api/live.mp4`/`/api/live.mjpeg` Live Mirror, `/api/upload`, `/api/clipboard`, `/api/zip`). Uses `LocalMediaAuth` (`Authorization: Bearer`, `HttpOnly` cookie, or `?t=`) and `LocalMediaUpnpRoutes` for UPnP/DLNA MediaServer:1. `WebRtcMirrorManager` adds WebRTC streaming via `stream-webrtc-android`.
- Access control is `PairingManager` (pairing requests, codes, approvals, known screens, per-screen video limits and time limits, expiry) + `ShareSettings` (what is shared: all / folders / selected; port; name; extras). `RemoteControl`, `WatchPartyManager`, `UpnpServer`, `LiveMirrorServer`, `ResumeStore`, `WatchLog`, `ActivityTracker`, `SubtitleFinder` are persistence/helper objects. Several keep data in SharedPreferences; any new preference file or host-key/pin file must be excluded in `res/xml/backup_rules.xml` and `data_extraction_rules.xml`.

**TV remote (`tv/`)** — `TvRemote` is one big state machine (`State`: Idle, Connecting, NeedsPin, Connected, Failed) choosing a `Link` (FireTv, AndroidTv, Samsung, Lg, Adb) after detecting the TV by probing ports. Protocols are hand-written, with no vendor SDKs:
- Fire TV: HTTPS + 4-digit PIN (`FireTvApi`); volume goes through ADB.
- Android TV Remote v2: hand-rolled protobuf over TLS with a client certificate, 6-character pairing code, voice (`AndroidTvApi`, `AndroidTvLink`, `VoiceRecorder`).
- Samsung and LG webOS: WebSocket (`WebSocketClient`, `WebSocketTvs`), keys/tokens stored per host. LG opens a second pointer-input socket for buttons.
- ADB via the `dadb` library. `LanNetwork` binds TV sockets to the Wi-Fi `Network` (needed when mobile data is on). `TvCommands` maps `TvKey` codes to each protocol's commands. Connection logic uses a generation counter (`generation` / `mine`) so a stale attempt can never overwrite a newer one: keep that pattern when adding flows.

**Casting (`cast/`)** — `CastController` wraps the Google Cast SDK + MediaRouter: the Chromecast fetches the file from the phone's server (so casting needs sharing on and the same Wi-Fi). `DlnaRendererClient` discovers UPnP/DLNA `MediaRenderer:1` TVs via SSDP and pushes URLs via `AVTransport:1`. `ShareIntake` handles "share a video to Caster".

**Remote Connections & PC Remote (`remote/`)** — `ConnectionsScreen` supports SSH (`SshSession` with TOFU host-key verification in `SshKnownHosts`, SFTP editor, quick dashboard), RDP (`RdpSession` backed by `FreeRdpNative` / FreeRDP 3 for `arm64-v8a` only with `RdpKnownHosts` TOFU certificate verification, bidirectional `cliprdr` text clipboard sync with Unicode-typing fallback, OpenSL ES `rdpsnd`/`audin` audio, drive redirection, and display resize), VNC (`VncSession`), Telnet (`TelnetSession`), FTP, SMB (`smbj`), and WebDAV. `PcRemoteController` unifies Bluetooth HID, Wi-Fi PC App (`PcWifiController` + the Java PC app in `PC-App/` for Windows/Linux/macOS, `X-Caster-Key` auth), and Wi-Fi USB Dongle. The Java PC app in `PC-App/` (`PS.caster`) speaks the protocol. Beyond the touchpad, `ui/PcRemoteTools.kt` (`PcToolsCard`) adds tilt-to-move, PC camera view, brightness, blank screen, open link, task manager, app launcher and run-command: phone→PC commands `sys:brightness_up|brightness_down|blank`, `url:`, `app:`, `kill:`, `run:<id>:`; mouse input goes over UDP 45777 with an automatic HTTP fallback (`remote/UdpPathState`: the PC's events poll carries `udp=1|0`; older PC apps send nothing and keep UDP); the `caster-pc://` QR `host` may be a comma-separated list of addresses; the game controller (`ui/PcGamepadScreen`, `remote/GamepadState`) sends the WHOLE state (button bits + 4 stick axes + a 16-bit counter) as UDP type 6 or HTTP `gp:seq,buttons,lx,ly,rx,ry` (the queued older one is replaced), never press/release events; the PC (`Gamepad.java`) turns it into keys/mouse, releases everything 0.5 s after the packets stop, and announces support with `gp=1` in its poll (button bits and layout must match on both sides: 16 bits, L3/R3 are bits 14 and 15); the phone names the buttons Xbox/PS5/Nintendo (`remote/GamepadStyle`, labels only) and can drive a stick from the motion sensor (`remote/GamepadSensors` maths, `ui/PcGamepadSensor`, options kept by `GamepadLayoutStore.options`), so the PC only ever sees axes; the PC app has a Gamepad page (`GamepadPage.java`) where each control gets a key or key combination, per game or for all games (`gamepadKeys`/`gamepadProfiles`/`gamepadMouseSpeed` in caster.json, applied live through `CasterClient.applyGamepadSettings`); controller layouts are per game, built in `remote/GamepadLayout` (positions as fractions of the screen) and saved by `GamepadLayoutStore` in `caster_gamepad.xml` (excluded from backups); the open layout's name goes to the PC as `gpl:name` so `Gamepad.java` can apply that game's keys (`gamepadProfiles` in caster.json); opening the task manager or app list sends `tools:now` so the PC app (`ToolsPusher.poke`) answers at once instead of at its next 0.5 s check (the Windows process and app lists come from `psfe`: a Toolhelp snapshot and a Start Menu shortcut scan, cached 15 s); the PC answers on `GET /api/pc-remote/features` (what the phone is looking at) and `POST /api/pc-remote/data` (`PcTools`); the camera reuses the live-view route via `"src":"webcam"` in the screen config. Phone→PC files are pulled: the phone queues them in `remote/PcOutbox`, the PC app (`PhoneFiles`) polls `/api/pc-remote/outbox` (PC key only) and saves to `Downloads/Caster`. The PC app reports text-field focus (`TextFocusWatcher` helper scripts) as `{"type":"text_focus"}` on `/api/pc-remote/data`; the full-screen touchpad (`ui/PcFullScreenPad`) opens the keyboard from it.

**UI (`ui/`, `ui/viewmodel/`)** — 4-tab Compose app (`SHARE`, `REMOTE`, `CONNECT`, `TOOLS`) in `CasterApp` (`HomeScreen`, `RemoteScreen`, `PcTouchpadScreen` + `PcShortcutDeck`, `ConnectionsScreen`, `ToolsScreen`, plus full-screen `SettingsScreen`, `HistoryScreen`, and media pickers). `ui/viewmodel/` contains `PcRemoteViewModel` (wired in `PcTouchpadScreen`), `ConnectionsViewModel` (wired in `ConnectionsScreen` for protocol filter, search query, editor dialog, and delete confirmation), and `ToolsViewModel` (wired in `ToolsScreen` for active tool/host inspection, busy state, and speed-test status). The phone's IP/port/`.local` address is shown only in Settings (and carried by the QR code in `QrCode.kt`); keep it out of other screens, notifications and messages.

**Cross-cutting** — `CrashLog` writes crash records and an "activity trail" (`CrashLog.note(...)`) shown in Settings > Diagnostics; use it to make hard-to-reproduce TV/connection failures traceable. PIN lock is in `security/PinLock`, and `security/LocalTlsPin` persists TOFU TLS certificate pins for Chromecast and Fire TV in `filesDir/local_tls_pins.properties`. The app targets Android 17, which requires the `ACCESS_LOCAL_NETWORK` permission before any LAN traffic.

## Tests

JUnit-only unit tests under `app/src/test/java/mano/algo/caster/` (`server/`: pairing, resume; `tv/`: command mapping and loopback fake TVs for Android TV and WebSocket TVs; `security/`: PIN, `LocalTlsPinTest`; `remote/`: SSH, SMB, `RdpKnownHostsTest`). They avoid Android classes, so they run on the JVM. `app/src/androidTest` holds only instrumented scaffolding.
