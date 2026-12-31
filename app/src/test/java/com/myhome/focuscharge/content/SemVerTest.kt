package com.myhome.focuscharge.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P5：min_app_version 用的轻量语义版本比较。 */
class SemVerTest {

    @Test
    fun `数值逐段比较而非字典序`() {
        assertTrue(SemVer.compare("1.10.0", "1.2.0") > 0)
        assertTrue(SemVer.compare("2.0.0", "1.9.9") > 0)
        assertTrue(SemVer.compare("1.2.0", "1.10.0") < 0)
        assertTrue(SemVer.compare("1.0.0", "1.0.0") == 0)
    }

    @Test
    fun `缺失段补零且忽略后缀`() {
        assertEquals(0, SemVer.compare("1.0", "1.0.0"))
        assertEquals(0, SemVer.compare("1.0.0-beta", "1.0.0"))
        assertEquals(0, SemVer.compare("v1.2.3+build5", "1.2.3"))
        assertEquals(1, SemVer.compare("1.0.1", "1.0"))
    }

    @Test
    fun `isAtLeast 覆盖边界`() {
        assertTrue(SemVer.isAtLeast("1.0.0", "1.0.0"))
        assertFalse(SemVer.isAtLeast("1.9.9", "1.10.0"))
        assertTrue(SemVer.isAtLeast("1.10.0", "1.9.9"))
        assertTrue(SemVer.isAtLeast("v1.2.3", "1.2.0"))
    }
}
