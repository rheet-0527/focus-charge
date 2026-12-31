#!/usr/bin/env python3
"""升级清单生成器回归测试：版本号读取、哈希/大小、写文件、--check 一致性。"""
from __future__ import annotations

import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_update_manifest as mk  # noqa: E402


class MakeUpdateManifestTest(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="update_manifest_test_"))
        (self.tmp / "app").mkdir(parents=True)
        self.write_gradle('versionCode = 3\n        versionName = "1.2.0"\n')
        self.apk = self.tmp / "dist/focus-charge-1.2.0-release.apk"
        self.apk.parent.mkdir(parents=True)
        self.apk.write_bytes(b"abc")

    def tearDown(self) -> None:
        shutil.rmtree(self.tmp, ignore_errors=True)

    def write_gradle(self, body: str) -> None:
        (self.tmp / "app/build.gradle.kts").write_text(body, encoding="utf-8")

    def test_read_version_and_errors(self) -> None:
        self.assertEqual((3, "1.2.0"), mk.read_version('versionCode = 3\nversionName = "1.2.0"'))
        with self.assertRaises(ValueError):
            mk.read_version('versionName = "1.2.0"')
        with self.assertRaises(ValueError):
            mk.read_version('versionCode = 3\nversionName = "1.2"')
        with self.assertRaises(ValueError):
            mk.read_version('versionCode = 0\nversionName = "1.2.0"')

    def test_build_manifest_fields(self) -> None:
        manifest = mk.build_manifest(self.tmp, self.apk, "  修复若干问题\n优化体验  ")
        self.assertEqual(3, manifest["version_code"])
        self.assertEqual("1.2.0", manifest["version_name"])
        self.assertEqual("focus-charge-1.2.0-release.apk", manifest["apk_url"])
        # sha256("abc")
        self.assertEqual("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", manifest["sha256"])
        self.assertEqual(3, manifest["size_bytes"])
        self.assertEqual("修复若干问题\n优化体验", manifest["notes"])
        self.assertNotIn("published_at", manifest)
        with_ts = mk.build_manifest(self.tmp, self.apk, "x", published_at="2026-12-31T00:00:00Z")
        self.assertEqual("2026-12-31T00:00:00Z", with_ts["published_at"])

    def test_build_manifest_missing_apk(self) -> None:
        with self.assertRaises(ValueError):
            mk.build_manifest(self.tmp, self.tmp / "dist/none.apk", "x")

    def test_main_writes_and_check_detects_drift(self) -> None:
        out = self.tmp / "dist/version.json"
        self.assertEqual(0, mk.main(["--root", str(self.tmp), "--apk", str(self.apk), "--notes", "更新说明", "--out", str(out)]))
        doc = json.loads(out.read_text(encoding="utf-8"))
        self.assertEqual("1.2.0", doc["version_name"])
        self.assertEqual("focus-charge-1.2.0-release.apk", doc["apk_url"])
        self.assertTrue(doc["published_at"].endswith("Z"))

        # 与当前 APK / 版本号一致时 --check 通过
        self.assertEqual(0, mk.main(["--root", str(self.tmp), "--apk", str(self.apk), "--check", "--out", str(out)]))

        # APK 内容变了但清单没重生成 → --check 失败
        self.apk.write_bytes(b"abcd")
        self.assertEqual(1, mk.main(["--root", str(self.tmp), "--apk", str(self.apk), "--check", "--out", str(out)]))

        # 版本号变了 → --check 失败
        self.apk.write_bytes(b"abc")
        self.write_gradle('versionCode = 4\nversionName = "1.3.0"\n')
        self.assertEqual(1, mk.main(["--root", str(self.tmp), "--apk", str(self.apk), "--check", "--out", str(out)]))

    def test_main_requires_notes(self) -> None:
        out = self.tmp / "dist/version.json"
        self.assertEqual(1, mk.main(["--root", str(self.tmp), "--apk", str(self.apk), "--out", str(out)]))
        self.assertFalse(out.exists())


if __name__ == "__main__":
    unittest.main(verbosity=2)
