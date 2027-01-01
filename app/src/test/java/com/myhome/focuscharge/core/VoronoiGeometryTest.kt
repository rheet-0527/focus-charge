package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sqrt

/** P14/P18：等面积蜂窝拼圆——块数正确、每块全等、形心在圆内、点击不串块、确定性可复现。 */
class VoronoiGeometryTest {

    private val sizes = listOf(4, 6, 9, 12, 16, 20, 25, 30, 36, 49, 64)

    @Test
    fun `分割块数等于请求数量且每块多边形至少三个顶点`() {
        val board = VoronoiGeometry.partition(n = 12, diameter = 400f, seed = 42)
        assertEquals(12, board.cells.size)
        board.cells.forEach { cell ->
            assertTrue("块 ${cell.index} 多边形顶点过少", cell.polygon.size >= 3)
        }
    }

    @Test
    fun `每块形心都落在圆形内部`() {
        val diameter = 400f
        val r = diameter / 2f
        val board = VoronoiGeometry.partition(n = 12, diameter = diameter, seed = 7)
        board.cells.forEach { cell ->
            val dx = cell.centroid.first - r
            val dy = cell.centroid.second - r
            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble())
            assertTrue("形心超出圆外 dist=$dist", dist <= r + 0.5)
        }
    }

    @Test
    fun `相同种子可复现相同分割`() {
        val a = VoronoiGeometry.partition(12, 400f, seed = 99)
        val b = VoronoiGeometry.partition(12, 400f, seed = 99)
        assertEquals(a.cells.size, b.cells.size)
        for (i in a.cells.indices) {
            assertEquals(a.cells[i].centroid, b.cells[i].centroid)
            assertEquals(a.cells[i].polygon.size, b.cells[i].polygon.size)
        }
    }

    @Test
    fun `单块退化时仍返回一块完整圆`() {
        val board = VoronoiGeometry.partition(1, 200f, seed = 1)
        assertEquals(1, board.cells.size)
        assertEquals(200f, board.diameter, 0.01f)
        assertTrue(board.cells[0].polygon.size >= 32)
    }

    @Test
    fun `不同种子产生不同的分割`() {
        val a = VoronoiGeometry.partition(12, 400f, seed = 1)
        val b = VoronoiGeometry.partition(12, 400f, seed = 2)
        val aCentroids = a.cells.map { it.centroid }
        val bCentroids = b.cells.map { it.centroid }
        assertTrue("不同种子应产生不同旋转角", aCentroids != bCentroids)
    }

    @Test
    fun `P18 所有块面积完全相等`() {
        sizes.forEach { n ->
            val board = VoronoiGeometry.partition(n, 400f, seed = n * 31 + 4)
            val areas = board.cells.map { polygonArea(it.polygon) }
            val ratio = areas.max() / areas.min()
            assertTrue("n=$n 面积比过大 ratio=$ratio", ratio <= 1.02f)
        }
    }

    @Test
    fun `P18 所有块内切半径一致且足够大`() {
        sizes.forEach { n ->
            val diameter = 400f
            val board = VoronoiGeometry.partition(n, diameter, seed = n * 31 + 4)
            val eqR = sqrt((PI * (diameter / 2f) * (diameter / 2f) / n) / PI.toFloat())
            val radii = board.cells.map { inscribedRadius(it) }
            assertTrue("n=$n 最小内切半径过小 ${radii.min()} / 均等值 $eqR", radii.min() >= eqR * 0.50f)
            assertTrue("n=$n 内切半径不均 ${radii.max()} / ${radii.min()}", radii.max() / radii.min() <= 1.02f)
        }
    }

    @Test
    fun `P18 所有顶点都落在圆形画布内`() {
        listOf(2, 7, 12, 19, 20, 36, 64).forEach { n ->
            val diameter = 400f
            val r = diameter / 2f
            val board = VoronoiGeometry.partition(n, diameter, seed = n * 17)
            board.cells.forEach { cell ->
                cell.polygon.forEach { (x, y) ->
                    val d = hypot((x - r).toDouble(), (y - r).toDouble())
                    assertTrue("n=$n 块 ${cell.index} 顶点越出圆形 d=$d", d <= r + 0.5)
                }
            }
        }
    }

    @Test
    fun `P18 多边形互不重叠_块内任意采样点唯一命中本块`() {
        val diameter = 300f
        val board = VoronoiGeometry.partition(12, diameter, seed = 42)
        var checked = 0
        var y = 2f
        while (y < diameter - 2f) {
            var x = 2f
            while (x < diameter - 2f) {
                val hit = VoronoiHitTest.find(board.cells, x, y, maxDistance = 0f)
                if (hit >= 0) {
                    assertTrue("点 ($x,$y) 命中了错误块 $hit", VoronoiHitTest.contains(board.cells[hit].polygon, x, y))
                    checked++
                }
                x += 7f
            }
            y += 7f
        }
        assertTrue("有效采样过少 checked=$checked", checked > 500)
    }

    @Test
    fun `P18 块间细缝退化到最近形心且远处不命中`() {
        val diameter = 320f
        val board = VoronoiGeometry.partition(20, diameter, seed = 9)
        val maxDist = diameter * 0.16f
        // 取一对相邻块：形心连线中点落在细缝中，应命中这两块之一（不会误触第三块）
        val a = board.cells[0]
        val nearest = board.cells.drop(1).minBy { cell ->
            hypot((cell.centroid.first - a.centroid.first).toDouble(), (cell.centroid.second - a.centroid.second).toDouble())
        }
        val mx = (a.centroid.first + nearest.centroid.first) / 2f
        val my = (a.centroid.second + nearest.centroid.second) / 2f
        val hit = VoronoiHitTest.find(board.cells, mx, my, maxDistance = maxDist)
        assertTrue("细缝命中了无关块 hit=$hit", hit == a.index || hit == nearest.index)
        assertEquals(-1, VoronoiHitTest.find(board.cells, -60f, -60f, maxDistance = maxDist))
    }

    private fun polygonArea(pts: List<Pair<Float, Float>>): Float {
        var twice = 0f
        for (i in pts.indices) {
            val (x0, y0) = pts[i]
            val (x1, y1) = pts[(i + 1) % pts.size]
            twice += x0 * y1 - x1 * y0
        }
        return kotlin.math.abs(twice) / 2f
    }

    private fun inscribedRadius(cell: VoronoiCell): Float {
        val (cx, cy) = cell.centroid
        val pts = cell.polygon
        var best = Float.MAX_VALUE
        for (i in pts.indices) {
            val (ax, ay) = pts[i]
            val (bx, by) = pts[(i + 1) % pts.size]
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq <= 1e-6f) 0f else (((cx - ax) * dx + (cy - ay) * dy) / lenSq).coerceIn(0f, 1f)
            val d = hypot((cx - ax - t * dx).toDouble(), (cy - ay - t * dy).toDouble()).toFloat()
            if (d < best) best = d
        }
        return best
    }
}
