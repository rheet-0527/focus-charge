package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P7：休息提醒计时——只累计活跃时间、只触发一次、暂停缺口钳制、退出清零。 */
class RestReminderTest {

    @Test
    fun `活跃累计到阈值才触发且只触发一次`() {
        val r = RestReminder(5.0)
        assertFalse(r.tick(0.0, active = true))
        assertFalse(r.tick(2000.0, active = true))
        assertFalse(r.tick(4000.0, active = true))
        // 4000 + 1000 = 5000ms 正好达到阈值
        assertTrue(r.tick(5000.0, active = true))
        assertFalse(r.tick(7000.0, active = true))
        assertFalse(r.tick(9000.0, active = true))
        assertTrue(r.isReminded)
        assertEquals(9.0, r.elapsedSec, 1e-9)
    }

    @Test
    fun `非活跃期间不累计且恢复后不会一次性补扣`() {
        val r = RestReminder(5.0)
        r.tick(0.0, true)
        r.tick(1000.0, true)
        assertEquals(1.0, r.elapsedSec, 1e-9)
        assertFalse(r.tick(60000.0, active = false))
        assertEquals(1.0, r.elapsedSec, 1e-9)
        // 恢复后的首个活跃 tick 只建立新的时间锚点，不累计停摆的 59s
        assertFalse(r.tick(61000.0, active = true))
        assertEquals(1.0, r.elapsedSec, 1e-9)
        assertFalse(r.tick(63000.0, active = true))
        assertEquals(3.0, r.elapsedSec, 1e-9)
    }

    @Test
    fun `单次 tick 间隔被钳制到 2 秒防止卡顿后暴冲`() {
        val r = RestReminder(5.0)
        r.tick(0.0, true)
        r.tick(10000.0, true)
        assertEquals(2.0, r.elapsedSec, 1e-9)
        r.tick(10500.0, true)
        assertEquals(2.5, r.elapsedSec, 1e-9)
    }

    @Test
    fun `reset 后重新计时并可再次触发`() {
        val r = RestReminder(3.0)
        r.tick(0.0, true)
        r.tick(1000.0, true)
        r.tick(2000.0, true)
        assertTrue(r.tick(3000.0, true))
        r.reset()
        assertFalse(r.isReminded)
        assertEquals(0.0, r.elapsedSec, 1e-9)
        assertFalse(r.tick(100000.0, true))
        assertFalse(r.tick(101000.0, true))
        assertFalse(r.tick(102000.0, true))
        assertTrue(r.tick(103000.0, true))
    }

    @Test
    fun `时间回拨不产生负累计`() {
        val r = RestReminder(5.0)
        r.tick(5000.0, true)
        r.tick(4000.0, true)
        assertEquals(0.0, r.elapsedSec, 1e-9)
        r.tick(4500.0, true)
        assertEquals(0.5, r.elapsedSec, 1e-9)
    }

    @Test
    fun `阈值非正时首个活跃 tick 立即触发`() {
        val r = RestReminder(0.0)
        assertTrue(r.tick(0.0, true))
        assertFalse(r.tick(100.0, true))
    }
}
