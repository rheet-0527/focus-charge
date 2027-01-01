package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P13：可交互元素形状风格——五种风格按序号轮换、主题绑定、负数安全。 */
class ShapeStyleTest {

    @Test
    fun `五种风格按序号循环轮换`() {
        assertEquals(ShapeStyle.SQUARE, ShapeStyle.forIndex(0))
        assertEquals(ShapeStyle.CIRCLE, ShapeStyle.forIndex(1))
        assertEquals(ShapeStyle.HEX, ShapeStyle.forIndex(2))
        assertEquals(ShapeStyle.BLOSSOM, ShapeStyle.forIndex(3))
        assertEquals(ShapeStyle.PEBBLE, ShapeStyle.forIndex(4))
        assertEquals(ShapeStyle.SQUARE, ShapeStyle.forIndex(5))
        assertEquals(5, ShapeStyle.count)
    }

    @Test
    fun `负数与超大序号也能安全回绕`() {
        assertEquals(ShapeStyle.PEBBLE, ShapeStyle.forIndex(-1))
        assertEquals(ShapeStyle.BLOSSOM, ShapeStyle.forIndex(-2))
        assertEquals(ShapeStyle.SQUARE, ShapeStyle.forIndex(-5))
        assertEquals(ShapeStyle.CIRCLE, ShapeStyle.forIndex(1001))
    }

    @Test
    fun `每个风格都有非空且互不相同的中文标签`() {
        val labels = ShapeStyle.values().map { it.label }
        assertEquals(ShapeStyle.count, labels.size)
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `主题绑定映射到对应形状且未知主题回退有机圆角`() {
        assertEquals(ShapeStyle.CIRCLE, ShapeStyle.bind("default_dark"))
        assertEquals(ShapeStyle.CIRCLE, ShapeStyle.bind("default_light"))
        assertEquals(ShapeStyle.HEX, ShapeStyle.bind("lab"))
        assertEquals(ShapeStyle.BLOSSOM, ShapeStyle.bind("tech"))
        assertEquals(ShapeStyle.HEX, ShapeStyle.bind("forest"))
        assertEquals(ShapeStyle.PEBBLE, ShapeStyle.bind("ink"))
        assertEquals(ShapeStyle.PEBBLE, ShapeStyle.bind("history"))
        // 暖陶默认用卵石（与拼圆棋盘绑定），未知主题回退到有机圆角
        assertEquals(ShapeStyle.PEBBLE, ShapeStyle.bind("warm_terracotta"))
        assertEquals(ShapeStyle.SQUARE, ShapeStyle.bind("unknown_theme"))
        assertEquals(ShapeStyle.SQUARE, ShapeStyle.bind(""))
    }
}
