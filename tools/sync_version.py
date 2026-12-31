#!/usr/bin/env python3
"""从 app/build.gradle.kts 的 versionName 同步 app_config.json.app_version。"""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="同步版本号镜像")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    parser.add_argument("--check", action="store_true", help="只检查一致性，不写文件")
    args = parser.parse_args()
    root = args.root.resolve()
    gradle = (root / "app/build.gradle.kts").read_text(encoding="utf-8")
    match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
    if not match:
        print("[ERR] app/build.gradle.kts 缺少 versionName", file=sys.stderr)
        return 1
    version = match.group(1)
    config_path = root / "app/src/main/assets/config/app_config.json"
    cfg = json.loads(config_path.read_text(encoding="utf-8"))
    if cfg.get("app_version") == version:
        print(f"版本号一致：{version}")
        return 0
    if args.check:
        print(f"[ERR] app_version={cfg.get('app_version')} != versionName={version}", file=sys.stderr)
        return 1
    cfg["app_version"] = version
    config_path.write_text(json.dumps(cfg, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"已同步 app_version -> {version}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
