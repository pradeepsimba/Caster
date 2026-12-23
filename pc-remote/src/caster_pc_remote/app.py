"""Caster — standalone desktop receiver matching Caster mobile style, code pairing, and instant dynamic QR."""

import base64
import concurrent.futures
import ctypes
import hashlib
import hmac
import http.client
import http.server
import json
import math
import mimetypes
import os
import platform
import secrets
import socket
import ssl
import sys
import threading
import time
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

from caster_pc_remote.input_backend import create_backend, execute_command
from caster_pc_remote.qr import encode_qr
from caster_pc_remote.screen_capture import ScreenCapturer


def resource_path(filename: str) -> Path:
    if getattr(sys, "frozen", False) and hasattr(sys, "_MEIPASS"):
        return Path(sys._MEIPASS) / "caster_pc_remote" / filename
    return Path(__file__).resolve().parent / filename


def config_path() -> Path:
    if platform.system() == "Windows":
        base = Path(os.environ.get("APPDATA", Path.home()))
        return base / "Caster" / "config.json"
    return Path.home() / ".config" / "caster" / "config.json"


def _machine_key() -> bytes:
    raw = f"{platform.node()}:{os.path.expanduser('~')}:caster-pc-remote".encode("utf-8")
    return hashlib.sha256(raw).digest()


_KEYRING_SERVICE = "caster-pc-remote"
_KEYRING_USER = "auth_key"


def _encrypt_secret(plain: str) -> str:
    if not plain:
        return ""
    # 1. Prefer OS keyring (Windows Credential Manager / macOS Keychain / Linux Secret Service).
    try:
        import keyring

        keyring.set_password(_KEYRING_SERVICE, _KEYRING_USER, plain)
        return "keyring:v1"
    except Exception:
        pass
    # 2. Next prefer authenticated AES-256-GCM via `cryptography`.
    key = _machine_key()
    nonce = secrets.token_bytes(12)
    try:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM

        ct = AESGCM(key).encrypt(nonce, plain.encode("utf-8"), None)
        return "enc:v2:" + base64.urlsafe_b64encode(nonce + ct).decode("ascii")
    except Exception:
        pass
    # 3. Fallback when optional crypto/keyring packages are absent.
    nonce16 = secrets.token_bytes(16)
    stream = hashlib.sha256(key + nonce16).digest()
    data = plain.encode("utf-8")
    ct = bytes(b ^ stream[i % len(stream)] for i, b in enumerate(data))
    tag = hmac.new(key, nonce16 + ct, hashlib.sha256).digest()[:16]
    return "enc:v1:" + base64.urlsafe_b64encode(nonce16 + tag + ct).decode("ascii")


def _decrypt_secret(val: str) -> str:
    if not val:
        return ""
    if val == "keyring:v1":
        try:
            import keyring

            return keyring.get_password(_KEYRING_SERVICE, _KEYRING_USER) or ""
        except Exception:
            return ""
    if val.startswith("enc:v2:"):
        try:
            from cryptography.hazmat.primitives.ciphers.aead import AESGCM

            raw = base64.urlsafe_b64decode(val[7:].encode("ascii"))
            nonce, ct = raw[:12], raw[12:]
            return AESGCM(_machine_key()).decrypt(nonce, ct, None).decode("utf-8")
        except Exception:
            return ""
    if not val.startswith("enc:v1:"):
        return val
    try:
        raw = base64.urlsafe_b64decode(val[7:].encode("ascii"))
        nonce, tag, ct = raw[:16], raw[16:32], raw[32:]
        key = _machine_key()
        expected = hmac.new(key, nonce + ct, hashlib.sha256).digest()[:16]
        if not hmac.compare_digest(tag, expected):
            return ""
        stream = hashlib.sha256(key + nonce).digest()
        return bytes(b ^ stream[i % len(stream)] for i, b in enumerate(ct)).decode("utf-8")
    except Exception:
        return ""


