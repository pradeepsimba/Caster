"""Lightweight cross-platform PC telemetry snapshot helper for Caster PC Remote.

Uses psutil when installed; falls back cleanly to standard library / /proc on Linux.
"""

from __future__ import annotations

import os
import platform
import shutil
import time


def collect_pc_stats(path: str | None = None) -> dict:
    """Return a JSON-serializable snapshot of CPU, memory, disk, and battery metrics."""
    disk_path = path or (os.environ.get("SystemDrive", "C:\\") if os.name == "nt" else "/")
    total_disk, used_disk, free_disk = _disk_usage(disk_path)
    mem_pct, mem_used_mb, mem_total_mb = _memory_usage()
    cpu_pct = _cpu_percent()
    battery_pct, battery_plugged = _battery_status()

    return {
        "ts": int(time.time()),
        "host": platform.node(),
        "os": platform.system(),
        "cpu_pct": cpu_pct,
        "mem_pct": mem_pct,
        "mem_used_mb": mem_used_mb,
        "mem_total_mb": mem_total_mb,
        "disk_pct": round((used_disk / total_disk) * 100.0, 1) if total_disk > 0 else None,
        "disk_free_gb": round(free_disk / (1024 ** 3), 1) if total_disk > 0 else None,
        "battery_pct": battery_pct,
        "battery_plugged": battery_plugged,
    }


def _disk_usage(path: str) -> tuple[int, int, int]:
    try:
        u = shutil.disk_usage(path)
        return u.total, u.used, u.free
    except Exception:
        return 0, 0, 0


def _memory_usage() -> tuple[float | None, int | None, int | None]:
    try:
        import psutil  # type: ignore

        vm = psutil.virtual_memory()
        return round(vm.percent, 1), int(vm.used // (1024 * 1024)), int(vm.total // (1024 * 1024))
    except Exception:
        pass
    if os.path.exists("/proc/meminfo"):
        try:
            vals: dict[str, int] = {}
            with open("/proc/meminfo", "r", encoding="utf-8") as f:
                for line in f:
                    parts = line.split()
                    if len(parts) >= 2:
                        vals[parts[0].rstrip(":")] = int(parts[1])
            total_kb = vals.get("MemTotal", 0)
            avail_kb = vals.get("MemAvailable", vals.get("MemFree", 0))
            if total_kb > 0:
                used_kb = max(0, total_kb - avail_kb)
                return round((used_kb / total_kb) * 100.0, 1), used_kb // 1024, total_kb // 1024
        except Exception:
            pass
    return None, None, None


def _cpu_percent() -> float | None:
    try:
        import psutil  # type: ignore

        return round(float(psutil.cpu_percent(interval=None)), 1)
    except Exception:
        pass
    try:
        if hasattr(os, "getloadavg"):
            load1 = os.getloadavg()[0]
            cpus = os.cpu_count() or 1
            return round(min(100.0, (load1 / cpus) * 100.0), 1)
    except Exception:
        pass
    return None


def _battery_status() -> tuple[float | None, bool | None]:
    try:
        import psutil  # type: ignore

        b = psutil.sensors_battery()
        if b is not None:
            return round(float(b.percent), 1), bool(b.power_plugged)
    except Exception:
        pass
    return None, None
