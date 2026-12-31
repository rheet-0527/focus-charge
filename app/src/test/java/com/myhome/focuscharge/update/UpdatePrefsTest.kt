package com.myhome.focuscharge.update

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** P10：更新节流状态文件读写、损坏回退。 */
class UpdatePrefsTest {
    private val dir: File = Files.createTempDirectory("focus_prefs_test").toFile()
    private val file = File(dir, "update_state.json")

    @Test
    fun `无文件时返回默认状态`() {
        assertEquals(UpdatePrefsState(0L, 0), UpdatePrefs(file).load())
    }

    @Test
    fun `保存后可读回且损坏内容回退默认`() {
        val prefs = UpdatePrefs(file)
        prefs.save(UpdatePrefsState(lastCheckMs = 1_777_000_000_000L, skippedVersionCode = 5))
        assertEquals(UpdatePrefsState(1_777_000_000_000L, 5), prefs.load())

        file.writeText("{不是 JSON", Charsets.UTF_8)
        assertEquals(UpdatePrefsState(0L, 0), prefs.load())
        file.deleteRecursively()
    }
}
