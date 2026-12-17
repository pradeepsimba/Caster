"""Cross-platform input backend for Windows (Win32), macOS (CoreGraphics), and Linux (Wayland Portal / xdotool)."""

import platform
import shutil
import subprocess

SYS = platform.system()

# Full HID A-Z (0x04..0x1D) + navigation keys
KEYSYM_MAP = {
    **{0x04 + i: 0x0061 + i for i in range(26)},
    0x28: 0xFF0D,
    0x29: 0xFF1B,
    0x2A: 0xFF08,
    0x2B: 0xFF09,
    0x2C: 0x0020,
    0x3E: 0xFFC2,
    0x4B: 0xFF55,
    0x4E: 0xFF56,
    0x4F: 0xFF53,
    0x50: 0xFF51,
    0x51: 0xFF54,
    0x52: 0xFF52,
}

MEDIA_KEYSYM = {
    0xCD: 0x1008FF14,
    0xB5: 0x1008FF17,
    0xB6: 0x1008FF16,
    0xE9: 0x1008FF13,
    0xEA: 0x1008FF11,
    0xE2: 0x1008FF12,
}

MOD_KEYSYMS = [(1, 0xFFE3), (2, 0xFFE1), (4, 0xFFE9), (8, 0xFFEB)]

WIN_KMAP = {
    **{0x04 + i: 0x41 + i for i in range(26)},
    0x28: 0x0D,
    0x29: 0x1B,
    0x2A: 0x08,
    0x2B: 0x09,
    0x2C: 0x20,
    0x3E: 0x74,
    0x4B: 0x21,
    0x4E: 0x22,
    0x4F: 0x27,
    0x50: 0x25,
    0x51: 0x28,
    0x52: 0x26,
}

WIN_MKMAP = {
    0xCD: 0xB3,
    0xB5: 0xB0,
    0xB6: 0xB1,
    0xE9: 0xAF,
    0xEA: 0xAE,
    0xE2: 0xAD,
}


