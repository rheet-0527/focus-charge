package com.myhome.focuscharge

import com.myhome.focuscharge.core.DifficultyMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** P3：难度配置解析与文字条目数映射。 */
class DifficultyMapperTest {
    private fun mapper(): DifficultyMapper {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        val text = File(dir, "app/src/main/assets/config/difficulty_config.json").readText(Charsets.UTF_8)
        return DifficultyMapper(text)
    }

    @Test
    fun `六档解析与格数一致`() {
        val m = mapper()
        assertEquals(6, m.levels.size)
        assertEquals(listOf("warmup", "easy", "normal", "hard", "expert", "hell"), m.levels.map { it.id })
        assertEquals(listOf(12, 20, 25, 36, 49, 64), m.levels.map { it.cellCount })
        m.levels.forEach { level ->
            assertEquals(level.rows * level.cols, level.cellCount)
        }
        assertEquals(2.0, m.timePenaltySec, 1e-9)
        assertEquals(3 to 4, m.level("warmup")!!.previewSec to m.level("easy")!!.previewSec)
        assertEquals("heavy", m.level("hell")!!.disturbProfile)
    }

    @Test
    fun `文字条目数映射首个满足上限的档位`() {
        val m = mapper()
        assertEquals("warmup", m.levelForTextItems(4)!!.id)
        assertEquals("normal", m.levelForTextItems(5)!!.id)
        assertEquals("hard", m.levelForTextItems(6)!!.id)
        assertEquals("expert", m.levelForTextItems(8)!!.id)
        assertNull(m.levelForTextItems(9))
        assertNotNull(m.levelForTextItems(3))
    }
}
