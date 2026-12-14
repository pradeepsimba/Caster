"""Cross-platform input backend for Windows (Win32) and Linux (Wayland Portal / xdotool)."""

import platform
import shutil
import subprocess

SYS = platform.system()

KEYSYM_MAP = {
    0x07: 0x0064,
    0x09: 0x0066,
    0x1D: 0x007A,
    0x28: 0xFF0D,
    0x29: 0xFF1B,
    0x2A: 0xFF08,
    0x2B: 0xFF09,
    0x2C: 0x0020,
    0x3E: 0xFFC2,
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
    0x07: 0x44,
    0x09: 0x46,
    0x1D: 0x5A,
    0x28: 0x0D,
    0x29: 0x1B,
    0x2A: 0x08,
    0x2B: 0x09,
    0x2C: 0x20,
    0x3E: 0x74,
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

        self.user32 = ctypes.windll.user32
        self.MOUSEEVENTF_MOVE = 0x0001
        self.MOUSEEVENTF_LEFTDOWN = 0x0002
        self.MOUSEEVENTF_LEFTUP = 0x0004
        self.MOUSEEVENTF_RIGHTDOWN = 0x0008
        self.MOUSEEVENTF_RIGHTUP = 0x0010
        self.MOUSEEVENTF_WHEEL = 0x0800
        self.MOUSEEVENTF_HWHEEL = 0x1000
        self.KEYEVENTF_KEYUP = 0x0002
        self.KEYEVENTF_UNICODE = 0x0004

    def move(self, dx: int, dy: int):
        self.user32.mouse_event(self.MOUSEEVENTF_MOVE, int(dx), int(dy), 0, 0)

    def click(self, btn: int):
        if btn == 1:
            self.user32.mouse_event(self.MOUSEEVENTF_LEFTDOWN, 0, 0, 0, 0)
            self.user32.mouse_event(self.MOUSEEVENTF_LEFTUP, 0, 0, 0, 0)
        else:
            self.user32.mouse_event(self.MOUSEEVENTF_RIGHTDOWN, 0, 0, 0, 0)
            self.user32.mouse_event(self.MOUSEEVENTF_RIGHTUP, 0, 0, 0, 0)

    def scroll(self, wheel: int):
        self.user32.mouse_event(self.MOUSEEVENTF_WHEEL, 0, 0, int(wheel) * 120, 0)

    def scroll_h(self, wheel: int):
        self.user32.mouse_event(self.MOUSEEVENTF_HWHEEL, 0, 0, int(wheel) * 120, 0)

    def key(self, mods: int, usage: int):
        mod_vks = [(1, 0xA2), (2, 0xA0), (4, 0xA4), (8, 0x5B)]
        for bit, vk in mod_vks:
            if mods & bit:
                self.user32.keybd_event(vk, 0, 0, 0)
        vk = WIN_KMAP.get(usage)
        if vk:
            self.user32.keybd_event(vk, 0, 0, 0)
            self.user32.keybd_event(vk, 0, self.KEYEVENTF_KEYUP, 0)
        for bit, vk in reversed(mod_vks):
            if mods & bit:
                self.user32.keybd_event(vk, 0, self.KEYEVENTF_KEYUP, 0)

    def media_key(self, usage16: int):
        vk = WIN_MKMAP.get(usage16)
        if vk:
            self.user32.keybd_event(vk, 0, 0, 0)
            self.user32.keybd_event(vk, 0, self.KEYEVENTF_KEYUP, 0)

    def type_text(self, text: str):
        import ctypes

        class KEYBDINPUT(ctypes.Structure):
            _fields_ = [
                ("wVk", ctypes.c_ushort),
                ("wScan", ctypes.c_ushort),
                ("dwFlags", ctypes.c_ulong),
                ("time", ctypes.c_ulong),
                ("dwExtraInfo", ctypes.POINTER(ctypes.c_ulong)),
            ]

        class INPUT_UNION(ctypes.Union):
            _fields_ = [("ki", KEYBDINPUT), ("padding", ctypes.c_ubyte * 24)]

        class INPUT(ctypes.Structure):
            _fields_ = [("type", ctypes.c_ulong), ("union", INPUT_UNION)]

        for ch in text:
            code = ord(ch)
            down = INPUT(type=1, union=INPUT_UNION(ki=KEYBDINPUT(0, code, self.KEYEVENTF_UNICODE, 0, None)))
            up = INPUT(
                type=1,
                union=INPUT_UNION(ki=KEYBDINPUT(0, code, self.KEYEVENTF_UNICODE | self.KEYEVENTF_KEYUP, 0, None)),
            )
            self.user32.SendInput(1, ctypes.byref(down), ctypes.sizeof(INPUT))
            self.user32.SendInput(1, ctypes.byref(up), ctypes.sizeof(INPUT))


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
        self._run("click", "1" if btn == 1 else "3")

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
            0x07: "d",
            0x09: "f",
            0x1D: "z",
            0x28: "Return",
            0x29: "Escape",
            0x2A: "BackSpace",
            0x2B: "Tab",
            0x2C: "space",
            0x3E: "F5",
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


class NoopBackend:
    def move(self, dx: int, dy: int):
        pass

    def click(self, btn: int):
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
