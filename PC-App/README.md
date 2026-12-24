# Caster PC Remote

The PC side of the **Caster** Android app's "PC remote": Java 25 + JavaFX, with a small native helper (`psfe`) for
power, volume, brightness and the process and application lists. It runs on Windows, Linux and macOS.

## Using it

- **Pairing**: open Caster on the phone, press *Scan network* on the *Phone* page (it scans the local /24 networks for
  Caster on port 8080), pick the phone and press *Pair* (type the code shown in Caster, or accept the request on the
  phone). Or scan the QR code in the window with Caster (Remote, PC, Scan QR code).
  The key the phone hands over is stored in `~/.pcoid/caster.json` (mode 600 on Linux/macOS); press *Forget phone* or
  delete the file to unpair.
- **What works**: touchpad, keyboard and text, media/volume keys, power/lock, the live PC screen on the phone, PC
  statistics, clipboard and file sending, phone-microphone playback on the PC, and the PC tools: tilt-to-move mouse
  (phone only), PC camera view, task manager, app launcher, brightness, blank screen, open a link on the PC and run a
  command.
- **Run commands** is off until you switch on *Run commands* on the *Controls* page. Whoever controls the paired phone
  can then run programs on this PC, so only switch it on when you want it.
- **Network**: the phone must reach this PC on UDP 45777 (fast mouse input) and, for QR pairing, on the TCP port shown in
  the QR code. If the Windows/Linux firewall asks, allow Java on private networks.
  - **Windows firewall**: Windows rules belong to one exact program path, so a new or moved `Caster.exe` has no rule, and
    a Cancel on the Windows prompt creates a *Block* rule. Caster checks this at start-up; if it is missing or blocked, the
    Phone page shows an **Allow Caster** button (one administrator prompt) that adds inbound Allow rules for this program
    (UDP and TCP, all profiles, so Public networks such as a phone hotspot work) and removes this program's Block rules.
  - **Mouse falls back automatically**: the PC reports `udp=1|0` (did a signed UDP packet arrive in the last 30 s) in every
    poll. While it is `0` the phone sends mouse moves over the normal HTTP channel (slower, but it works through a
    firewall) and probes UDP once in a while; it goes back to UDP as soon as packets get through.
  - **Several networks**: the QR code carries every private address of this PC (real adapters first, virtual ones such as
    Hyper-V/WSL/VMware last); the phone tries each one.
- **Game controller** (phone: PC tools, Game controller): the phone's on-screen controller becomes keyboard keys and
  mouse movement, so no driver is needed. Defaults: D-pad = arrow keys, left stick = W A S D, right stick = mouse,
  cross = Space, circle = E, square = R, triangle = F, L1 = Shift, L2 = right mouse button, R1 = Q, R2 = left mouse
  button, L3 = Ctrl, R3 = V, Select = Tab, Start = Esc. Every key is let go if the phone stops sending (about half a
  second), when the phone leaves the screen, and when the app quits. Games that accept only a real Xbox/XInput
  controller do not see this; that needs a virtual-controller driver (ViGEmBus), which Caster does not install.
- **Choose the keys** (PC app, **Gamepad** page): click the key next to a button and press the key you want, or a
  combination such as Ctrl+C (up to four keys); the **Mouse** menu gives the left, right or middle mouse button, and
  **Reset** goes back to the default. Pick a game in "Keys for" (the names of the layouts the phone has opened appear
  there, or add one by typing its name) to give that game its own keys; buttons you leave alone use the "All games"
  key. A slider sets how fast the right stick and tilt-to-mouse move the pointer. "Buttons named like" only changes
  the names shown here (Generic, Xbox, PlayStation 5, Nintendo). Changes apply at once. They are stored in
  `~/.pcoid/caster.json` as `gamepadKeys` (all games), `gamepadProfiles` (per game, for example
  `"gamepadProfiles": { "Racing": { "cross": "SPACE", "r2": "UP", "lstickleft": "LEFT" } }`, matched without regard to
  case), `gamepadMouseSpeed` (4 to 60, default 20) and `gamepadStyle`. Control names: up, down, left, right,
  triangle, cross, square, circle, l1, l2, r1, r2, select, start, l3, r3, lstickup, lstickdown, lstickleft,
  lstickright; keys: A-Z, 0-9, F1-F12, SPACE, ENTER, ESC, TAB, SHIFT, CTRL, ALT, arrows, MOUSE1/2/3.
- **A layout for each game**: on the phone the controller has a "Layouts" button. Make a layout named after the game
  (empty, or a copy of one you have), then add, drag, resize and remove controls. The built-in "Default" layout cannot
  be changed, but "Customize" makes an editable copy. The phone tells this app which layout is open, and that game's
  keys (above) apply while it is open.
- **Controller options** (phone: Options button in the controller): name the buttons like an Xbox, PlayStation 5 or
  Nintendo controller (only the labels change), and use the motion sensor as a steering wheel (left stick sideways),
  to tilt the left stick, or to look around with the mouse (right stick). Sensitivity Low/Medium/High, flip
  left-right or up-down, and "Recenter" to set the pose that counts as straight. This is all done on the phone, so
  the PC sees the same stick movements either way.
- **Limits of any remote mouse**: Windows does not let a normal program control elevated (administrator) windows, the UAC
  prompt or the lock screen; Wayland (Linux) and macOS need their own input permissions.
- **Not supported**: WebRTC screen streaming (the phone falls back to JPEG pictures automatically), HTTPS phones
  (`https://` server address: turn HTTPS off in Caster's sharing settings), and PC audio streaming to the phone.

Run it with `gradlew run` using any JDK (Gradle finds or needs JDK 25 through its toolchain), build an installer with
`gradlew jpackage`. Tests: `gradlew test` runs the PC app against a fake phone (`src/test/java/PS/caster`); they run
headless, so they never move the real mouse.

## Building an installer

`./build_installer.sh` builds the installer for the OS it runs on into `build/jpackage/`: a `.deb` on Linux, an `.exe`
on Windows (run it in Git Bash; needs WiX Toolset plus the Windows build requirements below), a `.dmg` on macOS.
`./build_installer.sh rpm` or `msi` builds the other format.

The Windows installer wizard is Caster's own: `src/installer/ui.wxf` (the standard WiX "install folder" wizard plus a
"Start Caster now" tick box on the last page) with the two pictures `dialog.bmp` and `banner.bmp`, which
`src/installer/make_images.py` draws from `Caster.png` (run it only when the logo or colours change). Gradle's
`installerResources` task puts them next to the icon for `jpackage`. The look is limited to what Windows Installer
dialogs can do (fixed size, system fonts); a fully modern wizard would need a different installer tool.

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

Notes: macOS asks for the Accessibility (mouse/keyboard), Screen Recording (PC screen view) and Automation (power, volume)
permissions. Mouse/keyboard injection and screen capture use `java.awt.Robot`, which does not work on a Wayland session
(use an X11 session). A missing tool is logged and the action is ignored.
