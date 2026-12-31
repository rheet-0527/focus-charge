package com.myhome.focuscharge.core

import com.myhome.focuscharge.content.GeneratorSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** P5：数字生成器读取 pack_number.generator 参数（start/step/order）。 */
class NumberGeneratorTest {

    @Test
    fun `无生成器配置回退 1 到 N`() {
        val targets = NumberGenerator.targets(12, null)
        assertEquals((1..12).map { it.toString() }, targets.map { it.text })
        assertEquals((1..12).map { "t$it" }, targets.map { it.id })
        assertEquals((0 until 12).toList(), targets.map { it.orderIndex })
    }

    @Test
    fun `按 start step order 生成等差序列`() {
        val asc = NumberGenerator.targets(
            12,
            GeneratorSpec("schulte_number", mapOf("start" to 5.0, "step" to 5.0, "order" to "asc")),
        )
        assertEquals((1..12).map { (it * 5).toString() }, asc.map { it.text })
        assertEquals((1..12).map { "t$it" }, asc.map { it.id })

        val desc = NumberGenerator.targets(
            12,
            GeneratorSpec("schulte_number", mapOf("start" to 5.0, "step" to 5.0, "order" to "desc")),
        )
        assertEquals((12 downTo 1).map { (it * 5).toString() }, desc.map { it.text })
        assertEquals((1..12).map { "t$it" }, desc.map { it.id })
    }

    @Test
    fun `未知生成器与非法参数回退安全值`() {
        val unknown = NumberGenerator.targets(9, GeneratorSpec("magic", mapOf("start" to 100.0)))
        assertEquals((1..9).map { it.toString() }, unknown.map { it.text })

        val badStep = NumberGenerator.targets(
            6,
            GeneratorSpec("schulte_number", mapOf("start" to 10.0, "step" to 0.0)),
        )
        assertEquals(listOf("10", "11", "12", "13", "14", "15"), badStep.map { it.text })
    }

    @Test
    fun `生成目标可并入棋盘且种子可复现`() {
        val targets = NumberGenerator.targets(
            25,
            GeneratorSpec("schulte_number", mapOf("start" to 1.0, "step" to 1.0, "order" to "asc")),
        )
        val board = BoardGenerator.buildBoard(targets, emptyList(), Random(42))
        val sameSeed = BoardGenerator.buildBoard(targets, emptyList(), Random(42))
        assertEquals(25, board.size)
        assertEquals(25, board.map { it.text }.toSet().size)
        assertEquals(board.map { it.id }, sameSeed.map { it.id })
        assertEquals(board.map { it.text }, sameSeed.map { it.text })
        assertTrue(board.all { it.kind == CardKind.TARGET })
    }
}
