package com.myhome.focuscharge

import com.myhome.focuscharge.utils.Clock

/** 确定性时钟：单测中手动推进毫秒。 */
class TestClock(var now: Long = 0L) : Clock {
    override fun nowMillis(): Long = now

    fun advanceSec(sec: Double) {
        now += (sec * 1000.0).toLong()
    }
}
