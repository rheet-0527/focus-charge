#!/usr/bin/env python3
"""对局帧率采集（P9 性能验收）：零第三方依赖，复用 e2e_mumu 的 MuMu/adb 驱动。

流程：安装 debug 或 release APK → 清数据启动 → 设置页选特效档位 → 选包页进数字关卡 →
reset gfxinfo → 在 PLAYING 中按顺序点击目标卡（不点完，保持对局进行）N 秒 →
dumpsys gfxinfo framestats，解析总帧数 / 实际 FPS / Janky 占比 / 各百分位 / 慢帧计数。

用法：
  python tools/perf_gfxinfo.py --apk debug --level hell --quality high --duration 10
  python tools/perf_gfxinfo.py --apk release --level hard --quality mid --json
"""
from __future__ import annotations

import argparse
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import e2e_mumu as e2e  # noqa: E402

DEBUG_APK = e2e.APK
RELEASE_APK = e2e.ROOT / "app/build/outputs/apk/release/app-release.apk"

QUALITY_LABELS = {"low": "低", "mid": "中", "high": "高"}
# 与 difficulty_config.json 保持一致：数字档位格数与预览时长（release 下没有 FC_BOARD 日志，按格数找数字文本）
LEVEL_CELLS = {"warmup": 12, "easy": 20, "normal": 25, "hard": 36, "expert": 49, "hell": 64}
LEVEL_PREVIEW_SEC = {"warmup": 4, "easy": 4, "normal": 4, "hard": 5, "expert": 5, "hell": 6}
LEVEL_LABELS = {"warmup": "热身", "easy": "简单", "normal": "标准", "hard": "进阶", "expert": "挑战", "hell": "地狱"}


# ---------------------------------------------------------------- framestats 解析

