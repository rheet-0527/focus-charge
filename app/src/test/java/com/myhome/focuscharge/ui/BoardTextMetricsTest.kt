package com.myhome.focuscharge.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P5：文字卡片字号自适应（长条目在小格子里也要能放下，数字保持原字号）。 */
class BoardTextMetricsTest {

    @Test
    fun `纯数字保持 22sp 不受格子尺寸影响`() {
        assertEquals(22f, BoardTextMetrics.fontSizeSp("1", 44), 1e-6f)
        assertEquals(22f, BoardTextMetrics.fontSizeSp("64", 47), 1e-6f)
        assertEquals(22f, BoardTextMetrics.fontSizeSp("12", 102), 1e-6f)
    }

    @Test
    fun `五言诗句在 102dp 格子放大且不超基础字号上限`() {
        val font = BoardTextMetrics.fontSizeSp("床前明月光", 102)
        assertTrue("字号应 > 13sp，实际 $font", font > 13f)
        assertTrue("字号应 <= 17sp，实际 $font", font <= 17f)
        assertTrue("单行宽度应留边距，实际 $font", font * 5 <= 102 * 0.9f + 1e-3f)
    }

    @Test
    fun `十二字长条目在 44dp 格子仍可三行放下`() {
        val text = "一二三四五六七八九十十一"
        val cell = 44
        val font = BoardTextMetrics.fontSizeSp(text, cell)
        assertTrue("字号不应低于 9sp 下限，实际 $font", font >= 9f)
        assertTrue("每行 4 字宽度应 <= 格子宽度，实际 $font", font * 4 <= cell * 0.92f)
        assertTrue("三行高度应 <= 格子高度，实际 $font", font * 3 * 1.2f <= cell * 0.82f)
    }

    @Test
    fun `同格子下文本越长字号越小或相等`() {
        val short = BoardTextMetrics.fontSizeSp("对光", 76)
        val medium = BoardTextMetrics.fontSizeSp("取镜安放", 76)
        val long = BoardTextMetrics.fontSizeSp("实验室制取氧气", 76)
        assertTrue(short >= medium)
        assertTrue(medium >= long)
        assertTrue(long > 0f)
    }

    @Test
    fun `空串与单字符不崩溃`() {
        assertEquals(22f, BoardTextMetrics.fontSizeSp("", 60), 1e-6f)
        assertEquals(16f, BoardTextMetrics.fontSizeSp("甲", 60), 1e-6f)
    }
}
