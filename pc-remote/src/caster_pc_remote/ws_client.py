"""Minimal RFC 6455 WebSocket client (text frames, ping/pong, close) using only the standard library.

The phone pushes PC commands over this socket the moment they exist, instead of the PC polling for them.
"""

from __future__ import annotations

import base64
import hashlib
import os
import socket
import ssl
import struct

_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"


class WsError(Exception):
    pass


class WsClosed(WsError):
    pass


class WsClient:
    def __init__(self, host: str, port: int, path: str, headers: dict[str, str] | None = None,
                 secure: bool = False, connect_timeout: float = 5.0):
        raw = socket.create_connection((host, port), timeout=connect_timeout)
        raw.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        if secure:
            ctx = ssl._create_unverified_context()
            raw = ctx.wrap_socket(raw, server_hostname=host)
        self.sock = raw
        key = base64.b64encode(os.urandom(16)).decode()
        lines = [
            f"GET {path} HTTP/1.1",
            f"Host: {host}:{port}",
            "Upgrade: websocket",
            "Connection: Upgrade",
            f"Sec-WebSocket-Key: {key}",
            "Sec-WebSocket-Version: 13",
        ]
        for k, v in (headers or {}).items():
            lines.append(f"{k}: {v}")
        self.sock.sendall(("\r\n".join(lines) + "\r\n\r\n").encode("latin-1"))
        head = b""
        while b"\r\n\r\n" not in head:
            chunk = self.sock.recv(1024)
            if not chunk:
                raise WsError("connection closed during handshake")
            head += chunk
            if len(head) > 16384:
                raise WsError("handshake too long")
        head, _, self._buf = head.partition(b"\r\n\r\n")
        text = head.decode("latin-1")
        status = text.split("\r\n", 1)[0]
        if " 101" not in status:
            raise WsError(f"not upgraded: {status}")
        want = base64.b64encode(hashlib.sha1((key + _GUID).encode()).digest()).decode()
        if want not in text:
            raise WsError("bad Sec-WebSocket-Accept")

    def _read(self, n: int) -> bytes:
        while len(self._buf) < n:
            chunk = self.sock.recv(65536)
            if not chunk:
                raise WsClosed("closed")
            self._buf += chunk
        out, self._buf = self._buf[:n], self._buf[n:]
        return out

    def _send(self, opcode: int, payload: bytes = b"") -> None:
        n = len(payload)
        head = bytearray([0x80 | opcode])
        if n < 126:
            head.append(0x80 | n)
        elif n < 65536:
            head.append(0x80 | 126)
            head += struct.pack(">H", n)
        else:
            head.append(0x80 | 127)
            head += struct.pack(">Q", n)
        mask = os.urandom(4)
        head += mask
        self.sock.sendall(bytes(head) + bytes(b ^ mask[i & 3] for i, b in enumerate(payload)))

    def send_text(self, text: str) -> None:
        self._send(0x1, text.encode("utf-8"))

    def recv_text(self, timeout: float) -> str | None:
        """The next text message, or None when nothing arrived within [timeout] seconds. Raises WsClosed when it ends."""
        self.sock.settimeout(timeout)
        message = b""
        while True:
            try:
                b0, b1 = self._read(2)
            except socket.timeout:
                return None
            self.sock.settimeout(10.0)  # a frame that has started should finish promptly
            fin, opcode = b0 & 0x80, b0 & 0x0F
            length = b1 & 0x7F
            if length == 126:
                (length,) = struct.unpack(">H", self._read(2))
            elif length == 127:
                (length,) = struct.unpack(">Q", self._read(8))
            if length > (1 << 24):
                raise WsError("message too long")
            mask = self._read(4) if b1 & 0x80 else None
            payload = self._read(length) if length else b""
            if mask:
                payload = bytes(b ^ mask[i & 3] for i, b in enumerate(payload))
            if opcode == 0x8:
                raise WsClosed("closed by phone")
            if opcode == 0x9:
                self._send(0xA, payload)
            elif opcode in (0x1, 0x0):
                message += payload
                if fin:
                    return message.decode("utf-8", "replace")
            self.sock.settimeout(timeout)

    def close(self) -> None:
        try:
            self._send(0x8, struct.pack(">H", 1000))
        except Exception:
            pass
        try:
            self.sock.close()
        except Exception:
            pass
