package com.myhome.focuscharge

import com.myhome.focuscharge.utils.ScreenAdapt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证 min_cell_dp=44 约束下的 gap 降级与滚动判定。 */
class ScreenAdaptTest {

    @Test
    fun `360dp 8x8 先收窄间距仍超宽则滚动`() {
        val layout = ScreenAdapt.compute(360, 8, 8, 44, 8, 16)
        assertEquals(44, layout.cellDp)
        assertEquals(4, layout.gapDp)
        assertTrue(layout.needsScroll)
        assertEquals(8 * 44 + 7 * 4, layout.boardWidthDp)
    }

    @Test
    fun `412dp 6x6 保持基础间距且不滚动`() {
        val layout = ScreenAdapt.compute(412, 6, 6, 44, 8, 16)
        assertEquals(56, layout.cellDp)
        assertEquals(8, layout.gapDp)
        assertFalse(layout.needsScroll)
        assertEquals(6 * 56 + 5 * 8, layout.boardWidthDp)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝非法行列`() {
        ScreenAdapt.compute(360, 0, 5, 44, 8, 16)
    }
}
