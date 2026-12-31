package com.myhome.focuscharge

import com.myhome.focuscharge.core.BoardGenerator
import com.myhome.focuscharge.core.ClickValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P3：点击校验只认 targetSequence[targetIndex].id。 */
class ClickValidatorTest {
    @Test
    fun `按序点击推进并在最后一张标记完成`() {
        val targets = BoardGenerator.numberTargets(4)
        for (i in targets.indices) {
            val outcome = ClickValidator.validate(targets[i].id, i, targets)
            assertTrue(outcome.hit)
            assertEquals(i == targets.lastIndex, outcome.finished)
            assertEquals(targets[i].id, outcome.expectedCardId)
        }
    }

    @Test
    fun `错位点击判失误不改变期望目标`() {
        val targets = BoardGenerator.numberTargets(4)
        val outcome = ClickValidator.validate("t3", 0, targets)
        assertFalse(outcome.hit)
        assertFalse(outcome.finished)
        assertEquals("t1", outcome.expectedCardId)
    }

    @Test
    fun `完成后越界点击不命中`() {
        val targets = BoardGenerator.numberTargets(3)
        val outcome = ClickValidator.validate("t1", 3, targets)
        assertFalse(outcome.hit)
        assertFalse(outcome.finished)
        assertEquals(null, outcome.expectedCardId)
    }
}
