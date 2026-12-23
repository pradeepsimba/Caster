# 2022updatedesktop

## Caster PC remote (default mode)

Started normally, this app is the PC side of the **Caster** Android app's "PC remote" (it replaces the Python app in
`Caster/pc-remote`). The old PCOID phone app is still supported: start with `--legacy` (or `-Dpcoid.legacy=true`).

- **Pairing**: press *Find phone* (scans the local /24 networks for Caster on port 8080), pick the phone and press *Pair*
  (type the code shown in Caster, or accept the request on the phone), or scan the QR code in the window with Caster.
  The key the phone hands over is stored in `~/.pcoid/caster.json` (mode 600 on Linux/macOS); delete the file or press
  *Forget phone* to unpair.
- **What works**: touchpad, keyboard and text, media/volume keys, power/lock, the live PC screen on the phone,
  PC statistics, clipboard and file sending, and the PC tools: tilt-to-move mouse (phone only), PC camera view, task
  manager, app launcher, brightness, blank screen, open a link on the PC and run a command.
- **Run a command** is off until you tick *Allow the phone to run commands on this PC* in this window. Whoever controls
  the paired phone can then run programs here, so only switch it on when you want it.
- **Network**: the phone must reach this PC on UDP 45777 (fast mouse input) and, for QR pairing, on the TCP port shown in
  the QR code. If the Windows/Linux firewall asks, allow Java on private networks.
- **Not ported from the Python app**: WebRTC screen streaming (the phone falls back to JPEG pictures automatically), the
  WebSocket command channel (this app uses the phone's long-poll channel), HTTPS phones (`https://` server address: pair
  with the phone's HTTP port instead), PC audio streaming to the phone and phone-microphone playback on the PC, and the
  `/pc-media` browser (the Caster app does not use it).
- **Not testable here / needs real hardware**: the Linux/macOS builds, Wayland (java.awt.Robot cannot capture or control
  it), webcams, and the Caster Android UI (compiled and unit-tested only).

Tests: `gradlew test` runs the PC app against a fake phone (`src/test/java/PS/caster`). They run headless, so they never
move the real mouse.


## Platform support

The PC server runs on Windows, Linux and macOS. The OS-specific work (power, lock, blank screen, volume, media keys,
brightness, application list, task manager, kill) goes through `PS.platform.SystemControl`
(`src/main/java/PS/platform`), which uses the native library **psfe** (`psfe/src/main/cpp/psfe.cpp`, built with
CMake on every OS):

| | Windows | Linux | macOS |
|---|---|---|---|
| Library | `psfe.dll` (C++, Qt 6, Win32) | `libpsfe.so` (C++17 + POSIX, **no Qt**) | `libpsfe.dylib` (C++17 + POSIX, no Qt) |
| Power, lock, blank screen | Win32 / `shutdown` | `systemctl`, `loginctl`, `xset` | `osascript`, `pmset` |
| Volume / media keys | key events (`SendInput`) | `pactl`/`wpctl`/`amixer`, `playerctl` | `osascript` (media keys: Music and Spotify only) |
| Brightness | WMI | `brightnessctl`, `light`, `xbacklight` | not supported |
| App list | Start-menu shortcuts | `.desktop` files | `.app` folders |
| Task manager / kill | WMI / `taskkill` | `/proc` / `kill` | `libproc` / `kill` |

**Build requirements.** Windows: CMake, Visual Studio C++ tools and Qt 6 (see `psfe/build.gradle`). Linux and macOS: only
CMake 3.21+, a C++17 compiler (`g++`/`clang++`), `make` or `ninja`, and the JDK (for its headers). Nothing else; `gradlew run`
or `gradlew jpackage` builds the library into `psfe/build/native` and puts it into the app image. On Linux/macOS the library
is optional: if CMake or a compiler is missing the build only warns, and the same jobs are done with the command line
tools listed above (and Java for the `ps`/`.desktop` parts).

`jpackage` can only build the installer of the OS it runs on: run `gradlew jpackage` on each OS
(`.exe`/`.msi`, `.deb`/`.rpm`, `.dmg`). The `.deb` needs `dpkg` and `fakeroot`, the `.rpm` needs `rpmbuild`.

Notes: game-pad settings (`playerN.json`) live in the current directory on Windows and in `~/.pcoid/` on Linux/macOS.
macOS asks for the Accessibility (mouse/keyboard), Screen Recording (PC screen view) and Automation (power, volume)
permissions. Mouse/keyboard injection and screen capture use `java.awt.Robot`, which does not work on a Wayland session
(use an X11 session). A missing tool is logged and the action is ignored.
