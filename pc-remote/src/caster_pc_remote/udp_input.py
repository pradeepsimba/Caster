"""Low-latency binary UDP input receiver for Caster PC Remote.

Packet format (little-endian, prefixed by 1-byte magic 0xC5 and 1-byte version 0x01):
  - Mouse move:   <BBbhh>  type=1, buttons=0, dx(i16), dy(i16)
  - Mouse click:  <BBbB>   type=2, button(u8)  (1=left, 2=right, 3=middle)
  - Mouse wheel:  <BBbh>   type=3, delta(i16)
  - Mouse down:   <BBbB>   type=4, button(u8)
  - Mouse up:     <BBbB>   type=5, button(u8)

Auth: when an auth_key is set, packets must use VERSION_AUTH (0x02) and carry an
8-byte truncated HMAC-SHA256 tag over the packet header + payload, verified in
constant time. Unauthenticated v1 packets are only accepted when no auth_key is set.
"""

from __future__ import annotations

import hashlib
import hmac
import socket
import struct
import threading

MAGIC = 0xC5
VERSION = 0x01
VERSION_AUTH = 0x02
HMAC_TAG_LEN = 8
DEFAULT_UDP_PORT = 45777

MSG_MOVE = 1
MSG_CLICK = 2
MSG_WHEEL = 3
MSG_DOWN = 4
MSG_UP = 5


class UdpInputServer:
    def __init__(self, backend, port: int = DEFAULT_UDP_PORT, auth_key: str | None = None):
        self._backend = backend
        self.port = port
        self._allowed_ip: str | None = None
        self._auth_key: bytes | None = auth_key.encode("utf-8") if auth_key else None
        self._sock: socket.socket | None = None
        self._stop = threading.Event()
        self._thread: threading.Thread | None = None

    def set_allowed_ip(self, ip: str | None):
        self._allowed_ip = ip

    def set_auth_key(self, auth_key: str | None):
        self._auth_key = auth_key.encode("utf-8") if auth_key else None

    def start(self) -> int:
        if self._thread is not None and self._thread.is_alive():
            return self.port
        self._stop.clear()
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            sock.bind(("0.0.0.0", self.port))
        except OSError:
            sock.bind(("0.0.0.0", 0))
            self.port = sock.getsockname()[1]
        sock.settimeout(0.5)
        self._sock = sock
        self._thread = threading.Thread(target=self._serve, daemon=True)
        self._thread.start()
        return self.port

    def stop(self):
        self._stop.set()
        if self._sock is not None:
            try:
                self._sock.close()
            except Exception:
                pass
            self._sock = None
        self._thread = None

    def _serve(self):
        sock = self._sock
        if sock is None:
            return
        while not self._stop.is_set():
            try:
                data, addr = sock.recvfrom(64)
            except socket.timeout:
                continue
            except OSError:
                break
            if self._allowed_ip and addr[0] != self._allowed_ip:
                continue
            self.handle_packet(data)

    def handle_packet(self, data: bytes) -> bool:
        if len(data) < 4 or data[0] != MAGIC:
            return False
        version = data[1]
        if self._auth_key:
            if version != VERSION_AUTH or len(data) < 4 + HMAC_TAG_LEN:
                return False
            body, tag = data[:-HMAC_TAG_LEN], data[-HMAC_TAG_LEN:]
            expected = hmac.new(self._auth_key, body, hashlib.sha256).digest()[:HMAC_TAG_LEN]
            if not hmac.compare_digest(tag, expected):
                return False
            data = body
        elif version == VERSION_AUTH:
            return False
        elif version != VERSION:
            return False
        msg_type = data[2]
        try:
            if msg_type == MSG_MOVE and len(data) >= 7:
                dx, dy = struct.unpack_from("<hh", data, 3)
                if dx or dy:
                    self._backend.move_mouse(dx, dy)
                return True
            if msg_type == MSG_CLICK and len(data) >= 4:
                self._backend.click_mouse(data[3])
                return True
            if msg_type == MSG_WHEEL and len(data) >= 5:
                (delta,) = struct.unpack_from("<h", data, 3)
                if delta:
                    self._backend.scroll_wheel(delta)
                return True
            if msg_type == MSG_DOWN and len(data) >= 4:
                self._backend.mouse_down(data[3])
                return True
            if msg_type == MSG_UP and len(data) >= 4:
                self._backend.mouse_up(data[3])
                return True
        except Exception:
            return False
        return False
