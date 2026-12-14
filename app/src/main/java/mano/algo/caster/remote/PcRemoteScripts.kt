package mano.algo.caster.remote

import java.net.URLEncoder

/**
 * Generates self-contained PC receiver scripts with the phone's server URL and pairing token
 * embedded, so running the downloaded file connects immediately with no setup.
 */
object PcRemoteScripts {

    fun windowsBat(baseUrl: String, token: String): String {
        val safeUrl = baseUrl.trimEnd('/')
        val safeToken = URLEncoder.encode(token, "UTF-8")
        // Embed PowerShell in a .bat wrapper so double-clicking runs without ExecutionPolicy prompts.
        return buildString {
            appendLine("@echo off")
            appendLine("title Caster PC Remote")
            appendLine("echo Connecting to Caster at $safeUrl ...")
            appendLine("powershell -NoProfile -ExecutionPolicy Bypass -Command ^")
            appendLine("\"\$ErrorActionPreference='SilentlyContinue'; ^")
            appendLine("Add-Type -AssemblyName System.Windows.Forms; ^")
            appendLine("Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; public class CasterInput { [DllImport(\\\"user32.dll\\\")] public static extern void mouse_event(uint f, int dx, int dy, int d, UIntPtr e); [DllImport(\\\"user32.dll\\\")] public static extern void keybd_event(byte vk, byte s, uint f, UIntPtr e); }'; ^")
            appendLine("\$url = '$safeUrl/api/pc-remote/events?k=$safeToken&name=' + [uri]::EscapeDataString(\$env:COMPUTERNAME); ^")
            appendLine("Write-Host 'Connected! Keep this window open while controlling your PC.' -ForegroundColor Green; ^")
            appendLine("\$kmap = @{ 0x07=0x44; 0x09=0x46; 0x1D=0x5A; 0x28=0x0D; 0x29=0x1B; 0x2A=0x08; 0x2B=0x09; 0x2C=0x20; 0x3E=0x74; 0x4F=0x27; 0x50=0x25; 0x51=0x28; 0x52=0x26 }; ^")
            appendLine("\$mkmap = @{ 0xCD=0xB3; 0xB5=0xB0; 0xB6=0xB1; 0xE9=0xAF; 0xEA=0xAE; 0xE2=0xAD }; ^")
            appendLine("while (\$true) { ^")
            appendLine("  try { ^")
            appendLine("    \$res = Invoke-RestMethod -Uri \$url -TimeoutSec 25; ^")
            appendLine("    foreach (\$cmd in \$res.commands) { ^")
            appendLine("      if (\$cmd.StartsWith('m:')) { \$p = \$cmd.Substring(2).Split(','); [CasterInput]::mouse_event(1, [int]\$p[0], [int]\$p[1], 0, [UIntPtr]::Zero) } ^")
            appendLine("      elseif (\$cmd -eq 'c:1') { [CasterInput]::mouse_event(2,0,0,0,[UIntPtr]::Zero); [CasterInput]::mouse_event(4,0,0,0,[UIntPtr]::Zero) } ^")
            appendLine("      elseif (\$cmd -eq 'c:2') { [CasterInput]::mouse_event(8,0,0,0,[UIntPtr]::Zero); [CasterInput]::mouse_event(16,0,0,0,[UIntPtr]::Zero) } ^")
            appendLine("      elseif (\$cmd.StartsWith('s:')) { [CasterInput]::mouse_event(0x800, 0, 0, ([int]\$cmd.Substring(2)) * 120, [UIntPtr]::Zero) } ^")
            appendLine("      elseif (\$cmd.StartsWith('sh:')) { [CasterInput]::mouse_event(0x1000, 0, 0, ([int]\$cmd.Substring(3)) * 120, [UIntPtr]::Zero) } ^")
            appendLine("      elseif (\$cmd.StartsWith('mk:')) { \$vk = \$mkmap[[int]\$cmd.Substring(3)]; if (\$vk) { [CasterInput]::keybd_event(\$vk,0,0,[UIntPtr]::Zero); [CasterInput]::keybd_event(\$vk,0,2,[UIntPtr]::Zero) } } ^")
            appendLine("      elseif (\$cmd.StartsWith('k:')) { ^")
            appendLine("        \$p = \$cmd.Substring(2).Split(','); \$m = [int]\$p[0]; \$u = [int]\$p[1]; ^")
            appendLine("        if (\$m -band 1) { [CasterInput]::keybd_event(0xA2,0,0,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 2) { [CasterInput]::keybd_event(0xA0,0,0,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 4) { [CasterInput]::keybd_event(0xA4,0,0,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 8) { [CasterInput]::keybd_event(0x5B,0,0,[UIntPtr]::Zero) }; ^")
            appendLine("        \$vk = \$kmap[\$u]; if (\$vk) { [CasterInput]::keybd_event(\$vk,0,0,[UIntPtr]::Zero); [CasterInput]::keybd_event(\$vk,0,2,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 8) { [CasterInput]::keybd_event(0x5B,0,2,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 4) { [CasterInput]::keybd_event(0xA4,0,2,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 2) { [CasterInput]::keybd_event(0xA0,0,2,[UIntPtr]::Zero) }; ^")
            appendLine("        if (\$m -band 1) { [CasterInput]::keybd_event(0xA2,0,2,[UIntPtr]::Zero) }; ^")
            appendLine("      } ^")
            appendLine("      elseif (\$cmd.StartsWith('t:')) { ^")
            appendLine("        \$txt = \$cmd.Substring(2) -replace '([+^%~(){}\\[\\]])','{\$1}'; ^")
            appendLine("        [System.Windows.Forms.SendKeys]::SendWait(\$txt); ^")
            appendLine("      } ^")
            appendLine("    } ^")
            appendLine("  } catch { Start-Sleep -Milliseconds 700 } ^")
            appendLine("}\"")
            appendLine("pause")
        }
    }

