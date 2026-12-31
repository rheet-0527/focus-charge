#!/usr/bin/env python3
"""perf_gfxinfo 解析器回归测试：用合成 framestats 验证 FPS / 百分位 / 异常处理。"""
from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from perf_gfxinfo import parse_framestats  # noqa: E402

HEADER = (
    "Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,"
    "AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,SyncStart,"
    "IssueDrawCommandsStart,SwapBuffers,FrameCompleted,DequeueBufferDuration,"
    "QueueBufferDuration,"
)


def build_output(interval_ms: float, count: int, work_ms: float = 5.0,
                 summary_frames: int = 0, janky: int = 0, janky_pct: float = 0.0,
                 include_profile: bool = True, unfinished: int = 0) -> str:
    lines = [
        "** Graphics info for pid 1234 [com.myhome.focuscharge] **",
        "",
        f"Total frames rendered: {summary_frames or count}",
        f"Janky frames: {janky} ({janky_pct:.2f}%)",
        "50th percentile: 6ms",
        "90th percentile: 9ms",
        "95th percentile: 12ms",
        "99th percentile: 20ms",
        "Number Missed Vsync: 2",
        "Number Slow UI thread: 1",
        "Number Slow issue draw commands: 0",
        "Number Slow bitmap uploads: 0",
    ]
    if include_profile:
        lines.append("---PROFILEDATA---")
        lines.append(HEADER)
        base = 1_000_000_000_000
        for i in range(count):
            intended = base + int(round(i * interval_ms * 1e6))
            completed = intended + int(round(work_ms * 1e6))
            if i >= count - unfinished:
                completed = 0
            lines.append(
                f"0,{intended},{intended},9223372036854775807,0,{intended},{intended},"
                f"{intended},{intended},{intended},{intended},{intended},{intended},{completed},1000,2000,"
            )
        lines.append("---PROFILEDATA---")
    return "\n".join(lines) + "\n"


class PerfParseTest(unittest.TestCase):
    def test_sixty_fps_cadence(self) -> None:
        stats = parse_framestats(build_output(1000.0 / 60.0, 61, summary_frames=61, janky=1, janky_pct=1.64))
        self.assertAlmostEqual(stats["fps"], 60.0, delta=0.3)
        self.assertEqual(stats["total_frames"], 61)
        self.assertEqual(stats["profiled_frames"], 61)
        self.assertEqual(stats["janky_frames"], 1)
        self.assertAlmostEqual(stats["janky_pct"], 1.64, places=2)
        self.assertEqual(stats["gfx_p50_ms"], 6)
        self.assertEqual(stats["gfx_p90_ms"], 9)
        self.assertEqual(stats["gfx_p95_ms"], 12)
        self.assertEqual(stats["gfx_p99_ms"], 20)
        self.assertAlmostEqual(stats["frame_ms_p50"], 5.0, delta=0.2)
        self.assertAlmostEqual(stats["frame_ms_p99"], 5.0, delta=0.5)
        self.assertEqual(stats["missed_vsync"], 2)
        self.assertEqual(stats["slow_ui"], 1)
        self.assertEqual(stats["slow_draw"], 0)

    def test_twenty_fps_cadence(self) -> None:
        stats = parse_framestats(build_output(50.0, 21))
        self.assertAlmostEqual(stats["fps"], 20.0, delta=0.2)
        self.assertAlmostEqual(stats["vsync_span_sec"], 1.0, delta=0.02)

    def test_summary_only_without_profile(self) -> None:
        stats = parse_framestats(build_output(16.67, 30, include_profile=False, summary_frames=30))
        self.assertEqual(stats["total_frames"], 30)
        self.assertEqual(stats["profiled_frames"], 0)
        self.assertEqual(stats["fps"], 0.0)
        self.assertEqual(stats["frame_ms_max"], 0.0)

    def test_unfinished_frames_are_ignored(self) -> None:
        stats = parse_framestats(build_output(16.67, 30, work_ms=4.0, unfinished=10))
        self.assertEqual(stats["profiled_frames"], 20)
        self.assertAlmostEqual(stats["fps"], 60.0, delta=0.5)

    def test_single_frame_has_zero_fps(self) -> None:
        stats = parse_framestats(build_output(16.67, 1))
        self.assertEqual(stats["profiled_frames"], 1)
        self.assertEqual(stats["fps"], 0.0)

    def test_garbage_raises(self) -> None:
        with self.assertRaises(ValueError):
            parse_framestats("No graphics info here\n")
        with self.assertRaises(ValueError):
            parse_framestats("")


if __name__ == "__main__":
    unittest.main()
