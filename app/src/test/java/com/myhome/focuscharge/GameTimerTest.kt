package com.myhome.focuscharge

import com.myhome.focuscharge.utils.Clock
import com.myhome.focuscharge.utils.GameTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 可注入时钟验证计时器的开始、暂停、继续、重置。 */
class GameTimerTest {
    private class FakeClock : Clock {
        var now = 0L
        override fun nowMillis(): Long = now
    }

    @Test
    fun `暂停期间不计时继续后累加`() {
        val clock = FakeClock()
        val timer = GameTimer(clock)
        timer.start()
        clock.now = 3_400
        assertEquals(3.4, timer.elapsedSec(), 1e-9)
        timer.pause()
        clock.now = 99_000
        assertEquals(3.4, timer.elapsedSec(), 1e-9)
        assertFalse(timer.isRunning)
        timer.resume()
        clock.now = 101_600
        assertEquals(6.0, timer.elapsedSec(), 1e-9)
        assertTrue(timer.isRunning)
        timer.reset()
        assertEquals(0.0, timer.elapsedSec(), 1e-9)
        assertFalse(timer.isRunning)
    }
}
