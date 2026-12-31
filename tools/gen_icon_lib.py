#!/usr/bin/env python3
"""P8 图标库生成器（零第三方依赖）：纯 Python 光栅化 + zlib PNG 写出。

输出 4 组 27 个 96x96 RGBA 图标到 app/src/main/assets/icon_lib/<group>/<name>.png，
并同步写入 icon_lib/index.json（ContentRepository 读取的 group_id/group_name/icons 结构）。
图标同时用于「图标序列」内容包的目标卡与各文字题第三优先级干扰卡。
"""
from __future__ import annotations

import json
import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/icon_lib"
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


def ellipse(cx: float, cy: float, rx: float, ry: float):
    return lambda x, y: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1.0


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
        for i, (xi, yi) in enumerate(points):
            xj, yj = points[j]
            if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
                odd = not odd
            j = i
        return odd

    return inside


def not_(shape):
    return lambda x, y: not shape(x, y)


def union(*shapes):
    return lambda x, y: any(s(x, y) for s in shapes)


def minus(a, b):
    return lambda x, y: a(x, y) and not b(x, y)


def badge(c: Canvas, bg: str) -> None:
    """统一的圆角方形底：保证图标在浅色与深色卡片上都清晰可见。"""
    c.fill(round_rect(5, 5, 91, 91, 22), bg)
    c.fill(round_rect(9, 9, 87, 87, 19), "#FFFFFF")
    c.fill(round_rect(5, 5, 91, 91, 22), bg)


# ---------------------------------------------------------------- life 生命

