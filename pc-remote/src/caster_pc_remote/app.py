"""Caster — standalone desktop receiver matching Caster mobile style, code pairing, and instant dynamic QR."""

import concurrent.futures
import ctypes
import http.client
import http.server
import json
import math
import os
import platform
import secrets
import socket
import sys
import threading
import time
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

from caster_pc_remote.input_backend import create_backend, execute_command
from caster_pc_remote.qr import encode_qr


def resource_path(filename: str) -> Path:
    if getattr(sys, "frozen", False) and hasattr(sys, "_MEIPASS"):
        return Path(sys._MEIPASS) / "caster_pc_remote" / filename
    return Path(__file__).resolve().parent / filename


def config_path() -> Path:
    if platform.system() == "Windows":
        base = Path(os.environ.get("APPDATA", Path.home()))
        return base / "Caster" / "config.json"
    return Path.home() / ".config" / "caster" / "config.json"


def load_config() -> dict:
    p = config_path()
    if p.exists():
        try:
            return json.loads(p.read_text(encoding="utf-8"))
        except Exception:
            pass
    return {}


def save_config(cfg: dict):
    p = config_path()
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(cfg, indent=2), encoding="utf-8")


def get_local_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"


def ping_caster(base_url: str, timeout: float = 0.55) -> dict | None:
    try:
        req = urllib.request.Request(f"{base_url}/api/pc-remote/ping")
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            if data.get("app") == "caster" and data.get("pcRemote"):
                return data
    except Exception:
        return None
    return None


def scan_lan_for_caster(port: int = 8080) -> list[tuple[str, str]]:
    """Fast parallel scan of the local /24 subnet; returns [(base_url, device_name)]."""
    found: list[tuple[str, str]] = []
    local_ip = get_local_ip()
    if "." not in local_ip or local_ip.startswith("127."):
        return found
    prefix = ".".join(local_ip.split(".")[:3])
    candidates = [f"http://{prefix}.{i}:{port}" for i in range(1, 255)]

    def probe(url: str):
        info = ping_caster(url, timeout=0.45)
        if info:
            return (url, info.get("name", "Android Device"))
        return None

    with concurrent.futures.ThreadPoolExecutor(max_workers=48) as pool:
        for res in pool.map(probe, candidates):
            if res:
                found.append(res)
    found.sort(key=lambda item: item[1].lower())
    return found


class QrPairServer:
    """Ephemeral local HTTP server that receives QR scan handshakes from the Caster mobile app."""

    def __init__(self, on_qr_connected):
        self.on_qr_connected = on_qr_connected
        self.secret = secrets.token_urlsafe(12)
        self.port = 0
        self._server: http.server.ThreadingHTTPServer | None = None

    def rotate_secret(self) -> str:
        self.secret = secrets.token_urlsafe(12)
        return self.secret

    def start(self) -> int:
        outer = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, format, *args):
                return

            def do_GET(self):
                parsed = urllib.parse.urlparse(self.path)
                if parsed.path != "/pair":
                    self.send_response(404)
                    self.end_headers()
                    return
                qs = urllib.parse.parse_qs(parsed.query)
                sec = qs.get("secret", [""])[0]
                if sec != outer.secret:
                    self.send_response(401)
                    self.end_headers()
                    return
                phone = qs.get("phone", ["Mobile Device"])[0]
                key = qs.get("key", [""])[0]
                server = qs.get("server", [""])[0]
                if not key or not server:
                    self.send_response(400)
                    self.end_headers()
                    return
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.end_headers()
                self.wfile.write(b'{"status":"connected"}')
                outer.on_qr_connected(phone, server, key)

        self._server = http.server.ThreadingHTTPServer(("0.0.0.0", 0), Handler)
        self.port = self._server.server_address[1]
        threading.Thread(target=self._server.serve_forever, daemon=True).start()
        return self.port

    def build_qr_uri(self, pc_id: str, pc_name: str) -> str:
        ip = get_local_ip()
        return (
            f"caster-pc://pair?id={urllib.parse.quote(pc_id)}"
            f"&name={urllib.parse.quote(pc_name)}"
            f"&host={urllib.parse.quote(ip)}"
            f"&port={self.port}"
            f"&secret={urllib.parse.quote(self.secret)}"
        )

    def stop(self):
        if self._server:
            try:
                self._server.shutdown()
                self._server.server_close()
            except Exception:
                pass


