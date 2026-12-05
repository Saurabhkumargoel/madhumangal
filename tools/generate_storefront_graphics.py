#!/usr/bin/env python3
"""Generate Fastlane storefront PNG assets (icon.png & featureGraphic.png).

Pure Python 3 stdlib only (no Pillow required). Renders anti-aliased SDF
vector shapes in dark-OLED and indigo launcher colors.
"""

from __future__ import annotations

import math
import struct
import zlib
from pathlib import Path


def _clamp(v: float, lo: float = 0.0, hi: float = 1.0) -> float:
    return lo if v < lo else (hi if v > hi else v)


def _smoothstep(edge0: float, edge1: float, x: float) -> float:
    t = _clamp((x - edge0) / (edge1 - edge0))
    return t * t * (3.0 - 2.0 * t)


def _blend(dst: tuple[float, float, float], src: tuple[float, float, float], alpha: float) -> tuple[float, float, float]:
    a = _clamp(alpha)
    inv = 1.0 - a
    return (
        dst[0] * inv + src[0] * a,
        dst[1] * inv + src[1] * a,
        dst[2] * inv + src[2] * a,
    )


def _sd_rounded_rect(px: float, py: float, cx: float, cy: float, hw: float, hh: float, r: float) -> float:
    qx = abs(px - cx) - (hw - r)
    qy = abs(py - cy) - (hh - r)
    dx = max(qx, 0.0)
    dy = max(qy, 0.0)
    return math.hypot(dx, dy) + min(max(qx, qy), 0.0) - r


def _sd_capsule(px: float, py: float, ax: float, ay: float, bx: float, by: float, r: float) -> float:
    pax, pay = px - ax, py - ay
    bax, bay = bx - ax, by - ay
    denom = bax * bax + bay * bay
    h = _clamp((pax * bax + pay * bay) / denom) if denom > 0.0 else 0.0
    return math.hypot(pax - bax * h, pay - bay * h) - r


def _sd_arc_u(px: float, py: float, cx: float, cy: float, radius: float, half_stroke: float) -> float:
    # Lower semicircle arc centered at (cx, cy) for the microphone cradle
    dx = px - cx
    dy = py - cy
    if dy >= 0.0:
        d = abs(math.hypot(dx, dy) - radius) - half_stroke
    else:
        d_left = math.hypot(dx + radius, dy) - half_stroke
        d_right = math.hypot(dx - radius, dy) - half_stroke
        d = min(d_left, d_right)
    return d


def _mic_sdf(px: float, py: float, cx: float, cy: float, scale: float) -> float:
    # Scaled from ic_launcher_foreground.xml (viewport 108x108, center at 54,54)
    def sx(v: float) -> float:
        return cx + (v - 54.0) * scale

    def sy(v: float) -> float:
        return cy + (v - 54.0) * scale

    # Capsule body: x=54, y=40..60, r=10
    d_body = _sd_capsule(px, py, sx(54.0), sy(40.0), sx(54.0), sy(60.0), 10.0 * scale)
    # Cradle arc: center=(54,54), radius=19.5, stroke=5 -> half_stroke=2.5
    d_arc = _sd_arc_u(px, py, sx(54.0), sy(54.0), 19.5 * scale, 2.5 * scale)
    # Stem: x=54, y=73.5..82, half_w=4
    d_stem = _sd_rounded_rect(px, py, sx(54.0), sy(77.5), 4.0 * scale, 4.5 * scale, 1.5 * scale)
    # Base foot: x=54, y=82, half_w=10, half_h=2.5
    d_base = _sd_rounded_rect(px, py, sx(54.0), sy(82.0), 10.0 * scale, 2.5 * scale, 2.5 * scale)
    return min(d_body, d_arc, d_stem, d_base)


def _encode_png(width: int, height: int, rgb_bytes: bytearray) -> bytes:
    stride = width * 3
    raw = bytearray((stride + 1) * height)
    for y in range(height):
        row_start = y * (stride + 1)
        raw[row_start] = 0  # Filter type 0 (None)
        src_start = y * stride
        raw[row_start + 1 : row_start + 1 + stride] = rgb_bytes[src_start : src_start + stride]

    compressed = zlib.compress(bytes(raw), level=6)

    def chunk(tag: bytes, data: bytes) -> bytes:
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return b"".join([
        b"\x89PNG\r\n\x1a\n",
        chunk(b"IHDR", ihdr),
        chunk(b"IDAT", compressed),
        chunk(b"IEND", b""),
    ])