class WindowsBackend:
    def __init__(self):
        import ctypes

        self.ctypes = ctypes
        self.user32 = ctypes.windll.user32
        self.MOUSEEVENTF_MOVE = 0x0001
        self.MOUSEEVENTF_LEFTDOWN = 0x0002
        self.MOUSEEVENTF_LEFTUP = 0x0004
        self.MOUSEEVENTF_RIGHTDOWN = 0x0008
        self.MOUSEEVENTF_RIGHTUP = 0x0010
        self.MOUSEEVENTF_WHEEL = 0x0800
        self.MOUSEEVENTF_HWHEEL = 0x1000
        self.KEYEVENTF_EXTENDEDKEY = 0x0001
        self.KEYEVENTF_KEYUP = 0x0002
        self.KEYEVENTF_UNICODE = 0x0004
        self.EXTENDED_VKS = {0x25, 0x26, 0x27, 0x28, 0x5B, 0x5C, 0xA3, 0xA5}

        ulong_ptr = ctypes.c_size_t

        class MOUSEINPUT(ctypes.Structure):
            _fields_ = [
                ("dx", ctypes.c_long),
                ("dy", ctypes.c_long),
                ("mouseData", ctypes.c_ulong),
                ("dwFlags", ctypes.c_ulong),
                ("time", ctypes.c_ulong),
                ("dwExtraInfo", ulong_ptr),
            ]

        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [
                ("wVk", ctypes.c_ushort),
                ("wScan", ctypes.c_ushort),
                ("dwFlags", ctypes.c_ulong),
                ("time", ctypes.c_ulong),
                ("dwExtraInfo", ulong_ptr),
            ]

        class HARDWAREINPUT(ctypes.Structure):
            _fields_ = [
                ("uMsg", ctypes.c_ulong),
                ("wParamL", ctypes.c_ushort),
                ("wParamH", ctypes.c_ushort),
            ]

        class INPUT_UNION(ctypes.Union):
            _fields_ = [
                ("mi", MOUSEINPUT),
                ("ki", KEYBDINPUT),
                ("hi", HARDWAREINPUT),
            ]

        class INPUT(ctypes.Structure):
            _fields_ = [("type", ctypes.c_ulong), ("union", INPUT_UNION)]

        self._MOUSEINPUT = MOUSEINPUT
        self._KEYBDINPUT = KEYBDINPUT
        self._INPUT_UNION = INPUT_UNION
        self._INPUT = INPUT
        self.user32.SendInput.argtypes = [ctypes.c_uint, ctypes.POINTER(INPUT), ctypes.c_int]
        self.user32.SendInput.restype = ctypes.c_uint

    def _send_inputs(self, events: list):
        if not events:
            return
        arr = (self._INPUT * len(events))(*events)
        self.user32.SendInput(len(events), arr, self.ctypes.sizeof(self._INPUT))

    def _mouse_input(self, flags: int, dx: int = 0, dy: int = 0, data: int = 0):
        return self._INPUT(
            type=0,
            union=self._INPUT_UNION(
                mi=self._MOUSEINPUT(
                    dx=int(dx),
                    dy=int(dy),
                    mouseData=self.ctypes.c_uint32(int(data)).value,
                    dwFlags=flags,
                    time=0,
                    dwExtraInfo=0,
                )
            ),
        )

    def _key_input(self, vk: int, key_up: bool = False):
        flags = self.KEYEVENTF_KEYUP if key_up else 0
        if vk in self.EXTENDED_VKS:
            flags |= self.KEYEVENTF_EXTENDEDKEY
        scan = self.user32.MapVirtualKeyW(vk, 0)
        return self._INPUT(
            type=1,
            union=self._INPUT_UNION(
                ki=self._KEYBDINPUT(wVk=vk, wScan=scan, dwFlags=flags, time=0, dwExtraInfo=0)
            ),
        )

    def move(self, dx: int, dy: int):
        self._send_inputs([self._mouse_input(self.MOUSEEVENTF_MOVE, dx=dx, dy=dy)])

    def click(self, btn: int):
        if btn == 1:
            self._send_inputs([
                self._mouse_input(self.MOUSEEVENTF_LEFTDOWN),
                self._mouse_input(self.MOUSEEVENTF_LEFTUP),
            ])
        elif btn == 3:
            self._send_inputs([
                self._mouse_input(0x0020),  # MOUSEEVENTF_MIDDLEDOWN
                self._mouse_input(0x0040),  # MOUSEEVENTF_MIDDLEUP
            ])
        else:
            self._send_inputs([
                self._mouse_input(self.MOUSEEVENTF_RIGHTDOWN),
                self._mouse_input(self.MOUSEEVENTF_RIGHTUP),
            ])

    def mouse_down(self, btn: int):
        flag = self.MOUSEEVENTF_LEFTDOWN if btn == 1 else (0x0020 if btn == 3 else self.MOUSEEVENTF_RIGHTDOWN)
        self._send_inputs([self._mouse_input(flag)])

    def mouse_up(self, btn: int):
        flag = self.MOUSEEVENTF_LEFTUP if btn == 1 else (0x0040 if btn == 3 else self.MOUSEEVENTF_RIGHTUP)
        self._send_inputs([self._mouse_input(flag)])

    def system_action(self, action: str):
        if action == "lock":
            ctypes.windll.user32.LockWorkStation()
        elif action == "sleep":
            subprocess.Popen(["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"])
        elif action == "shutdown":
            subprocess.Popen(["shutdown", "/s", "/t", "0"])
        elif action == "restart":
            subprocess.Popen(["shutdown", "/r", "/t", "0"])
        elif action == "alt_tab":
            self.key(0x04, 0x2B)  # Alt + Tab

    def scroll(self, wheel: int):
        self._send_inputs([self._mouse_input(self.MOUSEEVENTF_WHEEL, data=int(wheel) * 120)])

    def scroll_h(self, wheel: int):
        self._send_inputs([self._mouse_input(self.MOUSEEVENTF_HWHEEL, data=int(wheel) * 120)])

    def key(self, mods: int, usage: int):
        mod_vks = [(1, 0xA2), (2, 0xA0), (4, 0xA4), (8, 0x5B)]
        events = []
        for bit, vk in mod_vks:
            if mods & bit:
                events.append(self._key_input(vk, key_up=False))
        vk = WIN_KMAP.get(usage)
        if vk:
            events.append(self._key_input(vk, key_up=False))
            events.append(self._key_input(vk, key_up=True))
        for bit, vk in reversed(mod_vks):
            if mods & bit:
                events.append(self._key_input(vk, key_up=True))
        self._send_inputs(events)

    def media_key(self, usage16: int):
        vk = WIN_MKMAP.get(usage16)
        if vk:
            self._send_inputs([
                self._INPUT(
                    type=1,
                    union=self._INPUT_UNION(
                        ki=self._KEYBDINPUT(wVk=vk, wScan=0, dwFlags=self.KEYEVENTF_EXTENDEDKEY, time=0, dwExtraInfo=0)
                    ),
                ),
                self._INPUT(
                    type=1,
                    union=self._INPUT_UNION(
                        ki=self._KEYBDINPUT(
                            wVk=vk,
                            wScan=0,
                            dwFlags=self.KEYEVENTF_EXTENDEDKEY | self.KEYEVENTF_KEYUP,
                            time=0,
                            dwExtraInfo=0,
                        )
                    ),
                ),
            ])

    def type_text(self, text: str):
        events = []
        for ch in text:
            code = ord(ch)
            events.append(
                self._INPUT(
                    type=1,
                    union=self._INPUT_UNION(
                        ki=self._KEYBDINPUT(0, code, self.KEYEVENTF_UNICODE, 0, 0)
                    ),
                )
            )
            events.append(
                self._INPUT(
                    type=1,
                    union=self._INPUT_UNION(
                        ki=self._KEYBDINPUT(0, code, self.KEYEVENTF_UNICODE | self.KEYEVENTF_KEYUP, 0, 0)
                    ),
                )
            )
        self._send_inputs(events)


