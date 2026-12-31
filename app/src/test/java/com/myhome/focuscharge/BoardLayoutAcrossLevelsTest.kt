package com.myhome.focuscharge

import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.utils.ScreenAdapt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P3：六档在 360dp / 412dp 下的 44dp 点击热区与滚动降级。 */
class BoardLayoutAcrossLevelsTest {
    private fun levels(): DifficultyMapper {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return DifficultyMapper(File(dir, "app/src/main/assets/config/difficulty_config.json").readText(Charsets.UTF_8))
    }

    @Test
    fun `360dp 下六档每格都不小于 44dp 且地狱档需要滚动`() {
        levels().levels.forEach { lv ->
            val layout = ScreenAdapt.compute(360, lv.rows, lv.cols, 44, 8, 16)
            assertTrue("${lv.id} cellDp=${layout.cellDp} < 44", layout.cellDp >= 44)
            if (lv.id == "hell") {
                assertTrue(layout.needsScroll)
                assertEquals(4, layout.gapDp)
                assertEquals(380, layout.boardWidthDp)
            }
        }
    }

    @Test
    fun `412dp 下地狱档贴边一屏放下仍满足 44dp`() {
        val layout = ScreenAdapt.compute(412, 8, 8, 44, 8, 16)
        assertEquals(44, layout.cellDp)
        assertEquals(4, layout.gapDp)
        assertEquals(380, layout.boardWidthDp)
        assertFalse(layout.needsScroll)
    }

    @Test
    fun `低档位保持原始 8dp 间距不触发滚动`() {
        val layout = ScreenAdapt.compute(360, 3, 4, 44, 8, 16)
        assertEquals(8, layout.gapDp)
        assertEquals(76, layout.cellDp)
        assertFalse(layout.needsScroll)
    }
}