def icon_seed(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(ellipse(48, 70, 34, 13), "#8A5A2B")
    c.fill(ellipse(48, 52, 17, 23), "#C98B4E")
    c.fill(ellipse(43, 45, 5, 8), "#E9C08A")


def icon_sprout(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(ellipse(48, 74, 30, 11), "#8A5A2B")
    c.fill(round_seg(48, 74, 48, 46, 6), "#3E8B4A")
    c.fill(ellipse(33, 44, 15, 9), "#5BAE5F")
    c.fill(ellipse(63, 44, 15, 9), "#5BAE5F")


def icon_seedling(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(ellipse(48, 80, 28, 9), "#8A5A2B")
    c.fill(round_seg(48, 80, 48, 30, 6), "#3E8B4A")
    c.fill(ellipse(31, 56, 15, 8), "#5BAE5F")
    c.fill(ellipse(65, 56, 15, 8), "#5BAE5F")
    c.fill(ellipse(33, 36, 14, 8), "#7CC57A")
    c.fill(ellipse(63, 36, 14, 8), "#7CC57A")


def icon_flower(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(round_seg(48, 88, 48, 52, 6), "#3E8B4A")
    c.fill(ellipse(32, 70, 14, 7), "#5BAE5F")
    for i in range(5):
        ang = -math.pi / 2 + i * 2 * math.pi / 5
        c.fill(circle(48 + 17 * math.cos(ang), 38 + 17 * math.sin(ang), 12), "#E8707A")
    c.fill(circle(48, 38, 9), "#F5C542")


def icon_fruit(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(round_seg(48, 24, 52, 34, 5), "#7A4A22")
    c.fill(ellipse(61, 26, 11, 6), "#5BAE5F")
    c.fill(circle(38, 56, 22), "#D9534F")
    c.fill(circle(58, 56, 22), "#D9534F")
    c.fill(ellipse(35, 46, 5, 7), "#F29B94")


def icon_egg(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(ellipse(48, 52, 24, 30), "#FFF6E3")
    c.fill(ring(48, 52, 24, 2), "#D9C7A3")
    c.fill(circle(42, 46, 5), "#4A4A4A")
    c.fill(circle(55, 56, 4), "#4A4A4A")


def icon_caterpillar(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    for cx, cy, r in ((26, 66, 11), (38, 58, 12), (52, 54, 12), (65, 50, 11)):
        c.fill(circle(cx, cy, r), "#6DBF5A")
    c.fill(circle(78, 42, 11), "#E39A3B")
    c.fill(circle(82, 39, 2.5), "#3B2F2A")
    c.fill(round_seg(74, 32, 70, 22, 3), "#E39A3B")
    c.fill(round_seg(82, 32, 86, 22, 3), "#E39A3B")


def icon_pupa(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(round_seg(24, 24, 70, 24, 6), "#7A4A22")
    c.fill(round_seg(50, 26, 50, 36, 4), "#7A4A22")
    c.fill(ellipse(50, 56, 14, 22), "#A9743C")
    c.fill(ring(50, 56, 14, 2), "#7A4A22")
    c.fill(round_seg(38, 46, 62, 46, 2), "#7A4A22")
    c.fill(round_seg(39, 58, 61, 58, 2), "#7A4A22")


def icon_butterfly(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(ellipse(33, 40, 18, 15), "#E8707A")
    c.fill(ellipse(63, 40, 18, 15), "#E8707A")
    c.fill(ellipse(36, 64, 13, 11), "#F2A33A")
    c.fill(ellipse(60, 64, 13, 11), "#F2A33A")
    c.fill(round_seg(48, 34, 48, 70, 6), "#4A3A2A")
    c.fill(round_seg(46, 33, 38, 22, 3), "#4A3A2A")
    c.fill(round_seg(50, 33, 58, 22, 3), "#4A3A2A")


# ---------------------------------------------------------------- nature 自然

def icon_sun(c: Canvas) -> None:
    badge(c, "#FFF3D3")
    for i in range(8):
        ang = i * math.pi / 4
        c.fill(round_seg(48 + 25 * math.cos(ang), 48 + 25 * math.sin(ang),
                          48 + 38 * math.cos(ang), 48 + 38 * math.sin(ang), 6), "#F2A33A")
    c.fill(circle(48, 48, 22), "#F5C542")


def icon_cloud(c: Canvas) -> None:
    badge(c, "#E4F2FA")
    c.fill(union(circle(34, 56, 17), circle(50, 46, 21), circle(66, 58, 15),
                 round_rect(20, 56, 78, 72, 8)), "#FFFFFF")
    c.fill(union(circle(34, 56, 17), circle(50, 46, 21), circle(66, 58, 15),
                 round_rect(20, 56, 78, 72, 8)), "#C7DCEC")
    c.fill(union(circle(34, 54, 14), circle(50, 44, 18), circle(66, 56, 12),
                 round_rect(23, 54, 76, 68, 7)), "#FFFFFF")


def icon_rain(c: Canvas) -> None:
    badge(c, "#E4F2FA")
    c.fill(union(circle(34, 42, 15), circle(50, 34, 18), circle(64, 44, 13),
                 round_rect(22, 42, 76, 56, 7)), "#B7D3E8")
    for x, y in ((32, 64), (48, 68), (64, 64)):
        c.fill(ellipse(x, y + 4, 5, 8), "#3E8FD0")
        c.fill(polygon([(x - 5, y + 2), (x, y - 9), (x + 5, y + 2)]), "#3E8FD0")


def icon_river(c: Canvas) -> None:
    badge(c, "#E4F2FA")
    mask = round_rect(9, 9, 87, 87, 19)
    river = polygon([(44, 9), (56, 9), (50, 40), (62, 62), (56, 87), (42, 87), (46, 62), (34, 40)])
    c.fill(lambda x, y: mask(x, y), "#8DC78A")
    c.fill(lambda x, y: river(x, y) and mask(x, y), "#4FA8E0")
    c.fill(round_seg(48, 26, 50, 36, 3), "#BFE0F5")
    c.fill(round_seg(42, 54, 44, 64, 3), "#BFE0F5")


def icon_sea(c: Canvas) -> None:
    badge(c, "#E4F2FA")
    c.fill(round_rect(5, 6, 91, 46, 20), "#BFE3F7")
    c.fill(circle(68, 28, 10), "#F5C542")
    waves = []
    for i in range(0, 41):
        waves.append((16 + i * 1.6, 52 + 5 * math.sin(i * 0.6)))
    for i in range(40, -1, -1):
        waves.append((16 + i * 1.6, 78 + 5 * math.sin(i * 0.6)))
    c.fill(polygon(waves), "#3E8FD0")
    c.fill(polygon([(20, 60), (76, 60), (72, 68), (24, 68)]), "#7EC3EC")


def icon_tree(c: Canvas) -> None:
    badge(c, "#E4F3DC")
    c.fill(round_rect(42, 58, 54, 86, 4), "#8A5A2B")
    c.fill(union(circle(48, 40, 22), circle(31, 52, 15), circle(65, 52, 15),
                 circle(48, 56, 16)), "#4E9E56")
    c.fill(circle(40, 34, 6), "#6DBF5A")


# ---------------------------------------------------------------- space 星空

def icon_moon_new(c: Canvas) -> None:
    badge(c, "#EDE9FA")
    c.fill(circle(48, 48, 28), "#3A3F6E")
    c.fill(ring(48, 48, 28, 3), "#7C7FBF")
    c.fill(circle(40, 40, 3), "#555B95")
    c.fill(circle(56, 54, 4), "#555B95")


def icon_moon_first(c: Canvas) -> None:
    badge(c, "#EDE9FA")
    c.fill(circle(48, 48, 28), "#3A3F6E")
    # 北半球上弦月：右半边亮
    c.fill(ellipse(48, 48, 14, 28), "#FFE8A3")
    c.fill(ring(48, 48, 28, 3), "#7C7FBF")


def icon_moon_full(c: Canvas) -> None:
    badge(c, "#EDE9FA")
    c.fill(circle(48, 48, 28), "#FFE8A3")
    c.fill(ring(48, 48, 28, 3), "#E0B84A")
    c.fill(circle(39, 40, 6), "#F2CF6E")
    c.fill(circle(57, 54, 8), "#F2CF6E")
    c.fill(circle(42, 60, 4), "#F2CF6E")


def icon_moon_last(c: Canvas) -> None:
    badge(c, "#EDE9FA")
    c.fill(circle(48, 48, 28), "#3A3F6E")
    # 北半球下弦月：左半边亮
    c.fill(ellipse(48, 48, 14, 28), "#FFE8A3")
    c.fill(ring(48, 48, 28, 3), "#7C7FBF")


def icon_earth(c: Canvas) -> None:
    badge(c, "#E4F2FA")
    c.fill(circle(48, 48, 28), "#3E8FD0")
    c.fill(ellipse(38, 38, 13, 9), "#5BAE5F")
    c.fill(ellipse(58, 56, 12, 10), "#5BAE5F")
    c.fill(ellipse(56, 32, 7, 5), "#7CC57A")
    c.fill(ring(48, 48, 28, 3), "#2C6FA8")


def icon_rocket(c: Canvas) -> None:
    badge(c, "#EDE9FA")
    c.fill(polygon([(48, 12), (66, 44), (66, 68), (30, 68), (30, 44)]), "#FFFFFF")
    c.fill(polygon([(48, 12), (66, 44), (66, 52), (48, 24), (30, 52), (30, 44)]), "#E8707A")
    c.fill(ring(48, 48, 10, 5), "#3E8FD0")
    c.fill(polygon([(30, 56), (18, 76), (32, 70)]), "#E8707A")
    c.fill(polygon([(66, 56), (78, 76), (64, 70)]), "#E8707A")
    c.fill(polygon([(40, 78), (48, 92), (56, 78)]), "#F5A623")
    c.fill(polygon([(44, 78), (48, 86), (52, 78)]), "#FFE08A")


# ---------------------------------------------------------------- lab 实验

def icon_beaker(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    c.fill(round_rect(28, 22, 68, 80, 8), "#DCEBF5")
    c.fill(round_rect(33, 46, 63, 76, 5), "#5BB6E8")
    c.fill(ring(48, 50, 6, 3), "#BFE0F5")
    c.fill(circle(40, 62, 3), "#BFE0F5")
    c.fill(ring(48, 51, 22, 4), "#7FA8C4")
    c.fill(round_rect(24, 18, 72, 26, 4), "#7FA8C4")


def icon_flask(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    c.fill(polygon([(42, 22), (54, 22), (54, 40), (76, 78), (20, 78), (42, 40)]), "#DCEBF5")
    c.fill(polygon([(34, 58), (62, 58), (74, 76), (22, 76)]), "#E8707A")
    c.fill(polygon([(46, 68), (46, 56), (54, 56), (54, 68)]), "#E8707A")
    c.fill(round_rect(38, 16, 58, 24, 4), "#7FA8C4")


def icon_microscope(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    c.fill(round_rect(22, 74, 74, 84, 5), "#4A5A78")
    c.fill(round_rect(30, 30, 42, 72, 5), "#4A5A78")
    c.fill(polygon([(38, 22), (62, 30), (58, 46), (36, 38)]), "#5B7FA8")
    c.fill(round_rect(52, 12, 62, 34, 3), "#4A5A78")
    c.fill(round_rect(40, 52, 64, 60, 3), "#7FA8C4")
    c.fill(round_rect(48, 60, 54, 74, 2), "#7FA8C4")


def icon_magnet(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    outer = union(round_rect(24, 18, 42, 70, 6), round_rect(54, 18, 72, 70, 6),
                  round_rect(24, 54, 72, 78, 12))
    inner = union(round_rect(34, 18, 47, 60, 2), round_rect(49, 18, 62, 60, 2),
                  round_rect(34, 54, 62, 68, 6))
    c.fill(minus(outer, inner), "#E0483E")
    c.fill(round_rect(24, 18, 42, 32, 4), "#B7C4D6")
    c.fill(round_rect(54, 18, 72, 32, 4), "#B7C4D6")


def icon_battery(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    c.fill(round_rect(16, 32, 76, 68, 8), "#3B4A5A")
    c.fill(round_rect(20, 36, 72, 64, 6), "#F5C542")
    c.fill(round_rect(76, 42, 84, 58, 3), "#3B4A5A")
    c.fill(polygon([(48, 40), (38, 54), (47, 54), (43, 62), (56, 48), (47, 48)]), "#3B4A5A")


def icon_thermometer(c: Canvas) -> None:
    badge(c, "#FDF0DF")
    c.fill(round_rect(40, 12, 56, 68, 8), "#DCEBF5")
    c.fill(round_rect(44, 30, 52, 68, 4), "#E0483E")
    c.fill(circle(48, 72, 14), "#E0483E")
    c.fill(circle(44, 69, 4), "#F29B94")
    c.fill(round_rect(32, 24, 40, 28, 1), "#7FA8C4")
    c.fill(round_rect(32, 38, 40, 42, 1), "#7FA8C4")
    c.fill(round_rect(32, 52, 40, 56, 1), "#7FA8C4")


GROUPS: list[tuple[str, str, list[tuple[str, str, object]]]] = [
    ("life", "生命", [
        ("seed", "种子", icon_seed), ("sprout", "嫩芽", icon_sprout),
        ("seedling", "幼苗", icon_seedling), ("flower", "花朵", icon_flower),
        ("fruit", "果实", icon_fruit), ("egg", "卵", icon_egg),
        ("caterpillar", "毛毛虫", icon_caterpillar), ("pupa", "蛹", icon_pupa),
        ("butterfly", "蝴蝶", icon_butterfly),
    ]),
    ("nature", "自然", [
        ("sun", "太阳", icon_sun), ("cloud", "云", icon_cloud), ("rain", "雨", icon_rain),
        ("river", "河流", icon_river), ("sea", "大海", icon_sea), ("tree", "大树", icon_tree),
    ]),
    ("space", "星空", [
        ("moon_new", "新月", icon_moon_new), ("moon_first", "上弦月", icon_moon_first),
        ("moon_full", "满月", icon_moon_full), ("moon_last", "下弦月", icon_moon_last),
        ("earth", "地球", icon_earth), ("rocket", "火箭", icon_rocket),
    ]),
    ("lab", "实验", [
        ("beaker", "烧杯", icon_beaker), ("flask", "烧瓶", icon_flask),
        ("microscope", "显微镜", icon_microscope), ("magnet", "磁铁", icon_magnet),
        ("battery", "电池", icon_battery), ("thermometer", "温度计", icon_thermometer),
    ]),
]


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
    index = {"version": "1.0.0", "groups": []}
    total = 0
    for group_id, group_name, icons in GROUPS:
        group_dir = OUT / group_id
        group_dir.mkdir(parents=True, exist_ok=True)
        entries = []
        for icon_id, name, painter in icons:
            canvas = Canvas()
            painter(canvas)
            target = group_dir / f"{icon_id}.png"
            write_png(target, SIZE, SIZE, canvas.downsample())
            entries.append({"id": f"{group_id}_{icon_id}", "name": name, "file": f"{group_id}/{icon_id}.png"})
            total += 1
        index["groups"].append({"group_id": group_id, "group_name": group_name, "icons": entries})
        print(f"group {group_id}: {len(entries)} icons")
    (OUT / "index.json").write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"total {total} icons, index -> {OUT / 'index.json'}")


if __name__ == "__main__":
    main()