def load_config() -> dict:
    p = config_path()
    if p.exists():
        try:
            cfg = json.loads(p.read_text(encoding="utf-8"))
            if "auth_key" in cfg:
                cfg["auth_key"] = _decrypt_secret(cfg["auth_key"])
            return cfg
        except Exception:
            pass
    return {}


def save_config(cfg: dict):
    p = config_path()
    p.parent.mkdir(parents=True, exist_ok=True)
    out = dict(cfg)
    if out.get("auth_key"):
        out["auth_key"] = _encrypt_secret(out["auth_key"])
    p.write_text(json.dumps(out, indent=2), encoding="utf-8")
    if platform.system() != "Windows":
        try:
            os.chmod(p, 0o600)
        except Exception:
            pass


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
        self.paired_auth_key = ""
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
                qs = urllib.parse.parse_qs(parsed.query)
                if parsed.path == "/pc-media/list":
                    key = self.headers.get("X-Caster-Key") or qs.get("secret", [""])[0]
                    if key != outer.secret and key != outer.paired_auth_key:
                        self.send_response(401)
                        self.end_headers()
                        return
                    items = []
                    roots = [
                        ("v", Path.home() / "Videos", {".mp4", ".mkv", ".webm", ".mov", ".avi"}),
                        ("a", Path.home() / "Music", {".mp3", ".flac", ".wav", ".m4a", ".ogg"}),
                        ("i", Path.home() / "Pictures", {".jpg", ".jpeg", ".png", ".webp", ".gif"}),
                    ]
                    for kind, root, exts in roots:
                        if not root.exists():
                            continue
                        for f in sorted(root.rglob("*")):
                            if len(items) >= 200:
                                break
                            if f.is_file() and f.suffix.lower() in exts:
                                try:
                                    st = f.stat()
                                    items.append({
                                        "kind": kind,
                                        "name": f.name,
                                        "path": str(f),
                                        "size": st.st_size,
                                    })
                                except Exception:
                                    pass
                    payload = json.dumps({"items": items}).encode("utf-8")
                    self.send_response(200)
                    self.send_header("Content-Type", "application/json; charset=utf-8")
                    self.send_header("Content-Length", str(len(payload)))
                    self.end_headers()
                    self.wfile.write(payload)
                    return

                if parsed.path == "/pc-media/file":
                    key = self.headers.get("X-Caster-Key") or qs.get("secret", [""])[0]
                    if key != outer.secret and key != outer.paired_auth_key:
                        self.send_response(401)
                        self.end_headers()
                        return
                    req_path = Path(qs.get("path", [""])[0]).resolve()
                    allowed_roots = [(Path.home() / d).resolve() for d in ("Videos", "Music", "Pictures")]
                    if not req_path.is_file() or not any(str(req_path).startswith(str(r)) for r in allowed_roots):
                        self.send_response(403)
                        self.end_headers()
                        return
                    size = req_path.stat().st_size
                    mime = mimetypes.guess_type(str(req_path))[0] or "application/octet-stream"
                    rng = self.headers.get("Range")
                    start, end = 0, size - 1
                    status = 200
                    if rng and rng.startswith("bytes="):
                        parts = rng[6:].split("-", 1)
                        start = int(parts[0]) if parts[0] else 0
                        end = int(parts[1]) if len(parts) > 1 and parts[1] else size - 1
                        end = min(end, size - 1)
                        status = 206
                    length = max(0, end - start + 1)
                    self.send_response(status)
                    self.send_header("Content-Type", mime)
                    self.send_header("Accept-Ranges", "bytes")
                    self.send_header("Content-Length", str(length))
                    if status == 206:
                        self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
                    self.end_headers()
                    with open(req_path, "rb") as fp:
                        fp.seek(start)
                        rem = length
                        while rem > 0:
                            chunk = fp.read(min(65536, rem))
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                            rem -= len(chunk)
                    return

                if parsed.path != "/pair":
                    self.send_response(404)
                    self.end_headers()
                    return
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
                outer.paired_auth_key = key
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

    def send_clipboard(self, base_url: str, auth_key: str, text: str) -> bool:
        try:
            body = json.dumps({"text": text}).encode("utf-8")
            req = urllib.request.Request(
                f"{base_url}/api/clipboard?k={urllib.parse.quote(auth_key)}",
                data=body,
                headers={"Content-Type": "application/json"},
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=3.0) as resp:
                return resp.status == 200
        except Exception:
            return False

    def fetch_clipboard(self, base_url: str, auth_key: str) -> tuple[str, str, int] | None:
        try:
            req = urllib.request.Request(
                f"{base_url}/api/clipboard?k={urllib.parse.quote(auth_key)}",
                method="GET",
            )
            with urllib.request.urlopen(req, timeout=3.0) as resp:
                data = json.loads(resp.read().decode("utf-8"))
                return (data.get("text", ""), data.get("source", ""), int(data.get("ts", 0)))
        except Exception:
            return None

    def upload_file(self, base_url: str, auth_key: str, file_path: str) -> tuple[bool, str]:
        try:
            p = Path(file_path)
            data = p.read_bytes()
            req = urllib.request.Request(
                f"{base_url}/api/upload?k={urllib.parse.quote(auth_key)}&name={urllib.parse.quote(p.name)}",
                data=data,
                headers={
                    "Content-Type": "application/octet-stream",
                    "Content-Length": str(len(data)),
                },
                method="POST",
            )
            with urllib.request.urlopen(req, timeout=30.0) as resp:
                res = json.loads(resp.read().decode("utf-8"))
                return (bool(res.get("ok")), res.get("fileName", p.name))
        except Exception as e:
            return (False, str(e))

    def start_screen_tx(self, base_url: str, auth_key: str):
        if getattr(self, "_screen_tx_running", False):
            return
        self._screen_tx_running = True
        capturer = ScreenCapturer()
        self._screen_capturer = capturer

        def worker():
            q_key = urllib.parse.quote(auth_key)
            screen_url = f"{base_url}/api/pc-remote/screen?k={q_key}"
            active = False
            last_keyframe = 0.0
            target_fps = 10
            while self._screen_tx_running and not self.stop_event.is_set():
                try:
                    if not active:
                        req = urllib.request.Request(screen_url, method="GET")
                        with urllib.request.urlopen(req, timeout=1.5) as resp:
                            st = json.loads(resp.read().decode("utf-8"))
                            active = bool(st.get("active"))
                            cfg = st.get("config")
                            if isinstance(cfg, dict):
                                capturer.configure(
                                    max_width=cfg.get("max_width"),
                                    jpeg_quality=cfg.get("quality"),
                                    monitor_index=cfg.get("monitor"),
                                    fmt=cfg.get("fmt"),
                                )
                                target_fps = max(1, min(30, int(cfg.get("fps") or 10)))
                        if not active:
                            time.sleep(0.45)
                            continue
                    data = capturer.grab_jpeg_delta(force=(time.monotonic() - last_keyframe > 3.0))
                    if not data:
                        time.sleep(0.12)
                        continue
                    last_keyframe = time.monotonic()
                    req = urllib.request.Request(
                        screen_url,
                        data=data,
                        headers={"Content-Type": "image/jpeg", "Content-Length": str(len(data))},
                        method="POST",
                    )
                    with urllib.request.urlopen(req, timeout=1.5) as resp:
                        st = json.loads(resp.read().decode("utf-8"))
                        active = bool(st.get("active"))
                        cfg = st.get("config")
                        if isinstance(cfg, dict):
                            capturer.configure(
                                max_width=cfg.get("max_width"),
                                jpeg_quality=cfg.get("quality"),
                                monitor_index=cfg.get("monitor"),
                                fmt=cfg.get("fmt"),
                            )
                            target_fps = max(1, min(30, int(cfg.get("fps") or 10)))
                except Exception:
                    active = False
                    time.sleep(0.35)
                    continue
                time.sleep(max(0.033, 1.0 / target_fps) if active else 0.45)
            capturer.stop()
            self._screen_tx_running = False

        threading.Thread(target=worker, daemon=True).start()

    def stop_screen_tx(self):
        self._screen_tx_running = False
        cap = getattr(self, "_screen_capturer", None)
        if cap is not None:
            cap.stop()

    def start_pc_audio_tx(self, base_url: str, auth_key: str):
        if getattr(self, "_pc_audio_tx_running", False):
            return
        self._pc_audio_tx_running = True

        def worker():
            import shutil
            import subprocess
            proc = None
            if platform.system() == "Linux" and shutil.which("parec"):
                proc = subprocess.Popen(
                    ["parec", "--raw", "--rate=16000", "--format=s16le", "--channels=1", "-d", "@DEFAULT_MONITOR@"],
                    stdout=subprocess.PIPE,
                    stderr=subprocess.DEVNULL,
                )
            if proc is None or proc.stdout is None:
                self._pc_audio_tx_running = False
                return
            try:
                active = False
                while self._pc_audio_tx_running and not self.stop_event.is_set():
                    chunk = proc.stdout.read(3200)
                    if not chunk:
                        break
                    if not active:
                        # Poll status cheaply until phone enables PC Audio
                        try:
                            req = urllib.request.Request(
                                f"{base_url}/api/pc-remote/pc-audio?k={urllib.parse.quote(auth_key)}",
                                method="GET",
                            )
                            with urllib.request.urlopen(req, timeout=1.0) as resp:
                                active = bool(json.loads(resp.read().decode("utf-8")).get("active"))
                        except Exception:
                            pass
                        if not active:
                            time.sleep(0.25)
                            continue
                    try:
                        req = urllib.request.Request(
                            f"{base_url}/api/pc-remote/pc-audio?k={urllib.parse.quote(auth_key)}",
                            data=chunk,
                            headers={"Content-Type": "application/octet-stream", "Content-Length": str(len(chunk))},
                            method="POST",
                        )
                        with urllib.request.urlopen(req, timeout=1.5) as resp:
                            active = bool(json.loads(resp.read().decode("utf-8")).get("active"))
                    except Exception:
                        active = False
            finally:
                self._pc_audio_tx_running = False
                try:
                    proc.terminate()
                except Exception:
                    pass

        threading.Thread(target=worker, daemon=True).start()

    def stop_pc_audio_tx(self):
        self._pc_audio_tx_running = False

    def start_audio_rx(self, base_url: str, auth_key: str, on_error):
        if getattr(self, "_audio_running", False):
            return
        self._audio_running = True

        def worker():
            import shutil
            import subprocess
            proc = None
            if platform.system() == "Linux":
                if shutil.which("paplay"):
                    proc = subprocess.Popen(
                        ["paplay", "--raw", "--rate=16000", "--format=s16le", "--channels=1"],
                        stdin=subprocess.PIPE,
                    )
                elif shutil.which("aplay"):
                    proc = subprocess.Popen(
                        ["aplay", "-f", "S16_LE", "-r", "16000", "-c", "1", "-t", "raw"],
                        stdin=subprocess.PIPE,
                    )
            if proc is None:
                self._audio_running = False
                on_error("Install paplay/aplay (Linux) for live mic playback")
                return
            try:
                while self._audio_running and not self.stop_event.is_set():
                    try:
                        req = urllib.request.Request(
                            f"{base_url}/api/pc-remote/audio?k={urllib.parse.quote(auth_key)}",
                            method="GET",
                        )
                        with urllib.request.urlopen(req, timeout=2.0) as resp:
                            pcm = resp.read()
                        if pcm and proc.stdin:
                            proc.stdin.write(pcm)
                            proc.stdin.flush()
                    except Exception:
                        pass
                    time.sleep(0.08)
            finally:
                self._audio_running = False
                try:
                    if proc.stdin:
                        proc.stdin.close()
                    proc.terminate()
                except Exception:
                    pass

        threading.Thread(target=worker, daemon=True).start()

    def send_stats(self, base_url: str, auth_key: str) -> bool:
        """Send a live PC telemetry snapshot (CPU, RAM, disk, battery) to the phone."""
        try:
            from .pc_stats import collect_pc_stats

            payload = json.dumps(collect_pc_stats()).encode("utf-8")
            req = urllib.request.Request(
                f"{base_url}/api/pc-remote/stats?k={urllib.parse.quote(auth_key)}",
                data=payload,
                method="POST",
                headers={"Content-Type": "application/json", "X-Caster-Key": auth_key},
            )
            with urllib.request.urlopen(req, timeout=2.0) as resp:
                return 200 <= resp.status < 300
        except Exception:
            return False

    def stop_audio_rx(self):
        self._audio_running = False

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
        udp = getattr(self, "_udp_server", None)
        if udp is not None:
            try:
                udp.stop()
            except Exception:
                pass
            self._udp_server = None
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

    def _execute_safely(self, cmd):
        # One bad or unsupported command must not end the thread that carries all remote control.
        try:
            execute_command(self.backend, cmd)
        except Exception as exc:
            print(f"Command failed: {exc}", file=sys.stderr)

    def _run_ws(self, host: str, port: int, is_https: bool, auth_key: str, phone_name: str, base_url: str) -> bool:
        """Runs the phone's command WebSocket until it ends. False when the phone doesn't offer one (use long-polling)."""
        from .ws_client import WsClient, WsError

        path = (
            f"/api/pc-remote/ws?name={urllib.parse.quote(self.hostname)}"
            f"&os={urllib.parse.quote(platform.system().lower())}"
        )
        try:
            ws = WsClient(host, port, path, {"X-Caster-Key": auth_key}, secure=is_https)
        except Exception:
            return False
        last_stats_sent = 0.0
        try:
            self.on_status(f"Connected · {phone_name}", True)
            while not self.stop_event.is_set():
                if time.monotonic() - last_stats_sent >= 5.0:
                    last_stats_sent = time.monotonic()
                    threading.Thread(target=self.send_stats, args=(base_url, auth_key), daemon=True).start()
                text = ws.recv_text(1.0)
                if text is None:
                    continue
                try:
                    cmds = json.loads(text).get("commands", [])
                except ValueError:
                    continue
                if cmds:
                    for cmd in cmds:
                        if isinstance(cmd, dict) and cmd.get("type") == "webrtc_offer":
                            self._handle_webrtc_offer(ws, cmd)
                            continue
                        self._execute_safely(cmd)
                    self.cmd_count += len(cmds)
                    self.on_cmd_count(self.cmd_count)
        except (WsError, OSError):
            if not self.stop_event.is_set():
                self.on_status(f"Reconnecting · {phone_name}", False)
                time.sleep(0.6)
        finally:
            if getattr(self, "_webrtc", None) is not None:
                self._webrtc.close()
                self._webrtc = None
            ws.close()
        return True

    def _handle_webrtc_offer(self, ws, cmd: dict):
        try:
            from .webrtc_server import WebRtcSessionManager, WEBRTC_AVAILABLE

            if not WEBRTC_AVAILABLE:
                ws.send_text(json.dumps({"type": "webrtc_error", "error": "unavailable"}))
                return
            if getattr(self, "_webrtc", None) is None:
                if getattr(self, "_capturer", None) is None:
                    self._capturer = ScreenCapturer()
                self._webrtc = WebRtcSessionManager(self._capturer, self.backend)
            sdp = str(cmd.get("sdp", ""))
            sdp_type = str(cmd.get("sdpType", "offer"))
            ans = self._webrtc.handle_offer_sync(sdp, sdp_type)
            ws.send_text(json.dumps({"type": "webrtc_answer", "sdp": ans["sdp"], "sdpType": ans["type"]}))
        except Exception as exc:
            try:
                ws.send_text(json.dumps({"type": "webrtc_error", "error": str(exc)}))
            except Exception:
                pass

    def _run_loop(self, base_url: str, phone_name: str, auth_key: str):
        parsed = urllib.parse.urlparse(base_url)
        host = parsed.hostname or "127.0.0.1"
        is_https = parsed.scheme == "https"
        port = parsed.port or (8443 if is_https else 8080)
        path = (
            f"/api/pc-remote/events"
            f"?name={urllib.parse.quote(self.hostname)}"
            f"&os={urllib.parse.quote(platform.system().lower())}"
        )
        conn: http.client.HTTPConnection | None = None
        last_stats_sent = 0.0
        try:
            from .udp_input import UdpInputServer

            udp_srv = UdpInputServer(self.backend, auth_key=auth_key)
            udp_srv.set_allowed_ip(host)
            udp_srv.start()
            self._udp_server = udp_srv
        except Exception:
            self._udp_server = None
        ws_retry_at = 0.0
        while not self.stop_event.is_set():
            if time.monotonic() >= ws_retry_at:
                if self._run_ws(host, port, is_https, auth_key, phone_name, base_url):
                    continue  # the socket worked and then ended: reconnect
                ws_retry_at = time.monotonic() + 60.0  # older phone app (no socket): long-poll for a minute, then try again
            if time.monotonic() - last_stats_sent >= 5.0:
                last_stats_sent = time.monotonic()
                threading.Thread(target=self.send_stats, args=(base_url, auth_key), daemon=True).start()
            try:
                if conn is None:
                    if is_https:
                        ctx = ssl._create_unverified_context()
                        conn = http.client.HTTPSConnection(host, port, timeout=12, context=ctx)
                    else:
                        conn = http.client.HTTPConnection(host, port, timeout=12)
                conn.request("GET", path, headers={"Connection": "keep-alive", "X-Caster-Key": auth_key})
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
                        self._execute_safely(cmd)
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
    from tkinter import filedialog

    if platform.system() == "Windows":
        try:
            ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("mano.algo.caster.pc")
        except Exception:
            pass

    # Mobile app Midnight Studio palette
    BG = "#07090E"
    SURFACE = "#0E121B"
    CARD = "#141926"
    CARD_BG = "#141926"
    CARD_HIGH = "#1B2232"
    CARD_HIGHEST = "#242D42"
    BORDER = "#2A344B"
    INDIGO = "#5B4CF5"
    CYAN = "#06B6D4"
    HERO_STOPS = ["#2E1F7A", "#1B3B8A", "#0B5D7A"]
    PILL_STOPS = ["#5B4CF5", "#06B6D4"]
    GREEN = "#10B981"
    BLUE = "#3B82F6"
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
        client.start_screen_tx(base_url, auth_key)
        client.start_pc_audio_tx(base_url, auth_key)
        redraw()

    def disconnect_now():
        nonlocal connected_info
        c = load_config()
        client.stop_screen_tx()
        client.stop_pc_audio_tx()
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
            card_h = 266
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
            half_w = (x1 - x0 - 50) / 2
            _draw_rounded_rect(
                main_canvas, x0 + 20, y + 98, x0 + 20 + half_w, y + 136, 12, fill=BLUE, outline="", tag="btn_clip_push"
            )
            main_canvas.create_text(
                x0 + 20 + half_w / 2, y + 117, text="Copy PC -> Phone", font=("Segoe UI", 9, "bold"), fill="#FFFFFF", tags="btn_clip_push"
            )
            _draw_rounded_rect(
                main_canvas, x0 + 30 + half_w, y + 98, x1 - 20, y + 136, 12, fill=CARD_BG, outline=BORDER, tag="btn_clip_pull"
            )
            main_canvas.create_text(
                x0 + 30 + half_w + half_w / 2, y + 117, text="Paste Phone -> PC", font=("Segoe UI", 9, "bold"), fill=TEXT, tags="btn_clip_pull"
            )
            _draw_rounded_rect(
                main_canvas, x0 + 20, y + 148, x0 + 20 + half_w, y + 188, 12, fill=INDIGO, outline="", tag="btn_send_file"
            )
            main_canvas.create_text(
                x0 + 20 + half_w / 2, y + 168, text="Send File", font=("Segoe UI", 9, "bold"), fill="#FFFFFF", tags="btn_send_file"
            )
            mic_on = getattr(client, "_audio_running", False)
            _draw_rounded_rect(
                main_canvas, x0 + 30 + half_w, y + 148, x1 - 20, y + 188, 12,
                fill=GREEN if mic_on else CARD_BG, outline=BORDER, tag="btn_mic_rx"
            )
            main_canvas.create_text(
                x0 + 30 + half_w + half_w / 2, y + 168,
                text="Mic Audio: On" if mic_on else "Listen Mic",
                font=("Segoe UI", 9, "bold"), fill="#FFFFFF" if mic_on else TEXT, tags="btn_mic_rx"
            )
            _draw_rounded_rect(
                main_canvas, x0 + 20, y + 204, x1 - 20, y + 244, 12, fill=RED, outline="", tag="btn_disc"
            )
            main_canvas.create_text(
                (x0 + x1) / 2,
                y + 224,
                text="Disconnect",
                font=("Segoe UI", 10, "bold"),
                fill="#FFFFFF",
                tags="btn_disc",
            )

            def push_clip(_e=None):
                try:
                    txt = root.clipboard_get()
                except Exception:
                    txt = ""
                if not txt:
                    set_status("PC clipboard is empty", True)
                    return
                info = connected_info
                if info and client.send_clipboard(info["server"], info["key"], txt):
                    set_status("Clipboard sent to phone", True)
                else:
                    set_status("Failed to send clipboard", True)

            def pull_clip(_e=None):
                info = connected_info
                if not info:
                    return
                res = client.fetch_clipboard(info["server"], info["key"])
                if res and res[0]:
                    root.clipboard_clear()
                    root.clipboard_append(res[0])
                    root.update()
                    set_status(f"Copied from {res[1] or 'Phone'}", True)
                else:
                    set_status("Phone clipboard is empty", True)

            def send_file(_e=None):
                path = filedialog.askopenfilename(title="Select file to send to phone")
                if not path or not connected_info:
                    return
                info = connected_info
                set_status("Uploading file...", True)

                def worker():
                    ok, msg = client.upload_file(info["server"], info["key"], path)
                    root.after(0, lambda: set_status(f"Sent: {msg}" if ok else f"Upload failed: {msg}", True))

                threading.Thread(target=worker, daemon=True).start()

            def toggle_mic(_e=None):
                info = connected_info
                if not info:
                    return
                if getattr(client, "_audio_running", False):
                    client.stop_audio_rx()
                    set_status("Mic audio stopped", True)
                else:
                    client.start_audio_rx(
                        info["server"],
                        info["key"],
                        lambda msg: root.after(0, lambda: (set_status(msg, True), redraw())),
                    )
                    set_status("Listening to phone mic", True)
                redraw()

            main_canvas.tag_bind("btn_clip_push", "<Button-1>", push_clip)
            main_canvas.tag_bind("btn_clip_pull", "<Button-1>", pull_clip)
            main_canvas.tag_bind("btn_send_file", "<Button-1>", send_file)
            main_canvas.tag_bind("btn_mic_rx", "<Button-1>", toggle_mic)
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

    tray_icon_holder: list = []

    def quit_app():
        icon = tray_icon_holder[0] if tray_icon_holder else None
        if icon is not None:
            try:
                icon.stop()
            except Exception:
                pass
        c = load_config()
        client.stop(c.get("server_url"), c.get("auth_key"))
        qr_server.stop()
        try:
            root.after(0, root.destroy)
        except Exception:
            pass

    def show_app():
        try:
            root.after(0, lambda: (root.deiconify(), root.lift()))
        except Exception:
            pass

    try:
        from .tray import start_tray_icon

        t_icon = start_tray_icon(show_app, quit_app, resource_path("caster.png"))
        if t_icon is not None:
            tray_icon_holder.append(t_icon)
    except Exception:
        pass

    def on_close():
        if tray_icon_holder:
            root.withdraw()
            return
        quit_app()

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
