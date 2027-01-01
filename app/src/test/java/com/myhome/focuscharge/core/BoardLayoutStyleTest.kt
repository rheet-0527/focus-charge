package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P13：棋盘整体排布风格——四种风格按序号轮换、主题绑定、负数安全。 */
class BoardLayoutStyleTest {

    @Test
    fun `五种排布风格按序号循环轮换`() {
        assertEquals(BoardLayoutStyle.GRID, BoardLayoutStyle.forIndex(0))
        assertEquals(BoardLayoutStyle.RING, BoardLayoutStyle.forIndex(1))
        assertEquals(BoardLayoutStyle.HONEYCOMB, BoardLayoutStyle.forIndex(2))
        assertEquals(BoardLayoutStyle.PETAL, BoardLayoutStyle.forIndex(3))
        assertEquals(BoardLayoutStyle.VORONOI, BoardLayoutStyle.forIndex(4))
        assertEquals(BoardLayoutStyle.GRID, BoardLayoutStyle.forIndex(5))
        assertEquals(5, BoardLayoutStyle.count)
    }

    @Test
    fun `负数与超大序号也能安全回绕`() {
        assertEquals(BoardLayoutStyle.VORONOI, BoardLayoutStyle.forIndex(-1))
        assertEquals(BoardLayoutStyle.PETAL, BoardLayoutStyle.forIndex(-2))
        assertEquals(BoardLayoutStyle.GRID, BoardLayoutStyle.forIndex(-5))
        assertEquals(BoardLayoutStyle.RING, BoardLayoutStyle.forIndex(1001))
    }

    @Test
    fun `每个风格都有非空且互不相同的中文标签`() {
        val labels = BoardLayoutStyle.values().map { it.label }
        assertEquals(BoardLayoutStyle.count, labels.size)
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `主题绑定映射到对应排布且未知主题回退方阵`() {
        assertEquals(BoardLayoutStyle.VORONOI, BoardLayoutStyle.bind("default_dark"))
        assertEquals(BoardLayoutStyle.VORONOI, BoardLayoutStyle.bind("default_light"))
        assertEquals(BoardLayoutStyle.HONEYCOMB, BoardLayoutStyle.bind("lab"))
        assertEquals(BoardLayoutStyle.HONEYCOMB, BoardLayoutStyle.bind("tech"))
        assertEquals(BoardLayoutStyle.PETAL, BoardLayoutStyle.bind("ink"))
        assertEquals(BoardLayoutStyle.PETAL, BoardLayoutStyle.bind("history"))
        assertEquals(BoardLayoutStyle.VORONOI, BoardLayoutStyle.bind("warm_terracotta"))
        assertEquals(BoardLayoutStyle.HONEYCOMB, BoardLayoutStyle.bind("forest"))
        assertEquals(BoardLayoutStyle.GRID, BoardLayoutStyle.bind("unknown_theme"))
        assertEquals(BoardLayoutStyle.GRID, BoardLayoutStyle.bind(""))
    }
}