def render_icon(size: int = 512) -> bytes:
    buf = bytearray(size * size * 3)
    cx = cy = size * 0.5
    scale = size / 108.0 * 1.18
    c_top = (15.0 / 255.0, 23.0 / 255.0, 42.0 / 255.0)       # #0F172A
    c_indigo = (61.0 / 255.0, 90.0 / 255.0, 254.0 / 255.0)   # #3D5AFE
    c_sky = (56.0 / 255.0, 189.0 / 255.0, 248.0 / 255.0)     # #38BDF8
    c_purple = (168.0 / 255.0, 85.0 / 255.0, 247.0 / 255.0)  # #A855F7
    c_white = (1.0, 1.0, 1.0)

    idx = 0
    for y in range(size):
        ny = y / (size - 1)
        for x in range(size):
            nx = x / (size - 1)
            diag = _clamp(0.45 * nx + 0.55 * ny)
            col = _blend(c_top, c_indigo, 0.55 + 0.45 * diag)

            dist = math.hypot(x - cx, y - cy)
            # Soft radial aura
            aura = math.exp(-((dist / (size * 0.42)) ** 2))
            col = _blend(col, c_sky, 0.18 * aura)

            # Concentric acoustic pulse rings
            for r_frac, ring_col, alpha in (
                (0.32, c_sky, 0.30),
                (0.40, c_purple, 0.22),
            ):
                ring_d = abs(dist - size * r_frac) - 2.2
                ring_a = (1.0 - _smoothstep(-1.2, 1.2, ring_d)) * alpha
                col = _blend(col, ring_col, ring_a)

            # Subtle inner dark slate disc behind mic for crisp contrast
            disc_d = dist - size * 0.27
            disc_a = (1.0 - _smoothstep(-1.5, 1.5, disc_d)) * 0.22
            col = _blend(col, (7.0 / 255.0, 9.0 / 255.0, 14.0 / 255.0), disc_a)

            # Crisp anti-aliased microphone silhouette
            mic_d = _mic_sdf(x + 0.5, y + 0.5, cx, cy, scale)
            mic_a = 1.0 - _smoothstep(-1.0, 1.0, mic_d)
            col = _blend(col, c_white, mic_a)

            buf[idx] = int(_clamp(col[0]) * 255.0 + 0.5)
            buf[idx + 1] = int(_clamp(col[1]) * 255.0 + 0.5)
            buf[idx + 2] = int(_clamp(col[2]) * 255.0 + 0.5)
            idx += 3

    return _encode_png(size, size, buf)


