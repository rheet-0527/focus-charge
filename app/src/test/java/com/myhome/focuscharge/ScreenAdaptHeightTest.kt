package com.myhome.focuscharge

import com.myhome.focuscharge.utils.ScreenAdapt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P6：横屏/旋屏下的高度约束——既保持 44dp 热区，也在不够时降级为纵向滚动。 */
class ScreenAdaptHeightTest {

    @Test
    fun `横屏 3x4 按可用高度收窄格子且不滚动`() {
        // 465dp 高的横屏，顶栏与预览条约占 230dp：可用高 235dp
        val layout = ScreenAdapt.compute(
            screenWidthDp = 1016,
            rows = 3,
            cols = 4,
            minCellDp = 44,
            baseGapDp = 8,
            horizontalPaddingDp = 16,
            screenHeightDp = 465,
            reservedHeightDp = 230,
        )
        assertEquals(73, layout.cellDp)
        assertEquals(8, layout.gapDp)
        assertEquals(4 * 73 + 3 * 8, layout.boardWidthDp)
        assertEquals(3 * 73 + 2 * 8, layout.boardHeightDp)
        assertFalse(layout.needsScroll)
        assertFalse(layout.needsVerticalScroll)
    }

    @Test
    fun `横屏 8x8 保底 44dp 并需要纵向滚动`() {
        val layout = ScreenAdapt.compute(
            screenWidthDp = 1016,
            rows = 8,
            cols = 8,
            minCellDp = 44,
            baseGapDp = 8,
            horizontalPaddingDp = 16,
            screenHeightDp = 465,
            reservedHeightDp = 230,
        )
        assertEquals(44, layout.cellDp)
        assertEquals(4, layout.gapDp)
        assertEquals(380, layout.boardWidthDp)
        assertEquals(380, layout.boardHeightDp)
        assertFalse(layout.needsScroll)
        assertTrue(layout.needsVerticalScroll)
    }

    @Test
    fun `竖屏即使传入高度仍由宽度决定格子`() {
        val layout = ScreenAdapt.compute(
            screenWidthDp = 465,
            rows = 3,
            cols = 4,
            minCellDp = 44,
            baseGapDp = 8,
            horizontalPaddingDp = 16,
            screenHeightDp = 1016,
            reservedHeightDp = 230,
        )
        assertEquals(102, layout.cellDp)
        assertEquals(4 * 102 + 3 * 8, layout.boardWidthDp)
        assertFalse(layout.needsVerticalScroll)
    }

    @Test
    fun `不传高度时保持 P3 行为不变`() {
        val layout = ScreenAdapt.compute(360, 3, 4, 44, 8, 16)
        assertEquals(76, layout.cellDp)
        assertFalse(layout.needsVerticalScroll)
    }
}
