"""Optional system tray icon and cross-platform launch-at-login helper for Caster PC Remote."""

from __future__ import annotations

import os
import sys
from pathlib import Path


APP_NAME = "Caster PC Remote"


def autostart_path() -> Path:
    if sys.platform.startswith("linux"):
        return Path.home() / ".config" / "autostart" / "caster-pc-remote.desktop"
    if sys.platform == "darwin":
        return Path.home() / "Library" / "LaunchAgents" / "mano.algo.caster.pcremote.plist"
    return Path(os.environ.get("APPDATA", "")) / "Microsoft" / "Windows" / "Start Menu" / "Programs" / "Startup" / "CasterPcRemote.cmd"


def is_autostart_enabled() -> bool:
    return autostart_path().exists()


def set_autostart(enabled: bool, exec_cmd: str | None = None) -> bool:
    """Enable or disable launch-at-login for the current user."""
    path = autostart_path()
    if not enabled:
        try:
            if path.exists():
                path.unlink()
            return True
        except Exception:
            return False

    cmd = exec_cmd or f'"{sys.executable}" -m caster_pc_remote'
    try:
        path.parent.mkdir(parents=True, exist_ok=True)
        if sys.platform.startswith("linux"):
            path.write_text(
                "[Desktop Entry]\n"
                "Type=Application\n"
                f"Name={APP_NAME}\n"
                f"Exec={cmd}\n"
                "Terminal=false\n"
                "X-GNOME-Autostart-enabled=true\n",
                encoding="utf-8",
            )
        elif sys.platform == "darwin":
            parts = cmd.split()
            prog_args = "\n".join(f"    <string>{p}</string>" for p in parts)
            path.write_text(
                '<?xml version="1.0" encoding="UTF-8"?>\n'
                '<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" '
                '"http://www.apple.com/DTDs/PropertyList-1.0.dtd">\n'
                '<plist version="1.0"><dict>\n'
                '  <key>Label</key><string>mano.algo.caster.pcremote</string>\n'
                '  <key>ProgramArguments</key><array>\n'
                f"{prog_args}\n"
                '  </array>\n'
                '  <key>RunAtLoad</key><true/>\n'
                '</dict></plist>\n',
                encoding="utf-8",
            )
        else:
            path.write_text(f"@echo off\nstart \"\" {cmd}\n", encoding="utf-8")
        return True
    except Exception:
        return False


def start_tray_icon(on_show, on_quit, icon_path: str | Path | None = None):
    """Starts an optional pystray system tray icon in a background thread.

    Returns the tray Icon object if pystray & Pillow are available, else None.
    """
    try:
        import pystray  # type: ignore
        from PIL import Image

        if icon_path and Path(icon_path).exists():
            img = Image.open(icon_path)
        else:
            img = Image.new("RGBA", (64, 64), (79, 70, 229, 255))

        menu = pystray.Menu(
            pystray.MenuItem("Open Caster PC Remote", lambda _i, _it: on_show()),
            pystray.MenuItem("Quit", lambda _i, _it: on_quit()),
        )
        icon = pystray.Icon("caster_pc_remote", img, APP_NAME, menu)
        icon.run_detached()
        return icon
    except Exception:
        return None
