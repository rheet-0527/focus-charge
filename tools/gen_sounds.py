#!/usr/bin/env python3
"""P7 音效生成器：Python 标准库合成 PCM -> ffmpeg(libvorbis) 编码为 ogg。

输出 9 个短音效到 app/src/main/assets/sound/（44100Hz 单声道），
与 utils/SoundPlayer.kt 的 SoundEffect 枚举文件名一一对应：
click_ok / click_error / game_start / game_end / star_1~3 / shell_pass / countdown_tick。
依赖：本机 PATH 中的 ffmpeg（仅构建期重生成资源时使用，App 运行时不依赖）。
"""
from __future__ import annotations

import math
import random
import subprocess
import tempfile
import wave
from array import array
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/assets/sound"
RATE = 44100


def merge(parts: list[tuple[float, float, float]], total: float) -> list[float]:
    """把若干 (起始秒, 时长秒, 频率Hz) 单音叠加成一条时间线。"""
    n = int(total * RATE)
    buf = [0.0] * n
    for start, dur, freq in parts:
        s0 = int(start * RATE)
        count = min(int(dur * RATE), n - s0)
        for i in range(max(0, count)):
            t = i / RATE
            env = math.exp(-t * 9.0) * min(1.0, i / (0.004 * RATE))
            buf[s0 + i] += env * (math.sin(2 * math.pi * freq * t) + 0.22 * math.sin(4 * math.pi * freq * t))
    return buf


def glide(total: float, f0: float, f1: float, decay: float, buzz: float = 0.0) -> list[float]:
    n = int(total * RATE)
    out = [0.0] * n
    phase = 0.0
    for i in range(n):
        t = i / RATE
        k = i / max(1, n - 1)
        freq = f0 + (f1 - f0) * k
        phase += 2 * math.pi * freq / RATE
        env = math.exp(-t * decay) * min(1.0, i / (0.003 * RATE))
        w = math.sin(phase)
        if buzz > 0:
            w = (1 - buzz) * w + buzz * math.copysign(1.0, math.sin(phase))
        out[i] = env * w
    return out


def chime(total: float, freqs: list[float], step: float = 0.11) -> list[float]:
    parts = [(idx * step, total - idx * step, f) for idx, f in enumerate(freqs) if total - idx * step > 0]
    return merge(parts, total)


def whoosh(total: float) -> list[float]:
    rnd = random.Random(7)
    n = int(total * RATE)
    out = [0.0] * n
    lp = 0.0
    for i in range(n):
        t = i / RATE
        k = i / max(1, n - 1)
        cutoff = 0.06 + 0.45 * math.sin(math.pi * k)
        lp += cutoff * (rnd.uniform(-1.0, 1.0) - lp)
        env = math.sin(math.pi * k) ** 1.4
        out[i] = env * lp * 2.2
    return out


def normalize(samples: list[float], peak: float = 0.72) -> list[float]:
    top = max((abs(v) for v in samples), default=0.0)
    if top <= 0:
        return samples
    gain = peak / top
    return [v * gain for v in samples]


def write_wav(path: Path, samples: list[float]) -> None:
    data = array("h", (int(max(-1.0, min(1.0, v)) * 32767) for v in samples))
    with wave.open(str(path), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(RATE)
        wav.writeframes(data.tobytes())


SOUNDS: dict[str, list[float]] = {
    "click_ok": normalize(glide(0.11, 880.0, 1320.0, 26.0, buzz=0.08)),
    "click_error": normalize(glide(0.22, 230.0, 140.0, 12.0, buzz=0.35)),
    "countdown_tick": normalize(glide(0.06, 1250.0, 1000.0, 55.0)),
    "game_start": normalize(chime(0.46, [523.25, 659.25, 783.99], 0.10)),
    "game_end": normalize(chime(0.62, [659.25, 783.99, 1046.5, 1318.5], 0.085)),
    "star_1": normalize(chime(0.30, [783.99], 0.0)),
    "star_2": normalize(chime(0.40, [783.99, 987.77], 0.11)),
    "star_3": normalize(chime(0.56, [783.99, 987.77, 1318.51, 1567.98], 0.09)),
    "shell_pass": normalize(whoosh(0.36), 0.55),
}


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for name, samples in SOUNDS.items():
            wav_path = Path(tmp) / f"{name}.wav"
            write_wav(wav_path, samples)
            ogg_path = OUT / f"{name}.ogg"
            subprocess.run(
                [
                    "ffmpeg", "-y", "-hide_banner", "-loglevel", "error",
                    "-i", str(wav_path), "-c:a", "libvorbis", "-q:a", "4", str(ogg_path),
                ],
                check=True,
            )
            print(f"sound {name}.ogg: {ogg_path.stat().st_size} bytes, {len(samples) / RATE:.2f}s")


if __name__ == "__main__":
    main()
