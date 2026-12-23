import json
import sys
import unittest
from pathlib import Path

SRC = Path(__file__).resolve().parents[1] / "src"
if str(SRC) not in sys.path:
    sys.path.insert(0, str(SRC))

from caster_pc_remote.webrtc_server import WebRtcSessionManager


class _FakeBackend:
    def __init__(self):
        self.calls = []

    def move(self, dx, dy):
        self.calls.append(("move", dx, dy))

    def click(self, btn):
        self.calls.append(("click", btn))

    def mouse_down(self, btn):
        self.calls.append(("mouse_down", btn))

    def mouse_up(self, btn):
        self.calls.append(("mouse_up", btn))

    def scroll(self, wheel):
        self.calls.append(("scroll", wheel))

    def scroll_h(self, wheel):
        self.calls.append(("scroll_h", wheel))

    def key(self, mods, usage):
        self.calls.append(("key", mods, usage))

    def media_key(self, usage):
        self.calls.append(("media_key", usage))

    def type_text(self, text):
        self.calls.append(("type_text", text))

    def system_action(self, action):
        self.calls.append(("system_action", action))


class WebRtcDispatchControlTest(unittest.TestCase):
    def setUp(self):
        self.backend = _FakeBackend()
        self.mgr = WebRtcSessionManager(capturer=None, backend=self.backend)

    def test_mouse_and_scroll_events(self):
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "move", "dx": 10, "dy": -5})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "click", "button": 2})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "down", "button": 1})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "up", "button": 1})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "wheel", "delta": -3})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "hwheel", "delta": 2})))
        self.assertEqual(
            self.backend.calls,
            [
                ("move", 10, -5),
                ("click", 2),
                ("mouse_down", 1),
                ("mouse_up", 1),
                ("scroll", -3),
                ("scroll_h", 2),
            ],
        )

    def test_keyboard_media_text_and_system_events(self):
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "key", "mods": 1, "usage": 4})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "media_key", "usage": 0xCD})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "text", "text": "hello"})))
        self.assertTrue(self.mgr._dispatch_control(json.dumps({"type": "system", "action": "lock"})))
        self.assertEqual(
            self.backend.calls,
            [
                ("key", 1, 4),
                ("media_key", 0xCD),
                ("type_text", "hello"),
                ("system_action", "lock"),
            ],
        )

    def test_invalid_payloads_rejected(self):
        self.assertFalse(self.mgr._dispatch_control("not json"))
        self.assertFalse(self.mgr._dispatch_control(json.dumps(["list"])))
        self.assertFalse(self.mgr._dispatch_control(json.dumps({"type": "unknown"})))
        self.assertFalse(self.mgr._dispatch_control(json.dumps({"type": "text", "text": ""})))
        self.assertFalse(self.mgr._dispatch_control(json.dumps({"type": "system", "action": ""})))
        self.assertEqual(self.backend.calls, [])


if __name__ == "__main__":
    unittest.main()