class RemoteClient:
    """Manages code-based pairing and persistent HTTP Keep-Alive event polling."""

    def __init__(self, on_status, on_cmd_count):
        self.on_status = on_status
        self.on_cmd_count = on_cmd_count
        self.backend = create_backend()
        self.stop_event = threading.Event()
        self.pair_cancel = threading.Event()
        self.thread: threading.Thread | None = None
        self.hostname = socket.gethostname() or "PC"
        self.client_id = str(uuid.uuid4())
        self.cmd_count = 0

    def start_code_pair(self, base_url: str, code: str, on_approved, on_failed):
        self.pair_cancel.set()
        cancel = threading.Event()
        self.pair_cancel = cancel

        def worker():
            try:
                pair_url = (
                    f"{base_url}/api/pc-remote/pair"
                    f"?id={urllib.parse.quote(self.client_id)}"
                    f"&name={urllib.parse.quote(self.hostname)}"
                    f"&code={urllib.parse.quote(code)}"
                )
                with urllib.request.urlopen(pair_url, timeout=5) as resp:
                    data = json.loads(resp.read().decode("utf-8"))
                    req_id = data.get("id", self.client_id)

                status_url = f"{base_url}/api/pc-remote/pair/status?id={urllib.parse.quote(req_id)}"
                deadline = time.time() + 90.0
                while time.time() < deadline and not cancel.is_set():
                    with urllib.request.urlopen(status_url, timeout=5) as resp:
                        st = json.loads(resp.read().decode("utf-8"))
                        if st.get("status") == "approved" and st.get("key"):
                            if not cancel.is_set():
                                on_approved(st["key"])
                            return
                        if st.get("status") == "denied":
                            if not cancel.is_set():
                                on_failed("Connection declined on mobile")
                            return
                    time.sleep(0.6)
                if not cancel.is_set():
                    on_failed("Code expired — tap device again")
            except Exception:
                if not cancel.is_set():
                    on_failed("Could not reach device")

        threading.Thread(target=worker, daemon=True).start()

    def start_loop(self, base_url: str, phone_name: str, auth_key: str):
        self.stop()
        self.stop_event.clear()
        self.thread = threading.Thread(
            target=self._run_loop, args=(base_url, phone_name, auth_key), daemon=True
        )
        self.thread.start()

    def stop(self, base_url: str | None = None, auth_key: str | None = None):
        self.stop_event.set()
        self.pair_cancel.set()
        if base_url and auth_key:
            try:
                bye_url = (
                    f"{base_url}/api/pc-remote/events"
                    f"?k={urllib.parse.quote(auth_key)}"
                    f"&name={urllib.parse.quote(self.hostname)}&bye=1"
                )
                urllib.request.urlopen(bye_url, timeout=1.0).close()
            except Exception:
                pass

    def _run_loop(self, base_url: str, phone_name: str, auth_key: str):
        parsed = urllib.parse.urlparse(base_url)
        host = parsed.hostname or "127.0.0.1"
        port = parsed.port or 8080
        path = (
            f"/api/pc-remote/events"
            f"?k={urllib.parse.quote(auth_key)}"
            f"&name={urllib.parse.quote(self.hostname)}"
        )
        conn: http.client.HTTPConnection | None = None
        while not self.stop_event.is_set():
            try:
                if conn is None:
                    conn = http.client.HTTPConnection(host, port, timeout=12)
                conn.request("GET", path, headers={"Connection": "keep-alive"})
                resp = conn.getresponse()
                body = resp.read()
                if resp.status == 401:
                    self.on_status("Session expired", False)
                    break
                if resp.status != 200:
                    conn.close()
                    conn = None
                    time.sleep(0.5)
                    continue
                self.on_status(f"Connected · {phone_name}", True)
                data = json.loads(body.decode("utf-8"))
                cmds = data.get("commands", [])
                if cmds:
                    for cmd in cmds:
                        execute_command(self.backend, cmd)
                    self.cmd_count += len(cmds)
                    self.on_cmd_count(self.cmd_count)
            except Exception:
                if conn is not None:
                    try:
                        conn.close()
                    except Exception:
                        pass
                    conn = None
                self.on_status(f"Reconnecting · {phone_name}", False)
                time.sleep(0.6)


