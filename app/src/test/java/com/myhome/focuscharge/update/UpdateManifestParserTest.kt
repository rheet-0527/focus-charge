package com.myhome.focuscharge.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P10：更新清单解析、相对 apk_url 解析与展示格式化。 */
class UpdateManifestParserTest {

    private val validJson = """
        {
          "version_code": 3,
          "version_name": "1.2.0",
          "apk_url": "focus-charge-1.2.0-release.apk",
          "sha256": "${"a".repeat(64)}",
          "size_bytes": 1268353,
          "notes": "修复若干问题\n优化体验"
        }
    """.trimIndent()

    @Test
    fun `合法清单完整解析`() {
        val m = UpdateManifestParser.parse(validJson)
        assertEquals(3, m.versionCode)
        assertEquals("1.2.0", m.versionName)
        assertEquals("focus-charge-1.2.0-release.apk", m.apkUrl)
        assertEquals("a".repeat(64), m.sha256)
        assertEquals(1268353L, m.sizeBytes)
        assertEquals("修复若干问题\n优化体验", m.notes)
    }

    @Test
    fun `sha256 接受大写并归一化为小写`() {
        val m = UpdateManifestParser.parse(validJson.replace("a".repeat(64), "A".repeat(64)))
        assertEquals("a".repeat(64), m.sha256)
    }

    @Test
    fun `非法清单给出中文原因`() {
        fun failOf(text: String): String = try {
            UpdateManifestParser.parse(text)
            error("应当解析失败")
        } catch (e: IllegalArgumentException) {
            e.message.orEmpty()
        }
        assertTrue(failOf("[]").contains("JSON 对象"))
        assertTrue(failOf(validJson.replace("\"version_code\": 3", "\"version_code\": 0")).contains("version_code"))
        assertTrue(failOf(validJson.replace("1.2.0", "1.2")).contains("version_name"))
        assertTrue(failOf(validJson.replace("focus-charge-1.2.0-release.apk", "")).contains("apk_url"))
        assertTrue(failOf(validJson.replace("a".repeat(64), "xyz")).contains("sha256"))
        assertTrue(failOf(validJson.replace("1268353", "0")).contains("size_bytes"))
    }

    @Test
    fun `相对 apk_url 解析到清单同目录`() {
        val manifest = "https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json"
        assertEquals(
            "https://github.com/rheet-0527/focus-charge/releases/latest/download/focus-charge-1.2.0-release.apk",
            UpdateManifestParser.resolveApkUrl(manifest, "focus-charge-1.2.0-release.apk"),
        )
        assertEquals(
            "https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json",
            UpdateManifestParser.resolveApkUrl(manifest, "https://github.com/rheet-0527/focus-charge/releases/latest/download/version.json"),
        )
        // 清单地址带查询串时仍按目录拼接
        assertEquals(
            "http://127.0.0.1:8765/focus-charge-test.apk",
            UpdateManifestParser.resolveApkUrl("http://127.0.0.1:8765/version.json?v=2", "focus-charge-test.apk"),
        )
    }

    @Test
    fun `字节与百分比格式化`() {
        assertEquals("512 B", UpdateFormat.formatBytes(512))
        assertEquals("2 KB", UpdateFormat.formatBytes(2048))
        assertEquals("1.2 MB", UpdateFormat.formatBytes(1_268_353))
        assertEquals(25, UpdateFormat.percent(50, 200))
        assertEquals(0, UpdateFormat.percent(50, 0))
        assertEquals(100, UpdateFormat.percent(300, 200))
    }
}
