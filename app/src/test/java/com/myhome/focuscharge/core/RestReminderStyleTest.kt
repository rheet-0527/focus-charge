package com.myhome.focuscharge.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** P12：休息提醒造型按触发序号轮换——圆形 → 花瓣 → 六边形 → 卵石，循环且负数安全。 */
class RestReminderStyleTest {

    @Test
    fun `四种造型按序号循环轮换`() {
        assertEquals(RestReminderStyle.CIRCLE, RestReminderStyle.forIndex(0))
        assertEquals(RestReminderStyle.BLOSSOM, RestReminderStyle.forIndex(1))
        assertEquals(RestReminderStyle.HEX, RestReminderStyle.forIndex(2))
        assertEquals(RestReminderStyle.PEBBLE, RestReminderStyle.forIndex(3))
        assertEquals(RestReminderStyle.CIRCLE, RestReminderStyle.forIndex(4))
        assertEquals(RestReminderStyle.BLOSSOM, RestReminderStyle.forIndex(5))
        assertEquals(4, RestReminderStyle.count)
    }

    @Test
    fun `负数与超大序号也能安全回绕`() {
        assertEquals(RestReminderStyle.PEBBLE, RestReminderStyle.forIndex(-1))
        assertEquals(RestReminderStyle.HEX, RestReminderStyle.forIndex(-2))
        assertEquals(RestReminderStyle.CIRCLE, RestReminderStyle.forIndex(-4))
        assertEquals(RestReminderStyle.BLOSSOM, RestReminderStyle.forIndex(1001))
    }

    @Test
    fun `每个造型都有非空且互不相同的中文标签`() {
        val labels = RestReminderStyle.values().map { it.label }
        assertEquals(RestReminderStyle.count, labels.size)
        assertTrue(labels.all { it.isNotBlank() })
        assertEquals(labels.size, labels.toSet().size)
    }
}
