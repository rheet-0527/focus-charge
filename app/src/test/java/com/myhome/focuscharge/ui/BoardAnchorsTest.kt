package com.myhome.focuscharge.ui

import com.myhome.focuscharge.core.BoardLayoutStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** P13：棋盘锚点几何——方阵坐标精确、圆环不重叠、蜂巢错落、花瓣退化安全。 */
class BoardAnchorsTest {

    private fun anchors(style: BoardLayoutStyle, rows: Int, cols: Int): Triple<List<Pair<Float, Float>>, Float, Float> =
        BoardAnchors.compute(style, rows, cols, cell = 44f, gap = 8f)

    @Test
    fun `方阵锚点数量等于格子数且首格中心在左上`() {
        val (pts, w, h) = anchors(BoardLayoutStyle.GRID, 3, 4)
        assertEquals(12, pts.size)
        // 首格中心 = (cell/2, cell/2) = (22, 22)
        assertEquals(22f, pts[0].first, 0.01f)
        assertEquals(22f, pts[0].second, 0.01f)
        // 棋盘宽高 = cols*cell+(cols-1)*gap = 4*44+3*8 = 200；高 = 3*44+2*8 = 148
        assertEquals(200f, w, 0.01f)
        assertEquals(148f, h, 0.01f)
    }

    @Test
    fun `圆环锚点互不重叠且围成一圈`() {
        val (pts, _, _) = anchors(BoardLayoutStyle.RING, 3, 4) // 12 格
        assertEquals(12, pts.size)
        // 圆心为所有点均值
        val cx = pts.map { it.first }.average().toFloat()
        val cy = pts.map { it.second }.average().toFloat()
        val radii = pts.map { hypot((it.first - cx).toDouble(), (it.second - cy).toDouble()) }
        // 半径接近一致（圆环）
        val maxR = radii.max()
        val minR = radii.min()
        assertTrue("圆环半径应接近一致，max=$maxR min=$minR", maxR - minR < 0.5)
        // 相邻格中心距 >= cell+gap（不重叠）
        val chord = 52f
        for (i in pts.indices) {
            val j = (i + 1) % pts.size
            val d = hypot((pts[i].first - pts[j].first).toDouble(), (pts[i].second - pts[j].second).toDouble())
            assertTrue("相邻格应不重叠，d=$d", d >= chord - 0.01)
        }
    }

    @Test
    fun `蜂巢奇数行水平偏移半格`() {
        val (pts, _, _) = anchors(BoardLayoutStyle.HONEYCOMB, 3, 4)
        assertEquals(12, pts.size)
        val row0x = pts[0].first
        val row1x = pts[4].first // 第 2 行首格
        val offset = (44f + 8f) / 2f // (cell+gap)/2 = 26
        assertEquals(row0x + offset, row1x, 0.01f)
    }

    @Test
    fun `花瓣风格格数不足时退化为圆环仍返回正确数量`() {
        // 6 格 < 7，petal 退化为 ring
        val (pts, _, _) = anchors(BoardLayoutStyle.PETAL, 2, 3)
        assertEquals(6, pts.size)
        // 12 格 >= 11，走 5 瓣：中心 1 + 每瓣 2 格 + 剩余 1 格补齐 = 12
        val (pts2, _, _) = anchors(BoardLayoutStyle.PETAL, 3, 4)
        assertEquals(12, pts2.size)
    }
}
