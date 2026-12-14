# Caster PC Remote Desktop Application

Standalone installable desktop receiver for Windows (`.exe`) and Linux (`.deb`).
This folder is intentionally kept separate from the Android APK so you can share the built installer via Caster's media share or install it directly on your PC.

## Features
- **Authentication required**: Connects using either the 6-digit **Pair Code** shown in Caster's *PC Remote -> Wi-Fi PC App* card, or by sending an approval request to your phone (`Allow PC App Access?`).
- **Fast HTTP Keep-Alive polling**: Reuses a persistent TCP connection with coalesced mouse deltas for low-latency cursor, keyboard, and media control.
- **Auto-discovery**: Built-in LAN scanner to locate your phone's Caster server automatically.

## Building

### Linux (`.deb`)
```bash
cd pc-remote/src
./build.sh
```
Output: `pc-remote/applications/caster-pc-remote_1.0.0_all.deb`
Install with:
```bash
sudo apt install ./pc-remote/applications/caster-pc-remote_1.0.0_all.deb
```

### Windows (`.exe`)
On Windows (with Python 3.10+ and `pip install pyinstaller`):
```bat
cd pc-remote\src\windows
build_windows.bat
```
Output: `pc-remote/applications/CasterPcRemote.exe`