def render_feature_graphic(width: int = 1024, height: int = 500) -> bytes:
    buf = bytearray(width * height * 3)
    c_oled = (7.0 / 255.0, 9.0 / 255.0, 14.0 / 255.0)        # #07090E
    c_slate = (15.0 / 255.0, 20.0 / 255.0, 28.0 / 255.0)     # #0F141C
    c_surface = (21.0 / 255.0, 29.0 / 255.0, 42.0 / 255.0)   # #151D2A
    c_border = (34.0 / 255.0, 47.0 / 255.0, 62.0 / 255.0)    # #222F3E
    c_indigo = (61.0 / 255.0, 90.0 / 255.0, 254.0 / 255.0)   # #3D5AFE
    c_sky = (56.0 / 255.0, 189.0 / 255.0, 248.0 / 255.0)     # #38BDF8
    c_purple = (168.0 / 255.0, 85.0 / 255.0, 247.0 / 255.0)  # #A855F7
    c_white = (248.0 / 255.0, 250.0 / 255.0, 252.0 / 255.0)

    cx, cy = width * 0.5, height * 0.5
    # Symmetric equalizer bar heights on left and right of central emblem
    bar_heights = [26, 48, 86, 56, 112, 74, 42, 64, 30]
    bar_half_w = 6.5
    bar_spacing = 24.0

    idx = 0
    for y in range(height):
        ny = y / (height - 1)
        for x in range(width):
            nx = x / (width - 1)
            # Curated dark OLED gradient
            col = _blend(c_oled, c_slate, 0.35 + 0.65 * (1.0 - abs(ny - 0.5) * 1.4))

            # Subtle radial glow behind center emblem
            dist_center = math.hypot((x - cx) * 0.85, y - cy)
            glow_sky = math.exp(-((dist_center / 260.0) ** 2))
            col = _blend(col, c_indigo, 0.22 * glow_sky)
            glow_purp = math.exp(-((math.hypot(x - (cx + 180), y - (cy - 40)) / 240.0) ** 2))
            col = _blend(col, c_purple, 0.12 * glow_purp)

            # Outer subtle slate frame card
            card_d = _sd_rounded_rect(x + 0.5, y + 0.5, cx, cy, width * 0.5 - 24.0, height * 0.5 - 24.0, 28.0)
            if card_d < 0.0:
                col = _blend(col, c_surface, 0.22)
            border_a = (1.0 - _smoothstep(-1.2, 1.2, abs(card_d) - 1.0)) * 0.85
            col = _blend(col, c_border, border_a)

            # Concentric acoustic wave rings around center
            for r_px, r_col, r_alpha in (
                (148.0, c_sky, 0.26),
                (198.0, c_purple, 0.18),
                (252.0, c_sky, 0.10),
            ):
                ring_d = abs(math.hypot(x - cx, y - cy) - r_px) - 1.3
                ring_a = (1.0 - _smoothstep(-1.0, 1.0, ring_d)) * r_alpha
                col = _blend(col, r_col, ring_a)

            # Symmetric acoustic waveform bars (left & right wings)
            for i, bh in enumerate(bar_heights):
                offset_x = 165.0 + i * bar_spacing
                bar_col = _blend(c_sky, c_purple, i / max(1, len(bar_heights) - 1))
                for side in (-1.0, 1.0):
                    bx = cx + side * offset_x
                    bd = _sd_rounded_rect(x + 0.5, y + 0.5, bx, cy, bar_half_w, bh * 0.5, bar_half_w)
                    ba = (1.0 - _smoothstep(-1.0, 1.0, bd)) * 0.78
                    if ba > 0.001:
                        col = _blend(col, bar_col, ba)

            # Central rounded-square app icon badge (184x184)
            badge_d = _sd_rounded_rect(x + 0.5, y + 0.5, cx, cy, 92.0, 92.0, 42.0)
            if badge_d < 2.0:
                badge_a = 1.0 - _smoothstep(-1.0, 1.0, badge_d)
                grad_t = _clamp(((x - (cx - 92.0)) / 184.0) * 0.5 + ((y - (cy - 92.0)) / 184.0) * 0.5)
                badge_col = _blend(c_indigo, c_sky, 0.35 * grad_t)
                col = _blend(col, badge_col, badge_a)
            badge_rim_a = (1.0 - _smoothstep(-1.0, 1.0, abs(badge_d) - 1.0)) * 0.55
            col = _blend(col, c_sky, badge_rim_a)

            # White microphone emblem inside badge
            mic_d = _mic_sdf(x + 0.5, y + 0.5, cx, cy, 1.88)
            mic_a = 1.0 - _smoothstep(-1.0, 1.0, mic_d)
            col = _blend(col, c_white, mic_a)

            buf[idx] = int(_clamp(col[0]) * 255.0 + 0.5)
            buf[idx + 1] = int(_clamp(col[1]) * 255.0 + 0.5)
            buf[idx + 2] = int(_clamp(col[2]) * 255.0 + 0.5)
            idx += 3

    return _encode_png(width, height, buf)


def main() -> int:
    images_dir = Path(__file__).resolve().parent.parent / "fastlane" / "metadata" / "android" / "en-US" / "images"
    images_dir.mkdir(parents=True, exist_ok=True)
    (images_dir / "icon.png").write_bytes(render_icon(512))
    (images_dir / "featureGraphic.png").write_bytes(render_feature_graphic(1024, 500))
    print(f"Generated icon.png and featureGraphic.png in {images_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
