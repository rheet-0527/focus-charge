package com.myhome.focuscharge

import com.myhome.focuscharge.core.StarCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

/** P3：有效用时含失误惩罚，星级判定含边界。 */
class StarCalculatorTest {
    @Test
    fun `有效用时等于原始用时加失误乘惩罚系数`() {
        assertEquals(12.0, StarCalculator.effectiveTime(8.0, 2, 2.0), 1e-9)
        assertEquals(8.0, StarCalculator.effectiveTime(8.0, 0, 2.0), 1e-9)
    }

    @Test
    fun `阈值含边界得三星二星一星`() {
        val thresholds = 15.0 to 28.0
        assertEquals(3, StarCalculator.stars(15.0, thresholds))
        assertEquals(2, StarCalculator.stars(15.01, thresholds))
        assertEquals(2, StarCalculator.stars(28.0, thresholds))
        assertEquals(1, StarCalculator.stars(28.01, thresholds))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝负惩罚系数`() {
        StarCalculator.effectiveTime(10.0, 1, -1.0)
    }
}