# --- Rounded & Gradient Canvas Helpers ---

def _hex_to_rgb(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)


def _rgb_to_hex(r: int, g: int, b: int) -> str:
    return f"#{r:02x}{g:02x}{b:02x}"


def _draw_rounded_rect(canvas, x1, y1, x2, y2, r, fill="", outline="", width=1, tag=None):
    """Draws a geometrically accurate rounded square/rectangle using 4 corner arcs + rectangles."""
    r = min(r, max(1.0, (x2 - x1) / 2.0), max(1.0, (y2 - y1) / 2.0))
    d = 2 * r
    tags = (tag,) if tag else ()
    if fill:
        canvas.create_oval(x1, y1, x1 + d, y1 + d, fill=fill, outline="", tags=tags)
        canvas.create_oval(x2 - d, y1, x2, y1 + d, fill=fill, outline="", tags=tags)
        canvas.create_oval(x1, y2 - d, x1 + d, y2, fill=fill, outline="", tags=tags)
        canvas.create_oval(x2 - d, y2 - d, x2, y2, fill=fill, outline="", tags=tags)
        canvas.create_rectangle(x1 + r, y1, x2 - r, y2, fill=fill, outline="", tags=tags)
        canvas.create_rectangle(x1, y1 + r, x2, y2 - r, fill=fill, outline="", tags=tags)
    if outline:
        canvas.create_arc(x1, y1, x1 + d, y1 + d, start=90, extent=90, style="arc", outline=outline, width=width, tags=tags)
        canvas.create_arc(x2 - d, y1, x2, y1 + d, start=0, extent=90, style="arc", outline=outline, width=width, tags=tags)
        canvas.create_arc(x1, y2 - d, x1 + d, y2, start=180, extent=90, style="arc", outline=outline, width=width, tags=tags)
        canvas.create_arc(x2 - d, y2 - d, x2, y2, start=270, extent=90, style="arc", outline=outline, width=width, tags=tags)
        canvas.create_line(x1 + r, y1, x2 - r, y1, fill=outline, width=width, tags=tags)
        canvas.create_line(x1 + r, y2, x2 - r, y2, fill=outline, width=width, tags=tags)
        canvas.create_line(x1, y1 + r, x1, y2 - r, fill=outline, width=width, tags=tags)
        canvas.create_line(x2, y1 + r, x2, y2 - r, fill=outline, width=width, tags=tags)


