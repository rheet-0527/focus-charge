package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P14：不规则多边形拼圆——块数正确、形心在圆内、多边形闭合、确定性可复现。 */
class VoronoiGeometryTest {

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
    }

    @Test
    fun `不同种子产生不同的分割`() {
        val a = VoronoiGeometry.partition(12, 400f, seed = 1)
        val b = VoronoiGeometry.partition(12, 400f, seed = 2)
        val aCentroids = a.cells.map { it.centroid }
        val bCentroids = b.cells.map { it.centroid }
        assertTrue("不同种子应产生不同形心分布", aCentroids != bCentroids)
    }
}
