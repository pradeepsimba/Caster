# Caster

Caster is an all-in-one Android local media sharing hub, TV remote, remote desktop/server client, and PC remote suite.

## Modules

- **Android App (`app/`)** — Kotlin, Jetpack Compose, Material 3 (`mano.algo.caster`, `minSdk 26`, `targetSdk 37`)
  - **Share**: Local Wi-Fi HTTP/HTTPS media server (`LocalMediaServer`), mDNS (`<name>.local` on Android 16+), pairing & access limits, live transcoding, Watch Party sync & chat, Live Mirror (screen/camera), File Drop inbox, Clipboard Sync, UPnP/DLNA `MediaServer:1`, bandwidth throttling, and Automation Scenes.
  - **Cast**: Google Cast SDK + MediaRouter and UPnP/DLNA `MediaRenderer:1` client.
  - **Remote**: Zero-SDK TV remotes for Fire TV, Android TV Remote v2 (TLS + protobuf + voice), Samsung & LG webOS (WebSocket), ADB (`dadb`), macros, Wake-on-LAN, and TV sleep timer.
  - **Connect**: SSH (JSch, SFTP editor, quick dashboard, TOFU known hosts, snippets, RSA keygen), RDP (FreeRDP 3 native client, `arm64-v8a` only, with TOFU certificate pinning, bidirectional `cliprdr` text clipboard sync, OpenSL ES `rdpsnd`/`audin` audio, drive redirection, and display resize), VNC, Telnet, FTP, SMB, and WebDAV.
  - **PC Remote**: Bluetooth HID, Wi-Fi PC App bridge, and Wi-Fi USB dongle support.
  - **Tools & Security**: LAN scanner, port probe, LAN speed test, quick QR generator, PIN/biometric lock (with Connect-only option), passphrase-encrypted backups (`BackupManager`), AMOLED true black & accent themes, panic Disconnect All, and redacted diagnostics export.
- **Web Player / PWA (`docs/`)** — Bundled into the Android APK assets and hosted on GitHub Pages. Includes manifest icons, Web Share Target, service worker caching, subtitle size/sync controls, sleep timer, and A–B loop.
- **PC Remote Desktop Receiver (`pc-remote/`)** — Standalone Python desktop app for Linux (`.deb`) and Windows (`.exe`) with encrypted config, QR pairing, HTTP keep-alive polling, adaptive cross-platform screen capture (Wayland Portal/PipeWire, X11, Pillow, mss), audio streaming, and telemetry helper (`pc_stats.py`).

## Build & Verify

```bash
# Unit tests
./gradlew :app:testDebugUnitTest

# Lint
./gradlew :app:lintDebug

# Debug APK
./gradlew :app:assembleDebug

# Release APK (requires keystore.properties)
./gradlew assembleRelease
```

### PC Remote Installers

- **Linux (`.deb`)**: `cd pc-remote/src && ./build.sh`
- **Windows (`.exe`)**: `cd pc-remote\src\windows && build_windows.bat`

## Output

Release APK: `app/build/outputs/apk/release/app-release.apk`
