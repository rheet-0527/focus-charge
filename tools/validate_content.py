#!/usr/bin/env python3
"""零依赖配置与内容校验：覆盖 DESIGN.md §7 全部配置校验项。"""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

SEMVER = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+$")
COLOR = re.compile(r"^#[0-9A-Fa-f]{6}$")
MAX_XML_ITEMS = 8
MAX_XML_CHARS = 30
MAX_XML_HANZI = 12

# P7：与 utils/SoundPlayer.kt 的 SoundEffect 枚举一一对应
REQUIRED_SOUNDS = (
    "click_ok", "click_error", "game_start", "game_end",
    "star_1", "star_2", "star_3", "shell_pass", "countdown_tick",
)
ACHIEVEMENT_TYPES = (
    "clear_count", "zero_mistake", "level_clear", "streak_days",
    "pack_clear", "stars_total", "disturb_clear",
)
DISTURB_PROFILES = ("light", "medium", "heavy")


class Validator:
    def __init__(self, root: Path):
        self.root = root
        self.assets = root / "app/src/main/assets"
        self.config = self.assets / "config"
        self.errors: list[str] = []
        self.warnings: list[str] = []
        self.seen_json: set[str] = set()
        self.sequence_count = 0

    def err(self, where: str, msg: str) -> None:
        self.errors.append(f"[ERR] {where}: {msg}")

    def warn(self, where: str, msg: str) -> None:
        self.warnings.append(f"[WARN] {where}: {msg}")

    def load(self, rel: str) -> object | None:
        path = self.root / rel if rel.startswith("app/") else self.assets / rel
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            self.seen_json.add(path.resolve().as_posix())
            return data
        except FileNotFoundError:
            self.err(rel, "文件不存在")
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            self.err(rel, f"JSON 解析失败: {exc}")
        return None

    # ---------- 轻量 JSON Schema (draft-07 子集) ----------
    def check_schema(self, data: object, schema: dict, where: str) -> None:
        expected = schema.get("type")
        type_map = {"object": dict, "array": list, "string": str, "boolean": bool,
                    "integer": int, "number": (int, float)}
        if expected in type_map:
            want = type_map[expected]
            if expected == "integer" and isinstance(data, bool):
                self.err(where, "应为 integer，实际为 bool")
                return
            if not isinstance(data, want):
                self.err(where, f"应为 {expected}，实际为 {type(data).__name__}")
                return
        if "enum" in schema and data not in schema["enum"]:
            self.err(where, f"值 {data!r} 不在枚举 {schema['enum']} 内")
        if "anyOf" in schema and not any(self._matches(data, sub) for sub in schema["anyOf"]):
            self.err(where, f"值 {data!r} 不满足 anyOf 任一分支")
        if isinstance(data, dict):
            for key in schema.get("required", []):
                if key not in data:
                    self.err(where, f"缺少必填字段 {key}")
            for key, sub in schema.get("properties", {}).items():
                if key in data:
                    self.check_schema(data[key], sub, f"{where}.{key}")
        if isinstance(data, list):
            if "minItems" in schema and len(data) < schema["minItems"]:
                self.err(where, f"元素数 {len(data)} 少于 minItems {schema['minItems']}")
            if "maxItems" in schema and len(data) > schema["maxItems"]:
                self.err(where, f"元素数 {len(data)} 超过 maxItems {schema['maxItems']}")
            if isinstance(schema.get("items"), dict):
                for i, item in enumerate(data):
                    self.check_schema(item, schema["items"], f"{where}[{i}]")
        if isinstance(data, str):
            if "minLength" in schema and len(data) < schema["minLength"]:
                self.err(where, "字符串长度不足")
            if "pattern" in schema and not re.search(schema["pattern"], data):
                self.err(where, f"字符串 {data!r} 不匹配模式 {schema['pattern']}")
        if isinstance(data, (int, float)) and not isinstance(data, bool):
            for key in ("minimum", "maximum"):
                if key in schema:
                    bad = (key == "minimum" and data < schema[key]) or (key == "maximum" and data > schema[key])
                    if bad:
                        self.err(where, f"数值 {data} 违反 {key}={schema[key]}")

    def _matches(self, data: object, schema: dict) -> bool:
        snapshot = list(self.errors)
        self.check_schema(data, schema, "<anyOf>")
        ok = len(self.errors) == len(snapshot)
        del self.errors[len(snapshot):]
        return ok

    # ---------- 主流程 ----------
    def run(self) -> None:
        schemas = {name: self.load(f"config/schema/{name}")
                   for name in ("app_config.schema.json", "manifest.schema.json", "sequence.schema.json")}
        if any(v is None for v in schemas.values()):
            return
        app_cfg = self.load("config/app_config.json")
        registry = self.load("config/content_registry.json")
        difficulty = self.load("config/difficulty_config.json")
        disturb = self.load("config/disturb_config.json")
        theme_cfg = self.load("config/theme_config.json")
        achievement_cfg = self.load("config/achievement_config.json")
        ui_cfg = self.load("config/ui_config.json")
        if any(v is None for v in (app_cfg, registry, difficulty, disturb, theme_cfg, achievement_cfg, ui_cfg)):
            return
        assert isinstance(app_cfg, dict) and isinstance(registry, dict) and isinstance(difficulty, dict)
        assert isinstance(disturb, dict) and isinstance(theme_cfg, dict) and isinstance(achievement_cfg, dict)

        self.check_schema(app_cfg, schemas["app_config.schema.json"], "config/app_config.json")
        self.check_all_json()
        self.check_version(app_cfg)
        self.check_difficulty(difficulty, disturb)
        self.check_disturb(disturb)
        self.check_themes(theme_cfg, disturb)
        theme_ids = self.check_packs(
            registry, schemas["manifest.schema.json"], schemas["sequence.schema.json"],
            theme_ids={t["id"] for t in theme_cfg.get("themes", []) if isinstance(t, dict)},
            difficulty=difficulty,
        )
        self.check_unlock_refs(theme_cfg, achievement_cfg, registry)
        self.check_achievements(achievement_cfg, difficulty)
        self.check_particles()
        self.check_sounds()

    def check_all_json(self) -> None:
        for path in sorted(self.assets.rglob("*.json")):
            rel = path.relative_to(self.root).as_posix()
            try:
                json.loads(path.read_text(encoding="utf-8"))
                self.seen_json.add(path.resolve().as_posix())
            except (UnicodeDecodeError, json.JSONDecodeError) as exc:
                self.err(rel, f"JSON 解析失败: {exc}")

    def check_version(self, app_cfg: dict) -> None:
        gradle = (self.root / "app/build.gradle.kts").read_text(encoding="utf-8")
        match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
        if not match:
            self.err("app/build.gradle.kts", "缺少 versionName")
            return
        if app_cfg.get("app_version") != match.group(1):
            self.err("config/app_config.json", f"app_version={app_cfg.get('app_version')} 与 versionName={match.group(1)} 不一致（跑 tools/sync_version.py）")
        if not SEMVER.match(str(match.group(1))):
            self.err("app/build.gradle.kts", f"versionName {match.group(1)} 不符合 SemVer")

    def check_difficulty(self, difficulty: dict, disturb: dict) -> None:
        profiles = disturb.get("profiles", {})
        levels = difficulty.get("levels", [])
        if not levels:
            self.err("config/difficulty_config.json", "levels 为空")
        ids: set[str] = set()
        for lv in levels:
            where = f"difficulty_config.levels[{lv.get('id')}]"
            lid = lv.get("id")
            if lid in ids:
                self.err(where, "level id 重复")
            ids.add(lid)
            if lv.get("rows", 0) * lv.get("cols", 0) != lv.get("cell_count"):
                self.err(where, "rows*cols 与 cell_count 不一致")
            times = lv.get("star_time")
            if not (isinstance(times, list) and len(times) == 2 and 0 < times[0] < times[1]):
                self.err(where, "star_time 应为 [三星, 二星] 且严格递增")
            if lv.get("disturb_profile") not in profiles:
                self.err(where, f"disturb_profile {lv.get('disturb_profile')} 未定义")
        for item in difficulty.get("text_mapping", []):
            if item.get("level_id") not in ids:
                self.err("config/difficulty_config.json.text_mapping", f"level_id {item.get('level_id')} 不存在")

    def check_disturb(self, disturb: dict) -> None:
        for pid, profile in disturb.get("profiles", {}).items():
            for key, value in profile.items():
                if not isinstance(value, (int, float)) or value < 0:
                    self.err(f"disturb_config.profiles.{pid}.{key}", "强度必须为非负数值")
        a11y = disturb.get("a11y", {})
        if disturb["smoke"]["opacity_max"] > a11y["smoke_max_opacity_limit"]:
            self.err("disturb_config.smoke.opacity_max", "超过 a11y.smoke_max_opacity_limit")
        if disturb["smoke"].get("avoid_cover_cells", 99) > 2:
            self.err("disturb_config.smoke.avoid_cover_cells", "超过 2 个未点击卡片上限")
        if disturb["shell"].get("max_concurrent", 99) > 1:
            self.err("disturb_config.shell.max_concurrent", "炮弹同时最多 1 个")

    @staticmethod
    def _contrast(bg: str, fg: str) -> float:
        def lum(color: str) -> float:
            channels = [int(color[i:i + 2], 16) / 255 for i in (1, 3, 5)]
            channels = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in channels]
            return 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]
        l1, l2 = sorted([lum(bg), lum(fg)], reverse=True)
        return (l1 + 0.05) / (l2 + 0.05)

    def check_themes(self, theme_cfg: dict, disturb: dict) -> set[str]:
        a11y = disturb.get("a11y", {})
        normal_min = a11y.get("min_text_contrast", 4.5)
        done_min = a11y.get("done_text_contrast_min", 3.0)
        ids: set[str] = set()
        for theme in theme_cfg.get("themes", []):
            tid = theme.get("id")
            where = f"theme_config.themes[{tid}]"
            if tid in ids:
                self.err(where, "theme id 重复")
            ids.add(tid)
            path = self.assets / theme.get("path", "")
            if not (path / "preview.json").is_file():
                self.err(where, f"主题目录或 preview.json 不存在: {theme.get('path')}")
            colors = theme.get("colors", {})
            for key in ("bg", "card_normal", "card_text", "card_done", "card_done_text",
                        "target_highlight", "accent"):
                if not COLOR.match(str(colors.get(key, ""))):
                    self.err(f"{where}.colors.{key}", f"非法颜色值 {colors.get(key)!r}")
            if all(COLOR.match(str(colors.get(k, ""))) for k in ("card_normal", "card_text", "card_done", "card_done_text")):
                c1 = self._contrast(colors["card_normal"], colors["card_text"])
                c2 = self._contrast(colors["card_done"], colors["card_done_text"])
                if c1 < normal_min:
                    self.err(where, f"未点击文字对比度 {c1:.2f} < {normal_min}")
                if c2 < done_min:
                    self.err(where, f"完成态文字对比度 {c2:.2f} < {done_min}")
            unlock = theme.get("unlock", {})
            if unlock.get("type") not in ("free", "clear_count", "stars_total", "purchase"):
                self.err(f"{where}.unlock.type", f"未知解锁类型 {unlock.get('type')}")
        if theme_cfg.get("default") not in ids:
            self.err("config/theme_config.json.default", f"默认主题 {theme_cfg.get('default')} 不存在")
        return ids

    def check_packs(self, registry: dict, manifest_schema: dict, seq_schema: dict,
                    theme_ids: set[str], difficulty: dict) -> set[str]:
        packs = registry.get("packs", [])
        reg_ids: list[str] = []
        orders: list[int] = []
        pack_ids: set[str] = set()
        static_packs: dict[str, tuple[str, list]] = {}
        for item in packs:
            pid = item.get("pack_id")
            where = f"content_registry.packs[{pid}]"
            if pid in pack_ids:
                self.err(where, "注册表 pack_id 重复")
            pack_ids.add(pid)
            reg_ids.append(pid)
            orders.append(item.get("order", -1))
            folder = self.assets / item.get("path", "")
            manifest_path = folder / "manifest.json"
            if not manifest_path.is_file():
                self.err(where, f"内容包目录或 manifest.json 不存在: {item.get('path')}")
                continue
            manifest = self.load(manifest_path.relative_to(self.root).as_posix())
            if not isinstance(manifest, dict):
                continue
            self.check_schema(manifest, manifest_schema, manifest_path.relative_to(self.root).as_posix())
            if manifest.get("pack_id") != pid:
                self.err(where, f"manifest.pack_id={manifest.get('pack_id')} 与注册表不一致")
            if folder.name != pid:
                self.err(where, f"目录名 {folder.name} 不以 pack_id 命名")
            if manifest.get("builtin", True) != item.get("builtin", True):
                self.err(where, "builtin 与 manifest 不一致")
            if manifest.get("default_theme") and manifest["default_theme"] not in theme_ids:
                self.err(where, f"default_theme {manifest['default_theme']} 未定义")
            if manifest.get("type") == "static":
                seq_rel = folder / manifest.get("sequence_file", "sequences.json")
                if not seq_rel.is_file():
                    self.err(where, f"静态包缺少题库文件 {seq_rel.name}")
                    continue
                seq_doc = self.load(seq_rel.relative_to(self.root).as_posix())
                if not isinstance(seq_doc, dict):
                    continue
                if seq_doc.get("pack_id") != pid:
                    self.err(seq_rel.name, "sequences.pack_id 与 manifest 不一致")
                seqs = seq_doc.get("sequences", [])
                if not seqs:
                    self.err(f"{pid}/{seq_rel.name}", "题库为空（静态包至少需要 1 道题）")
                self.check_sequences(seqs, seq_schema, pid, theme_ids)
                static_packs[pid] = (str(manifest.get("category", "")), seqs)
        disk_packs = sorted(p.name for p in (self.assets / "content_packs").glob("pack_*") if p.is_dir())
        for name in disk_packs:
            if name not in pack_ids:
                self.err("content_packs", f"目录 {name} 未注册到 content_registry.json（跑 tools/sync_registry.py）")
        if len(set(orders)) != len(orders):
            self.err("content_registry.json", "order 存在重复值")
        self.check_distractor_pools(static_packs, difficulty)
        return pack_ids

    def check_distractor_pools(self, static_packs: dict[str, tuple[str, list]],
                               difficulty: dict) -> None:
        """文字题干扰卡池预算：棋盘格数 - items 数 = 需要干扰卡；池不足只告警（运行时留空并记日志）。"""
        mapping = sorted(difficulty.get("text_mapping", []), key=lambda m: m.get("max_items", 0))
        levels = {lv.get("id"): lv for lv in difficulty.get("levels", []) if isinstance(lv, dict)}
        icon_names: set[str] = set()
        index = self.load("icon_lib/index.json")
        if isinstance(index, dict):
            for group in index.get("groups", []):
                if not isinstance(group, dict):
                    continue
                for icon in group.get("icons", []):
                    if isinstance(icon, dict) and icon.get("name"):
                        icon_names.add(str(icon["name"]))
        for pid, (category, seqs) in static_packs.items():
            for seq in seqs:
                if not isinstance(seq, dict):
                    continue
                items = [self._item_text(it) for it in seq.get("items", [])]
                target = set(items)
                override = seq.get("board_override")
                if isinstance(override, dict) and override.get("rows") and override.get("cols"):
                    rows, cols = int(override["rows"]), int(override["cols"])
                else:
                    mapped = next((m for m in mapping if len(items) <= m.get("max_items", 0)), None)
                    lv = levels.get(mapped.get("level_id")) if mapped else None
                    if not lv:
                        continue
                    rows, cols = lv.get("rows", 0), lv.get("cols", 0)
                cells = rows * cols
                need = cells - len(items)
                if need <= 0:
                    continue
                pool: set[str] = set()
                for other_pid, (other_cat, other_seqs) in static_packs.items():
                    for other in other_seqs:
                        if not isinstance(other, dict):
                            continue
                        if other_pid == pid and other.get("id") == seq.get("id"):
                            continue
                        if other_pid == pid or other_cat == category:
                            for it in other.get("items", []):
                                text = self._item_text(it)
                                if text and text not in target:
                                    pool.add(text)
                pool |= (icon_names - target)
                if len(pool) < need:
                    self.warn(
                        f"{pid}.sequences[{seq.get('id')}]",
                        f"干扰卡池 {len(pool)} 个 < 需要 {need} 个（棋盘 {cells} 格 - {len(items)} 项），不足时棋盘留空",
                    )

    def check_sequences(self, seqs: list, seq_schema: dict,
                        pack_id: str, theme_ids: set[str]) -> None:
        self.sequence_count += len(seqs)
        seen: set[str] = set()
        for seq in seqs:
            where = f"{pack_id}.sequences[{seq.get('id')}]"
            self.check_schema(seq, seq_schema, where)
            sid = seq.get("id")
            if sid in seen:
                self.err(where, "sequence id 在包内重复")
            seen.add(sid)
            items = seq.get("items", [])
            texts = [self._item_text(it) for it in items]
            if len(set(texts)) != len(texts):
                self.err(where, "items 存在重复项，无法唯一点击")
            for t in texts:
                hanzi = len(re.findall(r"[\u4e00-\u9fff]", t))
                if hanzi > MAX_XML_HANZI or len(t) > MAX_XML_CHARS:
                    self.err(where, f"item {t!r} 超长：汉字 {hanzi}/{MAX_XML_HANZI}，总字符 {len(t)}/{MAX_XML_CHARS}")
            if seq.get("skin_tag") and seq["skin_tag"] not in theme_ids:
                self.err(where, f"skin_tag {seq['skin_tag']} 未定义")
            if seq.get("board_override"):
                bo = seq["board_override"]
                if bo.get("rows", 0) * bo.get("cols", 0) < len(items):
                    self.err(where, "board_override 格子数少于 items 数量")
            # P8：图标题资源校验——item.image 必须是 assets 下真实存在的 PNG，尺寸 >= 32x32
            item_type = seq.get("item_type", "text")
            with_image = []
            for it in items:
                if isinstance(it, dict):
                    img = str(it.get("image") or "").strip()
                    if img:
                        with_image.append(img)
                        path = self.assets / img
                        if not path.is_file():
                            self.err(where, f"item 图标不存在: {img}")
                        else:
                            size = self._png_size(path)
                            if size is None:
                                self.err(where, f"item 图标不是合法 PNG: {img}")
                            elif size[0] < 32 or size[1] < 32:
                                self.err(where, f"item 图标尺寸过小（占位图）: {img} {size[0]}x{size[1]}")
            if item_type == "image" and len(with_image) != len(items):
                self.err(where, "item_type=image 时每项都需提供 image")
            if item_type == "mixed" and not with_image:
                self.err(where, "item_type=mixed 时至少一项需提供 image")
            if item_type not in ("text", "image", "mixed"):
                self.err(where, f"未知 item_type {item_type!r}")

    @staticmethod
    def _item_text(item: object) -> str:
        if isinstance(item, str):
            return item
        if isinstance(item, dict):
            return str(item.get("text") or item.get("image") or "")
        return ""

    def check_unlock_refs(self, theme_cfg: dict, achievement_cfg: dict, registry: dict) -> None:
        pack_ids = {p["pack_id"] for p in registry.get("packs", [])}
        sources = [("theme_config", theme_cfg.get("themes", [])),
                   ("achievement_config", achievement_cfg.get("achievements", []))]
        for src, items in sources:
            for item in items:
                unlock = item.get("unlock") or item.get("condition") or {}
                if unlock.get("type") == "purchase":
                    self.warn(f"{src}[{item.get('id')}]", "V1.0 不接入内购，purchase 解锁项按锁定处理")
                if unlock.get("pack_id") and unlock["pack_id"] not in pack_ids:
                    self.err(f"{src}[{item.get('id')}]", f"unlock 引用不存在的 pack_id {unlock['pack_id']}")

    def check_achievements(self, achievement_cfg: dict, difficulty: dict) -> None:
        level_ids = {lv.get("id") for lv in difficulty.get("levels", [])}
        seen: set[str] = set()
        for ach in achievement_cfg.get("achievements", []):
            aid = ach.get("id")
            where = f"achievement_config[{aid}]"
            if aid in seen:
                self.err(where, "成就 id 重复")
            seen.add(aid)
            icon = self.assets / ach.get("icon", "")
            if not icon.is_file():
                self.err(where, f"图标不存在: {ach.get('icon')}")
            else:
                size = self._png_size(icon)
                if size is not None and (size[0] < 32 or size[1] < 32):
                    self.err(where, f"图标尺寸过小（占位图）: {size[0]}x{size[1]}")
            cond = ach.get("condition")
            if not isinstance(cond, dict):
                self.err(where, "缺少 condition")
                continue
            ctype = cond.get("type")
            if ctype not in ACHIEVEMENT_TYPES:
                self.err(f"{where}.condition.type", f"未知成就条件类型 {ctype!r}")
                continue
            if ctype in ("clear_count", "stars_total", "streak_days"):
                value = cond.get("value")
                if not isinstance(value, int) or value <= 0:
                    self.err(where, f"{ctype} 需要正整数 value")
            elif ctype == "level_clear":
                if cond.get("level_id") not in level_ids:
                    self.err(where, f"level_clear 引用不存在的难度 id {cond.get('level_id')!r}")
            elif ctype == "zero_mistake":
                if cond.get("min_level") not in level_ids:
                    self.err(where, f"zero_mistake 的 min_level 非法 {cond.get('min_level')!r}")
            elif ctype == "disturb_clear":
                min_profile = cond.get("min_profile", "medium")
                if min_profile not in DISTURB_PROFILES:
                    self.err(where, f"disturb_clear 的 min_profile 非法 {min_profile!r}")
            elif ctype == "pack_clear":
                if not cond.get("pack_id"):
                    self.err(where, "pack_clear 需要 pack_id")

    def _png_size(self, path: Path) -> tuple[int, int] | None:
        try:
            head = path.read_bytes()[:24]
        except OSError:
            return None
        if len(head) < 24 or head[:8] != b"\x89PNG\r\n\x1a\n":
            return None
        return int.from_bytes(head[16:20], "big"), int.from_bytes(head[20:24], "big")

    def check_sounds(self) -> None:
        for name in REQUIRED_SOUNDS:
            path = self.assets / "sound" / f"{name}.ogg"
            if not path.is_file():
                self.err(f"sound/{name}.ogg", "音效缺失（SoundPlayer 枚举要求 9 个 ogg）")
            elif path.stat().st_size < 500:
                self.err(f"sound/{name}.ogg", f"音效文件过小（{path.stat().st_size} bytes），疑似空文件")

    def check_particles(self) -> None:
        for path in sorted((self.assets / "particle").glob("*.json")):
            data = self.load(path.relative_to(self.root).as_posix())
            if isinstance(data, dict) and "intensity_scale" not in data:
                self.err(path.name, "粒子预设必须暴露 intensity_scale 参数")
        index = self.load("icon_lib/index.json")
        if isinstance(index, dict):
            total = 0
            saw_duplicate: set[str] = set()
            for group in index.get("groups", []):
                for icon in group.get("icons", []):
                    file = str(icon.get("file", ""))
                    path = self.assets / "icon_lib" / file
                    if not path.is_file():
                        self.err("icon_lib/index.json", f"图标文件不存在: {file}")
                        continue
                    total += 1
                    name = str(icon.get("name", ""))
                    if name in saw_duplicate:
                        self.err("icon_lib/index.json", f"图标名称重复: {name}")
                    saw_duplicate.add(name)
                    size = self._png_size(path)
                    if size is None:
                        self.err(f"icon_lib/{file}", "不是合法 PNG")
                    elif size[0] < 32 or size[1] < 32:
                        self.err(f"icon_lib/{file}", f"图标尺寸过小（占位图）: {size[0]}x{size[1]}")
            if total == 0:
                self.err("icon_lib/index.json", "图标库为空（P8 起图标序列与干扰卡需要 icon_lib）")


def main() -> int:
    parser = argparse.ArgumentParser(description="焦点冲锋配置与内容校验")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent,
                        help="工程根目录，默认脚本上级")
    args = parser.parse_args()
    v = Validator(args.root.resolve())
    v.run()
    for msg in v.warnings:
        print(msg)
    for msg in v.errors:
        print(msg)
    print(f"校验 JSON {len(v.seen_json)} 个，序列 {v.sequence_count} 条；"
          f"错误 {len(v.errors)}，警告 {len(v.warnings)}")
    return 1 if v.errors else 0


if __name__ == "__main__":
    sys.exit(main())