class XdotoolBackend:
    def __init__(self):
        self.bin = shutil.which("xdotool")
        if not self.bin:
            raise RuntimeError("xdotool not found")

    def _run(self, *args: str):
        subprocess.Popen([self.bin, *args], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    def move(self, dx: int, dy: int):
        self._run("mousemove_relative", "--", str(dx), str(dy))

    def click(self, btn: int):
        self._run("click", "1" if btn == 1 else ("2" if btn == 3 else "3"))

    def mouse_down(self, btn: int):
        self._run("mousedown", "1" if btn == 1 else ("2" if btn == 3 else "3"))

    def mouse_up(self, btn: int):
        self._run("mouseup", "1" if btn == 1 else ("2" if btn == 3 else "3"))

    def system_action(self, action: str):
        if action == "lock":
            subprocess.Popen(["loginctl", "lock-session"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "sleep":
            subprocess.Popen(["systemctl", "suspend"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "shutdown":
            subprocess.Popen(["systemctl", "poweroff"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "restart":
            subprocess.Popen(["systemctl", "reboot"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "alt_tab":
            self._run("key", "alt+Tab")

    def scroll(self, wheel: int):
        btn = "4" if wheel > 0 else "5"
        self._run("click", "--repeat", str(abs(wheel)), btn)

    def scroll_h(self, wheel: int):
        btn = "7" if wheel > 0 else "6"
        self._run("click", "--repeat", str(abs(wheel)), btn)

    def key(self, mods: int, usage: int):
        parts = []
        if mods & 1:
            parts.append("ctrl")
        if mods & 2:
            parts.append("shift")
        if mods & 4:
            parts.append("alt")
        if mods & 8:
            parts.append("super")
        xmap = {
            **{0x04 + i: chr(ord("a") + i) for i in range(26)},
            0x28: "Return",
            0x29: "Escape",
            0x2A: "BackSpace",
            0x2B: "Tab",
            0x2C: "space",
            0x3E: "F5",
            0x4B: "Prior",
            0x4E: "Next",
            0x4F: "Right",
            0x50: "Left",
            0x51: "Down",
            0x52: "Up",
        }
        k = xmap.get(usage)
        if k:
            parts.append(k)
            self._run("key", "+".join(parts))
        elif usage == 0 and mods != 0:
            solo = []
            if mods & 1:
                solo.append("Control_L")
            if mods & 2:
                solo.append("Shift_L")
            if mods & 4:
                solo.append("Alt_L")
            if mods & 8:
                solo.append("Super_L")
            if solo:
                self._run("key", "+".join(solo))

    def media_key(self, usage16: int):
        mmap = {
            0xCD: "XF86AudioPlay",
            0xB5: "XF86AudioNext",
            0xB6: "XF86AudioPrev",
            0xE9: "XF86AudioRaiseVolume",
            0xEA: "XF86AudioLowerVolume",
            0xE2: "XF86AudioMute",
        }
        k = mmap.get(usage16)
        if k:
            self._run("key", k)

    def type_text(self, text: str):
        self._run("type", "--delay", "0", "--", text)


class MacOSBackend:
    """Zero-dependency macOS backend using CoreGraphics CGEvents + osascript for media/text."""

    MAC_KEYCODE = {
        0x04: 0, 0x05: 11, 0x06: 8, 0x07: 2, 0x08: 14, 0x09: 3, 0x0A: 5, 0x0B: 4,
        0x0C: 34, 0x0D: 38, 0x0E: 40, 0x0F: 37, 0x10: 46, 0x11: 45, 0x12: 31, 0x13: 35,
        0x14: 12, 0x15: 15, 0x16: 1, 0x17: 17, 0x18: 32, 0x19: 9, 0x1A: 13, 0x1B: 7,
        0x1C: 16, 0x1D: 6,
        0x28: 36, 0x29: 53, 0x2A: 51, 0x2B: 48, 0x2C: 49, 0x3E: 96,
        0x4B: 116, 0x4E: 121, 0x4F: 124, 0x50: 123, 0x51: 125, 0x52: 126,
    }

    def __init__(self):
        import ctypes

        self.ctypes = ctypes
        self.cg = ctypes.CDLL("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")

        class CGPoint(ctypes.Structure):
            _fields_ = [("x", ctypes.c_double), ("y", ctypes.c_double)]

        self._CGPoint = CGPoint
        self.cg.CGEventCreate.argtypes = [ctypes.c_void_p]
        self.cg.CGEventCreate.restype = ctypes.c_void_p
        self.cg.CGEventGetLocation.argtypes = [ctypes.c_void_p]
        self.cg.CGEventGetLocation.restype = CGPoint
        self.cg.CGEventCreateMouseEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint32, CGPoint, ctypes.c_uint32]
        self.cg.CGEventCreateMouseEvent.restype = ctypes.c_void_p
        self.cg.CGEventCreateScrollWheelEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint32, ctypes.c_uint32, ctypes.c_int32, ctypes.c_int32]
        self.cg.CGEventCreateScrollWheelEvent.restype = ctypes.c_void_p
        self.cg.CGEventCreateKeyboardEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint16, ctypes.c_bool]
        self.cg.CGEventCreateKeyboardEvent.restype = ctypes.c_void_p
        self.cg.CGEventSetFlags.argtypes = [ctypes.c_void_p, ctypes.c_uint64]
        self.cg.CGEventPost.argtypes = [ctypes.c_uint32, ctypes.c_void_p]
        self.cg.CFRelease.argtypes = [ctypes.c_void_p]

    def _cursor_pos(self):
        ev = self.cg.CGEventCreate(None)
        pos = self.cg.CGEventGetLocation(ev)
        self.cg.CFRelease(ev)
        return pos

    def _post_mouse(self, ev_type: int, pos, button: int = 0):
        ev = self.cg.CGEventCreateMouseEvent(None, ev_type, pos, button)
        if ev:
            self.cg.CGEventPost(0, ev)
            self.cg.CFRelease(ev)

    def move(self, dx: int, dy: int):
        pos = self._cursor_pos()
        nxt = self._CGPoint(max(0.0, pos.x + dx), max(0.0, pos.y + dy))
        self._post_mouse(5, nxt, 0)

    def click(self, btn: int):
        pos = self._cursor_pos()
        if btn == 2:
            self._post_mouse(3, pos, 1)
            self._post_mouse(4, pos, 1)
        elif btn == 3:
            self._post_mouse(25, pos, 2)  # kCGEventOtherMouseDown
            self._post_mouse(26, pos, 2)  # kCGEventOtherMouseUp
        else:
            self._post_mouse(1, pos, 0)
            self._post_mouse(2, pos, 0)

    def mouse_down(self, btn: int):
        pos = self._cursor_pos()
        if btn == 2:
            self._post_mouse(3, pos, 1)
        elif btn == 3:
            self._post_mouse(25, pos, 2)
        else:
            self._post_mouse(1, pos, 0)

    def mouse_up(self, btn: int):
        pos = self._cursor_pos()
        if btn == 2:
            self._post_mouse(4, pos, 1)
        elif btn == 3:
            self._post_mouse(26, pos, 2)
        else:
            self._post_mouse(2, pos, 0)

    def system_action(self, action: str):
        if action == "lock":
            subprocess.Popen(["pmset", "displaysleepnow"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "sleep":
            subprocess.Popen(["pmset", "sleepnow"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif action == "alt_tab":
            self.key(0x08, 0x2B)  # Cmd + Tab

    def scroll(self, wheel: int):
        ev = self.cg.CGEventCreateScrollWheelEvent(None, 0, 1, wheel * 3, 0)
        if ev:
            self.cg.CGEventPost(0, ev)
            self.cg.CFRelease(ev)

    def scroll_h(self, wheel: int):
        ev = self.cg.CGEventCreateScrollWheelEvent(None, 0, 2, 0, wheel * 3)
        if ev:
            self.cg.CGEventPost(0, ev)
            self.cg.CFRelease(ev)

    def key(self, mods: int, usage: int):
        kc = self.MAC_KEYCODE.get(usage)
        if kc is None:
            return
        flags = 0
        if mods & 1:
            flags |= 1 << 18  # Control
        if mods & 2:
            flags |= 1 << 17  # Shift
        if mods & 4:
            flags |= 1 << 19  # Option/Alt
        if mods & 8:
            flags |= 1 << 20  # Command
        for down in (True, False):
            ev = self.cg.CGEventCreateKeyboardEvent(None, kc, down)
            if ev:
                if flags:
                    self.cg.CGEventSetFlags(ev, flags)
                self.cg.CGEventPost(0, ev)
                self.cg.CFRelease(ev)

    def media_key(self, usage16: int):
        script_map = {
            0xE9: "set volume output volume ((output volume of (get volume settings)) + 6)",
            0xEA: "set volume output volume ((output volume of (get volume settings)) - 6)",
            0xE2: "set volume with output muted (not (output muted of (get volume settings)))",
        }
        script = script_map.get(usage16)
        if script:
            subprocess.Popen(["osascript", "-e", script], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        elif usage16 == 0xCD:
            self.key(0, 0x2C)

    def type_text(self, text: str):
        escaped = text.replace("\\", "\\\\").replace('"', '\\"')
        subprocess.Popen(
            ["osascript", "-e", f'tell application "System Events" to keystroke "{escaped}"'],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )


class NoopBackend:
    def move(self, dx: int, dy: int):
        pass

    def click(self, btn: int):
        pass

    def mouse_down(self, btn: int):
        pass

    def mouse_up(self, btn: int):
        pass

    def system_action(self, action: str):
        pass

    def scroll(self, wheel: int):
        pass

    def scroll_h(self, wheel: int):
        pass

    def key(self, mods: int, usage: int):
        pass

    def media_key(self, usage16: int):
        pass

    def type_text(self, text: str):
        pass


def create_backend():
    if SYS == "Windows":
        return WindowsBackend()
    if SYS == "Darwin":
        try:
            return MacOSBackend()
        except Exception:
            return NoopBackend()
    try:
        return XdotoolBackend()
    except Exception:
        return NoopBackend()


def execute_command(backend, cmd: str):
    if cmd.startswith("m:"):
        dx, dy = cmd[2:].split(",", 1)
        backend.move(int(dx), int(dy))
    elif cmd == "c:1":
        backend.click(1)
    elif cmd == "c:2":
        backend.click(2)
    elif cmd == "c:3":
        backend.click(3)
    elif cmd.startswith("md:"):
        backend.mouse_down(int(cmd[3:]))
    elif cmd.startswith("mu:"):
        backend.mouse_up(int(cmd[3:]))
    elif cmd.startswith("sys:"):
        backend.system_action(cmd[4:])
    elif cmd.startswith("s:"):
        backend.scroll(int(cmd[2:]))
    elif cmd.startswith("sh:"):
        backend.scroll_h(int(cmd[3:]))
    elif cmd.startswith("mk:"):
        backend.media_key(int(cmd[3:]))
    elif cmd.startswith("k:"):
        m, u = cmd[2:].split(",", 1)
        backend.key(int(m), int(u))
    elif cmd.startswith("t:"):
        backend.type_text(cmd[2:])
