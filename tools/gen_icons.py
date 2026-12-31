#!/usr/bin/env python3
"""P7 正式成就徽章生成器（零第三方依赖）：纯 Python 光栅化 + zlib PNG 写出。

输出 6 张 96x96 RGBA PNG 到 app/src/main/assets/ui/icon/，替换 P1 的 1x1 透明占位图。
每枚徽章由外环、内盘与中心图形组成，3x 超采样抗锯齿。
"""
from __future__ import annotations

import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/ui/icon"
SIZE = 96
SS = 3


def parse_color(value: str) -> tuple[int, int, int, int]:
    raw = value.lstrip("#")
    if len(raw) == 6:
        raw += "FF"
    return int(raw[0:2], 16), int(raw[2:4], 16), int(raw[4:6], 16), int(raw[6:8], 16)


class Canvas:
    def __init__(self) -> None:
        self.n = SIZE * SS
        self.buf = bytearray(self.n * self.n * 4)

    def fill(self, inside, color: str) -> None:
        sr, sg, sb, sa = parse_color(color)
        a_src = sa / 255.0
        n = self.n
        buf = self.buf
        for iy in range(n):
            y = (iy + 0.5) / SS
            row = iy * n * 4
            for ix in range(n):
                x = (ix + 0.5) / SS
                if not inside(x, y):
                    continue
                off = row + ix * 4
                da = buf[off + 3] / 255.0
                out_a = a_src + da * (1 - a_src)
                if out_a <= 0:
                    continue
                for k, s in enumerate((sr, sg, sb)):
                    dst = buf[off + k] / 255.0
                    buf[off + k] = int(round(((s / 255.0) * a_src + dst * da * (1 - a_src)) / out_a * 255.0))
                buf[off + 3] = int(round(out_a * 255.0))

    def downsample(self) -> bytes:
        out = bytearray(SIZE * SIZE * 4)
        n = self.n
        buf = self.buf
        area = SS * SS
        for y in range(SIZE):
            for x in range(SIZE):
                r = g = b = a = 0
                for dy in range(SS):
                    base = ((y * SS + dy) * n + x * SS) * 4
                    for dx in range(SS):
                        off = base + dx * 4
                        r += buf[off]
                        g += buf[off + 1]
                        b += buf[off + 2]
                        a += buf[off + 3]
                o = (y * SIZE + x) * 4
                out[o] = r // area
                out[o + 1] = g // area
                out[o + 2] = b // area
                out[o + 3] = a // area
        return bytes(out)