def _draw_gradient_rounded_rect(canvas, x1, y1, x2, y2, r, stops: list[str], outline="", tag=None):
    """Draws a smooth horizontal multi-stop gradient with exact circular rounded corners."""
    r = min(r, max(1.0, (x2 - x1) / 2.0), max(1.0, (y2 - y1) / 2.0))
    w = max(1, int(x2 - x1))
    c_stops = [_hex_to_rgb(s) for s in stops]
    n_seg = len(c_stops) - 1
    steps = max(32, w // 2)
    dx = (x2 - x1) / steps
    tags = (tag,) if tag else ()
    for i in range(steps):
        t = i / max(1, steps - 1)
        seg = min(n_seg - 1, int(t * n_seg))
        local_t = (t * n_seg) - seg
        c1, c2 = c_stops[seg], c_stops[seg + 1]
        col = _rgb_to_hex(
            int(c1[0] + (c2[0] - c1[0]) * local_t),
            int(c1[1] + (c2[1] - c1[1]) * local_t),
            int(c1[2] + (c2[2] - c1[2]) * local_t),
        )
        sx1 = x1 + i * dx
        sx2 = min(x2, sx1 + dx + 0.8)
        cx_mid = (sx1 + sx2) * 0.5
        inset_y = 0.0
        if cx_mid < x1 + r:
            dd = (x1 + r) - cx_mid
            inset_y = r - math.sqrt(max(0.0, r * r - dd * dd))
        elif cx_mid > x2 - r:
            dd = cx_mid - (x2 - r)
            inset_y = r - math.sqrt(max(0.0, r * r - dd * dd))
        canvas.create_rectangle(
            sx1, y1 + inset_y, sx2, y2 - inset_y, fill=col, outline="", tags=tags
        )
    if outline:
        _draw_rounded_rect(canvas, x1, y1, x2, y2, r, fill="", outline=outline, width=1.2, tag=tag)


def run_gui():
    import tkinter as tk

    if platform.system() == "Windows":
        try:
            ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("mano.algo.caster.pc")
        except Exception:
            pass

    # Mobile app Midnight Studio palette
    BG = "#07090E"
    SURFACE = "#0E121B"
    CARD = "#141926"
    CARD_HIGH = "#1B2232"
    CARD_HIGHEST = "#242D42"
    BORDER = "#2A344B"
    INDIGO = "#5B4CF5"
    CYAN = "#06B6D4"
    HERO_STOPS = ["#2E1F7A", "#1B3B8A", "#0B5D7A"]
    PILL_STOPS = ["#5B4CF5", "#06B6D4"]
    GREEN = "#10B981"
    RED = "#E53935"
    TEXT = "#F1F3F9"
    MUTED = "#9EA6BC"

    root = tk.Tk(className="caster-pc-remote")
    root.title("Caster")
    root.geometry("460x660")
    root.minsize(420, 580)
    root.configure(bg=BG)

    # Set native dock / taskbar icon
    icon_photo = None
    png_file = resource_path("caster.png")
    ico_file = resource_path("caster.ico")
    if platform.system() == "Windows" and ico_file.exists():
        try:
            root.iconbitmap(str(ico_file))
        except Exception:
            pass
    if png_file.exists():
        try:
            icon_photo = tk.PhotoImage(file=str(png_file))
            root.iconphoto(True, icon_photo)
        except Exception:
            icon_photo = None

    cfg = load_config()
    status_text = "Ready"
    status_live = False
    cmd_count_val = 0
    active_tab = "devices"
    connected_info: dict | None = None
    discovered: list[tuple[str, str]] = []
    active_code: str | None = None
    active_code_phone: str = ""
    scanning_now = False

    # Centered studio canvas container (prevents stretching when maximized)
    outer = tk.Frame(root, bg=BG)
    outer.pack(fill="both", expand=True)

    main_canvas = tk.Canvas(outer, bg=BG, highlightthickness=0)
    main_canvas.pack(fill="both", expand=True)

    client: RemoteClient | None = None

    def set_status(msg: str, live: bool):
        nonlocal status_text, status_live
        status_text = msg
        status_live = live
        root.after(0, redraw)

    def set_cmds(count: int):
        nonlocal cmd_count_val
        cmd_count_val = count
        root.after(0, redraw)

    client = RemoteClient(set_status, set_cmds)

    def on_qr_connected(phone_name: str, server_url: str, auth_key: str):
        # Direct connect without extra PC approval click
        root.after(0, lambda: activate_connected(server_url, phone_name, auth_key))

    qr_server = QrPairServer(on_qr_connected)
    qr_server.start()

    def activate_connected(base_url: str, phone_name: str, auth_key: str):
        nonlocal connected_info, active_code
        active_code = None
        connected_info = {"server": base_url, "phone": phone_name, "key": auth_key}
        save_config({"server_url": base_url, "phone_name": phone_name, "auth_key": auth_key})
        client.start_loop(base_url, phone_name, auth_key)
        redraw()

    def disconnect_now():
        nonlocal connected_info
        c = load_config()
        client.stop(c.get("server_url"), c.get("auth_key"))
        save_config({})
        connected_info = None
        set_status("Ready", False)
        do_scan()

    def connect_with_phone(base_url: str, phone_name: str):
        nonlocal active_code, active_code_phone
        code = f"{secrets.randbelow(900000) + 100000}"
        active_code = f"{code[:3]} {code[3:]}"
        active_code_phone = phone_name
        set_status(f"Waiting · {phone_name}", False)
        redraw()

        def on_ok(auth_key: str):
            root.after(0, lambda: activate_connected(base_url, phone_name, auth_key))

        def on_err(msg: str):
            set_status(msg, False)

        client.start_code_pair(base_url, code, on_ok, on_err)

    def do_scan():
        nonlocal scanning_now
        if scanning_now:
            return
        scanning_now = True
        set_status("Scanning…", False)

        def worker():
            nonlocal discovered, scanning_now
            discovered = scan_lan_for_caster()
            scanning_now = False
            msg = f"{len(discovered)} phone{'s' if len(discovered) != 1 else ''}" if discovered else "No phones"
            set_status(msg, False)

        threading.Thread(target=worker, daemon=True).start()

    def refresh_qr():
        qr_server.rotate_secret()
        redraw()

    def auto_rotate_qr():
        if active_tab == "qr" and not connected_info:
            refresh_qr()
        root.after(60_000, auto_rotate_qr)

    def switch_tab(tab: str):
        nonlocal active_tab
        active_tab = tab
        if tab == "qr":
            qr_server.rotate_secret()
        redraw()

    def draw_devices_panel(px0: float, py: float, pw: float):
        px1 = px0 + pw
        main_canvas.create_text(
            px0 + 4, py + 10, text="NEARBY PHONES", font=("Segoe UI", 8, "bold"), fill=CYAN, anchor="w"
        )
        _draw_rounded_rect(
            main_canvas, px1 - 76, py - 2, px1, py + 24, 10, fill=CARD_HIGH, outline=BORDER, tag="btn_scan"
        )
        main_canvas.create_text(
            px1 - 38,
            py + 11,
            text="Scanning" if scanning_now else "Scan",
            font=("Segoe UI", 8, "bold"),
            fill=TEXT,
            tags="btn_scan",
        )
        main_canvas.tag_bind("btn_scan", "<Button-1>", lambda _e: do_scan())
        py += 34

        if not discovered:
            _draw_rounded_rect(
                main_canvas, px0, py, px1, py + 66, 14, fill=CARD, outline=BORDER
            )
            main_canvas.create_text(
                px0 + 16,
                py + 33,
                text="No Caster phones found. Start sharing on your phone and tap Scan.",
                font=("Segoe UI", 9),
                fill=MUTED,
                anchor="w",
                width=pw - 32,
            )
            py += 78
        else:
            for idx, (b_url, name) in enumerate(discovered[:4]):
                tag = f"dev_{idx}"
                _draw_rounded_rect(
                    main_canvas, px0, py, px1, py + 54, 14, fill=CARD_HIGH, outline=BORDER, tag=tag
                )
                main_canvas.create_text(
                    px0 + 18,
                    py + 27,
                    text=name,
                    font=("Segoe UI", 11, "bold"),
                    fill=TEXT,
                    anchor="w",
                    tags=tag,
                )
                _draw_gradient_rounded_rect(
                    main_canvas, px1 - 92, py + 12, px1 - 14, py + 42, 10, PILL_STOPS, tag=tag
                )
                main_canvas.create_text(
                    px1 - 53,
                    py + 27,
                    text="Connect",
                    font=("Segoe UI", 8, "bold"),
                    fill="#FFFFFF",
                    tags=tag,
                )
                main_canvas.tag_bind(
                    tag, "<Button-1>", lambda _e, u=b_url, n=name: connect_with_phone(u, n)
                )
                py += 62

        if active_code:
            py += 4
            _draw_rounded_rect(
                main_canvas, px0, py, px1, py + 118, 16, fill=CARD_HIGHEST, outline=INDIGO, width=1.5
            )
            main_canvas.create_text(
                (px0 + px1) / 2,
                py + 22,
                text=f"Enter this code on {active_code_phone}",
                font=("Segoe UI", 9),
                fill=MUTED,
            )
            main_canvas.create_text(
                (px0 + px1) / 2,
                py + 60,
                text=active_code,
                font=("Segoe UI", 26, "bold"),
                fill="#FFFFFF",
            )
            main_canvas.create_text(
                (px0 + px1) / 2,
                py + 96,
                text="Remote → PC Remote → Enter Code",
                font=("Segoe UI", 8, "bold"),
                fill=CYAN,
            )

    def draw_qr_panel(px0: float, py: float, pw: float):
        px1 = px0 + pw
        qr_card_h = 316
        _draw_rounded_rect(
            main_canvas, px0, py, px1, py + qr_card_h, 16, fill=CARD_HIGH, outline=BORDER
        )
        main_canvas.create_text(
            (px0 + px1) / 2,
            py + 24,
            text="Scan with Caster Mobile App",
            font=("Segoe UI", 11, "bold"),
            fill=TEXT,
        )
        main_canvas.create_text(
            (px0 + px1) / 2,
            py + 44,
            text="Connects automatically as soon as you scan.",
            font=("Segoe UI", 8),
            fill=MUTED,
        )

        qr_box = 196
        qx0 = (px0 + px1 - qr_box) / 2
        qy0 = py + 60
        _draw_rounded_rect(
            main_canvas, qx0, qy0, qx0 + qr_box, qy0 + qr_box, 14, fill="#FFFFFF", outline=""
        )
        uri = qr_server.build_qr_uri(client.client_id, client.hostname)
        matrix = encode_qr(uri)
        n = len(matrix)
        margin = 14
        cell = max(2, (qr_box - 2 * margin) // n)
        actual = n * cell
        ox = qx0 + (qr_box - actual) / 2
        oy = qy0 + (qr_box - actual) / 2
        for r in range(n):
            for c in range(n):
                if matrix[r][c]:
                    rx = ox + c * cell
                    ry = oy + r * cell
                    main_canvas.create_rectangle(
                        rx, ry, rx + cell, ry + cell, fill="#07090E", outline=""
                    )

        _draw_rounded_rect(
            main_canvas,
            (px0 + px1) / 2 - 58,
            py + 268,
            (px0 + px1) / 2 + 58,
            py + 298,
            10,
            fill=CARD_HIGHEST,
            outline=BORDER,
            tag="btn_qr_ref",
        )
        main_canvas.create_text(
            (px0 + px1) / 2,
            py + 283,
            text="Refresh QR",
            font=("Segoe UI", 8, "bold"),
            fill=TEXT,
            tags="btn_qr_ref",
        )
        main_canvas.tag_bind("btn_qr_ref", "<Button-1>", lambda _e: refresh_qr())

    def redraw(_event=None):
        main_canvas.delete("all")
        cw = max(400, main_canvas.winfo_width())
        wide = cw >= 740
        card_w = min(960, cw - 64) if wide else min(430, cw - 32)
        x0 = (cw - card_w) / 2
        x1 = x0 + card_w
        y = 16

        # 1. Top App Bar
        if icon_photo is not None:
            small_icon = icon_photo.subsample(4, 4)
            main_canvas._small_icon = small_icon
            main_canvas.create_image(x0 + 16, y + 18, image=small_icon)
        main_canvas.create_text(
            x0 + 44, y + 18, text="Caster", font=("Segoe UI", 16, "bold"), fill=TEXT, anchor="w"
        )

        # Status pill on top-right
        pill_w = min(180, max(100, len(status_text) * 7 + 34))
        _draw_rounded_rect(
            main_canvas, x1 - pill_w, y + 4, x1, y + 32, 10, fill=CARD_HIGH, outline=BORDER
        )
        dot_col = GREEN if status_live else MUTED
        main_canvas.create_oval(
            x1 - pill_w + 11, y + 14, x1 - pill_w + 19, y + 22, fill=dot_col, outline=""
        )
        main_canvas.create_text(
            x1 - pill_w + 26,
            y + 18,
            text=status_text,
            font=("Segoe UI", 8, "bold"),
            fill=TEXT,
            anchor="w",
        )
        y += 48

        # 2. Hero Gradient Studio Card
        hero_h = 122
        _draw_gradient_rounded_rect(
            main_canvas, x0, y, x1, y + hero_h, 18, HERO_STOPS, outline="#1091B2"
        )
        _draw_rounded_rect(
            main_canvas, x0 + 18, y + 16, x0 + 112, y + 38, 9, fill="#1E3A7A", outline=""
        )
        main_canvas.create_oval(
            x0 + 27, y + 23, x0 + 34, y + 30, fill=GREEN if connected_info else "#C5EEFF", outline=""
        )
        main_canvas.create_text(
            x0 + 40,
            y + 27,
            text="LIVE" if connected_info else "PC REMOTE",
            font=("Segoe UI", 8, "bold"),
            fill="#FFFFFF",
            anchor="w",
        )
        hero_title = connected_info["phone"] if connected_info else "Wireless Control"
        hero_sub = (
            "Controlling mouse, keyboard & media over Wi-Fi."
            if connected_info
            else "Select your phone for a code, or scan the dynamic QR."
        )
        main_canvas.create_text(
            x0 + 18, y + 58, text=hero_title, font=("Segoe UI", 16, "bold"), fill="#FFFFFF", anchor="w"
        )
        main_canvas.create_text(
            x0 + 18,
            y + 84,
            text=hero_sub,
            font=("Segoe UI", 9),
            fill="#DCE2EF",
            anchor="nw",
            width=card_w - 36,
        )
        y += hero_h + 16

        # 3. Connected View OR Auth Layout
        if connected_info:
            card_h = 160
            _draw_rounded_rect(
                main_canvas, x0, y, x1, y + card_h, 18, fill=CARD_HIGH, outline=GREEN, width=1.5
            )
            main_canvas.create_text(
                x0 + 20, y + 26, text="Session Active", font=("Segoe UI", 12, "bold"), fill=GREEN, anchor="w"
            )
            main_canvas.create_text(
                x0 + 20,
                y + 52,
                text=f"{cmd_count_val} commands executed",
                font=("Segoe UI", 10),
                fill=TEXT,
                anchor="w",
            )
            main_canvas.create_text(
                x0 + 20,
                y + 76,
                text="Keep Caster open while controlling your computer.",
                font=("Segoe UI", 8),
                fill=MUTED,
                anchor="w",
            )
            _draw_rounded_rect(
                main_canvas, x0 + 20, y + 102, x1 - 20, y + 142, 12, fill=RED, outline="", tag="btn_disc"
            )
            main_canvas.create_text(
                (x0 + x1) / 2,
                y + 122,
                text="Disconnect",
                font=("Segoe UI", 10, "bold"),
                fill="#FFFFFF",
                tags="btn_disc",
            )
            main_canvas.tag_bind("btn_disc", "<Button-1>", lambda _e: disconnect_now())
            return

        if wide:
            # Fullscreen / wide window: show ALL content side-by-side without tabs
            gap = 20
            col_w = (card_w - gap) / 2
            draw_devices_panel(x0, y, col_w)
            draw_qr_panel(x0 + col_w + gap, y, col_w)
        else:
            # Compact window: Mode Switcher Pill (Scan Devices | Dynamic QR)
            sw_h = 44
            _draw_rounded_rect(main_canvas, x0, y, x1, y + sw_h, 12, fill=CARD_HIGH, outline=BORDER)
            half = (card_w - 10) / 2
            if active_tab == "devices":
                _draw_gradient_rounded_rect(
                    main_canvas, x0 + 4, y + 4, x0 + 4 + half, y + sw_h - 4, 10, PILL_STOPS, tag="tab_dev"
                )
            else:
                _draw_gradient_rounded_rect(
                    main_canvas, x1 - 4 - half, y + 4, x1 - 4, y + sw_h - 4, 10, PILL_STOPS, tag="tab_qr"
                )
            main_canvas.create_text(
                x0 + 4 + half / 2,
                y + sw_h / 2,
                text="Scan Devices",
                font=("Segoe UI", 9, "bold"),
                fill="#FFFFFF" if active_tab == "devices" else MUTED,
                tags="tab_dev",
            )
            main_canvas.create_text(
                x1 - 4 - half / 2,
                y + sw_h / 2,
                text="Dynamic QR",
                font=("Segoe UI", 9, "bold"),
                fill="#FFFFFF" if active_tab == "qr" else MUTED,
                tags="tab_qr",
            )
            main_canvas.tag_bind("tab_dev", "<Button-1>", lambda _e: switch_tab("devices"))
            main_canvas.tag_bind("tab_qr", "<Button-1>", lambda _e: switch_tab("qr"))
            y += sw_h + 16

            if active_tab == "devices":
                draw_devices_panel(x0, y, card_w)
            else:
                draw_qr_panel(x0, y, card_w)

    main_canvas.bind("<Configure>", redraw)

    if cfg.get("server_url") and cfg.get("auth_key"):
        activate_connected(cfg["server_url"], cfg.get("phone_name", "Mobile Device"), cfg["auth_key"])
    else:
        do_scan()

    root.after(100, redraw)
    root.after(60_000, auto_rotate_qr)

    def on_close():
        c = load_config()
        client.stop(c.get("server_url"), c.get("auth_key"))
        qr_server.stop()
        root.destroy()

    root.protocol("WM_DELETE_WINDOW", on_close)
    root.mainloop()


def main():
    try:
        run_gui()
    except ImportError:
        print("python3-tk is required; install via: sudo apt install python3-tk")
        raise SystemExit(1)


if __name__ == "__main__":
    main()
