#!/usr/bin/env python3
"""生成在线升级清单 version.json（零依赖）。

版本号唯一来源是 app/build.gradle.kts（versionCode / versionName）；sha256、size 来自发布 APK。
apk_url 只写文件名：App 会把 .../releases/latest/download/version.json 里的相对文件名解析到
同目录（.../releases/latest/download/<文件名>），保证清单与安装包来自同一次 GitHub 发布。

用法：
  python tools/make_update_manifest.py --apk dist/focus-charge-1.1.0-release.apk \
      --notes-file dist/release-notes-1.1.0.txt --out dist/version.json
  python tools/make_update_manifest.py --apk dist/xxx.apk --notes "修复若干问题" --check --out dist/version.json
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from datetime import datetime, timezone
from pathlib import Path

SEMVER = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+$")
REQUIRED_FIELDS = ("version_code", "version_name", "apk_url", "sha256", "size_bytes", "notes")


def read_version(gradle_text: str) -> tuple[int, str]:
    """从 build.gradle.kts 读 versionCode / versionName；缺失或不合法抛 ValueError。"""
    code_match = re.search(r"versionCode\s*=\s*(\d+)", gradle_text)
    name_match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle_text)
    if not code_match or not name_match:
        raise ValueError("build.gradle.kts 缺少 versionCode 或 versionName")
    version_code = int(code_match.group(1))
    version_name = name_match.group(1)
    if version_code <= 0:
        raise ValueError(f"versionCode 必须为正整数，实际 {version_code}")
    if not SEMVER.match(version_name):
        raise ValueError(f"versionName 不符合 x.y.z：{version_name}")
    return version_code, version_name


def sha256_of(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(256 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def build_manifest(root: Path, apk: Path, notes: str, published_at: str | None = None) -> dict:
    """构造清单字典；apk_url 取 APK 文件名（相对发布目录），notes 去首尾空白。"""
    gradle = (root / "app/build.gradle.kts").read_text(encoding="utf-8")
    version_code, version_name = read_version(gradle)
    if not apk.is_file():
        raise ValueError(f"APK 不存在：{apk}")
    if apk.stat().st_size <= 0:
        raise ValueError(f"APK 为空文件：{apk}")
    manifest = {
        "version_code": version_code,
        "version_name": version_name,
        "apk_url": apk.name,
        "sha256": sha256_of(apk),
        "size_bytes": apk.stat().st_size,
        "notes": notes.strip(),
    }
    if published_at:
        manifest["published_at"] = published_at
    return manifest


def check_manifest(manifest_path: Path, expected: dict, ignore: tuple[str, ...] = ()) -> list[str]:
    """核对已有 version.json 与当前 gradle 版本 / APK 是否一致，返回差异列表。"""
    if not manifest_path.is_file():
        return [f"清单不存在：{manifest_path}"]
    try:
        actual = json.loads(manifest_path.read_text(encoding="utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        return [f"清单不是合法 JSON：{exc}"]
    diffs: list[str] = []
    for key in REQUIRED_FIELDS:
        if key in ignore:
            continue
        if key not in actual:
            diffs.append(f"缺少字段 {key}")
        elif actual[key] != expected[key]:
            diffs.append(f"{key} 不一致：清单={actual[key]!r} 期望={expected[key]!r}")
    return diffs


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="生成 / 校验在线升级清单 version.json")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    parser.add_argument("--apk", type=Path, required=True, help="发布 APK 路径（如 dist/focus-charge-1.1.0-release.apk）")
    parser.add_argument("--notes", default="", help="更新说明（与 --notes-file 二选一）")
    parser.add_argument("--notes-file", type=Path, default=None, help="从文本文件读取更新说明")
    parser.add_argument("--published-at", default=None, help="ISO 时间；缺省用当前 UTC 时间")
    parser.add_argument("--out", type=Path, default=None, help="输出路径，默认 dist/version.json")
    parser.add_argument("--check", action="store_true", help="只校验已有清单与 APK 是否一致，不写文件")
    args = parser.parse_args(argv)

    root = args.root.resolve()
    apk = args.apk if args.apk.is_absolute() else (root / args.apk)
    out = args.out if args.out is not None else (root / "dist/version.json")
    if not out.is_absolute():
        out = root / out

    notes = args.notes
    if args.notes_file is not None:
        notes_path = args.notes_file if args.notes_file.is_absolute() else root / args.notes_file
        notes = notes_path.read_text(encoding="utf-8")

    try:
        expected = build_manifest(root, apk, notes, published_at=None)
    except ValueError as exc:
        print(f"[ERR] {exc}", file=sys.stderr)
        return 1

    if args.check:
        diffs = check_manifest(out, expected, ignore=("notes",))
        if diffs:
            print("[ERR] version.json 与 APK/版本号不一致：", file=sys.stderr)
            for diff in diffs:
                print(f"  - {diff}", file=sys.stderr)
            return 1
        print(f"清单一致：v{expected['version_name']} (code {expected['version_code']}) sha256={expected['sha256'][:12]}…")
        return 0

    if not expected["notes"]:
        print("[ERR] 更新说明不能为空（--notes 或 --notes-file）", file=sys.stderr)
        return 1
    published_at = args.published_at or datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    manifest = build_manifest(root, apk, notes, published_at=published_at)
    # 提醒：<=1.1.5 的旧客户端在清单 notes 过长时会因更新浮层溢出而闪退（v1.1.7 已修复），
    # 线上清单的 notes 应保持简短，完整说明放 GitHub Release 正文 / release-notes-*.txt。
    note_lines = len([ln for ln in manifest["notes"].splitlines() if ln.strip()])
    if note_lines > 3 or len(manifest["notes"]) > 120:
        print(
            f"[WARN] 清单 notes 较长（{note_lines} 行 / {len(manifest['notes'])} 字）："
            "旧版客户端（<=1.1.5）可能因更新浮层溢出而闪退，建议 <=3 行且 <=120 字",
            file=sys.stderr,
        )
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(
        f"已生成 {out}：v{manifest['version_name']} (code {manifest['version_code']}) "
        f"{manifest['size_bytes']} bytes sha256={manifest['sha256']}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
