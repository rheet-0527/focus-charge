package com.myhome.focuscharge.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OrganicGeometryTest {

    @Test
    fun `同一 id 的顶点完全确定且不同 id 形状各异`() {
        val a = OrganicGeometry.vertices("t1", 100f, 100f, 0.1f)
        val b = OrganicGeometry.vertices("t1", 100f, 100f, 0.1f)
        val c = OrganicGeometry.vertices("t2", 100f, 100f, 0.1f)
        assertEquals(a, b)
        assertTrue("不同卡片轮廓应不同", a != c)
        assertEquals(16, a.size)
    }

    @Test
    fun `顶点落在卡片内且四边都被覆盖不裁切内容`() {
        for (i in 1..64) {
            val pts = OrganicGeometry.vertices("t$i", 96f, 96f, 0.1f)
            assertTrue("t$i 越界: $pts", pts.all { it.x in 0f..96f && it.y in 0f..96f })
            assertTrue("t$i 未覆盖上边", pts.any { it.y <= 96f * 0.06f })
            assertTrue("t$i 未覆盖左边", pts.any { it.x <= 96f * 0.06f })
            assertTrue("t$i 未覆盖右边", pts.any { it.x >= 96f * 0.94f })
            assertTrue("t$i 未覆盖下边", pts.any { it.y >= 96f * 0.94f })
        }
    }

    @Test
    fun `宽卡片轮廓覆盖完整左右边界且平滑中点数量匹配`() {
        val pts = OrganicGeometry.vertices("level-warmup", 320f, 72f, 0.055f)
        assertTrue("长条越界: $pts", pts.all { it.x in 0f..320f && it.y in 0f..72f })
        assertTrue("左侧过度内切: $pts", pts.any { it.x <= 6f })
        assertTrue("右侧过度内切: $pts", pts.any { it.x >= 314f })
        assertEquals(pts.size, OrganicGeometry.smoothMidpoints(pts).size)
        assertTrue(pts.all { abs(it.y - 36f) <= 36f })
    }
}
