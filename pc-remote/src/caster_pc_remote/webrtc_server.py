"""WebRTC screen, Opus audio, and DataChannel input server for Caster PC Remote.

Uses `aiortc` + `av` (PyAV) when installed (e.g. inside `pc-remote/.venv`).
Provides:
  - `ScreenVideoTrack`: streams desktop frames as H.264/VP8 WebRTC video.
  - `control` DataChannel: low-latency encrypted mouse/keyboard/scroll input.
  - Incoming audio track hook (Opus negotiated natively by WebRTC).
"""

from __future__ import annotations

import asyncio
import io
import json
import shutil
import subprocess
import threading
import time
from typing import Any

try:
    from aiortc import RTCPeerConnection, RTCSessionDescription, VideoStreamTrack
    from av import VideoFrame
    from PIL import Image

    WEBRTC_AVAILABLE = True
except Exception:  # pragma: no cover - optional runtime dependency
    RTCPeerConnection = None  # type: ignore[assignment]
    RTCSessionDescription = None  # type: ignore[assignment]
    VideoStreamTrack = object  # type: ignore[assignment,misc]
    VideoFrame = None  # type: ignore[assignment]
    Image = None  # type: ignore[assignment]
    WEBRTC_AVAILABLE = False


if WEBRTC_AVAILABLE:

    class ScreenVideoTrack(VideoStreamTrack):
        """Captures desktop frames from `ScreenCapturer` and feeds them to WebRTC."""

        kind = "video"

        def __init__(self, capturer: Any, fps: int = 24):
            super().__init__()
            self._capturer = capturer
            self._frame_interval = 1.0 / max(1, min(60, fps))
            self._last_frame: Any | None = None
            self._last_grab = 0.0

        async def recv(self) -> Any:
            pts, time_base = await self.next_timestamp()
            now = time.monotonic()
            if self._last_frame is None or (now - self._last_grab) >= self._frame_interval:
                self._last_grab = now
                if hasattr(self._capturer, "grab_image"):
                    img = await asyncio.to_thread(self._capturer.grab_image)
                    if img is not None:
                        try:
                            self._last_frame = VideoFrame.from_image(img)
                        except Exception:
                            pass
                else:
                    raw = await asyncio.to_thread(self._capturer.grab_jpeg)
                    if raw:
                        try:
                            img = Image.open(io.BytesIO(raw)).convert("RGB")
                            self._last_frame = VideoFrame.from_image(img)
                        except Exception:
                            pass
            frame = self._last_frame
            if frame is None:
                frame = VideoFrame(width=640, height=360, format="rgb24")
            frame.pts = pts
            frame.time_base = time_base
            return frame