def _percentile(values: list[float], p: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    if len(ordered) == 1:
        return ordered[0]
    k = (len(ordered) - 1) * p / 100.0
    lo = math.floor(k)
    hi = math.ceil(k)
    if lo == hi:
        return ordered[lo]
    return ordered[lo] + (ordered[hi] - ordered[lo]) * (k - lo)


def _search_int(text: str, pattern: str) -> int | None:
    m = re.search(pattern, text)
    return int(m.group(1)) if m else None


def parse_framestats(text: str) -> dict:
    """解析 `dumpsys gfxinfo <pkg> framestats` 输出；无任何帧信息时抛 ValueError。"""
    total = _search_int(text, r"Total frames rendered:\s*(\d+)")
    janky_frames = _search_int(text, r"Janky frames:\s*(\d+)")
    janky_pct = None
    m = re.search(r"Janky frames:\s*\d+\s*\(([\d.]+)%\)", text)
    if m:
        janky_pct = float(m.group(1))

    gfx_pct: dict[str, int | None] = {}
    for name, key in (("50th", "p50"), ("90th", "p90"), ("95th", "p95"), ("99th", "p99")):
        gfx_pct[key] = _search_int(text, rf"{name} percentile:\s*(\d+)ms")

    rows: list[dict[str, str]] = []
    header: list[str] | None = None
    for block in re.findall(r"---PROFILEDATA---\s*\n(.*?)\n---PROFILEDATA---", text, re.S):
        for raw in block.splitlines():
            line = raw.strip()
            if not line:
                continue
            if line.startswith("Flags"):
                header = [c.strip() for c in line.split(",")]
                continue
            if header is None:
                continue
            parts = [p.strip() for p in line.split(",")]
            if len(parts) >= len(header) and re.fullmatch(r"-?\d+", parts[0]):
                rows.append(dict(zip(header, parts)))

    durations_ms: list[float] = []
    intended_ns: list[int] = []
    for row in rows:
        try:
            intended = int(row.get("IntendedVsync", "0"))
            completed = int(row.get("FrameCompleted", "0"))
        except ValueError:
            continue
        if completed <= 0 or intended <= 0:
            continue
        intended_ns.append(intended)
        durations_ms.append((completed - intended) / 1e6)

    if total is None and not intended_ns:
        raise ValueError("输出中没有 gfxinfo 帧统计（包名或版本不对？）")

    intended_ns.sort()
    fps = 0.0
    span_sec = 0.0
    if len(intended_ns) >= 2:
        span_sec = (intended_ns[-1] - intended_ns[0]) / 1e9
        if span_sec > 0:
            fps = (len(intended_ns) - 1) / span_sec

    return {
        "total_frames": total if total is not None else len(intended_ns),
        "profiled_frames": len(intended_ns),
        "fps": round(fps, 1),
        "vsync_span_sec": round(span_sec, 3),
        "janky_frames": janky_frames if janky_frames is not None else 0,
        "janky_pct": janky_pct if janky_pct is not None else 0.0,
        "gfx_p50_ms": gfx_pct["p50"],
        "gfx_p90_ms": gfx_pct["p90"],
        "gfx_p95_ms": gfx_pct["p95"],
        "gfx_p99_ms": gfx_pct["p99"],
        "frame_ms_p50": round(_percentile(durations_ms, 50), 1),
        "frame_ms_p90": round(_percentile(durations_ms, 90), 1),
        "frame_ms_p99": round(_percentile(durations_ms, 99), 1),
        "frame_ms_max": round(max(durations_ms), 1) if durations_ms else 0.0,
        "missed_vsync": _search_int(text, r"Number Missed Vsync:\s*(\d+)") or 0,
        "slow_ui": _search_int(text, r"Number Slow UI thread:\s*(\d+)") or 0,
        "slow_draw": _search_int(text, r"Number Slow issue draw commands:\s*(\d+)") or 0,
        "slow_bitmap": _search_int(text, r"Number Slow bitmap uploads:\s*(\d+)") or 0,
    }


# ---------------------------------------------------------------- 设备驱动

def _set_quality(quality: str, debug: bool) -> None:
    e2e.tap_and_expect("设置", "体验反馈")
    e2e.tap_text(QUALITY_LABELS[quality], scroll=True)
    if debug:
        e2e.wait_profile(lambda p: p["settings"]["quality"] == quality, f"quality={quality}")
    else:
        time.sleep(0.4)
    e2e.tap_and_expect("返回首页", "开始训练")


def _release_cells(level: str) -> dict[int, tuple[int, int]]:
    """release 包没有 FC_BOARD 调试日志：从 uiautomator 文本节点取数字 1..N 的坐标。"""
    count = LEVEL_CELLS[level]
    time.sleep(LEVEL_PREVIEW_SEC[level] + 2.0)
    tree = e2e.dump_tree()
    cells: dict[int, tuple[int, int]] = {}
    for text, (x1, y1, x2, y2) in e2e.parse_nodes(tree):
        if text.isdigit() and 1 <= int(text) <= count:
            cells[int(text)] = ((x1 + x2) // 2, (y1 + y2) // 2)
    if len(cells) < count:
        raise RuntimeError(f"release 棋盘未找到全部数字卡：{len(cells)}/{count}")
    return cells


def collect(apk_kind: str, level: str, quality: str, duration: float, interval: float,
            keep_emulator: bool) -> dict:
    apk = DEBUG_APK if apk_kind == "debug" else RELEASE_APK
    if not apk.is_file():
        raise FileNotFoundError(f"缺少 APK：{apk}（debug 用 gradle assembleDebug，release 用 gradle assembleRelease）")
    debug = apk_kind == "debug"
    count = LEVEL_CELLS[level]
    port, started = e2e.ensure_emulator()
    try:
        e2e.adb("shell", "am", "force-stop", e2e.PKG)
        e2e.install_apk(apk)
        e2e.adb("shell", "pm", "clear", e2e.PKG)
        e2e.adb("logcat", "-c")
        e2e.adb("shell", "am", "start", "-n", e2e.ACTIVITY)
        time.sleep(2.4)
        e2e.expect_text("开始训练")
        _set_quality(quality, debug)

        e2e.tap_and_expect("开始训练", "选择训练内容包")
        e2e.tap_and_expect("数字冲锋", "返回选包")
        e2e.clear_log()
        e2e.tap_text(LEVEL_LABELS[level], scroll=True)
        if debug:
            cells = e2e.wait_board(level)
        else:
            cells = _release_cells(level)
        if len(cells) != count:
            raise RuntimeError(f"目标卡数量异常：{len(cells)} != {count}")

        adb = e2e.adb
        adb("shell", "dumpsys", "gfxinfo", e2e.PKG, "reset")
        t0 = time.time()
        max_taps = max(1, count - 2)  # 留 2 张不点，保持 PLAYING（RESULT 会停止 tick）
        taps = 0
        started_tap = time.time()
        while time.time() - started_tap < duration and taps < max_taps:
            target = taps + 1
            x, y = cells[target]
            adb("shell", "input", "tap", str(x), str(y))
            taps += 1
            spent = time.time() - started_tap
            if spent + interval > duration:
                break
            time.sleep(interval)
        wall = time.time() - t0
        raw = adb("shell", "dumpsys", "gfxinfo", e2e.PKG, "framestats", timeout=120)
        stats = parse_framestats(raw)
        stats.update({
            "apk": apk_kind,
            "level": level,
            "quality": quality,
            "taps": taps,
            "window_sec": round(wall, 2),
            "wall_fps": round(stats["total_frames"] / wall, 1) if wall > 0 else 0.0,
            "errors_expected": 0,
        })
        return stats
    finally:
        e2e.adb("shell", "am", "force-stop", e2e.PKG)
        if started and not keep_emulator:
            e2e.run([str(e2e.CLI), "control", "-v", "0", "shutdown"], timeout=60)


def main() -> int:
    parser = argparse.ArgumentParser(description="对局帧率采集（dumpsys gfxinfo framestats）")
    parser.add_argument("--apk", choices=["debug", "release"], default="debug")
    parser.add_argument("--level", choices=list(LEVEL_CELLS), default="hell", help="数字档位，默认 hell(8×8 heavy)")
    parser.add_argument("--quality", choices=list(QUALITY_LABELS), default="high", help="特效档位，默认 high")
    parser.add_argument("--duration", type=float, default=10.0, help="采样秒数，默认 10")
    parser.add_argument("--interval", type=float, default=0.3, help="点击间隔秒，默认 0.3")
    parser.add_argument("--keep-emulator", action="store_true", help="结束后不关闭由本脚本启动的模拟器")
    parser.add_argument("--json", action="store_true", help="只输出 JSON")
    args = parser.parse_args()

    result = collect(args.apk, args.level, args.quality, args.duration, args.interval, args.keep_emulator)
    if args.json:
        print(json.dumps(result, ensure_ascii=False))
    else:
        print(
            f"[PERF] apk={result['apk']} level={result['level']}({LEVEL_CELLS[result['level']]}格) "
            f"quality={result['quality']} taps={result['taps']} window={result['window_sec']}s"
        )
        print(
            f"       frames={result['total_frames']} wall_fps={result['wall_fps']} "
            f"vsync_fps={result['fps']} janky={result['janky_frames']}({result['janky_pct']}%) "
            f"frame_ms p50={result['frame_ms_p50']} p90={result['frame_ms_p90']} p99={result['frame_ms_p99']} "
            f"max={result['frame_ms_max']}"
        )
        print(
            f"       gfx_ms p50={result['gfx_p50_ms']} p90={result['gfx_p90_ms']} "
            f"p95={result['gfx_p95_ms']} p99={result['gfx_p99_ms']} | missed_vsync={result['missed_vsync']} "
            f"slow_ui={result['slow_ui']} slow_draw={result['slow_draw']} slow_bitmap={result['slow_bitmap']}"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
