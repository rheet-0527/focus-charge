#!/usr/bin/env python3
"""扫描 content_packs/pack_* 生成 content_registry.json（唯一加载入口）。"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path


def main() -> int:
    parser = argparse.ArgumentParser(description="同步内容包注册表")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent)
    parser.add_argument("--check", action="store_true", help="只检查差异，不写文件")
    args = parser.parse_args()
    root = args.root.resolve()
    assets = root / "app/src/main/assets"
    registry_path = assets / "config/content_registry.json"
    old = json.loads(registry_path.read_text(encoding="utf-8"))
    old_by_id = {p["pack_id"]: p for p in old.get("packs", [])}
    max_order = max([p.get("order", 0) for p in old.get("packs", [])] + [0])

    packs = []
    for folder in sorted((assets / "content_packs").glob("pack_*")):
        manifest_path = folder / "manifest.json"
        if not manifest_path.is_file():
            print(f"[ERR] 缺少 manifest.json: {folder.name}", file=sys.stderr)
            return 1
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        pid = manifest.get("pack_id")
        if pid != folder.name:
            print(f"[ERR] manifest.pack_id={pid} 与目录名 {folder.name} 不一致", file=sys.stderr)
            return 1
        prev = old_by_id.get(pid, {})
        order = prev.get("order")
        if order is None:
            max_order += 1
            order = max_order
        packs.append({
            "pack_id": pid,
            "path": f"content_packs/{pid}",
            "order": order,
            "builtin": manifest.get("builtin", True),
        })
    packs.sort(key=lambda p: p["order"])
    new = {"version": old.get("version", "1.0.0"), "packs": packs}
    if new == old:
        print(f"注册表一致：{len(packs)} 个内容包")
        return 0
    if args.check:
        print("[ERR] content_registry.json 与磁盘内容包不一致（跑 python tools/sync_registry.py）",
              file=sys.stderr)
        return 1
    registry_path.write_text(json.dumps(new, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"已同步注册表：{len(packs)} 个内容包")
    return 0


if __name__ == "__main__":
    sys.exit(main())