def circle(cx: float, cy: float, r: float):
    return lambda x, y: (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def ring(cx: float, cy: float, r: float, thick: float):
    inner = (r - thick / 2) ** 2
    outer = (r + thick / 2) ** 2
    return lambda x, y: inner <= (x - cx) ** 2 + (y - cy) ** 2 <= outer


def round_seg(x1: float, y1: float, x2: float, y2: float, thick: float):
    def inside(x: float, y: float) -> bool:
        dx, dy = x2 - x1, y2 - y1
        length_sq = dx * dx + dy * dy
        t = 0.0 if length_sq == 0 else max(0.0, min(1.0, ((x - x1) * dx + (y - y1) * dy) / length_sq))
        px, py = x1 + t * dx, y1 + t * dy
        return (x - px) ** 2 + (y - py) ** 2 <= (thick / 2) ** 2

    return inside


def round_rect(x0: float, y0: float, x1: float, y1: float, r: float):
    def inside(x: float, y: float) -> bool:
        if x < x0 or x > x1 or y < y0 or y > y1:
            return False
        cx = min(max(x, x0 + r), x1 - r)
        cy = min(max(y, y0 + r), y1 - r)
        return (x - cx) ** 2 + (y - cy) ** 2 <= r * r

    return inside


def polygon(points: list[tuple[float, float]]):
    def inside(x: float, y: float) -> bool:
        odd = False
        j = len(points) - 1
        for i in range(len(points)):
            xi, yi = points[i]
            xj, yj = points[j]
            if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
                odd = not odd
            j = i
        return odd

    return inside


def star(cx: float, cy: float, points: int, outer: float, inner: float, rotation: float = -math.pi / 2):
    verts = []
    for i in range(points * 2):
        r = outer if i % 2 == 0 else inner
        ang = rotation + i * math.pi / points
        verts.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
    return polygon(verts)


def badge(canvas: Canvas, rim: str, disc: str) -> None:
    canvas.fill(circle(48, 48, 45), rim)
    canvas.fill(circle(48, 48, 45), disc)
    canvas.fill(ring(48, 48, 45, 5), rim)
    canvas.fill(circle(48, 48, 38), disc)


def icon_first(c: Canvas) -> None:
    badge(c, "#E39A3B", "#FFF4DC")
    c.fill(ring(48, 48, 26, 8), "#C85A32")
    c.fill(ring(48, 48, 15, 6), "#E39A3B")
    c.fill(circle(48, 48, 6), "#B8532A")


def icon_zero(c: Canvas) -> None:
    badge(c, "#2E8B6E", "#E8F8F1")
    c.fill(round_seg(28, 50, 42, 64, 9), "#1F7A5C")
    c.fill(round_seg(42, 64, 69, 34, 9), "#1F7A5C")
    c.fill(circle(48, 48, 3), "#2E8B6E")


def icon_hell(c: Canvas) -> None:
    badge(c, "#B23A1E", "#FFE9D6")
    c.fill(star(48, 48, 8, 30, 13), "#D9481F")
    c.fill(star(48, 48, 8, 17, 7.5, rotation=-math.pi / 2 + math.pi / 8), "#F2A33A")
    c.fill(circle(48, 48, 4.5), "#B23A1E")


def icon_streak(c: Canvas) -> None:
    badge(c, "#8A5A2B", "#FBEFD9")
    for i in range(7):
        ang = -math.pi / 2 + i * 2 * math.pi / 7
        c.fill(circle(48 + 23 * math.cos(ang), 48 + 23 * math.sin(ang), 6.2), "#C77B2E")
    c.fill(star(48, 48, 5, 13, 5.6), "#B8532A")


def icon_g9(c: Canvas) -> None:
    badge(c, "#3F4C9A", "#E9EDFF")
    c.fill(round_rect(27, 34, 69, 43, 3.5), "#3F4C9A")
    c.fill(round_rect(30, 46, 66, 55, 3.5), "#5A6BC9")
    c.fill(round_rect(33, 58, 63, 67, 3.5), "#7C8BE0")
    c.fill(star(48, 25, 5, 8.5, 3.8), "#E39A3B")


def icon_ai(c: Canvas) -> None:
    badge(c, "#6A3FA0", "#F2E8FF")
    for ang_deg in (0, 90, 180, 270):
        ang = math.radians(ang_deg)
        c.fill(round_seg(48, 48, 48 + 24 * math.cos(ang), 48 + 24 * math.sin(ang), 4.5), "#6A3FA0")
    for ang_deg in (0, 90, 180, 270):
        ang = math.radians(ang_deg)
        c.fill(circle(48 + 24 * math.cos(ang), 48 + 24 * math.sin(ang), 7.5), "#9A6BD0")
    c.fill(circle(48, 48, 11), "#6A3FA0")
    c.fill(circle(48, 48, 4.5), "#F2E8FF")


ICONS = {
    "ach_first.png": icon_first,
    "ach_zero.png": icon_zero,
    "ach_hell.png": icon_hell,
    "ach_streak7.png": icon_streak,
    "ach_g9.png": icon_g9,
    "ach_ai.png": icon_ai,
}


def write_png(path: Path, width: int, height: int, rgba: bytes) -> None:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    stride = width * 4
    for y in range(height):
        raw.append(0)
        raw.extend(rgba[y * stride:(y + 1) * stride])
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    for name, painter in ICONS.items():
        canvas = Canvas()
        painter(canvas)
        target = OUT / name
        write_png(target, SIZE, SIZE, canvas.downsample())
        print(f"icon {name}: {target.stat().st_size} bytes")


if __name__ == "__main__":
    main()
