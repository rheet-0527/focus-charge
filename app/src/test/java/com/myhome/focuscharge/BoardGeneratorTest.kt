package com.myhome.focuscharge

import com.myhome.focuscharge.core.BoardGenerator
import com.myhome.focuscharge.core.CardItem
import com.myhome.focuscharge.core.CardKind
import com.myhome.focuscharge.core.DifficultyMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** P3：棋盘全覆盖、无重复、确定性洗牌与干扰卡约束。 */
class BoardGeneratorTest {
    private fun mapper(): DifficultyMapper {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return DifficultyMapper(File(dir, "app/src/main/assets/config/difficulty_config.json").readText(Charsets.UTF_8))
    }

    @Test
    fun `六档数字棋盘全覆盖且无重复`() {
        mapper().levels.forEach { level ->
            val board = BoardGenerator.numberBoard(level.cellCount, Random(2026))
            assertEquals(level.cellCount, board.size)
            assertEquals((1..level.cellCount).map { it.toString() }.toSet(), board.map { it.text }.toSet())
            assertEquals(level.cellCount, board.map { it.id }.toSet().size)
            assertTrue(board.all { it.kind == CardKind.TARGET })
            assertEquals((0 until level.cellCount).toSet(), board.map { it.orderIndex }.toSet())
        }
    }

    @Test
    fun `相同种子棋盘一致不同种子通常不同`() {
        val a = BoardGenerator.numberBoard(25, Random(42))
        val b = BoardGenerator.numberBoard(25, Random(42))
        val c = BoardGenerator.numberBoard(25, Random(43))
        assertEquals(a.map { it.id }, b.map { it.id })
        assertNotEquals(a.map { it.id }, c.map { it.id })
    }

    @Test
    fun `干扰卡补齐到格数且不与目标重复`() {
        val targets = listOf(
            CardItem("q1", "床前明月光", orderIndex = 0),
            CardItem("q2", "疑是地上霜", orderIndex = 1),
        )
        val distractors = listOf(
            CardItem("d1", "举头望明月", kind = CardKind.DISTRACTOR),
            CardItem("d2", "低头思故乡", kind = CardKind.DISTRACTOR),
            CardItem("d3", "春眠不觉晓", kind = CardKind.DISTRACTOR),
        )
        val board = BoardGenerator.buildBoard(targets, distractors, Random(7))
        assertEquals(5, board.size)
        assertEquals(5, board.map { it.id }.toSet().size)
        assertEquals(2, board.count { it.kind == CardKind.TARGET })
        assertEquals(3, board.count { it.kind == CardKind.DISTRACTOR })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝干扰卡文本与目标卡重复`() {
        BoardGenerator.buildBoard(
            listOf(CardItem("q1", "床前明月光")),
            listOf(CardItem("d1", "床前明月光", kind = CardKind.DISTRACTOR)),
            Random(1),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝棋盘卡片 id 重复`() {
        BoardGenerator.buildBoard(
            listOf(CardItem("same", "A")),
            listOf(CardItem("same", "B", kind = CardKind.DISTRACTOR)),
            Random(1),
        )
    }
}
