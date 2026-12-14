"""Pure-Python generator for Caster's 128x128 PNG and 64x64 ICO icons (no external deps)."""

import math
import struct
import zlib
from pathlib import Path


def _lerp_color(c1: tuple[int, int, int], c2: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    t = max(0.0, min(1.0, t))
    return (
        int(c1[0] + (c2[0] - c1[0]) * t),
        int(c1[1] + (c2[1] - c1[1]) * t),
        int(c1[2] + (c2[2] - c1[2]) * t),
    )


def _point_in_triangle(px: float, py: float, ax: float, ay: float, bx: float, by: float, cx: float, cy: float) -> bool:
    def sign(p1x, p1y, p2x, p2y, p3x, p3y):
        return (p1x - p3x) * (p2y - p3y) - (p2x - p3x) * (p1y - p3y)

    d1 = sign(px, py, ax, ay, bx, by)
    d2 = sign(px, py, bx, by, cx, cy)
    d3 = sign(px, py, cx, cy, ax, ay)
    has_neg = (d1 < 0) or (d2 < 0) or (d3 < 0)
    has_pos = (d1 > 0) or (d2 > 0) or (d3 > 0)
    return not (has_neg and has_pos)


def render_caster_rgba(size: int) -> bytes:
    """Renders Caster's rounded gradient tile + play glyph + broadcast arcs."""
    c_start = (0x4F, 0x46, 0xE5)
    c_mid = (0x3B, 0x82, 0xF6)
    c_end = (0x0E, 0xA5, 0xE9)

    margin = size * 0.04
    radius = size * 0.22
    left = margin
    top = margin
    right = size - margin
    bottom = size - margin

    # Play triangle in normalized 0..108 coords
    scale = size / 108.0
    tx1, ty1 = 30.0 * scale, 35.0 * scale
    tx2, ty2 = 30.0 * scale, 73.0 * scale
    tx3, ty3 = 61.0 * scale, 54.0 * scale

    arc_cx, arc_cy = 53.0 * scale, 54.0 * scale
    r1_min, r1_max = 13.0 * scale, 18.5 * scale
    r2_min, r2_max = 22.5 * scale, 28.0 * scale

    out = bytearray(size * size * 4)
    for y in range(size):
        for x in range(size):
            px, py = x + 0.5, y + 0.5
            # Rounded rect signed distance
            cx = min(max(px, left + radius), right - radius)
            cy = min(max(py, top + radius), bottom - radius)
            dist = math.hypot(px - cx, py - cy) - radius
            if dist > 0.75:
                continue
            alpha = int(255 * max(0.0, min(1.0, 0.75 - dist)))

            t = (px + py) / (2.0 * size)
            if t < 0.55:
                r, g, b = _lerp_color(c_start, c_mid, t / 0.55)
            else:
                r, g, b = _lerp_color(c_mid, c_end, (t - 0.55) / 0.45)

            # White play triangle
            if _point_in_triangle(px, py, tx1, ty1, tx2, ty2, tx3, ty3):
                r, g, b = 255, 255, 255
            else:
                # Broadcast arcs to the right
                dx, dy = px - arc_cx, py - arc_cy
                ang = abs(math.atan2(dy, dx))
                rad = math.hypot(dx, dy)
                if ang <= 0.72:
                    if r1_min <= rad <= r1_max:
                        r, g, b = 255, 255, 255
                    elif r2_min <= rad <= r2_max:
                        # 75% white blend
                        r = int(r * 0.25 + 255 * 0.75)
                        g = int(g * 0.25 + 255 * 0.75)
                        b = int(b * 0.25 + 255 * 0.75)

            idx = (y * size + x) * 4
            out[idx] = r
            out[idx + 1] = g
            out[idx + 2] = b
            out[idx + 3] = alpha
    return bytes(out)


def _png_chunk(tag: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def write_png(path: Path, size: int):
    rgba = render_caster_rgba(size)
    raw_rows = bytearray()
    stride = size * 4
    for y in range(size):
        raw_rows.append(0)  # filter type 0
        raw_rows.extend(rgba[y * stride : (y + 1) * stride])
    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    png = (
        b"\x89PNG\r\n\x1a\n"
        + _png_chunk(b"IHDR", ihdr)
        + _png_chunk(b"IDAT", zlib.compress(bytes(raw_rows), 9))
        + _png_chunk(b"IEND", b"")
    )
    path.write_bytes(png)


def write_ico(path: Path, size: int = 64):
    """Writes a PNG-compressed Vista+ .ico file (supported by Windows Explorer, taskbar, and PyInstaller)."""
    rgba = render_caster_rgba(size)
    raw_rows = bytearray()
    stride = size * 4
    for y in range(size):
        raw_rows.append(0)
        raw_rows.extend(rgba[y * stride : (y + 1) * stride])
    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    png_data = (
        b"\x89PNG\r\n\x1a\n"
        + _png_chunk(b"IHDR", ihdr)
        + _png_chunk(b"IDAT", zlib.compress(bytes(raw_rows), 9))
        + _png_chunk(b"IEND", b"")
    )
    header = struct.pack("<HHH", 0, 1, 1)
    w_byte = 0 if size >= 256 else size
    entry = struct.pack("<BBBBHHII", w_byte, w_byte, 0, 0, 1, 32, len(png_data), 6 + 16)
    path.write_bytes(header + entry + png_data)


if __name__ == "__main__":
    here = Path(__file__).resolve().parent
    write_png(here / "caster.png", 128)
    write_ico(here / "caster.ico", 64)
    print("Generated caster.png and caster.ico")
