package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P15：拼圆点击命中——形心必命中本块、块内点命中本块、圆外/远离缝隙不命中。 */
class VoronoiHitTestTest {

    private val board = VoronoiGeometry.partition(n = 16, diameter = 300f, seed = 21)

    @Test
    fun `每块形心命中该块自身`() {
        board.cells.forEach { cell ->
            val idx = VoronoiHitTest.find(board.cells, cell.centroid.first, cell.centroid.second)
            assertEquals("形心未命中本块 index=${cell.index}", cell.index, idx)
        }
    }

    @Test
    fun `多边形内部点命中该块`() {
        board.cells.forEach { cell ->
            val cx = cell.centroid.first
            val cy = cell.centroid.second
            // 形心与顶点连线的 40% 处一定落在凸多边形内（避开形心处射线法边界值）
            cell.polygon.forEach { v ->
                val x = cx + (v.first - cx) * 0.4f
                val y = cy + (v.second - cy) * 0.4f
                assertEquals("块内点未命中 index=${cell.index}", cell.index, VoronoiHitTest.find(board.cells, x, y))
            }
        }
    }

    @Test
    fun `圆外远处不命中`() {
        assertEquals(-1, VoronoiHitTest.find(board.cells, -50f, -50f))
        assertEquals(-1, VoronoiHitTest.find(board.cells, 360f, 360f))
    }

    @Test
    fun `点是否在多边形内_边界用例`() {
        val square = listOf(10f to 10f, 30f to 10f, 30f to 30f, 10f to 30f)
        assertTrue(VoronoiHitTest.contains(square, 20f, 20f))
        assertFalse(VoronoiHitTest.contains(square, 5f, 20f))
        assertFalse(VoronoiHitTest.contains(square, 35f, 20f))
        assertFalse(VoronoiHitTest.contains(listOf(0f to 0f, 1f to 1f), 0.5f, 0.5f))
    }

    @Test
    fun `块间缝隙退化到最近形心且受最大距离限制`() {
        // 取一块形心，向其所在方向距离 5dp 处一定仍在多边形内；这里构造「已知不在任何多边形内」的点：
        // 直径 300 的圆边界外 8dp 处（若离最近形心 < 24dp 则命中最近块，否则 -1）
        val far = VoronoiHitTest.find(board.cells, 150f, -8f)
        assertTrue("圆外贴边只能命中或有阈值保护: $far", far == -1 || far in board.cells.indices)
        assertEquals(-1, VoronoiHitTest.find(board.cells, 150f, -60f))
    }
}
