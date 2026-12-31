#!/usr/bin/env python3
"""校验器自身的回归测试：正例 + 6 类负例，全部在临时副本上跑。"""
from __future__ import annotations

import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from validate_content import Validator  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent


class ValidatorTest(unittest.TestCase):
    """覆盖配置表、题库、对比度、版本与资源引用的真实报错能力。"""

    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="focus_charge_test_"))
        shutil.copytree(ROOT / "app/src/main/assets", self.tmp / "app/src/main/assets")
        (self.tmp / "app").mkdir(exist_ok=True)
        shutil.copy2(ROOT / "app/build.gradle.kts", self.tmp / "app/build.gradle.kts")

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp)

    def run_validator(self) -> Validator:
        v = Validator(self.tmp)
        v.run()
        return v

    def test_positive(self) -> None:
        v = self.run_validator()
        self.assertEqual(v.errors, [], "\n".join(v.errors))
        self.assertEqual(v.warnings, [], "\n".join(v.warnings))
        self.assertEqual(v.sequence_count, 71)

    def test_distractor_pool_warning(self) -> None:
        rel = "content_packs/pack_chinese/sequences.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["sequences"] = [doc["sequences"][0]]
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        # P8：icon_lib 已填充，需同时清空图标库才能让单题包真正缺少干扰卡
        icon_index = self.tmp / "app/src/main/assets/icon_lib/index.json"
        icon_index.write_text(json.dumps({"version": "1.0.0", "groups": []}), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("干扰卡池" in w for w in v.warnings), v.warnings)

    def test_item_duplicate_and_length(self) -> None:
        rel = "content_packs/pack_chinese/sequences.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["sequences"][0]["items"] = ["床前明月光", "床前明月光", "举头望明月", "低头思故乡"]
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("重复项" in e for e in v.errors), v.errors)

        doc["sequences"][0]["items"] = ["一二三四五六七八九十十一十二", "疑是地上霜", "举头望明月", "低头思故乡"]
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("超长" in e for e in v.errors), v.errors)

    def test_theme_contrast(self) -> None:
        rel = "config/theme_config.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        warm = next(t for t in doc["themes"] if t["id"] == "warm_terracotta")
        warm["colors"]["card_done_text"] = warm["colors"]["card_done"]
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("完成态文字对比度" in e for e in v.errors), v.errors)

    def test_version_mismatch(self) -> None:
        path = self.tmp / "app/src/main/assets/config/app_config.json"
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["app_version"] = "9.9.9"
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("app_version" in e for e in v.errors), v.errors)

    def test_orphan_pack_dir(self) -> None:
        (self.tmp / "app/src/main/assets/content_packs/pack_extra").mkdir()
        v = self.run_validator()
        self.assertTrue(any("未注册到 content_registry" in e for e in v.errors), v.errors)

    def test_missing_achievement_icon(self) -> None:
        (self.tmp / "app/src/main/assets/ui/icon/ach_first.png").unlink()
        v = self.run_validator()
        self.assertTrue(any("图标不存在" in e for e in v.errors), v.errors)

    def test_placeholder_achievement_icon(self) -> None:
        # 1x1 透明 PNG（P1 占位图尺寸）：P7 起应报错
        tiny = bytes.fromhex(
            "89504e470d0a1a0a0000000d4948445200000001000000010806000000"
            "1f15c4890000000d49444154789c6360000000020001e221bc33000000"
            "0049454e44ae426082"
        )
        (self.tmp / "app/src/main/assets/ui/icon/ach_first.png").write_bytes(tiny)
        v = self.run_validator()
        self.assertTrue(any("占位图" in e for e in v.errors), v.errors)

    def test_achievement_bad_condition(self) -> None:
        path = self.tmp / "app/src/main/assets/config/achievement_config.json"
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["achievements"][0]["condition"] = {"type": "no_such_type"}
        doc["achievements"][2]["condition"] = {"type": "level_clear", "level_id": "nope"}
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("未知成就条件类型" in e for e in v.errors), v.errors)
        self.assertTrue(any("不存在的难度 id" in e for e in v.errors), v.errors)

    def test_missing_sound(self) -> None:
        (self.tmp / "app/src/main/assets/sound/click_ok.ogg").unlink()
        v = self.run_validator()
        self.assertTrue(any("音效缺失" in e for e in v.errors), v.errors)

    # ---------- P8：内容包 / 图标库 ----------
    def test_empty_static_pack(self) -> None:
        rel = "content_packs/pack_english/sequences.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["sequences"] = []
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("题库为空" in e for e in v.errors), v.errors)

    def test_icon_lib_missing_file(self) -> None:
        (self.tmp / "app/src/main/assets/icon_lib/life/seed.png").unlink()
        v = self.run_validator()
        self.assertTrue(any("图标文件不存在" in e for e in v.errors), v.errors)

    def test_icon_lib_placeholder(self) -> None:
        tiny = bytes.fromhex(
            "89504e470d0a1a0a0000000d4948445200000001000000010806000000"
            "1f15c4890000000d49444154789c6360000000020001e221bc33000000"
            "0049454e44ae426082"
        )
        (self.tmp / "app/src/main/assets/icon_lib/life/seed.png").write_bytes(tiny)
        v = self.run_validator()
        self.assertTrue(any("占位图" in e for e in v.errors), v.errors)

    def test_sequence_item_missing_icon(self) -> None:
        rel = "content_packs/pack_icon_seq/sequences.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["sequences"][0]["items"][0]["image"] = "icon_lib/life/no_such_icon.png"
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("item 图标不存在" in e for e in v.errors), v.errors)

    def test_image_type_requires_image(self) -> None:
        rel = "content_packs/pack_icon_seq/sequences.json"
        path = self.tmp / "app/src/main/assets" / rel
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["sequences"][0]["items"][0] = "种子"
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(any("item_type=image" in e for e in v.errors), v.errors)

    def test_update_manifest_url_must_be_https(self) -> None:
        # P10：在线升级清单地址必须是 HTTPS，防明文地址被中间人替换
        path = self.tmp / "app/src/main/assets/config/app_config.json"
        doc = json.loads(path.read_text(encoding="utf-8"))
        doc["update_manifest_url"] = "http://github.com/rheet-0527/focus-charge/releases/latest/download/version.json"
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(
            any("update_manifest_url" in e and "不匹配模式" in e for e in v.errors), v.errors
        )

    def test_update_manifest_url_optional(self) -> None:
        # P10：旧配置没有该字段应仍然合法（删除字段 = 不启用更新检查），非法类型要报错
        path = self.tmp / "app/src/main/assets/config/app_config.json"
        doc = json.loads(path.read_text(encoding="utf-8"))
        url = doc.pop("update_manifest_url")
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertEqual(v.errors, [], "\n".join(v.errors))
        self.assertEqual(v.warnings, [], "\n".join(v.warnings))

        doc["update_manifest_url"] = 123
        path.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
        v = self.run_validator()
        self.assertTrue(
            any("update_manifest_url" in e and "应为 string" in e for e in v.errors), v.errors
        )
        self.assertTrue(url.startswith("https://"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
