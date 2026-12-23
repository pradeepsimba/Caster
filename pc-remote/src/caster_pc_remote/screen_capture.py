"""Cross-platform JPEG screen capture for Caster PC Remote (Wayland Portal/PipeWire, X11, Windows, macOS)."""

import hashlib
import io
import os
import shutil
import subprocess
import tempfile
import threading
import uuid
from pathlib import Path


class WaylandPortalCapturer:
    """Streams monitor frames via org.freedesktop.portal.ScreenCast + GStreamer pipewiresrc."""

    def __init__(self):
        self._lock = threading.Lock()
        self._latest_jpeg: bytes | None = None
        self._pipeline = None
        self._started = False
        self._failed = False
        self._session_handle = None

    def grab_jpeg(self) -> bytes | None:
        if self._failed:
            return None
        if not self._started:
            with self._lock:
                if not self._started and not self._failed:
                    self._started = True
                    if not self._start_portal():
                        self._failed = True
                        return None
        with self._lock:
            return self._latest_jpeg

    def stop(self):
        with self._lock:
            if self._pipeline is not None:
                try:
                    self._pipeline.set_state(self._Gst.State.NULL)
                except Exception:
                    pass
                self._pipeline = None
            self._started = False
            self._latest_jpeg = None

    def _token_path(self) -> Path:
        return Path.home() / ".config" / "caster" / "screencast_token"

    def _load_token(self) -> str | None:
        p = self._token_path()
        if p.exists():
            try:
                t = p.read_text(encoding="utf-8").strip()
                return t or None
            except Exception:
                pass
        return None

    def _save_token(self, token: str):
        if not token:
            return
        try:
            p = self._token_path()
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(token, encoding="utf-8")
        except Exception:
            pass

    def _start_portal(self) -> bool:
        try:
            import gi

            gi.require_version("Gst", "1.0")
            gi.require_version("Gio", "2.0")
            gi.require_version("GLib", "2.0")
            from gi.repository import Gio, GLib, Gst

            Gst.init(None)
            self._Gst = Gst

            bus = Gio.bus_get_sync(Gio.BusType.SESSION, None)
            portal = Gio.DBusProxy.new_sync(
                bus,
                Gio.DBusProxyFlags.NONE,
                None,
                "org.freedesktop.portal.Desktop",
                "/org/freedesktop/portal/desktop",
                "org.freedesktop.portal.ScreenCast",
                None,
            )

            sender = bus.get_unique_name()[1:].replace(".", "_")
            loop = GLib.MainLoop()
            result_box: dict = {}

            def call_with_response(method_name: str, params_variant):
                token = f"caster_{uuid.uuid4().hex[:10]}"
                req_path = f"/org/freedesktop/portal/desktop/request/{sender}/{token}"
                res_holder = {}

                def on_resp(_conn, _sender, _path, _iface, _sig, params):
                    code, results = params.unpack()
                    res_holder["code"] = code
                    res_holder["results"] = results
                    loop.quit()

                sub_id = bus.signal_subscribe(
                    "org.freedesktop.portal.Desktop",
                    "org.freedesktop.portal.Request",
                    "Response",
                    req_path,
                    None,
                    Gio.DBusSignalFlags.NO_MATCH_RULE,
                    on_resp,
                )
                try:
                    portal.call_sync(method_name, params_variant(token), Gio.DBusCallFlags.NONE, -1, None)
                    GLib.timeout_add_seconds(30, loop.quit)
                    loop.run()
                finally:
                    bus.signal_unsubscribe(sub_id)
                return res_holder.get("code", 1), res_holder.get("results", {})

            # 1. CreateSession
            code, res = call_with_response(
                "CreateSession",
                lambda tok: GLib.Variant(
                    "(a{sv})",
                    (
                        {
                            "handle_token": GLib.Variant("s", tok),
                            "session_handle_token": GLib.Variant("s", f"cs_{uuid.uuid4().hex[:8]}"),
                        },
                    ),
                ),
            )
            if code != 0 or "session_handle" not in res:
                return False
            session_handle = res["session_handle"]
            self._session_handle = session_handle

            # 2. SelectSources (monitor = 1, cursor embedded = 2, persist_mode = 2)
            saved_tok = self._load_token()
            sel_opts = {
                "types": GLib.Variant("u", 1),
                "multiple": GLib.Variant("b", False),
                "cursor_mode": GLib.Variant("u", 2),
                "persist_mode": GLib.Variant("u", 2),
            }
            if saved_tok:
                sel_opts["restore_token"] = GLib.Variant("s", saved_tok)

            code, _ = call_with_response(
                "SelectSources",
                lambda tok: GLib.Variant(
                    "(oa{sv})",
                    (session_handle, {"handle_token": GLib.Variant("s", tok), **sel_opts}),
                ),
            )
            if code != 0:
                return False

            # 3. Start
            code, res = call_with_response(
                "Start",
                lambda tok: GLib.Variant(
                    "(osa{sv})",
                    (session_handle, "", {"handle_token": GLib.Variant("s", tok)}),
                ),
            )
            if code != 0 or not res.get("streams"):
                return False
            if res.get("restore_token"):
                self._save_token(str(res["restore_token"]))

            node_id = res["streams"][0][0]

            # 4. OpenPipeWireRemote -> fd
            fd_msg, fd_list = portal.call_with_unix_fd_list_sync(
                "OpenPipeWireRemote",
                GLib.Variant("(oa{sv})", (session_handle, {})),
                Gio.DBusCallFlags.NONE,
                -1,
                None,
                None,
            )
            fd = fd_list.get(fd_msg.unpack()[0])

            # 5. GStreamer pipeline
            pipe_str = (
                f"pipewiresrc fd={fd} path={node_id} do-timestamp=true ! "
                "videorate ! video/x-raw,framerate=10/1 ! "
                "videoconvert ! videoscale ! video/x-raw,width=854 ! "
                "jpegenc quality=55 ! appsink name=sink emit-signals=true max-buffers=1 drop=true"
            )
            pipeline = Gst.parse_launch(pipe_str)
            sink = pipeline.get_by_name("sink")

            def on_sample(appsink):
                sample = appsink.emit("pull-sample")
                if sample is None:
                    return Gst.FlowReturn.OK
                buf = sample.get_buffer()
                ok, mapinfo = buf.map(Gst.MapFlags.READ)
                if ok:
                    try:
                        with self._lock:
                            self._latest_jpeg = bytes(mapinfo.data)
                    finally:
                        buf.unmap(mapinfo)
                return Gst.FlowReturn.OK

            sink.connect("new-sample", on_sample)
            pipeline.set_state(Gst.State.PLAYING)
            self._pipeline = pipeline
            return True
        except Exception:
            return False