    fun unixSh(baseUrl: String, token: String): String {
        val safeUrl = baseUrl.trimEnd('/')
        val safeToken = URLEncoder.encode(token, "UTF-8")
        return """#!/usr/bin/env bash
set -e
if ! command -v python3 >/dev/null 2>&1; then
  echo "python3 is required to run Caster PC Remote."
  exit 1
fi
exec python3 - <<'CASTER_EOF'
import atexit, ctypes, ctypes.util, json, os, platform, random, shutil, signal, socket, subprocess, sys, time, urllib.error, urllib.parse, urllib.request

URL = "$safeUrl/api/pc-remote/events?k=$safeToken&name=" + urllib.parse.quote(socket.gethostname())
SYS = platform.system()

KEYSYM_MAP = {
    0x07: 0x0064, 0x09: 0x0066, 0x1D: 0x007A, 0x28: 0xFF0D, 0x29: 0xFF1B, 0x2A: 0xFF08,
    0x2B: 0xFF09, 0x2C: 0x0020, 0x3E: 0xFFC2, 0x4F: 0xFF53, 0x50: 0xFF51,
    0x51: 0xFF54, 0x52: 0xFF52,
}
MEDIA_KEYSYM = {
    0xCD: 0x1008FF14, 0xB5: 0x1008FF17, 0xB6: 0x1008FF16,
    0xE9: 0x1008FF13, 0xEA: 0x1008FF11, 0xE2: 0x1008FF12,
}
MOD_KEYSYMS = [(1, 0xFFE3), (2, 0xFFE1), (4, 0xFFE9), (8, 0xFFEB)]

class WaylandPortalBackend:
    def __init__(self):
        import gi
        gi.require_version("Gio", "2.0")
        gi.require_version("GLib", "2.0")
        from gi.repository import Gio, GLib
        self.GLib = GLib
        self.bus = Gio.bus_get_sync(Gio.BusType.SESSION, None)
        self.proxy = Gio.DBusProxy.new_sync(
            self.bus, Gio.DBusProxyFlags.NONE, None,
            "org.freedesktop.portal.Desktop", "/org/freedesktop/portal/desktop",
            "org.freedesktop.portal.RemoteDesktop", None
        )
        self.sender = self.bus.get_unique_name().lstrip(":").replace(".", "_")
        self.session = None
        self._start()

    def _call_req(self, method, params):
        tok = f"caster_{random.randint(1000, 999999)}"
        req_path = f"/org/freedesktop/portal/desktop/request/{self.sender}/{tok}"
        loop = self.GLib.MainLoop()
        result = {}
        def on_sig(conn, sender, path, iface, sig, parms):
            code, res = parms.unpack()
            result["code"] = code
            result["res"] = res
            loop.quit()
        sub = self.bus.signal_subscribe(
            "org.freedesktop.portal.Desktop", "org.freedesktop.portal.Request",
            "Response", req_path, None, Gio.DBusSignalFlags.NO_MATCH_RULE, on_sig
        )
        try:
            self.proxy.call_sync(method, params(tok), Gio.DBusCallFlags.NONE, -1, None)
            loop.run()
        finally:
            self.bus.signal_unsubscribe(sub)
        if result.get("code", 1) != 0:
            raise RuntimeError(f"Portal {method} declined ({result.get('code')})")
        return result.get("res", {})

    def _start(self):
        from gi.repository import GLib
        s_tok = f"caster_s_{random.randint(1000, 999999)}"
        res = self._call_req("CreateSession", lambda t: GLib.Variant("(a{sv})", ({
            "handle_token": GLib.Variant("s", t),
            "session_handle_token": GLib.Variant("s", s_tok),
        },)))
        self.session = res["session_handle"]
        self._call_req("SelectDevices", lambda t: GLib.Variant("(oa{sv})", (self.session, {
            "handle_token": GLib.Variant("s", t),
            "types": GLib.Variant("u", 3),
        })))
        self._call_req("Start", lambda t: GLib.Variant("(osa{sv})", (self.session, "", {
            "handle_token": GLib.Variant("s", t),
        })))

    def _call(self, method, variant):
        from gi.repository import Gio
        self.proxy.call_sync(method, variant, Gio.DBusCallFlags.NONE, -1, None)

    def move(self, dx, dy):
        self._call("NotifyPointerMotion", self.GLib.Variant("(oa{sv}dd)", (self.session, {}, float(dx), float(dy))))

    def click(self, btn):
        code = 272 if btn == 1 else 273
        self._call("NotifyPointerButton", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, code, 1)))
        self._call("NotifyPointerButton", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, code, 0)))

    def scroll(self, w):
        self._call("NotifyPointerAxisDiscrete", self.GLib.Variant("(oa{sv}ui)", (self.session, {}, 0, -int(w))))

    def scroll_h(self, w):
        self._call("NotifyPointerAxisDiscrete", self.GLib.Variant("(oa{sv}ui)", (self.session, {}, 1, -int(w))))

    def keysym(self, sym, mods=0):
        for bit, m_sym in MOD_KEYSYMS:
            if mods & bit:
                self._call("NotifyKeyboardKeysym", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, m_sym, 1)))
        if sym:
            self._call("NotifyKeyboardKeysym", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, sym, 1)))
            self._call("NotifyKeyboardKeysym", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, sym, 0)))
        for bit, m_sym in reversed(MOD_KEYSYMS):
            if mods & bit:
                self._call("NotifyKeyboardKeysym", self.GLib.Variant("(oa{sv}iu)", (self.session, {}, m_sym, 0)))

    def type_text(self, txt):
        for ch in txt:
            o = ord(ch)
            sym = 0xFF0D if ch == "\n" else o if 0x20 <= o <= 0x7E else (0x01000000 | o)
            self.keysym(sym, 0)
            time.sleep(0.012)

class X11Backend:
    def __init__(self):
        x11_name = ctypes.util.find_library("X11")
        xtst_name = ctypes.util.find_library("Xtst")
        if not x11_name or not xtst_name:
            raise RuntimeError("No X11/Xtst")
        self.x11 = ctypes.cdll.LoadLibrary(x11_name)
        self.xtst = ctypes.cdll.LoadLibrary(xtst_name)
        self.x11.XOpenDisplay.restype = ctypes.c_void_p
        self.x11.XOpenDisplay.argtypes = [ctypes.c_char_p]
        self.dpy = self.x11.XOpenDisplay(None)
        if not self.dpy:
            raise RuntimeError("Cannot open X11 display")
        self.x11.XKeysymToKeycode.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
        self.x11.XKeysymToKeycode.restype = ctypes.c_uint
        self.xtst.XTestFakeRelativeMotionEvent.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_ulong]
        self.xtst.XTestFakeButtonEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
        self.xtst.XTestFakeKeyEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
        self.x11.XFlush.argtypes = [ctypes.c_void_p]

    def move(self, dx, dy):
        self.xtst.XTestFakeRelativeMotionEvent(self.dpy, int(dx), int(dy), 0)
        self.x11.XFlush(self.dpy)

    def click(self, btn):
        b = 1 if btn == 1 else 3
        self.xtst.XTestFakeButtonEvent(self.dpy, b, 1, 0)
        self.xtst.XTestFakeButtonEvent(self.dpy, b, 0, 0)
        self.x11.XFlush(self.dpy)

    def scroll(self, w):
        b = 4 if w > 0 else 5
        for _ in range(abs(int(w))):
            self.xtst.XTestFakeButtonEvent(self.dpy, b, 1, 0)
            self.xtst.XTestFakeButtonEvent(self.dpy, b, 0, 0)
        self.x11.XFlush(self.dpy)

    def scroll_h(self, w):
        b = 7 if w > 0 else 6
        for _ in range(abs(int(w))):
            self.xtst.XTestFakeButtonEvent(self.dpy, b, 1, 0)
            self.xtst.XTestFakeButtonEvent(self.dpy, b, 0, 0)
        self.x11.XFlush(self.dpy)

    def keysym(self, sym, mods=0):
        down = []
        for bit, m_sym in MOD_KEYSYMS:
            if mods & bit:
                kc = self.x11.XKeysymToKeycode(self.dpy, m_sym)
                if kc:
                    self.xtst.XTestFakeKeyEvent(self.dpy, kc, 1, 0)
                    down.append(kc)
        if sym:
            kc = self.x11.XKeysymToKeycode(self.dpy, sym)
            if kc:
                self.xtst.XTestFakeKeyEvent(self.dpy, kc, 1, 0)
                self.xtst.XTestFakeKeyEvent(self.dpy, kc, 0, 0)
        for kc in reversed(down):
            self.xtst.XTestFakeKeyEvent(self.dpy, kc, 0, 0)
        self.x11.XFlush(self.dpy)

    def type_text(self, txt):
        shifted = '~!@#$%^&*()_+{}|:"<>?'
        for ch in txt:
            o = ord(ch)
            sym = 0xFF0D if ch == "\n" else o if 0x20 <= o <= 0x7E else (0x01000000 | o)
            shift = 2 if (ch.isupper() or ch in shifted) else 0
            self.keysym(sym, shift)
            time.sleep(0.012)

class WinBackend:
    def __init__(self):
        self.u32 = ctypes.windll.user32
        self.kmap = {0x07:0x44, 0x09:0x46, 0x1D:0x5A, 0x28:0x0D, 0x29:0x1B, 0x2A:0x08, 0x2B:0x09, 0x2C:0x20, 0x3E:0x74, 0x4F:0x27, 0x50:0x25, 0x51:0x28, 0x52:0x26}
        self.mkmap = {0xCD:0xB3, 0xB5:0xB0, 0xB6:0xB1, 0xE9:0xAF, 0xEA:0xAE, 0xE2:0xAD}

    def move(self, dx, dy): self.u32.mouse_event(1, int(dx), int(dy), 0, 0)
    def click(self, btn):
        d, u = (2, 4) if btn == 1 else (8, 16)
        self.u32.mouse_event(d, 0, 0, 0, 0); self.u32.mouse_event(u, 0, 0, 0, 0)
    def scroll(self, w): self.u32.mouse_event(0x800, 0, 0, int(w) * 120, 0)
    def scroll_h(self, w): self.u32.mouse_event(0x1000, 0, 0, int(w) * 120, 0)
    def key_hid(self, u, m=0):
        vks = [(1,0xA2),(2,0xA0),(4,0xA4),(8,0x5B)]
        for bit, vk in vks:
            if m & bit: self.u32.keybd_event(vk, 0, 0, 0)
        vk = self.kmap.get(u)
        if vk: self.u32.keybd_event(vk, 0, 0, 0); self.u32.keybd_event(vk, 0, 2, 0)
        for bit, vk in reversed(vks):
            if m & bit: self.u32.keybd_event(vk, 0, 2, 0)
    def media(self, u16):
        vk = self.mkmap.get(u16)
        if vk: self.u32.keybd_event(vk, 0, 0, 0); self.u32.keybd_event(vk, 0, 2, 0)
    def type_text(self, txt):
        for ch in txt:
            res = self.u32.VkKeyScanW(ord(ch))
            if res == -1: continue
            vk, shift = res & 0xFF, (res >> 8) & 0xFF
            if shift & 1: self.u32.keybd_event(0xA0, 0, 0, 0)
            self.u32.keybd_event(vk, 0, 0, 0); self.u32.keybd_event(vk, 0, 2, 0)
            if shift & 1: self.u32.keybd_event(0xA0, 0, 2, 0)

class MacBackend:
    def move(self, dx, dy): pass
    def click(self, btn):
        if btn == 1: subprocess.run(["osascript", "-e", 'tell application "System Events" to key code 36'])
    def scroll(self, w): pass
    def scroll_h(self, w): pass
    def keysym(self, sym, mods=0): pass
    def type_text(self, txt):
        esc = txt.replace('"', '\\"')
        subprocess.run(["osascript", "-e", f'tell application "System Events" to keystroke "{esc}"'])

def pick_backend():
    if SYS == "Windows":
        print("Backend: Windows user32")
        return WinBackend()
    if SYS == "Darwin":
        print("Backend: macOS osascript")
        return MacBackend()
    is_wayland = os.environ.get("XDG_SESSION_TYPE") == "wayland" or bool(os.environ.get("WAYLAND_DISPLAY"))
    if is_wayland:
        try:
            b = WaylandPortalBackend()
            print("Backend: Wayland RemoteDesktop Portal")
            return b
        except Exception as e:
            print("Wayland portal unavailable:", e)
    try:
        b = X11Backend()
        print("Backend: X11 XTest")
        return b
    except Exception as e:
        print("X11 XTest unavailable:", e)
    raise RuntimeError("No supported input backend found.")

backend = pick_backend()

def handle(cmd):
    if cmd.startswith("m:"):
        dx, dy = cmd[2:].split(",")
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
        u16 = int(cmd[3:])
        if hasattr(backend, "media"): backend.media(u16)
        else:
            sym = MEDIA_KEYSYM.get(u16)
            if sym: backend.keysym(sym, 0)
    elif cmd.startswith("k:"):
        m, u = [int(x) for x in cmd[2:].split(",")]
        if hasattr(backend, "key_hid"): backend.key_hid(u, m)
        else: backend.keysym(KEYSYM_MAP.get(u, 0), m)
    elif cmd.startswith("t:"):
        backend.type_text(cmd[2:])

def notify_bye(*_args):
    try:
        urllib.request.urlopen(URL + "&bye=1", timeout=0.6).read()
    except Exception:
        pass
    if _args:
        sys.exit(0)

atexit.register(notify_bye)
for _sig in (signal.SIGINT, signal.SIGTERM):
    signal.signal(_sig, notify_bye)
if hasattr(signal, "SIGHUP"):
    signal.signal(signal.SIGHUP, notify_bye)

print("Connected to Caster at $safeUrl. Keep this terminal open.")
while True:
    try:
        with urllib.request.urlopen(URL, timeout=6) as r:
            data = json.loads(r.read().decode("utf-8"))
            for c in data.get("commands", []):
                handle(c)
    except urllib.error.HTTPError as e:
        print(f"Server returned HTTP {e.code} — check pairing on phone.")
        time.sleep(2.0)
    except Exception as e:
        time.sleep(0.7)
CASTER_EOF
"""
    }
}
