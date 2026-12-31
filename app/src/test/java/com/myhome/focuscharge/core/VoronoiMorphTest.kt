package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/** P15：方阵 → 拼圆过渡几何——起点居中/缩放、终点等于原多边形、t=0 为正方形轮廓、中心线性插值。 */
class VoronoiMorphTest {

    @Test
    fun `方阵起点居中于圆容器`() {
        val grid = VoronoiMorph.gridLayout(rows = 2, cols = 2, cell = 40f, gap = 8f, diameter = 200f)
        assertEquals(4, grid.centers.size)
        // 方阵宽高 = 2*40+8 = 88，居中后左上角偏移 (200-88)/2 = 56
        assertEquals(76f, grid.centers[0].first, 0.01f)
        assertEquals(76f, grid.centers[0].second, 0.01f)
        assertEquals(124f, grid.centers[1].first, 0.01f)
        assertEquals(124f, grid.centers[3].second, 0.01f)
        assertEquals(40f, grid.cell, 0.01f)
    }

    @Test
    fun `方阵超出圆直径时整体等比缩小且不越界`() {
        val d = 200f
        val grid = VoronoiMorph.gridLayout(rows = 4, cols = 6, cell = 60f, gap = 8f, diameter = d)
        assertEquals(24, grid.centers.size)
        // 6*60+5*8 = 400 → 缩放 0.5 → 格 30、间距 4，总宽 200
        assertEquals(30f, grid.cell, 0.01f)
        val half = grid.cell / 2f
        grid.centers.forEach { (x, y) ->
            assertTrue("方阵越界 x=$x", x - half >= -0.01f && x + half <= d + 0.01f)
            assertTrue("方阵越界 y=$y", y - half >= -0.01f && y + half <= d + 0.01f)
        }
    }

    @Test
    fun `进度为 1 时顶点等于原 Voronoi 多边形`() {
        val board = VoronoiGeometry.partition(n = 12, diameter = 300f, seed = 7)
        val grid = VoronoiMorph.gridLayout(3, 4, 50f, 8f, 300f)
        board.cells.forEachIndexed { i, cell ->
            val polar = VoronoiMorph.polarOf(cell)
            val pts = VoronoiMorph.vertices(polar, grid.centers[i], grid.cell, t = 1f)
            assertEquals(cell.polygon.size, pts.size)
            cell.polygon.forEachIndexed { k, p ->
                assertEquals(p.first, pts[k].first, 0.05f)
                assertEquals(p.second, pts[k].second, 0.05f)
            }
        }
    }

    @Test
    fun `进度为 0 时顶点落在以方阵格中心为心的正方形边界上`() {
        val board = VoronoiGeometry.partition(n = 9, diameter = 240f, seed = 3)
        val grid = VoronoiMorph.gridLayout(3, 3, 60f, 10f, 240f)
        val half = grid.cell / 2f
        board.cells.forEachIndexed { i, cell ->
            val polar = VoronoiMorph.polarOf(cell)
            val from = grid.centers[i]
            val pts = VoronoiMorph.vertices(polar, from, grid.cell, t = 0f)
            pts.forEach { (x, y) ->
                val cheb = max(abs(x - from.first), abs(y - from.second))
                assertEquals("t=0 应落在正方形边界", half, cheb, 0.05f)
            }
        }
    }

    @Test
    fun `中心随进度线性插值且端点准确`() {
        val board = VoronoiGeometry.partition(n = 6, diameter = 200f, seed = 11)
        val grid = VoronoiMorph.gridLayout(2, 3, 50f, 8f, 200f)
        board.cells.forEachIndexed { i, cell ->
            val polar = VoronoiMorph.polarOf(cell)
            val from = grid.centers[i]
            val c0 = VoronoiMorph.center(polar, from, 0f)
            val c1 = VoronoiMorph.center(polar, from, 1f)
            val mid = VoronoiMorph.center(polar, from, 0.5f)
            assertEquals(from.first, c0.first, 0.01f)
            assertEquals(from.second, c0.second, 0.01f)
            assertEquals(cell.centroid.first, c1.first, 0.01f)
            assertEquals(cell.centroid.second, c1.second, 0.01f)
            assertEquals((from.first + cell.centroid.first) / 2f, mid.first, 0.01f)
            assertEquals((from.second + cell.centroid.second) / 2f, mid.second, 0.01f)
        }
    }

    @Test
    fun `进度越界会被钳制到 0 与 1`() {
        val board = VoronoiGeometry.partition(n = 4, diameter = 160f, seed = 5)
        val grid = VoronoiMorph.gridLayout(2, 2, 40f, 8f, 160f)
        val cell = board.cells[0]
        val polar = VoronoiMorph.polarOf(cell)
        val low = VoronoiMorph.vertices(polar, grid.centers[0], grid.cell, t = -2f)
        val zero = VoronoiMorph.vertices(polar, grid.centers[0], grid.cell, t = 0f)
        val high = VoronoiMorph.vertices(polar, grid.centers[0], grid.cell, t = 9f)
        val one = VoronoiMorph.vertices(polar, grid.centers[0], grid.cell, t = 1f)
        assertEquals(zero, low)
        assertEquals(one, high)
    }
}