class ScreenCapturer:
    def __init__(self, max_width: int = 854, jpeg_quality: int = 60, monitor_index: int = 1, fmt: str = "WEBP"):
        self._wayland: WaylandPortalCapturer | None = None
        self.max_width = max(320, min(1920, int(max_width)))
        self.jpeg_quality = max(20, min(95, int(jpeg_quality)))
        self.monitor_index = max(1, int(monitor_index))
        self.fmt = "WEBP" if str(fmt).upper() == "WEBP" else "JPEG"
        self._last_digest: str | None = None

    def _encode_image(self, img) -> bytes:
        img.thumbnail((self.max_width, self._max_height()))
        rgb = img.convert("RGB")
        buf = io.BytesIO()
        if self.fmt == "WEBP":
            try:
                rgb.save(buf, format="WEBP", quality=self.jpeg_quality, method=1)
                return buf.getvalue()
            except Exception:
                buf = io.BytesIO()
        rgb.save(buf, format="JPEG", quality=self.jpeg_quality)
        return buf.getvalue()

    def grab_jpeg_delta(self, force: bool = False) -> bytes | None:
        """Returns JPEG bytes only when the frame changed since the last call (or force=True)."""
        frame = self.grab_jpeg()
        if not frame:
            return None
        digest = hashlib.md5(frame, usedforsecurity=False).hexdigest()
        if not force and digest == self._last_digest:
            return None
        self._last_digest = digest
        return frame

    def configure(
        self,
        max_width: int | None = None,
        jpeg_quality: int | None = None,
        monitor_index: int | None = None,
        fmt: str | None = None,
    ):
        if max_width is not None:
            self.max_width = max(320, min(1920, int(max_width)))
        if jpeg_quality is not None:
            self.jpeg_quality = max(20, min(95, int(jpeg_quality)))
        if monitor_index is not None:
            self.monitor_index = max(1, int(monitor_index))
        if fmt is not None:
            self.fmt = "WEBP" if str(fmt).upper() == "WEBP" else "JPEG"

    def _max_height(self) -> int:
        return int(self.max_width * 9 / 16)

    def _fit_image(self, img):
        w, h = img.size
        max_h = self._max_height()
        if w > self.max_width or h > max_h:
            scale = min(self.max_width / max(1, w), max_h / max(1, h))
            img = img.resize((max(2, int(w * scale) & ~1), max(2, int(h * scale) & ~1)))
        return img.convert("RGB")

    def grab_image(self):
        """Returns a resized RGB PIL Image directly when possible, avoiding JPEG round-trips."""
        # 1. Pillow ImageGrab (Windows, macOS, X11)
        try:
            from PIL import ImageGrab

            return self._fit_image(ImageGrab.grab())
        except Exception:
            pass

        # 2. mss
        try:
            import mss
            from PIL import Image

            with mss.mss() as sct:
                idx = self.monitor_index if self.monitor_index < len(sct.monitors) else 1
                shot = sct.grab(sct.monitors[idx])
                img = Image.frombytes("RGB", shot.size, shot.bgra, "raw", "BGRX")
                return self._fit_image(img)
        except Exception:
            pass

        # 3. Fallback to encoded frame (Wayland portal / CLI tools)
        raw = self.grab_jpeg()
        if not raw:
            return None
        try:
            from PIL import Image

            return self._fit_image(Image.open(io.BytesIO(raw)))
        except Exception:
            return None

    def grab_jpeg(self) -> bytes | None:
        # 1. Wayland PipeWire portal
        if os.environ.get("XDG_SESSION_TYPE") == "wayland" or os.environ.get("WAYLAND_DISPLAY"):
            if self._wayland is None:
                self._wayland = WaylandPortalCapturer()
            frame = self._wayland.grab_jpeg()
            if frame:
                return frame

        # 2. Pillow ImageGrab (Windows, macOS, X11)
        try:
            from PIL import ImageGrab

            img = ImageGrab.grab()
            return self._encode_image(img)
        except Exception:
            pass

        # 3. mss
        try:
            import mss
            from PIL import Image

            with mss.mss() as sct:
                idx = self.monitor_index if self.monitor_index < len(sct.monitors) else 1
                shot = sct.grab(sct.monitors[idx])
                img = Image.frombytes("RGB", shot.size, shot.bgra, "raw", "BGRX")
                return self._encode_image(img)
        except Exception:
            pass

        # 4. Linux CLI fallbacks
        q = str(self.jpeg_quality)
        for tool, build_cmd in (
            ("grim", lambda p: ["grim", "-t", "jpeg", "-q", q, p]),
            ("scrot", lambda p: ["scrot", "-o", "-q", q, p]),
            ("gnome-screenshot", lambda p: ["gnome-screenshot", "-f", p]),
            ("import", lambda p: ["import", "-window", "root", "-quality", q, p]),
        ):
            if not shutil.which(tool):
                continue
            tmp = tempfile.NamedTemporaryFile(suffix=".jpg", delete=False)
            tmp.close()
            try:
                subprocess.run(
                    build_cmd(tmp.name),
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    timeout=2.0,
                    check=True,
                )
                raw = Path(tmp.name).read_bytes()
                if raw:
                    try:
                        from PIL import Image

                        img = Image.open(io.BytesIO(raw))
                        return self._encode_image(img)
                    except Exception:
                        return raw
            except Exception:
                pass
            finally:
                try:
                    os.unlink(tmp.name)
                except Exception:
                    pass
        return None

    def stop(self):
        if self._wayland is not None:
            self._wayland.stop()