class WebRtcSessionManager:
    """Manages active `aiortc` peer connections on a dedicated asyncio background thread."""

    def __init__(self, capturer: Any, backend: Any):
        self._capturer = capturer
        self._backend = backend
        self._pcs: set[Any] = set()
        self._tasks: set[asyncio.Task[Any]] = set()
        self._loop: asyncio.AbstractEventLoop | None = None
        self._thread: threading.Thread | None = None

    def _ensure_loop(self) -> asyncio.AbstractEventLoop:
        if self._loop is not None and self._loop.is_running():
            return self._loop
        loop = asyncio.new_event_loop()
        ready = threading.Event()

        def runner():
            asyncio.set_event_loop(loop)
            ready.set()
            loop.run_forever()

        t = threading.Thread(target=runner, name="CasterWebRtcLoop", daemon=True)
        t.start()
        ready.wait(timeout=2.0)
        self._loop = loop
        self._thread = t
        return loop

    def handle_offer_sync(self, sdp: str, sdp_type: str = "offer", timeout: float = 10.0) -> dict[str, str]:
        if not WEBRTC_AVAILABLE:
            raise RuntimeError("WebRTC dependencies missing (install aiortc and av)")
        loop = self._ensure_loop()
        fut = asyncio.run_coroutine_threadsafe(self._handle_offer(sdp, sdp_type), loop)
        return fut.result(timeout=timeout)

    async def _handle_offer(self, sdp: str, sdp_type: str) -> dict[str, str]:
        pc = RTCPeerConnection()
        self._pcs.add(pc)

        @pc.on("connectionstatechange")
        async def _on_state():
            if pc.connectionState in ("failed", "closed", "disconnected"):
                await pc.close()
                self._pcs.discard(pc)

        @pc.on("datachannel")
        def _on_dc(channel):
            @channel.on("message")
            def _on_msg(message):
                if isinstance(message, str):
                    self._dispatch_control(message)

        @pc.on("track")
        def _on_track(track):
            # Incoming Opus audio track (phone mic -> PC); resample to PCM s16 and play out.
            if track.kind == "audio":

                async def _play_audio():
                    sink = self._open_audio_sink()
                    resampler = None
                    try:
                        from av import AudioResampler

                        resampler = AudioResampler(format="s16", layout="mono", rate=48000)
                    except Exception:
                        resampler = None
                    try:
                        while True:
                            try:
                                frame = await track.recv()
                            except Exception:
                                break
                            if sink is None or resampler is None:
                                continue
                            try:
                                out_frames = resampler.resample(frame)
                                if not isinstance(out_frames, list):
                                    out_frames = [out_frames]
                                for out_f in out_frames:
                                    pcm = out_f.to_ndarray().tobytes()
                                    if pcm:
                                        await asyncio.to_thread(sink.write, pcm)
                            except Exception:
                                pass
                    finally:
                        if sink is not None:
                            try:
                                sink.close()
                            except Exception:
                                pass

                task = asyncio.create_task(_play_audio())
                self._tasks.add(task)
                task.add_done_callback(self._tasks.discard)

        pc.addTrack(ScreenVideoTrack(self._capturer))
        await pc.setRemoteDescription(RTCSessionDescription(sdp=sdp, type=sdp_type))
        answer = await pc.createAnswer()
        await pc.setLocalDescription(answer)
        return {
            "sdp": pc.localDescription.sdp,
            "type": pc.localDescription.type,
        }

    def _open_audio_sink(self) -> Any | None:
        """Opens a 48 kHz mono s16 PCM playback sink (sounddevice, paplay, or aplay)."""
        try:
            import sounddevice as sd  # type: ignore[import-not-found]

            stream = sd.RawOutputStream(samplerate=48000, channels=1, dtype="int16")
            stream.start()

            class _SdSink:
                def write(self, data: bytes):
                    stream.write(data)

                def close(self):
                    stream.stop()
                    stream.close()

            return _SdSink()
        except Exception:
            pass

        for cmd in (
            ("paplay", ["--raw", "--rate=48000", "--channels=1", "--format=s16le"]),
            ("aplay", ["-f", "S16_LE", "-r", "48000", "-c", "1", "-q"]),
        ):
            if not shutil.which(cmd[0]):
                continue
            try:
                proc = subprocess.Popen(
                    [cmd[0], *cmd[1]],
                    stdin=subprocess.PIPE,
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                )

                class _ProcSink:
                    def __init__(self, p):
                        self._p = p

                    def write(self, data: bytes):
                        if self._p.stdin is not None:
                            self._p.stdin.write(data)
                            self._p.stdin.flush()

                    def close(self):
                        try:
                            if self._p.stdin is not None:
                                self._p.stdin.close()
                        except Exception:
                            pass
                        try:
                            self._p.terminate()
                        except Exception:
                            pass

                return _ProcSink(proc)
            except Exception:
                pass
        return None

    def _dispatch_control(self, raw: str) -> bool:
        try:
            msg = json.loads(raw)
        except Exception:
            return False
        if not isinstance(msg, dict):
            return False
        t = msg.get("type")
        try:
            if t == "move":
                self._backend.move(int(msg.get("dx", 0)), int(msg.get("dy", 0)))
            elif t == "click":
                self._backend.click(int(msg.get("button", 1)))
            elif t == "down":
                self._backend.mouse_down(int(msg.get("button", 1)))
            elif t == "up":
                self._backend.mouse_up(int(msg.get("button", 1)))
            elif t == "wheel":
                self._backend.scroll(int(msg.get("delta", 0)))
            elif t == "hwheel":
                self._backend.scroll_h(int(msg.get("delta", 0)))
            elif t == "key":
                self._backend.key(int(msg.get("mods", 0)), int(msg.get("usage", 0)))
            elif t == "media_key":
                self._backend.media_key(int(msg.get("usage", 0)))
            elif t == "text":
                text = msg.get("text")
                if isinstance(text, str) and text:
                    self._backend.type_text(text)
                else:
                    return False
            elif t == "system":
                action = msg.get("action")
                if isinstance(action, str) and action:
                    self._backend.system_action(action)
                else:
                    return False
            else:
                return False
            return True
        except Exception:
            return False

    def close(self):
        loop = self._loop
        if loop is None or not loop.is_running():
            return

        async def _shutdown():
            for t in list(self._tasks):
                t.cancel()
            if self._tasks:
                await asyncio.gather(*list(self._tasks), return_exceptions=True)
                self._tasks.clear()
            coros = [pc.close() for pc in list(self._pcs)]
            self._pcs.clear()
            if coros:
                await asyncio.gather(*coros, return_exceptions=True)

        try:
            asyncio.run_coroutine_threadsafe(_shutdown(), loop).result(timeout=3.0)
        except Exception:
            pass
        loop.call_soon_threadsafe(loop.stop)
        self._loop = None
